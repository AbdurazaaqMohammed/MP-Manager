package io.github.abdurazaaqmohammed.util.archive;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import io.github.abdu.util.security.AesGcmSecretCodec;
import io.github.abdu.util.security.Credential;
import io.github.abdu.util.security.CredentialVault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.archive.ArchivePasswordStore;

public class ArchivePasswordStoreTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void rememberListsAndFindsEntries() throws Exception {
        ArchivePasswordStore store = store(newKey());
        Credential saved = store.remember("backup.zip", "hunter2", "nightly");

        List<Credential> entries = store.saved();
        assertEquals(1, entries.size());
        assertEquals("backup.zip", entries.get(0).label);
        assertEquals("hunter2", entries.get(0).secret);
        assertEquals("nightly", entries.get(0).note);
        assertEquals(Credential.KIND_ARCHIVE, entries.get(0).kind);
        assertEquals(saved.id, store.findByLabel("backup.zip").id);
        assertEquals(saved.id, store.findByLabel("BACKUP.ZIP").id);
        assertEquals(List.of("hunter2"), store.candidates());
    }

    @Test
    public void rememberingSameLabelUpdatesInsteadOfDuplicating() throws Exception {
        ArchivePasswordStore store = store(newKey());
        Credential first = store.remember("backup.zip", "old", "");
        Credential second = store.remember("Backup.zip", "new", "rotated");

        assertEquals(1, store.saved().size());
        assertEquals(first.id, second.id);
        assertEquals(first.createdAt, second.createdAt);
        assertEquals("new", store.findByLabel("backup.zip").secret);
        assertEquals("rotated", store.findByLabel("backup.zip").note);
    }

    @Test
    public void forgetRemovesOnlyTheRequestedEntry() throws Exception {
        ArchivePasswordStore store = store(newKey());
        Credential keep = store.remember("keep.zip", "one", "");
        Credential drop = store.remember("drop.zip", "two", "");

        assertTrue(store.forget(drop.id));
        assertFalse(store.forget(drop.id));
        assertEquals(1, store.saved().size());
        assertEquals(keep.id, store.saved().get(0).id);
    }

    @Test
    public void candidatesSkipBlankSecretsAndAreNewestFirst() throws Exception {
        CredentialVault vault = vault(newKey());
        ArchivePasswordStore store = new ArchivePasswordStore(vault);
        store.remember("a.zip", "alpha", "");
        Thread.sleep(10);
        store.remember("b.zip", "beta", "");
        // Blank secrets are impossible through remember (validation), so seed one
        // through the vault directly to prove candidates filters it.
        vault.put(Credential.KIND_ARCHIVE, "no-secret.zip", "", "", "");
        Thread.sleep(10);
        store.remember("blank.zip", "last", "");

        List<String> candidates = store.candidates();
        assertFalse(candidates.contains(""));
        assertEquals("last", candidates.get(0));
        assertTrue(candidates.indexOf("beta") < candidates.indexOf("alpha"));
    }

    @Test
    public void candidatesForPutsMatchingLabelFirstAndDedupesSecrets() throws Exception {
        ArchivePasswordStore store = new ArchivePasswordStore(vault(newKey()));
        store.remember("old.zip", "shared", "");
        Thread.sleep(10);
        store.remember("target.zip", "targetpw", "");
        Thread.sleep(10);
        store.remember("newer.zip", "shared", "");
        Thread.sleep(10);
        store.remember("newest.zip", "newestpw", "");

        // Matching label (case-insensitive) wins even though it is not newest,
        // and the duplicated "shared" secret appears only once.
        List<String> forTarget = store.candidatesFor("TARGET.zip");
        assertEquals("targetpw", forTarget.get(0));
        assertEquals(1, java.util.Collections.frequency(forTarget, "shared"));
        assertTrue(forTarget.indexOf("newestpw") < forTarget.indexOf("shared"));

        // Unknown label: newest-first, still de-duplicated.
        List<String> global = store.candidatesFor("missing.zip");
        assertEquals("newestpw", global.get(0));
        assertEquals(1, java.util.Collections.frequency(global, "shared"));
    }

    @Test
    public void everythingPersistsAcrossReopen() throws Exception {
        SecretKey key = newKey();
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        CredentialVault first = new CredentialVault(file, new AesGcmSecretCodec(key));
        new ArchivePasswordStore(first).remember("backup.zip", "hunter2", "");

        CredentialVault reopened = new CredentialVault(file, new AesGcmSecretCodec(key));
        ArchivePasswordStore store = new ArchivePasswordStore(reopened);
        assertEquals("hunter2", store.findByLabel("backup.zip").secret);
    }

    @Test
    public void blankLabelOrPasswordIsRejected() throws Exception {
        ArchivePasswordStore store = store(newKey());
        assertThrows(IllegalArgumentException.class, () -> store.remember("  ", "pw", ""));
        assertThrows(IllegalArgumentException.class, () -> store.remember("a.zip", "", ""));
        assertThrows(IllegalArgumentException.class, () -> store.remember("a.zip", null, ""));
    }

    @Test
    public void savedListIsCappedByEvictingTheLeastRecentlyUpdated() throws Exception {
        ArchivePasswordStore store = store(newKey());
        for (int i = 0; i <= ArchivePasswordStore.MAX_SAVED; i++) {
            store.remember("archive-" + i + ".zip", "pw-" + i, "");
            Thread.sleep(2);
        }
        List<Credential> entries = store.saved();
        assertEquals(ArchivePasswordStore.MAX_SAVED, entries.size());
        assertNull(store.findByLabel("archive-0.zip"));
        assertEquals("pw-" + ArchivePasswordStore.MAX_SAVED,
                store.findByLabel("archive-" + ArchivePasswordStore.MAX_SAVED + ".zip").secret);
    }

    private ArchivePasswordStore store(SecretKey key) throws Exception {
        return new ArchivePasswordStore(vault(key));
    }

    private CredentialVault vault(SecretKey key) throws Exception {
        return new CredentialVault(new File(folder.getRoot(), "vault/credentials.bin"),
                new AesGcmSecretCodec(key));
    }

    private static SecretKey newKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        return generator.generateKey();
    }
}
