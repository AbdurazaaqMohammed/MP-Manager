package io.github.abdurazaaqmohammed.feature.database;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.sql.Driver;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.domain.database.RuntimeLibCatalog;
import io.github.abdurazaaqmohammed.domain.database.RuntimeLibProvisionRules;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import dalvik.system.DexClassLoader;

/**
 * Runtime provisioning for the optional database engine libraries.
 *
 * <p>Realm, RocksDB and H2 are used by very few installs, so they are not
 * packaged in the APK (Realm/RocksDB native code for all four ABIs alone was
 * ~37 MiB compressed; {@code libsqlcipher.so} was already handled this way by
 * {@code SqlCipherLibraries}). On first use the pinned release is downloaded
 * from Maven Central over HTTPS, verified against embedded SHA-256 digests
 * (artifact and every extracted library), cached under the app's private
 * files directory and loaded from there — the same model the app already uses
 * for AAPT2. Plain SQLite/LevelDB work offline and never touch
 * this code. A failed verification always discards the artifact instead of
 * loading it, and no code is fetched over plain HTTP or from arbitrary URLs.</p>
 */
public final class DatabaseRuntimeLibs {

    private static final String TAG = "DatabaseRuntimeLibs";

    public static final String REALM_VERSION = "10.19.0";
    public static final String ROCKSDB_VERSION = "11.14.0";
    public static final String H2_VERSION = "1.4.200";

    private static final String REALM_AAR =
            "realm-android-library-" + REALM_VERSION + ".aar";
    private static final String REALM_AAR_URL = "https://repo1.maven.org/maven2/io/realm/"
            + "realm-android-library/" + REALM_VERSION + "/" + REALM_AAR;
    private static final String REALM_AAR_SHA256 =
            "2a54afec5cdf79240037707accbf1b964ee06290b83fc1ed1748352d3faebc58";

    private static final String ROCKSDB_AAR =
            "rocksdb-android-" + ROCKSDB_VERSION + ".aar";
    private static final String ROCKSDB_AAR_URL = "https://repo1.maven.org/maven2/io/maryk/"
            + "rocksdb/rocksdb-android/" + ROCKSDB_VERSION + "/" + ROCKSDB_AAR;
    private static final String ROCKSDB_AAR_SHA256 =
            "9478aee376de26620946fd948a5d804c22262fd31c89336b313144d95c45757c";

    private static final String H2_JAR = "h2-" + H2_VERSION + ".jar";
    private static final String H2_JAR_URL = "https://repo1.maven.org/maven2/com/h2database/"
            + "h2/" + H2_VERSION + "/" + H2_JAR;
    private static final String H2_JAR_SHA256 =
            "3ad9ac4b6aae9cd9d3ac1c447465e1ed06019b851b893dd6a8d76ddb6d85bca6";

    private static final long MAX_REALM_AAR_BYTES = 64L * 1024 * 1024;
    private static final long MAX_ROCKSDB_AAR_BYTES = 96L * 1024 * 1024;
    private static final long MAX_H2_JAR_BYTES = 16L * 1024 * 1024;

    /** Native libraries inside the RocksDB AAR, in safe preload order (leaves first). */
    private static final String[] ROCKSDB_LIBS = {
            "libc++_shared.so", "libbz2.so", "liblz4.so", "libsnappy.so",
            "libzstd.so", "librocksdb.so", "librocksdbjni.so",
    };

    private static final Object LOCK = new Object();
    private static volatile boolean realmLoaded;
    private static volatile boolean rocksDbLoaded;
    private static volatile boolean h2DriverReady;

    private DatabaseRuntimeLibs() {
    }

    // ------------------------------------------------------------- Realm

