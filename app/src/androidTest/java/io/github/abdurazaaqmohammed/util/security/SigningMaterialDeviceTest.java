package io.github.abdurazaaqmohammed.util.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

/**
 * Device-level proof for the signing export/import slice: the BouncyCastle
 * providers and keystore formats this feature depends on differ from the JVM,
 * so the roundtrip runs here under the real Android runtime.
 */
public class SigningMaterialDeviceTest {

    @Test
    public void jksExportsAndImportsOnDevice() throws Exception {
        File dir = new File(InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getCacheDir(), "signing-export-" + System.nanoTime());
        assertTrue(dir.mkdirs());

        File jks = new File(dir, "device.jks");
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.alias = "device-key";
        request.storePass = "storepass";
        request.keyPass = "storepass";
        request.commonName = "Device Roundtrip";
        request.jksFile = jks;
        BouncyCastleKeystoreGenerator.generate(request);
        assertTrue(jks.isFile());

        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "device-key",
                "storepass".toCharArray(), "storepass".toCharArray(), dir,
                "device-key", "exportpass".toCharArray());
        assertTrue(export.pkcs12().isFile());
        assertTrue(export.certificatePem().isFile());

        KeyStore portable = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(export.pkcs12())) {
            portable.load(in, "exportpass".toCharArray());
        }
        PrivateKey key = (PrivateKey) portable.getKey("device-key", "exportpass".toCharArray());
        X509Certificate cert = (X509Certificate) portable.getCertificate("device-key");
        assertNotNull(key);
        assertTrue(cert.getSubjectX500Principal().getName().contains("Device Roundtrip"));

        SigningMaterialIO.Imported imported = SigningMaterialIO.importPem(
                export.certificatePem(), export.privateKeyPem(), "exportpass".toCharArray(),
                dir, "from-pem");
        assertEquals("imported", imported.alias());
        assertTrue(imported.keystore().isFile());

        KeyStore check = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(imported.keystore())) {
            check.load(in, "exportpass".toCharArray());
        }
        assertTrue(check.isKeyEntry("imported"));
    }
}
