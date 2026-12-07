package mt.signature.generate;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class BouncyCastleKeystoreGeneratorTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void generatesRsa2048JksBksAndPk8WithPem() throws Exception {
        File dir = tempFolder.newFolder("keys2048");
        BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
        req.keySize = 2048;
        req.alias = "release";
        req.storePass = "storepass123";
        req.keyPass = "keypass123";
        req.validityDays = 3650L;
        req.commonName = "MP Manager Test";
        req.organizationName = "OpenSource";
        req.country = "US";
        req.jksFile = new File(dir, "test.jks");
        req.bksFile = new File(dir, "test.bks");
        req.pk8File = new File(dir, "test.pk8");
        req.pemFile = new File(dir, "test.x509.pem");

        X509Certificate cert = BouncyCastleKeystoreGenerator.generate(req);
        assertNotNull(cert);
        assertTrue(req.jksFile.isFile());
        assertTrue(req.bksFile.isFile());
        assertTrue(req.pk8File.isFile());
        assertTrue(req.pemFile.isFile());

        // A store password alone must not authenticate a differently protected private key.
        assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.jksFile, "storepass123"));
        assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "storepass123"));
        for (File store : new File[]{req.jksFile, req.bksFile}) {
            assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(store, "storepass123", "keypass123"));
            assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(store, "storepass123", "wrong-key"));
            assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(store, "wrong-store", "keypass123"));
        }
        assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "wrongpass"));

        KeyStore bks = KeyStore.getInstance("BKS", new BouncyCastleProvider());
        try (FileInputStream in = new FileInputStream(req.bksFile)) {
            bks.load(in, "storepass123".toCharArray());
        }
        PrivateKey loadedKey = (PrivateKey) bks.getKey("release", "keypass123".toCharArray());
        assertTrue(loadedKey instanceof RSAPrivateKey);
        assertEquals(2048, ((RSAPrivateKey) loadedKey).getModulus().bitLength());
        assertCanSign(loadedKey, cert);

        KeyStore jks = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
        assertEquals("JKS", jks.getProvider().getName());
        try (FileInputStream in = new FileInputStream(req.jksFile)) {
            jks.load(in, "storepass123".toCharArray());
        }
        assertCanSign(BouncyCastleKeystoreGenerator.readPrivateKeyEntry(jks, "keypass123".toCharArray()).getPrivateKey(), cert);

        // The generated file must also interoperate with a desktop JKS reader.
        KeyStore desktopJks = KeyStore.getInstance("JKS");
        try (FileInputStream in = new FileInputStream(req.jksFile)) {
            desktopJks.load(in, "storepass123".toCharArray());
        }
        assertCanSign((PrivateKey) desktopJks.getKey("release", "keypass123".toCharArray()), cert);

        byte[] pk8Bytes = Files.readAllBytes(req.pk8File.toPath());
        PrivateKey pk8Key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pk8Bytes));
        assertEquals(2048, ((RSAPrivateKey) pk8Key).getModulus().bitLength());
        assertCanSign(pk8Key, cert);

        try (FileInputStream pemIn = new FileInputStream(req.pemFile)) {
            X509Certificate pemCert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(pemIn);
            assertEquals(cert.getSerialNumber(), pemCert.getSerialNumber());
            assertCanSign(pk8Key, pemCert);
        }

        for (String line : Files.readAllLines(req.pemFile.toPath())) {
            assertTrue("PEM lines must be at most 64 characters", line.length() <= 64);
        }
    }

    @Test
    public void generatesRsa4096BksKeystore() throws Exception {
        File dir = tempFolder.newFolder("keys4096");
        BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
        req.keySize = 4096;
        req.alias = "highsec";
        req.storePass = "secret4096";
        req.keyPass = "secret4096";
        req.bksFile = new File(dir, "highsec.bks");

        BouncyCastleKeystoreGenerator.generate(req);
        KeyStore bks = KeyStore.getInstance("BKS", new BouncyCastleProvider());
        try (FileInputStream in = new FileInputStream(req.bksFile)) {
            bks.load(in, "secret4096".toCharArray());
        }
        RSAPrivateKey key = (RSAPrivateKey) bks.getKey("highsec", "secret4096".toCharArray());
        assertEquals(4096, key.getModulus().bitLength());
        assertCanSign(key, (X509Certificate) bks.getCertificate("highsec"));
        assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "secret4096"));
    }

    @Test
    public void rejectsCertificateOnlyAndEmptyStores() throws Exception {
        BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
        X509Certificate cert = BouncyCastleKeystoreGenerator.generate(req);
        for (String type : new String[]{"JKS", "BKS", "PKCS12"}) {
            KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore(type);
            store.load(null, "password".toCharArray());
            File file = tempFolder.newFile("empty-" + type);
            save(store, file);
            assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(file, "password"));
            store.setCertificateEntry("trusted", cert);
            save(store, file);
            assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(file, "password"));
        }
    }

    @Test
    public void selectsAnUnlockablePrivateKeyAmongTrustedAndOtherKeyEntries() throws Exception {
        BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
        req.jksFile = tempFolder.newFile("mixed.jks");
        req.storePass = "password";
        req.keyPass = "key-secret";
        X509Certificate cert = BouncyCastleKeystoreGenerator.generate(req);
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
        try (FileInputStream in = new FileInputStream(req.jksFile)) {
            store.load(in, "password".toCharArray());
        }
        PrivateKey key = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(store, "key-secret".toCharArray()).getPrivateKey();
        store.setCertificateEntry("aaa-trusted", cert);
        store.setKeyEntry("another-key", key, "different-secret".toCharArray(), new java.security.cert.Certificate[]{cert});
        save(store, req.jksFile);
        assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.jksFile, "password", "key-secret"));
        assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.jksFile, "password", "different-secret"));
        assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.jksFile, "password"));
    }

    @Test
    public void bundledProvidersWorkWithAnIncompletePlatformBcProvider() throws Exception {
        Provider original = Security.getProvider("BC");
        int originalPosition = 1;
        Provider[] providers = Security.getProviders();
        for (int i = 0; i < providers.length; i++) {
            if (providers[i] == original) originalPosition = i + 1;
        }
        Security.removeProvider("BC");
        Security.insertProviderAt(new Provider("BC", 1.0, "Incomplete Android-like BC") {}, 1);
        try {
            BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
            req.bksFile = tempFolder.newFile("platform-bc.bks");
            req.storePass = req.keyPass = "password";
            X509Certificate cert = BouncyCastleKeystoreGenerator.generate(req);
            assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "password"));
            assertTrue(BouncyCastleKeystoreGenerator.newKeyStore("BKS").getProvider() instanceof BouncyCastleProvider);
            File p12 = tempFolder.newFile("test.p12");
            KeyStore bks = BouncyCastleKeystoreGenerator.newKeyStore("BKS");
            try (FileInputStream in = new FileInputStream(req.bksFile)) {
                bks.load(in, "password".toCharArray());
            }
            PrivateKey key = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(bks, "password".toCharArray()).getPrivateKey();
            BouncyCastleKeystoreGenerator.writeKeyStore(p12, "PKCS12", null, key, cert,
                    "release", "password".toCharArray(), "password".toCharArray());
            assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(p12, "password"));
            assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(p12, "wrong-password"));
        } finally {
            Security.removeProvider("BC");
            if (original != null) Security.insertProviderAt(original, originalPosition);
        }
    }

    private static void save(KeyStore store, File file) throws Exception {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
            store.store(out, "password".toCharArray());
        }
    }

    private static void assertCanSign(PrivateKey key, X509Certificate cert) throws Exception {
        byte[] challenge = "APK signing key round trip".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(challenge);
        byte[] signed = signature.sign();
        signature.initVerify(cert);
        signature.update(challenge);
        assertTrue(signature.verify(signed));
        cert.verify(cert.getPublicKey());
    }
}