    /**
     * Ensures {@code librealm-jni.so} is loaded. Callers still invoke
     * {@code Realm.init} afterwards: when the library was provisioned here,
     * RealmCore's loaded flag is set so its ReLinker does not try (and fail)
     * to extract the library from the APK again.
     */
    public static void ensureRealmLoaded(Context context) throws IOException {
        if (realmLoaded) return;
        synchronized (LOCK) {
            if (realmLoaded) return;
            try {
                System.loadLibrary("realm-jni");
                realmLoaded = true;
                return;
            } catch (UnsatisfiedLinkError bundled) {
                // Not packaged (the normal case) — provision below.
            }
            if (context == null) {
                throw new RuntimeLibCatalog.UnavailableException("Realm is needed to open this database "
                        + "but its library is not available and cannot be downloaded "
                        + "without an application context.");
            }
            Context app = context.getApplicationContext();
            String abi = pickAbi(Build.SUPPORTED_ABIS);
            String expected = abi == null ? null : RuntimeLibCatalog.REALM_LIB_SHA256.get(abi);
            if (abi == null || expected == null) {
                throw new RuntimeLibCatalog.UnavailableException("Realm is not available for this device's "
                        + "CPU architecture (" + String.join(", ", Build.SUPPORTED_ABIS) + ").");
            }
            File dir = realmDir(app, abi);
            File lib = new File(dir, "librealm-jni.so");
            if (!RuntimeLibProvisionRules.isFileWithHash(lib, expected) || !looksLikeElf(lib)) {
                File aar = aarFile(app, REALM_AAR);
                if (!RuntimeLibProvisionRules.isFileWithHash(aar, REALM_AAR_SHA256)) {
                    FileUtils.deleteQuietly(aar);
                    RuntimeLibProvisionRules.downloadVerified(REALM_AAR_URL, aar, REALM_AAR_SHA256,
                            MAX_REALM_AAR_BYTES, "Realm");
                }
                Map<String, String> wanted = new LinkedHashMap<>();
                wanted.put("librealm-jni.so", expected);
                RuntimeLibProvisionRules.extractLibraries(aar, abi, wanted, dir, "Realm");
            }
            makeReadOnly(lib);
            try {
                System.load(lib.getAbsolutePath());
            } catch (UnsatisfiedLinkError | SecurityException e) {
                throw new RuntimeLibCatalog.UnavailableException("The Realm library was downloaded and "
                        + "verified but could not be loaded on this device. "
                        + "Check the connection and try again.", e);
            }
            RuntimeLibProvisionRules.markRealmCoreLoaded();
            realmLoaded = true;
            Log.i(TAG, "Realm " + REALM_VERSION + " loaded from " + lib.getAbsolutePath());
        }
    }

    /** Moved to {@link RuntimeLibProvisionRules#markRealmCoreLoaded()} (A2.md row 3). */
    private static void markRealmCoreLoaded() {
        RuntimeLibProvisionRules.markRealmCoreLoaded();
    }

    // ------------------------------------------------------------- RocksDB

