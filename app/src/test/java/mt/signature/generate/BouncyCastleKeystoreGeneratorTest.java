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

        assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.jksFile, "storepass123"));
        assertTrue(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "storepass123"));
        assertFalse(BouncyCastleKeystoreGenerator.verifyKeystorePassword(req.bksFile, "wrongpass"));

        KeyStore bks = KeyStore.getInstance("BKS", new BouncyCastleProvider());
        try (FileInputStream in = new FileInputStream(req.bksFile)) {
            bks.load(in, "storepass123".toCharArray());
        }
        PrivateKey loadedKey = (PrivateKey) bks.getKey("release", "keypass123".toCharArray());
        assertTrue(loadedKey instanceof RSAPrivateKey);
        assertEquals(2048, ((RSAPrivateKey) loadedKey).getModulus().bitLength());

        byte[] pk8Bytes = Files.readAllBytes(req.pk8File.toPath());
        PrivateKey pk8Key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pk8Bytes));
        assertEquals(2048, ((RSAPrivateKey) pk8Key).getModulus().bitLength());

        try (FileInputStream pemIn = new FileInputStream(req.pemFile)) {
            X509Certificate pemCert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(pemIn);
            assertEquals(cert.getSerialNumber(), pemCert.getSerialNumber());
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
    }
}
