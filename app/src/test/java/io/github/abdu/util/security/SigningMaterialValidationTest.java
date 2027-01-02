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

public class SigningMaterialValidationTest extends SigningMaterialTestBase {
    @Test
    public void exportAcceptsBlankAliasForSingleEntryStore() throws Exception {
        File jks = generate("JKS", "only", "Only Entry");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "only", EXPORT_PASS);
        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        List<String> aliases = java.util.Collections.list(portable.aliases());
        assertEquals(List.of("only"), aliases);
    }

    @Test
    public void repeatedExportGetsDistinctNames() throws Exception {
        File jks = generate("JKS", "release", "Duplicate Test");
        File dir = folder.newFolder("out");
        SigningMaterialIO.Export first = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, dir, "dup", EXPORT_PASS);
        SigningMaterialIO.Export second = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, dir, "dup", EXPORT_PASS);
        assertNotEquals(first.pkcs12(), second.pkcs12());
        assertNotEquals(first.certificatePem(), second.certificatePem());
        assertTrue(second.pkcs12().getName().startsWith("dup-1"));
        File[] files = dir.listFiles();
        assertNotNull(files);
        assertEquals(4, files.length);
    }

    @Test
    public void bksSourceExportsToo() throws Exception {
        File bks = generate("BKS", "bks-key", "Bks Test");
        SigningMaterialIO.Export export = SigningMaterialIO.export(bks, "",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "bks", EXPORT_PASS);
        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        assertTrue(portable.containsAlias("bks-key"));
    }

    @Test
    public void sanitizeKeepsSafeCharactersAndFallback() {
        assertEquals("my-key_1.2", SigningMaterialIO.sanitize("my-key_1.2", "x"));
        assertEquals("a-b", SigningMaterialIO.sanitize(" a b ", "x"));
        assertEquals("x", SigningMaterialIO.sanitize("..", "x"));
        assertEquals("x", SigningMaterialIO.sanitize(null, "x"));
    }
}
