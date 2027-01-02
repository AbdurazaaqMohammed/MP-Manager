package io.github.abdurazaaqmohammed.re.apk;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.security.KeyStore;
import java.util.List;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.re.apk.KeystoreInspector;

public class KeystoreInspectorTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static final String PASS = "storepass";

    @BeforeClass
    public static void providers() {
        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
    }

    private File newJks() throws Exception {
        File jks = new File(folder.getRoot(), "release.jks");
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.alias = "release";
        request.storePass = PASS;
        request.keyPass = PASS;
        request.commonName = "MP Test";
        request.jksFile = jks;
        BouncyCastleKeystoreGenerator.generate(request);
        return jks;
    }

    @Test
    public void listsKeyEntryWithAliasAndSubject() throws Exception {
        List<KeystoreInspector.KeyAlias> aliases =
                KeystoreInspector.listKeyAliases(newJks(), PASS);
        assertEquals(1, aliases.size());
        assertEquals("release", aliases.get(0).alias);
        assertTrue(aliases.get(0).subject.contains("MP Test"));
        assertTrue(aliases.get(0).notAfterMillis > System.currentTimeMillis());
    }

    @Test
    public void sortsAliasesAndIgnoresTrustedCertificateEntries() throws Exception {
        File jks = newJks();
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
        try (java.io.InputStream in = new java.io.FileInputStream(jks)) {
            store.load(in, PASS.toCharArray());
        }
        java.security.Key key = store.getKey("release", PASS.toCharArray());
        java.security.cert.Certificate[] chain = store.getCertificateChain("release");
        store.setKeyEntry("zulu", key, PASS.toCharArray(), chain);
        store.setCertificateEntry("trusted", chain[0]);
        try (java.io.OutputStream out = new java.io.FileOutputStream(jks)) {
            store.store(out, PASS.toCharArray());
        }

        List<KeystoreInspector.KeyAlias> aliases = KeystoreInspector.listKeyAliases(jks, PASS);
        assertEquals(2, aliases.size());
        assertEquals("release", aliases.get(0).alias);
        assertEquals("zulu", aliases.get(1).alias);
    }

    @Test
    public void bksKeystoreIsReadable() throws Exception {
        File bks = new File(folder.getRoot(), "release.bks");
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.alias = "bks-key";
        request.storePass = PASS;
        request.keyPass = PASS;
        request.bksFile = bks;
        BouncyCastleKeystoreGenerator.generate(request);

        List<KeystoreInspector.KeyAlias> aliases = KeystoreInspector.listKeyAliases(bks, PASS);
        assertEquals(1, aliases.size());
        assertEquals("bks-key", aliases.get(0).alias);
    }

    @Test
    public void unknownExtensionIsProbed() throws Exception {
        File jks = newJks();
        File probe = new File(folder.getRoot(), "release.keystore");
        assertTrue(jks.renameTo(probe));
        assertEquals(1, KeystoreInspector.listKeyAliases(probe, PASS).size());
    }

    @Test
    public void wrongPasswordFails() throws Exception {
        File jks = newJks();
        try {
            KeystoreInspector.listKeyAliases(jks, "nope");
            fail("expected a failure for a wrong password");
        } catch (Exception expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void pk8AndPemHaveNoAliases() throws Exception {
        File pk8 = new File(folder.getRoot(), "release.pk8");
        File pem = new File(folder.getRoot(), "release.x509.pem");
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.storePass = PASS;
        request.keyPass = PASS;
        request.pk8File = pk8;
        request.pemFile = pem;
        BouncyCastleKeystoreGenerator.generate(request);

        assertFalse(KeystoreInspector.isKeystore(pk8));
        assertTrue(KeystoreInspector.listKeyAliases(pk8, PASS).isEmpty());
        assertTrue(KeystoreInspector.listKeyAliases(pem, PASS).isEmpty());
    }

    @Test
    public void typeComesFromExtension() throws Exception {
        assertEquals("JKS", KeystoreInspector.typeFor(new File("a.jks")));
        assertEquals("BKS", KeystoreInspector.typeFor(new File("a.bks")));
        assertEquals("PKCS12", KeystoreInspector.typeFor(new File("a.p12")));
        assertEquals("PKCS12", KeystoreInspector.typeFor(new File("a.pfx")));
        assertEquals(null, KeystoreInspector.typeFor(new File("a.keystore")));
        assertEquals(null, KeystoreInspector.typeFor(new File("a.bin")));
    }

    @Test
    public void explicitAliasSelectsThatEntryAndUnknownAliasFails() throws Exception {
        File jks = newJks();
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
        try (java.io.InputStream in = new java.io.FileInputStream(jks)) {
            store.load(in, PASS.toCharArray());
        }
        KeyStore.PrivateKeyEntry entry = BouncyCastleKeystoreGenerator
                .readPrivateKeyEntry(store, PASS.toCharArray(), "release");
        assertNotNull(entry.getPrivateKey());
        assertEquals("CN=MP Test", ((java.security.cert.X509Certificate) entry.getCertificate())
                .getSubjectX500Principal().getName());

        try {
            BouncyCastleKeystoreGenerator.readPrivateKeyEntry(store, PASS.toCharArray(), "missing");
            fail("expected failure for unknown alias");
        } catch (java.security.KeyStoreException expected) {
            assertTrue(expected.getMessage().contains("missing"));
        }
    }
}
