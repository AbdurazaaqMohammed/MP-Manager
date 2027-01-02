package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** JVM fixture tests for the APK endpoint extractor, report and export. */
public class ApkEndpointExtractorTest {

    private static final int PUBLIC_STATIC =
            AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue();

    @Test
    public void extractsDexAndArscEvidenceWithDeduplication() throws Exception {
        File dir = Files.createTempDirectory("endpoint-extract").toFile();
        byte[] dexBytes = dex(
                clazz("Lfixture/Net;",
                        method("Lfixture/Net;", "fetch",
                                "HTTPS://API.Example.COM:443/v1/items/?page=2#frag",
                                "/account/login.php?next=/home",
                                "https://schemas.android.com/apk/res/android",
                                "/res/drawable/icon.png",
                                "plain-string"),
                        method("Lfixture/Net;", "other",
                                "https://api.example.com/v1/items",
                                "https://cdn.example.com/assets/app.js",
                                "/qbank/get_questions.php",
                                "/qbank/get_questions.php")),
                clazz("Lfixture/Extra;",
                        method("Lfixture/Extra;", "run",
                                "https://api.example.com/v1/items")));
        byte[] arscBytes = arsc(
                "https://nirnoi.com/somadhan/user",
                "/qbank/get_questions.php",
                "HTTPS://API.Example.COM:443/v1/items/",
                "not a url",
                "https://example.com/static/logo.png");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("classes.dex", dexBytes);
        entries.put("resources.arsc", arscBytes);
        File apk = apk(dir, "sample.apk", entries);

        ApkEndpointReport report = ApkEndpointExtractor.extract(apk);
        assertEquals(1, report.dexFilesScanned());
        assertEquals(8, report.dexStringsScanned());
        assertEquals(5, report.arscStringsScanned());
        assertTrue(report.resourcesArscPresent());
        assertEquals(2, report.urlCount());
        assertEquals(2, report.endpointCount());
        assertEquals(4, report.entries().size());

        ApkEndpointEntry api = entry(report, "https://api.example.com/v1/items");
        assertNotNull(api);
        assertEquals(EndpointCategory.URL, api.category());
        assertEquals(4, api.evidence().size());
        assertTrue(api.evidence().contains(
                new EndpointEvidence("classes.dex", "fixture.Net", "fetch")));
        assertTrue(api.evidence().contains(
                new EndpointEvidence("classes.dex", "fixture.Net", "other")));
        assertTrue(api.evidence().contains(
                new EndpointEvidence("classes.dex", "fixture.Extra", "run")));
        assertTrue(api.evidence().contains(
                new EndpointEvidence("resources.arsc", "", "")));

        ApkEndpointEntry account = entry(report, "/account/login.php");
        assertNotNull(account);
        assertEquals(EndpointCategory.ENDPOINT, account.category());
        assertEquals(List.of(new EndpointEvidence("classes.dex", "fixture.Net", "fetch")),
                account.evidence());
        assertEquals("classes.dex: fixture.Net#fetch",
                account.evidence().get(0).display());
        assertTrue(account.evidence().get(0).hasLocation());

        ApkEndpointEntry qbank = entry(report, "/qbank/get_questions.php");
        assertNotNull(qbank);
        assertEquals(2, qbank.evidence().size());
        assertTrue(qbank.evidence().contains(
                new EndpointEvidence("classes.dex", "fixture.Net", "other")));
        assertTrue(qbank.evidence().contains(
                new EndpointEvidence("resources.arsc", "", "")));

        ApkEndpointEntry nirnoi = entry(report, "https://nirnoi.com/somadhan/user");
        assertNotNull(nirnoi);
        assertEquals(EndpointCategory.URL, nirnoi.category());
        assertEquals(List.of(new EndpointEvidence("resources.arsc", "", "")),
                nirnoi.evidence());
        assertEquals("resources.arsc", nirnoi.evidence().get(0).display());
        assertFalse(nirnoi.evidence().get(0).hasLocation());

        String text = report.toText();
        assertTrue(text.startsWith("# APK Endpoint Report\n"));
        assertTrue(text.contains(
                "# URLs: 2 | Endpoints: 2 | DEX files: 1 | DEX strings: 8 | ARSC strings: 5\n"));
        assertTrue(text.contains("[URL] https://api.example.com/v1/items\n"));
        assertTrue(text.contains("[Endpoint] /account/login.php\n"));
        assertTrue(text.contains("  classes.dex: fixture.Net#fetch\n"));
        assertTrue(text.contains("  resources.arsc\n"));
        assertFalse(text.contains("schemas.android.com"));
        assertFalse(text.contains("assets/app.js"));
    }

