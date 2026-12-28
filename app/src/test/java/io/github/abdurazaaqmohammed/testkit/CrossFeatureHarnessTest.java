package io.github.abdurazaaqmohammed.testkit;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import io.github.abdurazaaqmohammed.re.diff.FileHexSource;
import io.github.abdurazaaqmohammed.re.diff.HexDiffEngine;
import io.github.abdurazaaqmohammed.domain.editor.text.ChannelPagedSource;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedLineReader;
import io.github.abdurazaaqmohammed.util.security.AesGcmSecretCodec;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.CredentialVault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Golden flow across four foundations on one fixture: archive fixtures feed
 * paged IO, the paged bytes feed the diff kernel, and the archive password
 * lands in the encrypted vault. If any layer's contract drifts, this fails
 * before the feature suites do.
 */
public class CrossFeatureHarnessTest {

    private static final byte[] DEX_V1 = ByteFixtures.pseudoRandom(8192, 21);
    // Same header, an injected method body in the middle, a longer tail.
    private static final byte[] DEX_V2 = ByteFixtures.insert(DEX_V1, 4096,
            ByteFixtures.utf8("INJECTED_METHOD_BODY"));

    @Test
    public void buildsArchivesReadsThemPagedDiffsThemAndSealsThePassword() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File firstZip = ZipFixtures.builder()
                    .addText("AndroidManifest.xml", manifest(1, "1.0.0"))
                    .addText("assets/config.json", "{\n  \"mode\": \"lite\",\n  \"debug\": false\n}\n")
                    .add("classes.dex", DEX_V1)
                    .deflated()
                    .writeTo(workspace.file("v1/app.zip"));

            File secondZip = ZipFixtures.builder()
                    .addText("AndroidManifest.xml", manifest(2, "1.1.0"))
                    .addText("assets/config.json",
                            "{\n  \"mode\": \"full\",\n  \"debug\": false,\n  \"trace\": true\n}\n")
                    .add("classes.dex", DEX_V2)
                    .deflated()
                    .writeTo(workspace.file("v2/app.zip"));

            Map<String, byte[]> v1 = unzip(firstZip);
            Map<String, byte[]> v2 = unzip(secondZip);
            assertEquals(List.of("AndroidManifest.xml", "assets/config.json", "classes.dex"),
                    new ArrayList<>(v1.keySet()));

            // Paged IO: walk the config without loading it as a string first.
            File config = workspace.write("extract/config.json", v1.get("assets/config.json"));
            File dexV1 = workspace.write("extract/classes-v1.dex", v1.get("classes.dex"));
            File dexV2 = workspace.write("extract/classes-v2.dex", v2.get("classes.dex"));
            List<String> lines = new ArrayList<>();
            try (ChannelPagedSource source = new ChannelPagedSource(Files.newByteChannel(
                    config.toPath(), java.nio.file.StandardOpenOption.READ));
                 PagedLineReader reader = new PagedLineReader(source, 64, 4096)) {
                assertEquals(v1.get("assets/config.json").length, source.size());
                PagedLineReader.Line line;
                while ((line = reader.next()) != null) lines.add(line.text);
            }
            assertEquals(List.of("{", "  \"mode\": \"lite\",", "  \"debug\": false", "}"), lines);

            // Diff kernel: identical by content when nothing changed, and a
            // real changed region after the insertion.
            assertTrue(compare(config, config).identical());
            HexDiffEngine.Result dexDiff = compare(dexV1, dexV2);
            assertFalse(dexDiff.identical());
            assertTrue(dexDiff.changedRegions() >= 1);
            assertEquals(DEX_V1.length, dexDiff.leftSize());
            assertEquals(DEX_V2.length, dexDiff.rightSize());
            assertEquals(DEX_V2.length - DEX_V1.length, dexDiff.insertedBytes());

            // Credential vault: password survives a reopen, plaintext does not
            // appear in the sealed file.
            SecretKey key = KeyGenerator.getInstance("AES").generateKey();
            File vaultFile = workspace.file("vault/credentials.bin");
            CredentialVault vault = new CredentialVault(vaultFile, new AesGcmSecretCodec(key));
            Credential saved = vault.put(Credential.KIND_ARCHIVE, "v2/app.zip",
                    "", "s3cret-archive-pw", "nightly build");
            CredentialVault reopened = new CredentialVault(vaultFile, new AesGcmSecretCodec(key));
            assertEquals(1, reopened.list().size());
            assertEquals("s3cret-archive-pw", reopened.find(saved.id).secret);
            byte[] sealed = Files.readAllBytes(vaultFile.toPath());
            assertFalse(contains(sealed, ByteFixtures.utf8("s3cret-archive-pw")));
            assertNotEquals(0, sealed.length);
        }
    }

    private static HexDiffEngine.Result compare(File left, File right) throws Exception {
        try (FileHexSource a = FileHexSource.open(left);
             FileHexSource b = FileHexSource.open(right)) {
            return HexDiffEngine.compare(a, b);
        }
    }

    private static Map<String, byte[]> unzip(File zip) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(
                Files.readAllBytes(zip.toPath())))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (!entry.isDirectory()) entries.put(entry.getName(), in.readAllBytes());
            }
        }
        return entries;
    }

    private static String manifest(int versionCode, String versionName) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    package=\"io.example.fixture\">\n"
                + "    <uses-permission android:name=\"android.permission.INTERNET\"/>\n"
                + "    <application android:label=\"Fixture\" android:versionCode=\""
                + versionCode + "\" android:versionName=\"" + versionName + "\"/>\n"
                + "</manifest>\n";
    }

    private static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }
}