    /**
     * Ensures the RocksDB JNI libraries are loaded. The AAR's companion
     * libraries are preloaded by absolute path in dependency order (the
     * Android linker does not search the loaded library's own directory for
     * DT_NEEDED entries and the AAR carries no $ORIGIN RUNPATH), then the
     * engine's own {@code RocksDB.loadLibrary(List)} hook loads
     * {@code librocksdbjni-linux-<os.arch>.so} from the same directory.
     */
    public static void ensureRocksDbLoaded(Context context) throws IOException {
        if (rocksDbLoaded) return;
        synchronized (LOCK) {
            if (rocksDbLoaded) return;
            try {
                org.rocksdb.RocksDB.loadLibrary();
                rocksDbLoaded = true;
                return;
            } catch (Throwable bundled) {
                // Not packaged (the normal case) — provision below.
            }
            if (context == null) {
                throw new RuntimeLibCatalog.UnavailableException("RocksDB is needed to open this database "
                        + "but its library is not available and cannot be downloaded "
                        + "without an application context.");
            }
            Context app = context.getApplicationContext();
            String abi = pickAbi(Build.SUPPORTED_ABIS);
            if (abi == null || !RuntimeLibCatalog.ROCKSDB_LIB_SHA256.containsKey(abi + "/librocksdb.so")) {
                throw new RuntimeLibCatalog.UnavailableException("RocksDB is not available for this device's "
                        + "CPU architecture (" + String.join(", ", Build.SUPPORTED_ABIS) + ").");
            }
            File dir = rocksDbDir(app, abi);
            Map<String, String> wanted = new LinkedHashMap<>();
            for (String libName : ROCKSDB_LIBS) {
                wanted.put(libName, RuntimeLibCatalog.ROCKSDB_LIB_SHA256.get(abi + "/" + libName));
            }
            boolean allPresent = true;
            for (Map.Entry<String, String> e : wanted.entrySet()) {
                File f = new File(dir, e.getKey());
                if (!RuntimeLibProvisionRules.isFileWithHash(f, e.getValue()) || !looksLikeElf(f)) {
                    allPresent = false;
                    break;
                }
            }
            if (!allPresent) {
                File aar = aarFile(app, ROCKSDB_AAR);
                if (!RuntimeLibProvisionRules.isFileWithHash(aar, ROCKSDB_AAR_SHA256)) {
                    FileUtils.deleteQuietly(aar);
                    RuntimeLibProvisionRules.downloadVerified(ROCKSDB_AAR_URL, aar, ROCKSDB_AAR_SHA256,
                            MAX_ROCKSDB_AAR_BYTES, "RocksDB");
                }
                RuntimeLibProvisionRules.extractLibraries(aar, abi, wanted, dir, "RocksDB");
            }
            for (String libName : ROCKSDB_LIBS) {
                makeReadOnly(new File(dir, libName));
            }
            // Preload DT_NEEDED companions in dependency order.
            try {
                for (String libName : ROCKSDB_LIBS) {
                    if ("librocksdbjni.so".equals(libName)) continue;
                    System.load(new File(dir, libName).getAbsolutePath());
                }
            } catch (UnsatisfiedLinkError | SecurityException e) {
                throw new RuntimeLibCatalog.UnavailableException("The RocksDB library was downloaded and "
                        + "verified but could not be loaded on this device. "
                        + "Check the connection and try again.", e);
            }
            String jniName = rocksJniFileName(System.getProperty("os.arch", ""));
            File jniCopy = new File(dir, jniName);
            try {
                RuntimeLibProvisionRules.copyVerified(new File(dir, "librocksdbjni.so"), jniCopy,
                        RuntimeLibCatalog.ROCKSDB_LIB_SHA256.get(abi + "/librocksdbjni.so"));
            } catch (IOException e) {
                throw new RuntimeLibCatalog.UnavailableException("The RocksDB library could not be prepared "
                        + "in app storage.", e);
            }
            makeReadOnly(jniCopy);
            try {
                org.rocksdb.RocksDB.loadLibrary(
                        Collections.singletonList(dir.getAbsolutePath()));
            } catch (Throwable hookFailure) {
                try {
                    System.load(jniCopy.getAbsolutePath());
                    RuntimeLibProvisionRules.markRocksDbLoaded();
                } catch (Throwable manualFailure) {
                    RuntimeLibCatalog.UnavailableException failure = new RuntimeLibCatalog.UnavailableException(
                            "The RocksDB library was downloaded and verified but could not "
                                    + "be loaded on this device. Check the connection "
                                    + "and try again.", manualFailure);
                    failure.addSuppressed(hookFailure);
                    throw failure;
                }
            }
            rocksDbLoaded = true;
            Log.i(TAG, "RocksDB " + ROCKSDB_VERSION + " loaded from " + dir.getAbsolutePath());
        }
    }

    /** Moved to {@link RuntimeLibProvisionRules#markRocksDbLoaded()} (A2.md row 4). */
    private static void markRocksDbLoaded() throws Exception {
        RuntimeLibProvisionRules.markRocksDbLoaded();
    }

    // ------------------------------------------------------------- H2

