package io.github.abdu.util.security;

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
import java.util.List;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.security.SigningMaterialIO;

public class SigningMaterialIOTest extends SigningMaterialTestBase {
    @Test
    public void importCopiesJksAsPortablePkcs12() throws Exception {
        File jks = generate("JKS", "bench", "Import Test");
        SigningMaterialIO.Imported imported = SigningMaterialIO.importKeyStore(jks,
                STORE_PASS, folder.newFolder("imported"), "copy");
        assertEquals("bench", imported.alias());
        assertTrue(imported.subject().contains("Import Test"));
        assertTrue(imported.keystore().getName().endsWith(".p12"));

        KeyStore store = openPkcs12(imported.keystore(), STORE_PASS);
        assertTrue(store.isKeyEntry("bench"));
        assertNotNull(BouncyCastleKeystoreGenerator
                .readPrivateKeyEntry(store, STORE_PASS, "bench").getPrivateKey());
    }

    @Test
    public void exportWritesOnlyProtectedStoreAndPublicCertificate() throws Exception {
        File jks = generate("JKS", "release", "Export Test");
        KeyStore.PrivateKeyEntry original = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(
                SigningMaterialIO.loadAny(jks, STORE_PASS), STORE_PASS, "release");
        File outDir = folder.newFolder("out");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, outDir, "release-key", EXPORT_PASS);

        assertTrue(export.pkcs12().isFile());
        assertTrue(export.certificatePem().isFile());
        File[] files = outDir.listFiles();
        assertNotNull(files);
        assertEquals(2, files.length);
        byte[] privateKeyDer = original.getPrivateKey().getEncoded();
        for (File file : files) {
            // ISO-8859-1 preserves every byte so this also detects raw DER in the P12.
            String contents = new String(Files.readAllBytes(file.toPath()),
                    StandardCharsets.ISO_8859_1);
            assertFalse("Plaintext PKCS#8 in " + file.getName(),
                    contents.contains(new String(privateKeyDer, StandardCharsets.ISO_8859_1)));
            assertFalse("Private-key PEM in " + file.getName(),
                    contents.contains("PRIVATE KEY-----"));
            assertFalse("Base64 private key in " + file.getName(),
                    contents.replaceAll("\\s", "").contains(Base64.toBase64String(privateKeyDer)));
        }

        for (char[] password : new char[][] {STORE_PASS, new char[0], null}) {
            assertThrows(Exception.class, () -> openPkcs12(export.pkcs12(), password));
        }

        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        assertTrue(portable.containsAlias("release"));
        assertTrue(portable.isKeyEntry("release"));
        X509Certificate cert = (X509Certificate) portable.getCertificate("release");
        assertTrue(cert.getSubjectX500Principal().getName().contains("Export Test"));

        try (InputStream in = new FileInputStream(export.certificatePem())) {
            X509Certificate parsed = (X509Certificate) CertificateFactory
                    .getInstance("X.509").generateCertificate(in);
            assertArrayEquals(original.getCertificate().getEncoded(), parsed.getEncoded());
        }
    }
}
