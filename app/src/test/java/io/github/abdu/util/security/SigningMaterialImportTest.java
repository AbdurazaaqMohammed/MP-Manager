package io.github.abdu.util.security;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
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

public class SigningMaterialImportTest extends SigningMaterialTestBase {
    @Test
    public void pkcs8PemImportsIntoSigningPkcs12() throws Exception {
        assertPemImportsAndSigns("PRIVATE KEY");
    }

    @Test
    public void pkcs1PemImportsIntoSigningPkcs12() throws Exception {
        assertPemImportsAndSigns("RSA PRIVATE KEY");
    }

    private void assertPemImportsAndSigns(String keyLabel) throws Exception {
        File jks = generate("JKS", "release", "Pem Import Test");
        KeyStore.PrivateKeyEntry original = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(
                SigningMaterialIO.loadAny(jks, STORE_PASS), STORE_PASS, "release");
        File fixtures = folder.newFolder("pem-fixtures");
        File certificatePem = new File(fixtures, "certificate.pem");
        File privateKeyPem = new File(fixtures, "private-key.pem");
        byte[] keyDer = original.getPrivateKey().getEncoded();
        if ("RSA PRIVATE KEY".equals(keyLabel)) {
            keyDer = PrivateKeyInfo.getInstance(keyDer).parsePrivateKey()
                    .toASN1Primitive().getEncoded();
        }
        // External PEM inputs are independent of the protected export path.
        writePemFixture(certificatePem, "CERTIFICATE", original.getCertificate().getEncoded());
        writePemFixture(privateKeyPem, keyLabel, keyDer);
        SigningMaterialIO.Imported imported = SigningMaterialIO.importPem(
                certificatePem, privateKeyPem, EXPORT_PASS, folder.newFolder("imported"), "from-pem");
        assertEquals("imported", imported.alias());
        assertTrue(imported.subject().contains("Pem Import Test"));
        assertSigningIdentity(original, imported);
    }
}
