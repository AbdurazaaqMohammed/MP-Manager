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

public class SigningMaterialRoundtripTest extends SigningMaterialTestBase {
    @Test
    public void protectedPkcs12RoundtripPreservesSigningIdentity() throws Exception {
        File jks = generate("JKS", "release", "Roundtrip Test");
        KeyStore.PrivateKeyEntry original = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(
                SigningMaterialIO.loadAny(jks, STORE_PASS), STORE_PASS, "release");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "roundtrip", EXPORT_PASS);

        SigningMaterialIO.Imported imported = SigningMaterialIO.importKeyStore(
                export.pkcs12(), EXPORT_PASS, folder.newFolder("imported"), "from-p12");
        assertEquals("release", imported.alias());
        assertTrue(imported.subject().contains("Roundtrip Test"));
        assertSigningIdentity(original, imported);
        assertThrows(Exception.class, () -> openPkcs12(imported.keystore(), STORE_PASS));
    }

    @Test
    public void importRejectsWrongPassword() throws Exception {
        File jks = generate("JKS", "bench", "Wrong Pass");
        try {
            SigningMaterialIO.importKeyStore(jks, "nope".toCharArray(),
                    folder.newFolder("imported"), "copy");
            fail("expected failure for a wrong password");
        } catch (Exception expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void exportWithoutPassphraseIsRejected() throws Exception {
        File jks = generate("JKS", "release", "No Pass");
        try {
            SigningMaterialIO.export(jks, "release", STORE_PASS, STORE_PASS,
                    folder.newFolder("out"), "bad", new char[0]);
            fail("expected failure for an empty export passphrase");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("passphrase"));
        }
    }
}
