package io.github.abdurazaaqmohammed.testkit;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import io.github.abdu.utils.ZstdBridge;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import org.junit.Assume;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Shared static helpers of the JVM unit tests. Each method body moved here unchanged. */
public final class JvmTestSupport {
    private JvmTestSupport() {}

    public static void assemble(File smali, File dex) throws IOException {
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dex.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        assertTrue(Smali.assemble(options, smali.getPath()));
    }

    public static void assertSentinelIntact(File outside) throws Exception {
        File sentinel = new File(outside, "sentinel.txt");
        assertTrue("outside sentinel still present", sentinel.isFile());
        assertEquals("do not delete", readText(sentinel));
    }

    public static void assumeNativeZstd() {
        Assume.assumeTrue("native zstd not available on this host",
                ZstdBridge.isLoaded());
    }

    public static byte[] buildMobi(boolean withExth) throws Exception {
        java.io.ByteArrayOutputStream rec0 = new java.io.ByteArrayOutputStream();
        rec0.write(new byte[16]); // PalmDOC header, filled below
        byte[] mobiHeader = new byte[264];
        System.arraycopy("MOBI".getBytes(StandardCharsets.ISO_8859_1), 0, mobiHeader, 0, 4);
        putU32(mobiHeader, 4, 264);
        putU32(mobiHeader, 8, 2);
        putU32(mobiHeader, 12, 1252);
        putU32(mobiHeader, 20, 6);
        rec0.write(mobiHeader);
        if (withExth) {
            byte[] author = "Mobi Author".getBytes(StandardCharsets.ISO_8859_1);
            byte[] title = "Mobi Title".getBytes(StandardCharsets.ISO_8859_1);
            int exthLen = 12 + (8 + author.length) + (8 + title.length);
            rec0.write("EXTH".getBytes(StandardCharsets.ISO_8859_1));
            writeU32(rec0, exthLen);
            writeU32(rec0, 2);
            writeU32(rec0, 100);
            writeU32(rec0, 8 + author.length);
            rec0.write(author);
            writeU32(rec0, 503);
            writeU32(rec0, 8 + title.length);
            rec0.write(title);
        }
        byte[] rec0Bytes = rec0.toByteArray();
        putU16(rec0Bytes, 0, 2);   // compression PalmDOC (irrelevant here)
        putU32(rec0Bytes, 4, 100); // text length
        putU16(rec0Bytes, 8, 5);   // text records -> unitCount

        byte[] textRecord = "hello".getBytes(StandardCharsets.ISO_8859_1);
        int headerSize = 78;
        int rec0Offset = headerSize + 2 * 8;
        int rec1Offset = rec0Offset + rec0Bytes.length;
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] header = new byte[headerSize];
        byte[] name = "Mobi Name".getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(name, 0, header, 0, name.length);
        putU16(header, 76, 2);
        out.write(header);
        writeU32(out, rec0Offset);
        out.write(new byte[4]);
        writeU32(out, rec1Offset);
        out.write(new byte[4]);
        out.write(rec0Bytes);
        out.write(textRecord);
        return out.toByteArray();
    }

    public static byte[] bytes(int len, int seed) {
        byte[] b = new byte[len];
        for (int i = 0; i < len; i++) b[i] = (byte) ((seed * 31 + i * 7) & 0xFF);
        return b;
    }

    public static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    public static int countOccurrences(String text, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = text.indexOf(needle, from);
            if (at < 0) return count;
            count++;
            from = at + needle.length();
        }
    }

    public static byte[] deflate(byte[] data) throws IOException {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED, true);
        try {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            while (!deflater.finished()) {
                int n = deflater.deflate(buf);
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    public static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }

    public static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return classDef;
        }
        return null;
    }

    public static File findLib(String abi, String name) {
        String rel = "jniLibs/" + abi + "/" + name;
        String[] prefixes = {"app/src/main/", "src/main/", "../app/src/main/", "../../app/src/main/"};
        for (String prefix : prefixes) {
            File f = new File(prefix + rel);
            if (f.isFile()) return f;
        }
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParentFile()) {
            File f = new File(dir, "app/src/main/" + rel);
            if (f.isFile()) return f;
        }
        return null;
    }

    public static Charset gbk() {
        return Charset.forName("GBK");
    }

    public static List<Instruction> instructions(Method method) {
        List<Instruction> instructions = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            instructions.add(instruction);
        }
        return instructions;
    }

    public static String invokedName(Instruction instruction) {
        return ((MethodReference) ((ReferenceInstruction) instruction).getReference()).getName();
    }

    public static byte[] key(String seed) {
        return ("ssh-ed25519 " + seed).getBytes(StandardCharsets.UTF_8);
    }

    public static List<String> lines(String... values) {
        return Arrays.asList(values);
    }

    public static Method namedMethod(ClassDef classDef, String name) {
        for (Method method : classDef.getMethods()) {
            if (method.getName().equals(name)) return method;
        }
        throw new AssertionError("Missing " + name);
    }

    public static SecretKey newKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        return generator.generateKey();
    }

    public static byte[] payload(int size) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) data[i] = (byte) ('a' + (i % 26));
        return data;
    }

    public static void putU16(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >> 8);
        data[offset + 1] = (byte) value;
    }

    public static void putU32(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >> 24);
        data[offset + 1] = (byte) (value >> 16);
        data[offset + 2] = (byte) (value >> 8);
        data[offset + 3] = (byte) value;
    }

    public static String read(Path p) throws IOException {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    public static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }

    public static String readText(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    public static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    public static String shell() {
        for (String candidate : new String[] {"C:/Program Files/Git/bin/sh.exe", "/bin/sh"}) {
            if (new File(candidate).isFile()) return candidate;
        }
        return null;
    }

    public static Map<String, Integer> single(String key, int value) {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put(key, value);
        return map;
    }

    public static Map<String, String> tree(String... alternating) {
        Map<String, String> map = new TreeMap<>();
        for (int i = 0; i < alternating.length; i += 2) {
            map.put(alternating[i], alternating[i + 1]);
        }
        return map;
    }

    public static int u16(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    public static long u32(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8)
                | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }

    public static void writeFile(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    public static void writeLength(ByteArrayOutputStream out, int length) {
        if (length > 0x7f) {
            out.write(((length >> 8) & 0x7f) | 0x80);
            out.write(length & 0xff);
        } else {
            out.write(length);
        }
    }

    public static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    public static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static void writeTree(File base, Map<String, String> files) throws Exception {
        for (Map.Entry<String, String> entry : files.entrySet()) {
            File file = new File(base, entry.getKey());
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            writeText(file, entry.getValue());
        }
    }

    public static void writeU32(java.io.ByteArrayOutputStream out, int value) throws Exception {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    public static void writeZip(File zipFile, String entryName, String content) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }
}
