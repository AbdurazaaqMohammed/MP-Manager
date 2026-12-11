package io.github.abdurazaaqmohammed.util.security;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import androidx.test.platform.app.InstrumentationRegistry;

import org.bouncycastle.util.encoders.Base64;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

/**
 * Device-level proof for the signing export/import slice: the BouncyCastle
 * providers and keystore formats this feature depends on differ from the JVM,
 * so the roundtrip runs here under the real Android runtime.
 */
public class SigningMaterialDeviceTest {

    @Test
    public void protectedExportHasNoPlaintextKeyAndRoundtripsOnDevice() throws Exception {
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
        KeyStore.PrivateKeyEntry original = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(
                SigningMaterialIO.loadAny(jks, "storepass".toCharArray()),
                "storepass".toCharArray(), "device-key");

        File outDir = new File(dir, "export");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "device-key",
                "storepass".toCharArray(), "storepass".toCharArray(), outDir,
                "device-key", "exportpass".toCharArray());
        assertTrue(export.pkcs12().isFile());
        assertTrue(export.certificatePem().isFile());
        File[] files = outDir.listFiles();
        assertNotNull(files);
        assertEquals(2, files.length);
        byte[] privateKeyDer = original.getPrivateKey().getEncoded();
        for (File file : files) {
            String contents = new String(Files.readAllBytes(file.toPath()),
                    StandardCharsets.ISO_8859_1);
            assertFalse("Plaintext PKCS#8 in " + file.getName(),
                    contents.contains(new String(privateKeyDer, StandardCharsets.ISO_8859_1)));
            assertFalse("Private-key PEM in " + file.getName(),
                    contents.contains("PRIVATE KEY-----"));
            assertFalse("Base64 private key in " + file.getName(),
                    contents.replaceAll("\\s", "").contains(Base64.toBase64String(privateKeyDer)));
        }
        for (char[] password : new char[][] {"storepass".toCharArray(), new char[0], null}) {
            assertThrows(Exception.class, () -> openPkcs12(export.pkcs12(), password));
        }

        KeyStore portable = openPkcs12(export.pkcs12(), "exportpass".toCharArray());
        PrivateKey key = (PrivateKey) portable.getKey("device-key", "exportpass".toCharArray());
        X509Certificate cert = (X509Certificate) portable.getCertificate("device-key");
        assertNotNull(key);
        assertArrayEquals(original.getPrivateKey().getEncoded(), key.getEncoded());
        assertTrue(cert.getSubjectX500Principal().getName().contains("Device Roundtrip"));
        try (InputStream in = new FileInputStream(export.certificatePem())) {
            X509Certificate parsed = (X509Certificate) CertificateFactory
                    .getInstance("X.509").generateCertificate(in);
            assertArrayEquals(original.getCertificate().getEncoded(), parsed.getEncoded());
        }

        SigningMaterialIO.Imported imported = SigningMaterialIO.importKeyStore(
                export.pkcs12(), "exportpass".toCharArray(), dir, "from-p12");
        assertEquals("device-key", imported.alias());
        assertTrue(imported.keystore().isFile());

        KeyStore check = openPkcs12(imported.keystore(), "exportpass".toCharArray());
        PrivateKey importedKey = (PrivateKey) check.getKey(imported.alias(),
                "exportpass".toCharArray());
        assertNotNull(importedKey);
        assertArrayEquals(original.getPrivateKey().getEncoded(), importedKey.getEncoded());
        assertArrayEquals(original.getCertificate().getEncoded(),
                check.getCertificate(imported.alias()).getEncoded());
        assertThrows(Exception.class,
                () -> openPkcs12(imported.keystore(), "storepass".toCharArray()));

        byte[] data = "device-signing-material".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(importedKey);
        signer.update(data);
        byte[] signature = signer.sign();
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(original.getCertificate().getPublicKey());
        verifier.update(data);
        assertTrue(verifier.verify(signature));
    }

    private KeyStore openPkcs12(File file, char[] password) throws Exception {
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(file)) {
            store.load(in, password);
        }
        return store;
    }
}