    @Test
    public void scansFlutterLibrariesAndBaseRelativePaths() throws Exception {
        File dir = Files.createTempDirectory("endpoint-flutter").toFile();
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("classes.dex", dex(clazz("Lfixture/Net;",
                method("Lfixture/Net;", "run", "/api/dex-only"))));
        entries.put("lib/arm64-v8a/libapp.so", dartLibrary(
                "https://prod.shomadhanbd.com/api/",
                "v1/questions/blocks/",
                "v1/auth/login/?next=/home",
                "/api/questions/available-count",
                "package:shomadhan/data/source.dart",
                "assets/images/logo.png",
                "v1/users/%s",
                "v1/questions/blocks/"));
        entries.put("lib/armeabi-v7a/libapp.so", dartLibrary(
                "v1/questions/blocks/",
                "/api/arm32-only"));
        entries.put("lib/arm64-v8a/libflutter.so", dartLibrary(
                "https://example.com/flutter-engine",
                "/api/flutter-bridge"));
        entries.put("assets/notlibapp.so", dartLibrary("/api/decoy"));
        entries.put("lib/arm64-v8a/libapp.so.bak", dartLibrary("/api/backup"));
        File apk = apk(dir, "flutter.apk", entries);

        ApkEndpointReport report = ApkEndpointExtractor.extract(apk);
        assertEquals(1, report.dexFilesScanned());
        assertEquals(1, report.dexStringsScanned());
        assertEquals(0, report.arscStringsScanned());
        assertFalse(report.resourcesArscPresent());
        assertEquals(3, report.dartFilesScanned());
        assertEquals(10, report.dartStringsScanned());
        assertEquals(2, report.urlCount());
        assertEquals(6, report.endpointCount());
        assertEquals(8, report.entries().size());

        ApkEndpointEntry baseUrl = entry(report, "https://prod.shomadhanbd.com/api");
        assertNotNull(baseUrl);
        assertEquals(List.of(new EndpointEvidence(
                        "lib/arm64-v8a/libapp.so", "", "")),
                baseUrl.evidence());
        assertEquals("lib/arm64-v8a/libapp.so", baseUrl.evidence().get(0).display());
        assertFalse(baseUrl.evidence().get(0).hasLocation());

        ApkEndpointEntry blocks = entry(report, "v1/questions/blocks");
        assertNotNull(blocks);
        assertEquals(EndpointCategory.ENDPOINT, blocks.category());
        assertEquals(2, blocks.evidence().size());
        assertTrue(blocks.evidence().contains(new EndpointEvidence(
                "lib/arm64-v8a/libapp.so", "", "")));
        assertTrue(blocks.evidence().contains(new EndpointEvidence(
                "lib/armeabi-v7a/libapp.so", "", "")));

        ApkEndpointEntry login = entry(report, "v1/auth/login");
        assertNotNull(login);
        assertNotNull(entry(report, "https://example.com/flutter-engine"));
        assertNotNull(entry(report, "/api/flutter-bridge"));
        assertNotNull(entry(report, "/api/arm32-only"));
        assertNotNull(entry(report, "/api/dex-only"));
        assertNull(entry(report, "/api/decoy"));
        assertNull(entry(report, "/api/backup"));

        String text = report.toText();
        assertTrue(text.contains(
                "# URLs: 2 | Endpoints: 6 | DEX files: 1 | DEX strings: 1 | ARSC strings: 0\n"));
        assertTrue(text.contains("# Dart files: 3 | Dart strings: 10\n"));
        assertTrue(text.contains("# resources.arsc: not found\n"));
        assertTrue(text.contains("[Endpoint] v1/questions/blocks\n"));
        assertTrue(text.contains("  lib/arm64-v8a/libapp.so\n"));
        assertTrue(text.contains("  lib/armeabi-v7a/libapp.so\n"));
        assertFalse(text.contains("/api/decoy"));
        assertFalse(text.contains("/api/backup"));

        List<String> messages = new ArrayList<>();
        List<long[]> updates = new ArrayList<>();
        ApkEndpointReport second = ApkEndpointExtractor.extract(apk, null,
                new OperationProgress() {
                    @Override
                    public void onMessage(String message) {
                        messages.add(message);
                    }

                    @Override
                    public void update(long done, long total) {
                        updates.add(new long[]{done, total});
                    }
                });
        assertEquals(10, second.dartStringsScanned());
        assertEquals(List.of("Scanning classes.dex",
                "Scanning lib/arm64-v8a/libapp.so",
                "Scanning lib/arm64-v8a/libflutter.so",
                "Scanning lib/armeabi-v7a/libapp.so"), messages);
        assertFalse(updates.isEmpty());
        long[] last = updates.get(updates.size() - 1);
        assertTrue(last[1] > 0);
        assertEquals(last[1], last[0]);
    }

