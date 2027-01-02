package io.github.abdurazaaqmohammed.util.security;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.security.KeyStore;
import java.util.List;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.security.AesGcmSecretCodec;
import io.github.abdu.util.security.Credential;
import io.github.abdu.util.security.CredentialVault;
import io.github.abdu.util.security.SigningKeyStore;

public class SigningKeyStoreTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private SecretKey newKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        return generator.generateKey();
    }

    private SigningKeyStore store() throws Exception {
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        return new SigningKeyStore(new CredentialVault(file, new AesGcmSecretCodec(newKey())));
    }

    @Test
    public void savesAndReadsProfileFields() throws Exception {
        SigningKeyStore store = store();
        Credential saved = store.save("release", "/keys/app.jks", "app", "storepass");

        assertFalse(saved.id.isEmpty());
        assertEquals(Credential.KIND_SIGNING, saved.kind);
        assertEquals("release", saved.label);
        assertEquals("/keys/app.jks", SigningKeyStore.keyPathOf(saved));
        assertEquals("app", SigningKeyStore.aliasOf(saved));
        assertEquals("storepass", SigningKeyStore.passphraseOf(saved));

        List<Credential> all = store.saved();
        assertEquals(1, all.size());
        assertEquals(saved, all.get(0));
        assertNotNull(store.find("/keys/app.jks", "app"));
        assertNull(store.find("/keys/app.jks", "other"));
    }

    @Test
    public void savingSamePathAndAliasUpdatesInsteadOfDuplicating() throws Exception {
        SigningKeyStore store = store();
        Credential first = store.save("release", "/keys/app.jks", "app", "one");
        Credential second = store.save("release-2", "/keys/app.jks", "app", "two");

        assertEquals(first.id, second.id);
        assertEquals(first.createdAt, second.createdAt);
        assertEquals("release-2", second.label);
        assertEquals("two", SigningKeyStore.passphraseOf(second));
        assertEquals(1, store.saved().size());
    }

    @Test
    public void aliasComparisonIsCaseInsensitiveAndTrimmed() throws Exception {
        SigningKeyStore store = store();
        store.save("release", "/keys/app.jks", "Release", "one");
        store.save("release", " /keys/app.jks ", "release", "two");
        assertEquals(1, store.saved().size());
        assertEquals("two", SigningKeyStore.passphraseOf(store.saved().get(0)));
    }

    @Test
    public void labelDefaultsToFileNameAndAlias() throws Exception {
        SigningKeyStore store = store();
        Credential saved = store.save("", "/keys/release.jks", "app", "pw");
        assertEquals("release.jks (app)", saved.label);

        Credential noAlias = store.save("", "/keys/debug.keystore", "", "android");
        assertEquals("debug.keystore", noAlias.label);
    }

    @Test
    public void keepsOnlyNewestProfilesAndDropsOldest() throws Exception {
        SigningKeyStore store = store();
        for (int i = 0; i < SigningKeyStore.MAX_SAVED + 3; i++) {
            store.save("profile-" + i, "/keys/key-" + i + ".jks", "a", "pw");
            Thread.sleep(2);
        }
        List<Credential> saved = store.saved();
        assertEquals(SigningKeyStore.MAX_SAVED, saved.size());
        assertEquals("profile-" + (SigningKeyStore.MAX_SAVED + 2), saved.get(0).label);
        assertNull(store.find("/keys/key-0.jks", "a"));
    }

    @Test
    public void purgePassphrasesClearsSecretsButKeepsProfiles() throws Exception {
        SigningKeyStore store = store();
        Credential withPass = store.save("release", "/keys/app.jks", "app", "storepass");
        Credential noPass = store.save("debug", "/keys/debug.keystore", "", "");

        assertEquals(1, store.purgePassphrases());

        List<Credential> all = store.saved();
        assertEquals(2, all.size());
        Credential purged = store.find("/keys/app.jks", "app");
        assertNotNull(purged);
        assertEquals(withPass.id, purged.id);
        assertEquals("release", purged.label);
        assertEquals("/keys/app.jks", SigningKeyStore.keyPathOf(purged));
        assertEquals("app", SigningKeyStore.aliasOf(purged));
        assertEquals("", SigningKeyStore.passphraseOf(purged));

        Credential untouched = store.find("/keys/debug.keystore", "");
        assertNotNull(untouched);
        assertEquals(noPass.id, untouched.id);

        // Idempotent: a second purge clears nothing more.
        assertEquals(0, store.purgePassphrases());
    }

    @Test
    public void deletesProfile() throws Exception {
        SigningKeyStore store = store();
        Credential saved = store.save("release", "/keys/app.jks", "app", "pw");
        assertTrue(store.delete(saved.id));
        assertTrue(store.saved().isEmpty());
        assertFalse(store.delete(saved.id));
    }

    @Test
    public void profileSurvivesVaultReopen() throws Exception {
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        SecretKey key = newKey();
        Credential saved = new SigningKeyStore(new CredentialVault(file, new AesGcmSecretCodec(key)))
                .save("release", "/keys/app.jks", "app", "pw");

        Credential reopened = new SigningKeyStore(new CredentialVault(file, new AesGcmSecretCodec(key)))
                .find("/keys/app.jks", "app");
        assertEquals(saved.id, reopened.id);
        assertEquals("/keys/app.jks", reopened.target);
    }

    @Test
    public void rejectsBlankKeyPath() throws Exception {
        SigningKeyStore store = store();
        try {
            store.save("release", "  ", "app", "pw");
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertEquals("key path required", expected.getMessage());
        }
    }

    /** The vault only keeps credentials; a profile must not be a plain KeyStore. */
    @Test
    public void profileIsStoredInVaultFileNotInPrefs() throws Exception {
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        SigningKeyStore store = new SigningKeyStore(
                new CredentialVault(file, new AesGcmSecretCodec(newKey())));
        store.save("release", "/keys/app.jks", "app", "pw");
        assertTrue(file.isFile());
        byte[] raw = java.nio.file.Files.readAllBytes(file.toPath());
        String asText = new String(raw, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(asText.contains("storepass"));
        assertFalse(asText.contains("/keys/app.jks"));
    }
}