    /**
     * Registers the H2 JDBC driver. H2 is pure Java and the editor only ever
     * talked to it through JDBC, so when the jar is not on the classpath
     * (the normal case for the packaged app) it is downloaded once, verified
     * and loaded through a DexClassLoader kept for the process lifetime.
     */
    public static void ensureH2Driver(Context context) throws IOException {
        if (h2DriverReady) return;
        synchronized (LOCK) {
            if (h2DriverReady) return;
            try {
                Class.forName("org.h2.Driver");
                h2DriverReady = true;
                return;
            } catch (ClassNotFoundException | LinkageError notBundled) {
                // Not on the classpath — provision below.
            }
            if (context == null) {
                throw new RuntimeLibCatalog.UnavailableException("The H2 database library is not available "
                        + "and cannot be downloaded without an application context.");
            }
            Context app = context.getApplicationContext();
            File jar = aarFile(app, H2_JAR);
            if (!RuntimeLibProvisionRules.isFileWithHash(jar, H2_JAR_SHA256)) {
                FileUtils.deleteQuietly(jar);
                RuntimeLibProvisionRules.downloadVerified(H2_JAR_URL, jar, H2_JAR_SHA256, MAX_H2_JAR_BYTES, "H2");
            }
            File dexDir = new File(new File(app.getCacheDir(), "runtime-libs"), "h2-dex");
            if (!dexDir.isDirectory() && !dexDir.mkdirs() && !dexDir.isDirectory()) {
                throw new RuntimeLibCatalog.UnavailableException("Cannot create the H2 library directory.");
            }
            DexClassLoader loader = new DexClassLoader(jar.getAbsolutePath(),
                    dexDir.getAbsolutePath(), null,
                    DatabaseRuntimeLibs.class.getClassLoader());
            try {
                Class<?> driverClass = Class.forName("org.h2.Driver", true, loader);
                Object instance = driverClass.getDeclaredConstructor().newInstance();
                if (instance instanceof Driver && !isDriverRegistered(driverClass)) {
                    java.sql.DriverManager.registerDriver((Driver) instance);
                }
            } catch (Exception e) {
                throw new RuntimeLibCatalog.UnavailableException("The H2 library was downloaded and verified "
                        + "but could not be loaded on this device. "
                        + "Check the connection and try again.", e);
            }
            h2DriverReady = true;
            Log.i(TAG, "H2 " + H2_VERSION + " loaded from " + jar.getAbsolutePath());
        }
    }

    private static boolean isDriverRegistered(Class<?> driverClass) {
        Enumeration<java.sql.Driver> drivers = java.sql.DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            if (drivers.nextElement().getClass() == driverClass) return true;
        }
        return false;
    }

    // ------------------------------------------------------------- download



    // ---------------------------------------------------------------- helpers

    private static File aarFile(Context context, String name) {
        return new File(new File(context.getCacheDir(), "runtime-libs"), name);
    }

    private static File realmDir(Context context, String abi) {
        return new File(context.getFilesDir(),
                "runtime-libs/realm/" + REALM_VERSION + "/" + abi);
    }

    private static File rocksDbDir(Context context, String abi) {
        return new File(context.getFilesDir(),
                "runtime-libs/rocksdb/" + ROCKSDB_VERSION + "/" + abi);
    }

    static String pickAbi(String[] supportedAbis) {
        return RuntimeLibCatalog.pickAbi(supportedAbis);
    }

    /** File name RocksDB's loader hook expects for the JNI library on this device. */
    static String rocksJniFileName(String osArch) {
        return RuntimeLibCatalog.rocksJniFileName(osArch);
    }

    static boolean looksLikeElf(File file) {
        return FileUtils.hasElfMagic(file);
    }

    private static File makeReadOnly(File file) throws IOException {
        // Android 14+ only allows dynamically loaded code that is read-only.
        try {
            Os.chmod(file.getAbsolutePath(), 0444);
        } catch (Exception ignored) {
            // Fall back to File#setReadOnly below.
        }
        if (file.canWrite() && !file.setReadOnly()) {
            throw new RuntimeLibCatalog.UnavailableException("Cannot mark the downloaded library read-only "
                    + "before loading it.");
        }
        if (file.canWrite()) {
            throw new RuntimeLibCatalog.UnavailableException("The downloaded library is still writable; "
                    + "refusing to load it.");
        }
        return file;
    }

}
