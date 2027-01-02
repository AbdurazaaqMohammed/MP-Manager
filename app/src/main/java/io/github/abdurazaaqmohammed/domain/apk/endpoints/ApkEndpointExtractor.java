package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;

import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.flutter.DartStringsExtractor;
import io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterDetector;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Offline APK endpoint scanner. Reads every {@code classes*.dex} instruction
 * string reference with class/method evidence, the global string pool of
 * {@code resources.arsc}, and printable strings from Flutter Dart libraries,
 * then normalizes and deduplicates the results.
 */
public final class ApkEndpointExtractor {

    private static final String ARSC_NAME = "resources.arsc";
    private static final int MIN_DART_STRING_LENGTH = 4;

    private ApkEndpointExtractor() {
    }

    public static ApkEndpointReport extract(File apkFile) throws IOException {
        return extract(apkFile, null, null);
    }

    public static ApkEndpointReport extract(
            File apkFile, TransferControl control, OperationProgress progress) throws IOException {
        if (apkFile == null || !apkFile.isFile()) {
            throw new IOException("APK file not found");
        }
        List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
        List<FileHeader> dexHeaders = new ArrayList<>();
        List<FileHeader> dartHeaders = new ArrayList<>();
        FileHeader arscHeader = null;
        for (FileHeader header : headers) {
            if (header == null) continue;
            String name = header.getFileName();
            if (isDexEntry(name)) {
                dexHeaders.add(header);
            } else if (ARSC_NAME.equals(name) && arscHeader == null) {
                arscHeader = header;
            } else if (FlutterDetector.isFlutterLibraryEntry(name)) {
                dartHeaders.add(header);
            }
        }
        dexHeaders.sort(Comparator
                .comparingInt((FileHeader header) -> dexIndex(header.getFileName()))
                .thenComparing(header -> header.getFileName()));
        dartHeaders.sort(Comparator.comparing(FileHeader::getFileName));

        long totalWork = 0L;
        for (FileHeader header : dexHeaders) totalWork += Math.max(0L, header.getUncompressedSize());
        if (arscHeader != null) totalWork += Math.max(0L, arscHeader.getUncompressedSize());
        for (FileHeader header : dartHeaders) totalWork += Math.max(0L, header.getUncompressedSize());
        if (totalWork <= 0L) totalWork = 1L;

        Map<String, Accumulator> entries = new LinkedHashMap<>();
        Set<String> seenDexStrings = new HashSet<>();
        int dexStringsScanned = 0;
        long doneWork = 0L;

        for (FileHeader header : dexHeaders) {
            checkpoint(control, progress);
            String dexName = header.getFileName();
            reportMessage(progress, "Scanning " + dexName);
            try (InputStream in = ZipCompat.openEntry(apkFile, dexName)) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                FileUtils.copyFile(in, buffer);
                DexBackedDexFile dex = new DexBackedDexFile(
                        Opcodes.getDefault(), buffer.toByteArray());
                for (ClassDef classDef : dex.getClasses()) {
                    checkpoint(control, progress);
                    String className = normalizeClassType(classDef.getType());
                    for (Method method : classDef.getMethods()) {
                        MethodImplementation implementation = method.getImplementation();
                        if (implementation == null) continue;
                        String methodName = method.getName();
                        for (Instruction instruction : implementation.getInstructions()) {
                            if (!(instruction instanceof ReferenceInstruction)) continue;
                            Object reference = ((ReferenceInstruction) instruction).getReference();
                            if (!(reference instanceof StringReference)) continue;
                            String raw = ((StringReference) reference).getString();
                            if (raw == null) continue;
                            if (seenDexStrings.add(raw)) dexStringsScanned++;
                            EndpointClassifier.Result match = EndpointClassifier.classify(raw);
                            if (match == null) continue;
                            add(entries, match,
                                    new EndpointEvidence(dexName, className, methodName));
                        }
                    }
                }
            } catch (IOException e) {
                throw new IOException("Failed to scan " + dexName + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                if (TransferCancelledException.isCancellation(e)) throw e;
                throw new IOException("Failed to scan " + dexName + ": " + e.getMessage(), e);
            }
            doneWork += Math.max(0L, header.getUncompressedSize());
            reportProgress(progress, doneWork, totalWork);
        }

        boolean arscPresent = arscHeader != null;
        int arscStringsScanned = 0;
        if (arscHeader != null) {
            checkpoint(control, progress);
            reportMessage(progress, "Scanning " + ARSC_NAME);
            try (InputStream in = ZipCompat.openEntry(apkFile, ARSC_NAME)) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                FileUtils.copyFile(in, buffer);
                List<String> strings = ArscStringPoolReader.read(buffer.toByteArray());
                arscStringsScanned = strings.size();
                for (int i = 0; i < strings.size(); i++) {
                    if ((i & 0xff) == 0) checkpoint(control, progress);
                    EndpointClassifier.Result match = EndpointClassifier.classify(strings.get(i));
                    if (match == null) continue;
                    add(entries, match, new EndpointEvidence(ARSC_NAME, "", ""));
                }
            } catch (IOException e) {
                throw new IOException("Failed to scan " + ARSC_NAME + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                if (TransferCancelledException.isCancellation(e)) throw e;
                throw new IOException("Failed to scan " + ARSC_NAME + ": " + e.getMessage(), e);
            }
            doneWork += Math.max(0L, arscHeader.getUncompressedSize());
            reportProgress(progress, doneWork, totalWork);
        }

        Set<String> seenDartStrings = new HashSet<>();
        for (FileHeader header : dartHeaders) {
            checkpoint(control, progress);
            String libName = header.getFileName();
            reportMessage(progress, "Scanning " + libName);
            try (InputStream in = ZipCompat.openEntry(apkFile, libName)) {
                DartStringsExtractor.scanStream(in, MIN_DART_STRING_LENGTH,
                        () -> checkpoint(control, progress),
                        raw -> {
                            seenDartStrings.add(raw);
                            EndpointClassifier.Result match = EndpointClassifier.classify(raw);
                            if (match == null) return;
                            add(entries, match, new EndpointEvidence(libName, "", ""));
                        });
            } catch (IOException e) {
                throw new IOException("Failed to scan " + libName + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                if (TransferCancelledException.isCancellation(e)) throw e;
                throw new IOException("Failed to scan " + libName + ": " + e.getMessage(), e);
            }
            doneWork += Math.max(0L, header.getUncompressedSize());
            reportProgress(progress, doneWork, totalWork);
        }

        List<ApkEndpointEntry> result = new ArrayList<>(entries.size());
        for (Map.Entry<String, Accumulator> item : entries.entrySet()) {
            Accumulator value = item.getValue();
            result.add(new ApkEndpointEntry(item.getKey(), value.category,
                    new ArrayList<>(value.evidence)));
        }
        return new ApkEndpointReport(result, dexHeaders.size(), dexStringsScanned,
                arscStringsScanned, arscPresent, dartHeaders.size(), seenDartStrings.size());
    }

    public static void exportToFile(ApkEndpointReport report, File outputFile) throws IOException {
        if (report == null) throw new IOException("Missing endpoint report");
        if (outputFile == null) throw new IOException("Missing output file");
        try (FileOutputStream out = new FileOutputStream(outputFile)) {
            out.write(report.toText().getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static void add(
            Map<String, Accumulator> entries,
            EndpointClassifier.Result match,
            EndpointEvidence evidence) {
        Accumulator accumulator = entries.get(match.endpoint());
        if (accumulator == null) {
            accumulator = new Accumulator(match.category());
            entries.put(match.endpoint(), accumulator);
        }
        accumulator.evidence.add(evidence);
    }

    private static void checkpoint(
            TransferControl control, OperationProgress progress) throws IOException {
        if (control != null) control.checkpoint();
        if (progress != null) {
            if (progress.isCancelled()) throw new TransferCancelledException();
            progress.checkpoint();
        }
    }

    private static void reportMessage(OperationProgress progress, String message) {
        if (progress != null) progress.onMessage(message);
    }

    private static void reportProgress(OperationProgress progress, long done, long total) {
        if (progress != null) progress.update(done, total);
    }

    private static boolean isDexEntry(String name) {
        if (name == null || !name.startsWith("classes") || !name.endsWith(".dex")) return false;
        if (name.length() == "classes.dex".length()) return "classes.dex".equals(name);
        String number = name.substring("classes".length(), name.length() - ".dex".length());
        if (number.isEmpty()) return false;
        for (int i = 0; i < number.length(); i++) {
            char c = number.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static int dexIndex(String name) {
        if ("classes.dex".equals(name)) return 1;
        String number = name.substring("classes".length(), name.length() - ".dex".length());
        try {
            return Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static String normalizeClassType(String type) {
        if (type == null) return "";
        if (type.startsWith("L") && type.endsWith(";") && type.length() >= 2) {
            type = type.substring(1, type.length() - 1);
        }
        return type.replace('/', '.');
    }

    private static final class Accumulator {
        final EndpointCategory category;
        final LinkedHashSet<EndpointEvidence> evidence = new LinkedHashSet<>();

        Accumulator(EndpointCategory category) {
            this.category = category;
        }
    }
}