    @Test
    public void scansDexFilesInNumericOrderAndExportsUtf8() throws Exception {
        File dir = Files.createTempDirectory("endpoint-order").toFile();
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("classes10.dex", dex(clazz("Lfixture/Ten;",
                method("Lfixture/Ten;", "run", "/api/ten", "/api/测试"))));
        entries.put("classes2.dex", dex(clazz("Lfixture/Two;",
                method("Lfixture/Two;", "run", "/api/two"))));
        entries.put("classes.dex", dex(clazz("Lfixture/One;",
                method("Lfixture/One;", "run", "/api/one"))));
        entries.put("classesbad.dex", new byte[]{1, 2, 3});
        entries.put("sub/classes3.dex", new byte[]{1, 2, 3});
        entries.put("classes1.dex.bak", new byte[]{1, 2, 3});
        File apk = apk(dir, "multi.apk", entries);

        ApkEndpointReport report = ApkEndpointExtractor.extract(apk);
        assertEquals(3, report.dexFilesScanned());
        assertEquals(4, report.dexStringsScanned());
        assertEquals(0, report.arscStringsScanned());
        assertFalse(report.resourcesArscPresent());
        List<String> endpoints = new ArrayList<>();
        for (ApkEndpointEntry entry : report.entries()) endpoints.add(entry.endpoint());
        assertEquals(List.of("/api/one", "/api/two", "/api/ten", "/api/测试"), endpoints);
        assertEquals(0, report.urlCount());
        assertEquals(4, report.endpointCount());

        String text = report.toText();
        assertTrue(text.contains("# resources.arsc: not found\n"));
        File out = new File(dir, "report.txt");
        ApkEndpointExtractor.exportToFile(report, out);
        assertEquals(text, Files.readString(out.toPath(), StandardCharsets.UTF_8));
        assertTrue(Files.readString(out.toPath(), StandardCharsets.UTF_8)
                .contains("[Endpoint] /api/测试\n"));
    }

