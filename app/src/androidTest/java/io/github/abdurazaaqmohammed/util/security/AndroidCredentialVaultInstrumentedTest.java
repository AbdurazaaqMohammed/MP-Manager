package io.github.abdurazaaqmohammed.util.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Real-device proof for the production vault: {@link AndroidCredentialVault}
 * over an AndroidKeystore key. JVM tests cannot exercise the Keystore, and
 * a caller-supplied IV is rejected by Keystore keys with randomised
 * encryption required, so seal/open must use the cipher-generated IV.
 *
 * <p>Runs only against the isolated {@code editorRegressionBuild} package
 * (see ThemePackPaletteLifecycleTest), and cleans the vault file up
 * afterwards so no synthetic credential is left behind.
 */
public class AndroidCredentialVaultInstrumentedTest {

    private static final String SECRET = "vault-instrumented-secret-7f3a9c";

    private Context context;
    private File vaultFile;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Run vault tests only with the isolated editorRegressionBuild",
                context.getPackageName().endsWith(".editorregression"));
        vaultFile = new File(new File(context.getFilesDir(), "vault"), "credentials.bin");
        deleteVaultFiles();
    }

    @After
    public void tearDown() {
        deleteVaultFiles();
    }

    private void deleteVaultFiles() {
        // Best-effort isolation cleanup inside the test app's own files dir.
        try {
            Files.deleteIfExists(vaultFile.toPath());
        } catch (Exception ignored) {
        }
        try {
            Files.deleteIfExists(new File(vaultFile.getAbsolutePath() + ".tmp").toPath());
        } catch (Exception ignored) {
        }
    }

    @Test
    public void open_putListFindRemove_roundTripsKeystoreAndHidesPlaintext()
            throws Exception {
        CredentialVault vault = AndroidCredentialVault.open(context);
        Credential saved = vault.put(Credential.KIND_ARCHIVE, "instrumented-backup.zip",
                "tester", SECRET, "instrumented");
        assertFalse(saved.id.isEmpty());

        List<Credential> listed = vault.list(Credential.KIND_ARCHIVE);
        assertEquals(1, listed.size());
        assertEquals(saved.id, listed.get(0).id);

        Credential found = vault.find(saved.id);
        assertNotNull(found);
        assertEquals(SECRET, found.secret);
        assertEquals("tester", found.username);

        // A fresh instance (new Keystore codec lookup) must open the blob
        // sealed by the first: proves the stored cipher-generated IV works.
        CredentialVault reopened = AndroidCredentialVault.open(context);
        Credential reopenedFound = reopened.find(saved.id);
        assertNotNull(reopenedFound);
        assertEquals(SECRET, reopenedFound.secret);

        // Nothing plaintext on disk.
        assertTrue(vaultFile.isFile());
        String onDisk = new String(Files.readAllBytes(vaultFile.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(onDisk.startsWith("MPVAULT1\n"));
        assertFalse("secret must not appear in the vault file", onDisk.contains(SECRET));
        assertFalse("label must not appear in the vault file",
                onDisk.contains("instrumented-backup.zip"));

        assertTrue(reopened.remove(saved.id));
        assertNull(reopened.find(saved.id));
        assertTrue(reopened.list().isEmpty());
    }
}
