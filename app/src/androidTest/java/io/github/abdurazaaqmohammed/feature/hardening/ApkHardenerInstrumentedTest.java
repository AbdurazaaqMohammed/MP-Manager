package io.github.abdurazaaqmohammed.feature.hardening;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * On-device binary round-trip for the hardening pipeline (§8.73/§8.98): the
 * production encoder needs a real Context, so decode → plan → encode →
 * atomic rebuild with META-INF stripped runs here rather than on the host.
 * Also covers split-APK rejection through the real {@code ApkHardener.apply}.
 */
public class ApkHardenerInstrumentedTest {

    private static final String MANIFEST_XML =
            "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                    + "package=\"io.bench.demo\">"
                    + "<application android:label=\"Bench\" android:debuggable=\"true\" "
                    + "android:allowBackup=\"true\" />"
                    + "</manifest>";

    private static final String SPLIT_MANIFEST_XML =
            "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                    + "package=\"io.bench.demo\" android:isSplitRequired=\"true\">"
                    + "<application android:label=\"Bench\" android:debuggable=\"true\" />"
                    + "</manifest>";

    private Context context;
    private final List<File> cleanup = new ArrayList<>();

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
    }

    @After public void tearDown() {
        for (File file : cleanup) deleteRecursively(file);
    }

    @Test public void binaryRoundTripHardensStripsSignatureAndKeepsPayloads() throws Exception {
        byte[] binaryManifest = encode(MANIFEST_XML);
        byte[] dexBytes = {1, 2, 3, 4, 5, 6, 7, 8};

        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(ApkHardener.ENTRY_MANIFEST, binaryManifest);
        entries.put("META-INF/MANIFEST.MF",
                "Manifest-Version: 1.0".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/CERT.SF",
                "Signature-Version: 1.0".getBytes(StandardCharsets.UTF_8));
        entries.put("classes.dex", dexBytes);
        File input = writeZip(entries);
        File output = new File(context.getCacheDir(),
                "hardened-out-" + System.nanoTime() + ".apk");
        cleanup.add(output);

        ApkHardener.Result result = ApkHardener.apply(context, input,
                EnumSet.allOf(ManifestHardening.Rule.class), output);
        assertNotNull("Hardened output produced", result.output());
        assertEquals(output, result.output());
        assertTrue(result.plan().hasChanges());

        try (ZipFile zip = new ZipFile(output)) {
            assertEquals("META-INF stripped", 0, countMetaInf(zip));
            assertArrayEquals(dexBytes, readEntry(zip, "classes.dex"));
            String hardened = decode(readEntry(zip, ApkHardener.ENTRY_MANIFEST));
            assertFalse(hardened.contains("android:debuggable"));
            assertTrue(hardened.contains("android:allowBackup=\"false\""));
            assertTrue(hardened.contains("android:label=\"Bench\""));
        }
    }

    @Test public void splitApkIsRejectedBeforeOutput() throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(ApkHardener.ENTRY_MANIFEST, encode(SPLIT_MANIFEST_XML));
        entries.put("classes.dex", new byte[]{9, 9, 9});
        File input = writeZip(entries);
        File output = new File(context.getCacheDir(),
                "split-out-" + System.nanoTime() + ".apk");
        cleanup.add(output);

        try {
            ApkHardener.apply(context, input,
                    EnumSet.allOf(ManifestHardening.Rule.class), output);
            fail("expected split rejection");
        } catch (IOException expected) {
            assertTrue("Rejection names isSplitRequired: " + expected.getMessage(),
                    String.valueOf(expected.getMessage()).contains("isSplitRequired"));
        }
        assertTrue("No output written for rejected split", !output.exists());
    }

    @Test public void failedRebuildLeavesNoPartialOutput() throws Exception {
        // Real input whose rebuild must fail midway: the replacement manifest
        // staged by apply() is valid, so force failure via a missing input
        // through the atomic helper itself (same path apply() uses).
        File output = new File(context.getCacheDir(),
                "atomic-out-" + System.nanoTime() + ".apk");
        cleanup.add(output);
        File missing = new File(context.getCacheDir(), "does-not-exist-" + System.nanoTime() + ".apk");
        try {
            ApkHardener.rebuildAtomically(missing, output,
                    Collections.emptyMap(), Collections.emptySet());
            fail("expected rebuild failure");
        } catch (IOException expected) {
            // expected
        }
        assertTrue("No partial output", !output.exists());
        File[] tempLeftovers = context.getCacheDir().listFiles(
                (dir, name) -> name.startsWith(output.getName() + ".tmp-"));
        assertTrue("No temp leftovers",
                tempLeftovers == null || tempLeftovers.length == 0);
    }

    private byte[] encode(String xml) throws Exception {
        return new aXMLEncoder().encodeString(xml, context, null,
                StringPoolChunk.Encoding.UTF8);
    }

    private String decode(byte[] binary) throws Exception {
        return new aXMLDecoder(new ByteArrayInputStream(binary), null).decodeAsString();
    }

    private File writeZip(Map<String, byte[]> entries) throws IOException {
        File apk = File.createTempFile("harden-roundtrip-", ".apk", context.getCacheDir());
        cleanup.add(apk);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apk))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }
        return apk;
    }

    private static byte[] readEntry(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        assertNotNull(name, entry);
        try (InputStream in = zip.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static int countMetaInf(ZipFile zip) {
        return Collections.list(zip.entries()).stream()
                .map(ZipEntry::getName)
                .filter(name -> name.startsWith("META-INF/"))
                .mapToInt(name -> 1)
                .sum();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }
}