    @Test
    public void handlesEmptyArchiveAndInvalidInputs() throws Exception {
        File dir = Files.createTempDirectory("endpoint-errors").toFile();
        File empty = apk(dir, "empty.apk", Map.of());
        ApkEndpointReport emptyReport = ApkEndpointExtractor.extract(empty);
        assertTrue(emptyReport.entries().isEmpty());
        assertEquals(0, emptyReport.dexFilesScanned());
        assertEquals(0, emptyReport.dexStringsScanned());
        assertEquals(0, emptyReport.arscStringsScanned());
        assertEquals(0, emptyReport.dartFilesScanned());
        assertEquals(0, emptyReport.dartStringsScanned());
        assertFalse(emptyReport.resourcesArscPresent());

        ApkEndpointReport normalized = new ApkEndpointReport(null, -1, -1, -1, false);
        assertTrue(normalized.entries().isEmpty());
        assertEquals(0, normalized.dexFilesScanned());
        assertEquals(0, normalized.dexStringsScanned());
        assertEquals(0, normalized.arscStringsScanned());
        assertEquals(0, normalized.dartFilesScanned());
        assertEquals(0, normalized.dartStringsScanned());
        ApkEndpointReport normalizedDart =
                new ApkEndpointReport(null, -1, -1, -1, false, -1, -1);
        assertEquals(0, normalizedDart.dartFilesScanned());
        assertEquals(0, normalizedDart.dartStringsScanned());
        assertEquals("", new ApkEndpointEntry(null, null, null).endpoint());

        File badDex = apk(dir, "bad-dex.apk",
                Map.of("classes.dex", new byte[]{1, 2, 3}));
        IOException dexError = assertThrows(IOException.class,
                () -> ApkEndpointExtractor.extract(badDex));
        assertTrue(dexError.getMessage().contains("classes.dex"));

        byte[] validDex = dex(clazz("Lfixture/One;",
                method("Lfixture/One;", "run", "/api/one")));
        Map<String, byte[]> badArscEntries = new LinkedHashMap<>();
        badArscEntries.put("classes.dex", validDex);
        badArscEntries.put("resources.arsc", new byte[]{1, 2, 3});
        File badArsc = apk(dir, "bad-arsc.apk", badArscEntries);
        IOException arscError = assertThrows(IOException.class,
                () -> ApkEndpointExtractor.extract(badArsc));
        assertTrue(arscError.getMessage().contains("resources.arsc"));

        assertThrows(IOException.class,
                () -> ApkEndpointExtractor.extract((File) null));
        assertThrows(IOException.class,
                () -> ApkEndpointExtractor.extract(new File(dir, "missing.apk")));
        assertThrows(IOException.class,
                () -> ApkEndpointExtractor.exportToFile(null, new File(dir, "x.txt")));
        assertThrows(IOException.class,
                () -> ApkEndpointExtractor.exportToFile(emptyReport, null));
        assertThrows(IOException.class, () -> ApkEndpointExtractor.exportToFile(
                emptyReport, new File(dir, "missing/out.txt")));
    }

    @Test
    public void reportsProgressAndHonorsCancellation() throws Exception {
        File dir = Files.createTempDirectory("endpoint-progress").toFile();
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("classes.dex", dex(clazz("Lfixture/One;",
                method("Lfixture/One;", "run", "/api/one"))));
        entries.put("resources.arsc", arsc("https://example.com/api"));
        File apk = apk(dir, "progress.apk", entries);

        List<String> messages = new ArrayList<>();
        List<long[]> updates = new ArrayList<>();
        OperationProgress progress = new OperationProgress() {
            @Override
            public void onMessage(String message) {
                messages.add(message);
            }

            @Override
            public void update(long done, long total) {
                updates.add(new long[]{done, total});
            }
        };
        ApkEndpointReport report = ApkEndpointExtractor.extract(apk, null, progress);
        assertEquals(2, report.entries().size());
        assertEquals(List.of("Scanning classes.dex", "Scanning resources.arsc"),
                messages);
        assertFalse(updates.isEmpty());
        long[] last = updates.get(updates.size() - 1);
        assertTrue(last[1] > 0);
        assertEquals(last[1], last[0]);

        TransferControl control = new TransferControl();
        control.cancel();
        assertThrows(TransferCancelledException.class,
                () -> ApkEndpointExtractor.extract(apk, control, null));

        OperationProgress cancelled = new OperationProgress() {
            @Override
            public boolean isCancelled() {
                return true;
            }
        };
        assertThrows(TransferCancelledException.class,
                () -> ApkEndpointExtractor.extract(apk, null, cancelled));

        OperationProgress failing = new OperationProgress() {
            @Override
            public void checkpoint() throws IOException {
                throw new IOException("stop");
            }
        };
        IOException error = assertThrows(IOException.class,
                () -> ApkEndpointExtractor.extract(apk, null, failing));
        assertEquals("stop", error.getMessage());
    }

