package io.github.abdurazaaqmohammed.re.dex;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.googlecode.d2j.dex.Dex2jar;

import org.benf.cfr.reader.api.CfrDriver;
import org.benf.cfr.reader.api.OutputSinkFactory;
import org.jd.core.v1.ClassFileToJavaSourceDecompiler;
import org.jd.core.v1.api.loader.Loader;
import org.jd.core.v1.api.printer.Printer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Multi-engine Smali/DEX-to-Java decompiler supporting JADX, CFR,
 * and JD-Core. Non-JADX engines convert the target DEX class to JVM
 * {@code .class} bytecode via {@code dex2jar} first.
 *
 * <p>Procyon and Vineflower are deliberately not shipped: Procyon-core
 * uses {@code MethodHandle.invokeExact} (Android API 26+, app minSdk is
 * 23, so it cannot be dexed), and Vineflower probes for a JDK runtime
 * image and loads its own class bytes through
 * {@code getResourceAsStream}, neither of which exists on Android.
 * Both fail on-device even though they pass on a desktop JVM.
 */
public final class MultiEngineDecompiler {

    public enum Backend {
        JADX("JADX"),
        CFR("CFR"),
        JD_CORE("JD-Core");

        public final String displayName;

        Backend(String displayName) {
            this.displayName = displayName;
        }
    }

    private MultiEngineDecompiler() {
    }

    @NonNull
    public static String decompile(@NonNull byte[] dexBytes,
                                   @NonNull String entryLabel,
                                   @NonNull String classDescriptorOrDotName,
                                   @NonNull Backend backend) throws IOException {
        if (backend == Backend.JADX) {
            return DexBrowserDecompiler.decompileDexBytesClass(dexBytes, entryLabel, classDescriptorOrDotName);
        }
        String descriptor = toDescriptor(classDescriptorOrDotName);
        String internalName = descriptor.substring(1, descriptor.length() - 1);
        byte[] singleClassDex = extractSingleClassDex(dexBytes, descriptor);
        File tmpDir = Files.createTempDirectory("mp_d2j_").toFile();
        try {
            // Directory destination, not a jar file: Dex2jar.to(Path) on a
            // file path creates the archive through a JDK ZipFS provider,
            // which Android does not ship ("cant find zipfs support").
            // The directory mode only needs java.nio.file, which the app
            // provides on all supported APIs via desugar_jdk_libs_nio.
            Dex2jar.from(singleClassDex).skipDebug(false).to(tmpDir.toPath());
            Map<String, byte[]> classes = readClassFiles(tmpDir, tmpDir);
            if (!classes.containsKey(internalName)) {
                throw new IOException("dex2jar did not emit class " + internalName);
            }
            switch (backend) {
                case CFR:
                    return decompileWithCfr(classes.get(internalName), internalName);
                case JD_CORE:
                    return decompileWithJdCore(classes, internalName);
                default:
                    throw new IOException("Unsupported backend: " + backend);
            }
        } catch (IOException ioe) {
            throw ioe;
        } catch (Throwable t) {
            throw new IOException(backend.displayName + " failed: " + t.getMessage(), t);
        } finally {
            deleteTreeQuietly(tmpDir);
        }
    }

    @NonNull
    static String toDescriptor(@NonNull String classDescriptorOrDotName) {
        String s = classDescriptorOrDotName.trim();
        if (s.startsWith("L") && s.endsWith(";")) return s;
        return "L" + s.replace('.', '/') + ";";
    }

