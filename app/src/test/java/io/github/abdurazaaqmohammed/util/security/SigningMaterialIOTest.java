package io.github.abdurazaaqmohammed.util.security;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.encoders.Base64;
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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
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

    private static void writePemFixture(File file, String label, byte[] der) throws Exception {
        Files.writeString(file.toPath(), "-----BEGIN " + label + "-----\n"
                + Base64.toBase64String(der) + "\n-----END " + label + "-----\n",
                StandardCharsets.US_ASCII);
    }

    private void assertSigningIdentity(KeyStore.PrivateKeyEntry original,
                                       SigningMaterialIO.Imported imported) throws Exception {
        KeyStore store = openPkcs12(imported.keystore(), EXPORT_PASS);
        PrivateKey key = (PrivateKey) store.getKey(imported.alias(), EXPORT_PASS);
        X509Certificate cert = (X509Certificate) store.getCertificate(imported.alias());
        assertNotNull(key);
        assertArrayEquals(original.getPrivateKey().getEncoded(), key.getEncoded());
        assertArrayEquals(original.getCertificate().getEncoded(), cert.getEncoded());

        byte[] data = "signing-material".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(data);
        byte[] signature = signer.sign();
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(original.getCertificate().getPublicKey());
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
        assertTrue(second.pkcs12().getName().startsWith("dup-1"));
        File[] files = dir.listFiles();
        assertNotNull(files);
        assertEquals(4, files.length);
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