    private static ApkEndpointEntry entry(ApkEndpointReport report, String endpoint) {
        for (ApkEndpointEntry entry : report.entries()) {
            if (entry.endpoint().equals(endpoint)) return entry;
        }
        return null;
    }

    private static byte[] dex(ClassDef... classes) throws Exception {
        DexPool pool = new DexPool(Opcodes.forApi(21));
        for (ClassDef classDef : classes) pool.internClass(classDef);
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return Arrays.copyOf(store.getData(), store.getSize());
    }

    private static ClassDef clazz(String type, ImmutableMethod... methods) {
        return new ImmutableClassDef(type, AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", null, null, null, null,
                Arrays.asList(methods));
    }

    private static ImmutableMethod method(String type, String name, String... strings) {
        List<Instruction> instructions = new ArrayList<>();
        for (String value : strings) {
            instructions.add(new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, 0,
                    new ImmutableStringReference(value)));
        }
        instructions.add(new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0));
        return new ImmutableMethod(type, name, List.of(), "Ljava/lang/String;",
                PUBLIC_STATIC, null, null,
                new ImmutableMethodImplementation(1, instructions, null, null));
    }

    private static File apk(File dir, String name, Map<String, byte[]> entries)
            throws IOException {
        File out = new File(dir, name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out;
    }

    private static byte[] dartLibrary(String... strings) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0);
        for (String value : strings) {
            out.write(value.getBytes(StandardCharsets.US_ASCII));
            out.write(0);
        }
        return out.toByteArray();
    }

    private static byte[] arsc(String... strings) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            byte[] bytes = strings[i].getBytes(StandardCharsets.UTF_8);
            writeLength(data, strings[i].length());
            writeLength(data, bytes.length);
            data.write(bytes);
        }
        byte[] stringData = data.toByteArray();
        int stringsStart = 28 + strings.length * 4;
        int poolSize = stringsStart + stringData.length;
        int totalSize = 12 + poolSize;
        ByteBuffer buffer = ByteBuffer.allocate(totalSize)
                .order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort(0, (short) 2);
        buffer.putShort(2, (short) 12);
        buffer.putInt(4, totalSize);
        buffer.putInt(8, 0);
        buffer.putShort(12, (short) 1);
        buffer.putShort(14, (short) 28);
        buffer.putInt(16, poolSize);
        buffer.putInt(20, strings.length);
        buffer.putInt(24, 0);
        buffer.putInt(28, 0x00000100);
        buffer.putInt(32, stringsStart);
        buffer.putInt(36, 0);
        for (int i = 0; i < offsets.length; i++) {
            buffer.putInt(40 + i * 4, offsets[i]);
        }
        System.arraycopy(stringData, 0, buffer.array(), 12 + stringsStart,
                stringData.length);
        return buffer.array();
    }

    private static void writeLength(ByteArrayOutputStream out, int length) {
        if (length > 0x7f) {
            out.write(((length >> 8) & 0x7f) | 0x80);
            out.write(length & 0xff);
        } else {
            out.write(length);
        }
    }
}
