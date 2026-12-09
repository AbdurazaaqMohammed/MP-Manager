package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

import io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries;

/**
 * Failure-path coverage for runtime SQLCipher provisioning. Both tests are
 * skipped unless the process starts in the state they need, so a normal online
 * run only exercises the happy path in {@link SqlCipherProvisioningTest}.
 */
public class SqlCipherFailureTest {

    private Context context;
    private File filesRoot;
    private File cacheRoot;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        filesRoot = new File(context.getFilesDir(), "runtime-libs");
        cacheRoot = new File(context.getCacheDir(), "runtime-libs");
    }

    @Test
    public void corruptPackageIsDiscardedAndReplaced() throws Exception {
        Assume.assumeFalse("library already loaded in this process",
                SqlCipherLibraries.isLoaded());
        deleteTree(filesRoot);
        deleteTree(cacheRoot);
        assertTrue(cacheRoot.mkdirs() || cacheRoot.isDirectory());
        File aar = new File(cacheRoot, "sqlcipher-android-4.21.0.aar");
        try (FileOutputStream out = new FileOutputStream(aar)) {
            out.write("this is not an aar".getBytes("US-ASCII"));
        }

        SqlCipherLibraries.ensureLoaded(context, null);

        assertTrue(SqlCipherLibraries.isLoaded());
        File library = new File(SqlCipherLibraries.libraryPath(context));
        assertTrue(library.isFile());
        assertFalse(library.canWrite());
        assertEquals(SqlCipherLibraries.VERSION,
                library.getParentFile().getParentFile().getName());
    }

    @Test
    public void offlineFirstUseFailsWithRetryableMessage() throws Exception {
        Assume.assumeFalse("library already loaded in this process",
                SqlCipherLibraries.isLoaded());
        Assume.assumeTrue("device is online; offline path not exercised", isOffline());
        deleteTree(filesRoot);
        deleteTree(cacheRoot);
        try {
            SqlCipherLibraries.ensureLoaded(context, null);
            fail("expected the library to be unavailable offline");
        } catch (SqlCipherLibraries.UnavailableException e) {
            assertTrue("offline failures must be retryable", e.retryable());
            assertTrue(e.getMessage(), e.getMessage().length() > 20);
        }
    }

    private boolean isOffline() {
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return true;
        android.net.Network network = manager.getActiveNetwork();
        if (network == null) return true;
        NetworkCapabilities caps = manager.getNetworkCapabilities(network);
        return caps == null
                || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