    @NonNull
    private static byte[] extractSingleClassDex(@NonNull byte[] dexBytes,
                                                @NonNull String descriptor) throws IOException {
        try {
            DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), dexBytes);
            for (DexBackedClassDef cd : dex.getClasses()) {
                if (descriptor.equals(cd.getType())) {
                    MemoryDataStore store = new MemoryDataStore();
                    ImmutableDexFile single = new ImmutableDexFile(
                            dex.getOpcodes(), Collections.<ClassDef>singletonList(cd));
                    DexPool.writeTo(store, single);
                    return store.getData();
                }
            }
        } catch (Throwable ignored) {
            // Fall back to passing the full dexBytes to dex2jar if filtering fails.
        }
        return dexBytes;
    }

    @NonNull
    private static Map<String, byte[]> readClassFiles(@NonNull File root, @NonNull File dir) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        File[] children = dir.listFiles();
        if (children == null) return out;
        for (File child : children) {
            if (child.isDirectory()) {
                out.putAll(readClassFiles(root, child));
            } else if (child.getName().endsWith(".class")) {
                String relative = root.toURI().relativize(child.toURI()).getPath();
                String internal = relative.substring(0, relative.length() - 6);
                try (InputStream is = new java.io.FileInputStream(child)) {
                    out.put(internal, readAllBytes(is));
                }
            }
        }
        return out;
    }

    @NonNull
    private static String decompileWithCfr(@Nullable byte[] classBytes,
                                           @NonNull String internalName) throws IOException {
        if (classBytes == null) {
            throw new IOException("Missing class bytes for " + internalName);
        }
        // Analyse only the target .class file. Analysing the whole dex2jar
        // output jar concatenates every class in the dex into the result
        // whenever single-class dex extraction falls back to the full dex.
        File tmpDir = Files.createTempDirectory("mp_cfr_").toFile();
        try {
            File classFile = new File(tmpDir, internalName + ".class");
            File parent = classFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(classFile)) {
                fos.write(classBytes);
            }
            final StringBuilder result = new StringBuilder();
            OutputSinkFactory sink = new OutputSinkFactory() {
                @Override
                public List<SinkClass> getSupportedSinks(SinkType sinkType, Collection<SinkClass> available) {
                    if (sinkType == SinkType.JAVA && available.contains(SinkClass.STRING)) {
                        return Collections.singletonList(SinkClass.STRING);
                    }
                    return Collections.emptyList();
                }

                @Override
                public <T> Sink<T> getSink(SinkType sinkType, SinkClass sinkClass) {
                    return sinkable -> {
                        if (sinkType == SinkType.JAVA && sinkable instanceof String) {
                            result.append((String) sinkable);
                        }
                    };
                }
            };
            CfrDriver driver = new CfrDriver.Builder()
                    .withOutputSink(sink)
                    .build();
            driver.analyse(Collections.singletonList(classFile.getAbsolutePath()));
            if (result.length() == 0) {
                throw new IOException("CFR produced empty output for " + internalName);
            }
            return result.toString();
        } finally {
            deleteTreeQuietly(tmpDir);
        }
    }

    @NonNull
    private static String decompileWithJdCore(@NonNull Map<String, byte[]> classes,
                                              @NonNull String internalName) throws Exception {
        Loader loader = new Loader() {
            @Override
            public byte[] load(String name) throws IOException {
                return classes.get(name);
            }

            @Override
            public boolean canLoad(String name) {
                return classes.containsKey(name);
            }
        };
        StringBuilderPrinter printer = new StringBuilderPrinter();
        new ClassFileToJavaSourceDecompiler().decompile(loader, printer, internalName);
        String out = printer.toString();
        if (out.trim().isEmpty()) {
            throw new IOException("JD-Core produced empty output for " + internalName);
        }
        return out;
    }

    private static void deleteTreeQuietly(@NonNull File dir) {
        File[] children = dir.listFiles();
        if (children != null) {
            for (File c : children) deleteTreeQuietly(c);
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }

    @NonNull
    private static byte[] readAllBytes(@NonNull InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static final class StringBuilderPrinter implements Printer {
        private final StringBuilder sb = new StringBuilder();
        private int indentation = 0;

        @Override public void start(int maxLineNumber, int majorVersion, int minorVersion) {}
        @Override public void end() {}
        @Override public void printText(String text) { sb.append(text); }
        @Override public void printNumericConstant(String constant) { sb.append(constant); }
        @Override public void printStringConstant(String constant, String ownerInternalName) { sb.append(constant); }
        @Override public void printKeyword(String keyword) { sb.append(keyword); }
        @Override public void printDeclaration(int type, String internalTypeName, String name, String descriptor) { sb.append(name); }
        @Override public void printReference(int type, String internalTypeName, String name, String descriptor, String ownerInternalName) { sb.append(name); }
        @Override public void indent() { indentation++; }
        @Override public void unindent() { if (indentation > 0) indentation--; }
        @Override public void startLine(int lineNumber) {
            for (int i = 0; i < indentation; i++) sb.append("    ");
        }
        @Override public void endLine() { sb.append('\n'); }
        @Override public void extraLine(int count) {
            for (int i = 0; i < count; i++) sb.append('\n');
        }
        @Override public void startMarker(int type) {}
        @Override public void endMarker(int type) {}
        @NonNull @Override public String toString() { return sb.toString(); }
    }
}
