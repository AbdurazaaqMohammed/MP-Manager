package com.android.apksig.internal.apk.v1;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Regression tests for signing APKs rebuilt from decompiled folders:
 * their META-INF/MANIFEST.MF can be empty, malformed, or missing the
 * Manifest-Version main attribute, which used to abort v1 signing with
 * "Mandatory Manifest-Version attribute missing".
 */
public class V1SchemeSignerManifestTest {

    private static Map<String, byte[]> oneEntry() {
        Map<String, byte[]> digests = new HashMap<>();
        digests.put("AndroidManifest.xml", new byte[32]);
        return digests;
    }

    private static void assertManifestVersion(byte[] sourceManifestBytes) throws Exception {
        V1SchemeSigner.OutputManifestFile out = V1SchemeSigner.generateManifestFile(
                DigestAlgorithm.SHA1, oneEntry(), sourceManifestBytes);
        assertNotNull(out.contents);
        String text = new String(out.contents, StandardCharsets.UTF_8);
        assertTrue(text, text.contains("Manifest-Version: 1.0"));
        assertNotNull(out.mainSectionAttributes.getValue("Manifest-Version"));
    }

    @Test
    public void sourceManifestWithoutVersionGetsDefault() throws Exception {
        byte[] source = "Created-By: somebody\r\n\r\n".getBytes(StandardCharsets.UTF_8);
        assertManifestVersion(source);
    }

    @Test
    public void emptySourceManifestGetsDefault() throws Exception {
        assertManifestVersion(new byte[0]);
    }

    @Test
    public void malformedSourceManifestFallsBackToDefaults() throws Exception {
        // Bytes that java.util.jar.Manifest cannot parse as a main section.
        byte[] source = new byte[]{(byte) 0xFF, (byte) 0xFE, 0x00, 0x01, 'x'};
        assertManifestVersion(source);
    }

    @Test
    public void validSourceManifestVersionIsKept() throws Exception {
        byte[] source = "Manifest-Version: 1.0\r\nCreated-By: test\r\n\r\n"
                .getBytes(StandardCharsets.UTF_8);
        V1SchemeSigner.OutputManifestFile out = V1SchemeSigner.generateManifestFile(
                DigestAlgorithm.SHA1, Collections.singletonMap("a.txt", new byte[32]), source);
        String text = new String(out.contents, StandardCharsets.UTF_8);
        assertTrue(text, text.contains("Manifest-Version: 1.0"));
        assertTrue(text, text.contains("Created-By: test"));
    }
}
