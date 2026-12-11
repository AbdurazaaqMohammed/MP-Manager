package io.github.abdurazaaqmohammed.util.security;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class SigningMaterialIOTest {

    private static final char[] STORE_PASS = "storepass".toCharArray();
    private static final char[] EXPORT_PASS = "exportpass".toCharArray();

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @BeforeClass
    public static void providers() {
        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
        if (java.security.Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            java.security.Security.addProvider(new BouncyCastleProvider());
        }
    }

    private File generate(String type, String alias, String commonName) throws Exception {
        File file = new File(folder.getRoot(), commonName.replace(' ', '_') + "." + type.toLowerCase());
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.alias = alias;
        request.storePass = new String(STORE_PASS);
        request.keyPass = new String(STORE_PASS);
        request.commonName = commonName;
        if ("JKS".equals(type)) request.jksFile = file;
        else request.bksFile = file;
        BouncyCastleKeystoreGenerator.generate(request);
        return file;
    }

    private KeyStore openPkcs12(File file, char[] pass) throws Exception {
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(file)) {
            store.load(in, pass);
        }
        return store;
    }

    @Test
    public void exportWritesPortableStoreAndPem() throws Exception {
        File jks = generate("JKS", "release", "Export Test");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "release-key", EXPORT_PASS);

        assertTrue(export.pkcs12().isFile());
        assertTrue(export.certificatePem().isFile());
        assertTrue(export.privateKeyPem().isFile());

        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        assertTrue(portable.containsAlias("release"));
        assertTrue(portable.isKeyEntry("release"));
        X509Certificate cert = (X509Certificate) portable.getCertificate("release");
        assertTrue(cert.getSubjectX500Principal().getName().contains("Export Test"));

        String pemText = Files.readString(export.privateKeyPem().toPath(), StandardCharsets.US_ASCII);
        assertTrue(pemText.startsWith("-----BEGIN PRIVATE KEY-----"));

        try (InputStream in = new FileInputStream(export.certificatePem())) {
            X509Certificate parsed = (X509Certificate) CertificateFactory
                    .getInstance("X.509").generateCertificate(in);
            assertEquals(cert.getSerialNumber(), parsed.getSerialNumber());
        }
    }

    @Test
    public void exportedPemImportsIntoSignedPkcs12() throws Exception {
        File jks = generate("JKS", "release", "Roundtrip Test");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "release",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "roundtrip", EXPORT_PASS);

        SigningMaterialIO.Imported imported = SigningMaterialIO.importPem(
                export.certificatePem(), export.privateKeyPem(), EXPORT_PASS,
                folder.newFolder("imported"), "from-pem");
        assertEquals("imported", imported.alias());
        assertTrue(imported.subject().contains("Roundtrip Test"));

        KeyStore store = openPkcs12(imported.keystore(), EXPORT_PASS);
        PrivateKey key = (PrivateKey) store.getKey(imported.alias(), EXPORT_PASS);
        X509Certificate cert = (X509Certificate) store.getCertificate(imported.alias());
        assertNotNull(key);

        byte[] data = "signing-material".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(data);
        byte[] signature = signer.sign();
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(cert.getPublicKey());
        verifier.update(data);
        assertTrue(verifier.verify(signature));
    }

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
    public void bksSourceExportsToo() throws Exception {
        File bks = generate("BKS", "bks-key", "Bks Test");
        SigningMaterialIO.Export export = SigningMaterialIO.export(bks, "",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "bks", EXPORT_PASS);
        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        assertTrue(portable.containsAlias("bks-key"));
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
        assertNotEquals(first.privateKeyPem(), second.privateKeyPem());
        assertTrue(second.pkcs12().getName().startsWith("dup-1"));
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

    @Test
    public void sanitizeKeepsSafeCharactersAndFallback() {
        assertEquals("my-key_1.2", SigningMaterialIO.sanitize("my-key_1.2", "x"));
        assertEquals("a-b", SigningMaterialIO.sanitize(" a b ", "x"));
        assertEquals("x", SigningMaterialIO.sanitize("..", "x"));
        assertEquals("x", SigningMaterialIO.sanitize(null, "x"));
    }

    @Test
    public void exportAcceptsBlankAliasForSingleEntryStore() throws Exception {
        File jks = generate("JKS", "only", "Only Entry");
        SigningMaterialIO.Export export = SigningMaterialIO.export(jks, "",
                STORE_PASS, STORE_PASS, folder.newFolder("out"), "only", EXPORT_PASS);
        KeyStore portable = openPkcs12(export.pkcs12(), EXPORT_PASS);
        List<String> aliases = java.util.Collections.list(portable.aliases());
        assertEquals(List.of("only"), aliases);
    }
}
