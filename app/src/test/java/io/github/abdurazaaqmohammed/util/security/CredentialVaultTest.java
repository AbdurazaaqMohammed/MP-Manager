package io.github.abdurazaaqmohammed.util.security;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.security.AesGcmSecretCodec;
import io.github.abdu.util.security.Credential;
import io.github.abdu.util.security.CredentialVault;

public class CredentialVaultTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void storesFindsAndRemovesEntries() throws Exception {
        CredentialVault vault = vault(newKey());
        Credential saved = vault.put(Credential.KIND_ARCHIVE, "backup.zip",
                "user", "hunter2", "old archive");

        assertFalse(saved.id.isEmpty());
        assertTrue(saved.createdAt > 0);
        assertEquals(saved.createdAt, saved.updatedAt);

        List<Credential> all = vault.list();
        assertEquals(1, all.size());
        assertEquals(saved, all.get(0));
        assertEquals(saved, vault.find(saved.id));

        assertTrue(vault.remove(saved.id));
        assertTrue(vault.list().isEmpty());
        assertFalse(vault.remove(saved.id));
        assertNull(vault.find(saved.id));
    }

    @Test
    public void persistsAcrossInstances() throws Exception {
        SecretKey key = newKey();
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        CredentialVault first = new CredentialVault(file, new AesGcmSecretCodec(key));
        Credential saved = first.put("signing", "release-key", "",
                "correct horse", "alias release");

        CredentialVault reopened = new CredentialVault(file, new AesGcmSecretCodec(key));
        assertEquals(1, reopened.list().size());
        assertEquals(saved, reopened.find(saved.id));
        assertEquals("correct horse", reopened.find(saved.id).secret);
    }

    @Test
    public void fileDoesNotContainPlaintext() throws Exception {
        SecretKey key = newKey();
        File file = new File(folder.getRoot(), "credentials.bin");
        CredentialVault vault = new CredentialVault(file, new AesGcmSecretCodec(key));
        vault.put(Credential.KIND_NETWORK, "nas", "admin", "s3cr3t-value", "LAN");

        String onDisk = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        assertTrue(onDisk.startsWith("MPVAULT1\n"));
        assertFalse(onDisk.contains("s3cr3t-value"));
        assertFalse(onDisk.contains("nas"));
    }

    @Test
    public void updateKeepsIdentityAndCreatedTime() throws Exception {
        CredentialVault vault = vault(newKey());
        Credential saved = vault.put("archive", "old-label", "u", "one", "");
        Thread.sleep(5);
        Credential update = new Credential("archive", "new-label", "u2", "two", "rotated");
        update.id = saved.id;
        Credential stored = vault.put(update);

        assertEquals(saved.id, stored.id);
        assertEquals(saved.createdAt, stored.createdAt);
        assertTrue(stored.updatedAt >= stored.createdAt);
        assertEquals("two", vault.find(saved.id).secret);
        assertEquals(1, vault.list().size());
    }

    @Test
    public void labelFallsBackToUsernameAndRequiresOne() throws Exception {
        CredentialVault vault = vault(newKey());
        Credential stored = vault.put("archive", "  ", "account", "pw", "");
        assertEquals("account", stored.label);

        try {
            vault.put("archive", " ", " ", "pw", "");
            fail("blank label and username must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
        try {
            vault.put("archive", "x", "", null, "");
            fail("null secret must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void listSortsAndFiltersByKind() throws Exception {
        CredentialVault vault = vault(newKey());
        vault.put("signing", "zeta", "", "a", "");
        vault.put("archive", "beta", "", "b", "");
        vault.put("archive", "Alpha", "", "c", "");
        vault.put("network", "nas", "", "d", "");

        List<Credential> all = vault.list();
        assertEquals(4, all.size());
        assertEquals("Alpha", all.get(0).displayName());
        assertEquals("beta", all.get(1).displayName());
        assertEquals("nas", all.get(2).displayName());
        assertEquals("zeta", all.get(3).displayName());

        assertEquals(2, vault.list("archive").size());
        assertTrue(vault.list("missing").isEmpty());
    }

    @Test
    public void wrongKeyCannotOpen() throws Exception {
        File file = new File(folder.getRoot(), "vault.bin");
        new CredentialVault(file, new AesGcmSecretCodec(newKey()))
                .put("archive", "a", "", "pw", "");
        CredentialVault other = new CredentialVault(file, new AesGcmSecretCodec(newKey()));
        try {
            other.list();
            fail("wrong key must fail");
        } catch (java.io.IOException expected) {
            // expected
        }
    }

    @Test
    public void corruptFileIsRejectedNotOverwritten() throws Exception {
        File file = new File(folder.getRoot(), "vault.bin");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("not a vault".getBytes(StandardCharsets.UTF_8));
        }
        CredentialVault vault = new CredentialVault(file, new AesGcmSecretCodec(newKey()));
        try {
            vault.list();
            fail("corrupt file must fail");
        } catch (java.io.IOException expected) {
            // expected
        }
        // The bad file stays untouched; a write does not silently discard it.
        assertTrue(file.length() > 0);
    }

    @Test
    public void saveLeavesNoTempFile() throws Exception {
        File file = new File(folder.getRoot(), "vault/credentials.bin");
        CredentialVault vault = new CredentialVault(file, new AesGcmSecretCodec(newKey()));
        vault.put("archive", "a", "", "pw", "");
        assertFalse(new File(file.getAbsolutePath() + ".tmp").exists());
        assertNotNull(vault.list().get(0));
    }

    @Test
    public void oversizeSaveRejectedAndPreviousVaultIntact() throws Exception {
        SecretKey key = newKey();
        File file = new File(folder.getRoot(), "credentials.bin");
        CredentialVault vault = new CredentialVault(file, new AesGcmSecretCodec(key));
        Credential saved = vault.put("archive", "small", "", "pw", "");
        byte[] before = Files.readAllBytes(file.toPath());

        char[] huge = new char[8 * 1024 * 1024 + 1024];
        Arrays.fill(huge, 'x');
        try {
            vault.put("archive", "huge", "", new String(huge), "");
            fail("oversize save must be rejected before writing");
        } catch (java.io.IOException expected) {
            // expected
        }

        // The rejected save must not have replaced or truncated the vault.
        assertArrayEquals(before, Files.readAllBytes(file.toPath()));
        assertFalse(new File(file.getAbsolutePath() + ".tmp").exists());
        List<Credential> all = vault.list();
        assertEquals(1, all.size());
        assertEquals(saved, all.get(0));
    }

    @Test
    public void oversizeLoadRejectedByLengthPrecheck() throws Exception {
        File file = new File(folder.getRoot(), "oversize.bin");
        writeOversize(file);
        CredentialVault vault = new CredentialVault(file, new AesGcmSecretCodec(newKey()));
        try {
            vault.list();
            fail("oversize vault must be rejected");
        } catch (java.io.IOException expected) {
            // expected
        }
    }

    @Test
    public void oversizeLoadRejectedWhileStreaming() throws Exception {
        File file = new File(folder.getRoot(), "oversize-streaming.bin");
        writeOversize(file);
        // Stub length() so the precheck passes and the streaming guard is
        // the branch that rejects the (really oversize) file.
        File lyingLength = new File(file.getAbsolutePath()) {
            @Override
            public long length() {
                return 1;
            }
        };
        CredentialVault vault = new CredentialVault(lyingLength,
                new AesGcmSecretCodec(newKey()));
        try {
            vault.list();
            fail("streaming oversize vault must be rejected");
        } catch (java.io.IOException expected) {
            // expected
        }
    }

    private static void writeOversize(File file) throws Exception {
        long remaining = 8L * 1024 * 1024 + 1;
        byte[] chunk = new byte[8192];
        Arrays.fill(chunk, (byte) 'A');
        try (FileOutputStream out = new FileOutputStream(file)) {
            while (remaining > 0) {
                int count = (int) Math.min(chunk.length, remaining);
                out.write(chunk, 0, count);
                remaining -= count;
            }
        }
    }

    private CredentialVault vault(SecretKey key) {
        return new CredentialVault(new File(folder.getRoot(), "credentials.bin"),
                new AesGcmSecretCodec(key));
    }

    private static SecretKey newKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        return generator.generateKey();
    }
}
