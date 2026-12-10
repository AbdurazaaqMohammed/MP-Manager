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
 * for AAPT2 and jpegtran. Plain SQLite/LevelDB work offline and never touch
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

    // SHA-256 of jni/<abi>/librealm-jni.so inside the pinned Realm AAR.
    private static final Map<String, String> REALM_LIB_SHA256 = new LinkedHashMap<>();

    // SHA-256 of jni/<abi>/<lib> inside the pinned RocksDB AAR, keyed "<abi>/<lib>".
    private static final Map<String, String> ROCKSDB_LIB_SHA256 = new LinkedHashMap<>();

    static {
        REALM_LIB_SHA256.put("arm64-v8a", "7693a9d21679f3e230f9f634459ff8102e30bd7ec73a764d7360df216d3099e0");
        REALM_LIB_SHA256.put("armeabi-v7a", "eac1baf6b53bc93a58113c9499540bad38182845893a3309ef69c66016f5959e");
        REALM_LIB_SHA256.put("x86", "28bb4f6174f32eeb9c7f8c5849b7483902d95aa42d9ec71326467b9d360309fb");
        REALM_LIB_SHA256.put("x86_64", "177ecc1fe13a7da1225c9b3ced87da66e7e6099675419d15dc6f09272193c6c9");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libbz2.so", "cfc529b20b6f348b535ec5c98d7aa1b544a68a30fb74d77fa50ad10702b3d7a5");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libc++_shared.so", "b5d97c38a728afe28d341cda3369f512d35eaf9c680c1b0563cd6a63e395230f");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/liblz4.so", "3ab07cba6312eecff9c186e68a69ce983f92d6be8b8149d9b1344adc259ba27a");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/librocksdb.so", "62ecfd151cb30a00bcedf4b31de56b901859e331d16e215fe747d679122aaefb");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/librocksdbjni.so", "9b360c7015d032ffc9cd217cbb7f7b05d1c258bb45fc1a944e01f82c8daff4ab");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libsnappy.so", "949d748a4fa743773f6304518cdf978b2780373c24d06a1ef00a3f96f6364c84");
        ROCKSDB_LIB_SHA256.put("arm64-v8a/libzstd.so", "007266696a7ee1e45e5e77c1c2a5f281b3f02c3641092f8a29d8380d7396c895");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libbz2.so", "57272252cf127ede80bc5b7c9c44f381609654b78b192eb7e3606054e219197a");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libc++_shared.so", "38331a1efcb446eb1a0db440a8db8f41fa4fb698d15c061ab8c491426531c2c0");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/liblz4.so", "4b423ab9ce76eb4c75b6b0ffab7829e2e27628214428224409c1ee1b14477f12");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/librocksdb.so", "f866049fc79f6494146fe4cbc581a3109c5bc3051b146d289914a6080b653588");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/librocksdbjni.so", "418f72fc8e82440457bc6f6eba5c17777d55291e1af75007458955a71ed8f90f");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libsnappy.so", "1b844c64152767c23abfb5a83a7227800a8719080ee761c8745cac22ce374230");
        ROCKSDB_LIB_SHA256.put("armeabi-v7a/libzstd.so", "40a5a2118f22ae1ab337fa694c0538cae7355aefbfcf337d387fbd9f2fb47bf8");
        ROCKSDB_LIB_SHA256.put("x86/libbz2.so", "45a8e0c762f60ba7d30bc30fa3bc0a66fe5f615a16cafa6c3eb7fb0850aa9a27");
        ROCKSDB_LIB_SHA256.put("x86/libc++_shared.so", "610038ed52a64e9f050ad7dce363c123cca2237542353afd8930c8d5629b47e7");
        ROCKSDB_LIB_SHA256.put("x86/liblz4.so", "4db36a95fbc991c4d4a2f0751a6b51e26148ac99fd29dfd4bdd4524931df0488");
        ROCKSDB_LIB_SHA256.put("x86/librocksdb.so", "8c50cc705505657bd208b7a2227ed3f066b03da610a2d5480fba87e159cbd884");
        ROCKSDB_LIB_SHA256.put("x86/librocksdbjni.so", "d19db3fd3cd75f8a3d972efa0045b8d3571f5ac143b75f3887d858da718f651c");
        ROCKSDB_LIB_SHA256.put("x86/libsnappy.so", "edf1e2b65739ce63ea73e65721469996ed23c615f8961ed0dd3242f61cbc1fcc");
        ROCKSDB_LIB_SHA256.put("x86/libzstd.so", "c561c4bef06e89b64cc769b904d9c20efae00d3e3db1cde120e8e73914db7f99");
        ROCKSDB_LIB_SHA256.put("x86_64/libbz2.so", "1039b10733e7b03942e42e5fa743a3640df03397779108ff16f7274793a23df7");
        ROCKSDB_LIB_SHA256.put("x86_64/libc++_shared.so", "39faf2d59346e65a18980f207794fab2f1faff8a8de3f087b8319a181fa16fbd");
        ROCKSDB_LIB_SHA256.put("x86_64/liblz4.so", "255f8f9acd9be960a2dc7b9722e94966b2b82f8034cbab3003395c5a9768b6ca");
        ROCKSDB_LIB_SHA256.put("x86_64/librocksdb.so", "0a6ea1ac56cd5f959c31db9c932f4493ad44a9f65c96ea4aa9ee9dc77acbe944");
        ROCKSDB_LIB_SHA256.put("x86_64/librocksdbjni.so", "8c2e8e85e16bf3d8d818c2e52ca9350842a3dfd171d4fde3de2f2a894847faea");
        ROCKSDB_LIB_SHA256.put("x86_64/libsnappy.so", "f161f0e1af523e85f8b5861c020653680991e6e8e1c5f26604d2e2e28ea28f02");
        ROCKSDB_LIB_SHA256.put("x86_64/libzstd.so", "448f149e31c98ad23d2f3a3d28cb05048ad2b2b7fd104977c4b2e5b9c8e731eb");
    }

    private static final Object LOCK = new Object();
    private static volatile boolean realmLoaded;
    private static volatile boolean rocksDbLoaded;
    private static volatile boolean h2DriverReady;

    private DatabaseRuntimeLibs() {
    }

    /** A runtime library could not be provisioned; the message is user-readable. */
    public static final class UnavailableException extends IOException {
        public UnavailableException(String message) {
            super(message);
        }

        public UnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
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
                throw new UnavailableException("Realm is needed to open this database "
                        + "but its library is not available and cannot be downloaded "
                        + "without an application context.");
            }
            Context app = context.getApplicationContext();
            String abi = pickAbi(Build.SUPPORTED_ABIS);
            String expected = abi == null ? null : REALM_LIB_SHA256.get(abi);
            if (abi == null || expected == null) {
                throw new UnavailableException("Realm is not available for this device's "
                        + "CPU architecture (" + joinAbis(Build.SUPPORTED_ABIS) + ").");
            }
            File dir = realmDir(app, abi);
            File lib = new File(dir, "librealm-jni.so");
            if (!isFileWithHash(lib, expected) || !looksLikeElf(lib)) {
                File aar = aarFile(app, REALM_AAR);
                if (!isFileWithHash(aar, REALM_AAR_SHA256)) {
                    deleteQuietly(aar);
                    downloadVerified(REALM_AAR_URL, aar, REALM_AAR_SHA256,
                            MAX_REALM_AAR_BYTES, "Realm");
                }
                Map<String, String> wanted = new LinkedHashMap<>();
                wanted.put("librealm-jni.so", expected);
                extractLibraries(aar, abi, wanted, dir, "Realm");
            }
            makeReadOnly(lib);
            try {
                System.load(lib.getAbsolutePath());
            } catch (UnsatisfiedLinkError | SecurityException e) {
                throw new UnavailableException("The Realm library was downloaded and "
                        + "verified but could not be loaded on this device. "
                        + "Check the connection and try again.", e);
            }
            markRealmCoreLoaded();
            realmLoaded = true;
            Log.i(TAG, "Realm " + REALM_VERSION + " loaded from " + lib.getAbsolutePath());
        }
    }

    private static void markRealmCoreLoaded() {
        try {
            Class<?> core = Class.forName("io.realm.internal.RealmCore");
            Field field = core.getDeclaredField("libraryIsLoaded");
            field.setAccessible(true);
            field.setBoolean(null, true);
        } catch (Exception ignored) {
            // Realm.init will surface its own error if the flag could not be set.
        }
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
                throw new UnavailableException("RocksDB is needed to open this database "
                        + "but its library is not available and cannot be downloaded "
                        + "without an application context.");
            }
            Context app = context.getApplicationContext();
            String abi = pickAbi(Build.SUPPORTED_ABIS);
            if (abi == null || !ROCKSDB_LIB_SHA256.containsKey(abi + "/librocksdb.so")) {
                throw new UnavailableException("RocksDB is not available for this device's "
                        + "CPU architecture (" + joinAbis(Build.SUPPORTED_ABIS) + ").");
            }
            File dir = rocksDbDir(app, abi);
            Map<String, String> wanted = new LinkedHashMap<>();
            for (String libName : ROCKSDB_LIBS) {
                wanted.put(libName, ROCKSDB_LIB_SHA256.get(abi + "/" + libName));
            }
            boolean allPresent = true;
            for (Map.Entry<String, String> e : wanted.entrySet()) {
                File f = new File(dir, e.getKey());
                if (!isFileWithHash(f, e.getValue()) || !looksLikeElf(f)) {
                    allPresent = false;
                    break;
                }
            }
            if (!allPresent) {
                File aar = aarFile(app, ROCKSDB_AAR);
                if (!isFileWithHash(aar, ROCKSDB_AAR_SHA256)) {
                    deleteQuietly(aar);
                    downloadVerified(ROCKSDB_AAR_URL, aar, ROCKSDB_AAR_SHA256,
                            MAX_ROCKSDB_AAR_BYTES, "RocksDB");
                }
                extractLibraries(aar, abi, wanted, dir, "RocksDB");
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
                throw new UnavailableException("The RocksDB library was downloaded and "
                        + "verified but could not be loaded on this device. "
                        + "Check the connection and try again.", e);
            }
            String jniName = rocksJniFileName(System.getProperty("os.arch", ""));
            File jniCopy = new File(dir, jniName);
            try {
                copyVerified(new File(dir, "librocksdbjni.so"), jniCopy,
                        ROCKSDB_LIB_SHA256.get(abi + "/librocksdbjni.so"));
            } catch (IOException e) {
                throw new UnavailableException("The RocksDB library could not be prepared "
                        + "in app storage.", e);
            }
            makeReadOnly(jniCopy);
            try {
                org.rocksdb.RocksDB.loadLibrary(
                        Collections.singletonList(dir.getAbsolutePath()));
            } catch (Throwable hookFailure) {
                try {
                    System.load(jniCopy.getAbsolutePath());
                    markRocksDbLoaded();
                } catch (Throwable manualFailure) {
                    UnavailableException failure = new UnavailableException(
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

    private static void markRocksDbLoaded() throws Exception {
        Class<?> rocksDb = Class.forName("org.rocksdb.RocksDB");
        Field state = rocksDb.getDeclaredField("libraryLoaded");
        state.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.concurrent.atomic.AtomicReference<Object> ref =
                (java.util.concurrent.atomic.AtomicReference<Object>) state.get(null);
        Class<?> stateType = Class.forName("org.rocksdb.RocksDB$LibraryState");
        for (Object constant : stateType.getEnumConstants()) {
            if ("LOADED".equals(((Enum<?>) constant).name())) {
                ref.set(constant);
                return;
            }
        }
        throw new IllegalStateException("LibraryState.LOADED not found");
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
                throw new UnavailableException("The H2 database library is not available "
                        + "and cannot be downloaded without an application context.");
            }
            Context app = context.getApplicationContext();
            File jar = aarFile(app, H2_JAR);
            if (!isFileWithHash(jar, H2_JAR_SHA256)) {
                deleteQuietly(jar);
                downloadVerified(H2_JAR_URL, jar, H2_JAR_SHA256, MAX_H2_JAR_BYTES, "H2");
            }
            File dexDir = new File(new File(app.getCacheDir(), "runtime-libs"), "h2-dex");
            if (!dexDir.isDirectory() && !dexDir.mkdirs() && !dexDir.isDirectory()) {
                throw new UnavailableException("Cannot create the H2 library directory.");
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
                throw new UnavailableException("The H2 library was downloaded and verified "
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

    private static void downloadVerified(String urlText, File dest, String expectedSha,
                                         long maxBytes, String label) throws IOException {
        File dir = dest.getParentFile();
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new UnavailableException("Cannot create the " + label + " cache directory.");
        }
        File partial = new File(dir, dest.getName() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(urlText);
                for (int redirect = 0; redirect <= 5; redirect++) {
                    if (!"https".equalsIgnoreCase(url.getProtocol())) {
                        throw new IOException(label + " download requires HTTPS");
                    }
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(60000);
                    connection.setInstanceFollowRedirects(false);
                    connection.setRequestProperty("Accept-Encoding", "identity");
                    int status = connection.getResponseCode();
                    if (status == 301 || status == 302 || status == 303
                            || status == 307 || status == 308) {
                        String location = connection.getHeaderField("Location");
                        connection.disconnect();
                        connection = null;
                        if (location == null || redirect == 5) {
                            throw new IOException("Too many " + label + " download redirects");
                        }
                        URL next = new URL(url, location);
                        if (!"https".equalsIgnoreCase(next.getProtocol())
                                || !isMavenHost(next.getHost())) {
                            throw new IOException(label + " download redirected to an "
                                    + "untrusted host");
                        }
                        url = next;
                        continue;
                    }
                    if (status != 200) throw new IOException("Server returned HTTP " + status);
                    break;
                }
                long total = connection.getContentLengthLong();
                if (total > maxBytes) {
                    throw new IOException(label + " package is larger than expected");
                }
                if (total > 0 && dir.getUsableSpace() < total + 2L * 1024 * 1024) {
                    throw new UnavailableException("Not enough free storage to download "
                            + label + ".");
                }
                MessageDigest digest = newSha256();
                long bytes = 0;
                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream out = new FileOutputStream(partial)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        bytes += read;
                        if (bytes > maxBytes) {
                            throw new IOException(label + " package is larger than expected");
                        }
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                    }
                    out.getFD().sync();
                }
                if (bytes == 0 || (total > 0 && bytes != total)) {
                    throw new IOException(label + " download was incomplete");
                }
                if (!expectedSha.equals(hex(digest.digest()))) {
                    deleteQuietly(partial);
                    throw new UnavailableException("The downloaded " + label + " package "
                            + "failed its integrity check and was discarded.");
                }
                if (!partial.renameTo(dest)) {
                    throw new IOException("Could not store the " + label + " package");
                }
                return;
            } catch (UnavailableException e) {
                throw e;
            } catch (UnknownHostException | java.net.ConnectException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(label + " is needed for this database "
                            + "and is not downloaded yet. No network connection is "
                            + "available; connect and try again.", e);
                }
            } catch (SocketTimeoutException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException("The " + label + " download timed out. "
                            + "Check the connection and try again.", e);
                }
            } catch (IOException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException("Could not download " + label + ": "
                            + e.getMessage() + ". Check the connection and try again.", e);
                }
            } finally {
                if (connection != null) connection.disconnect();
                if (attempt == 2) deleteQuietly(partial);
            }
        }
        throw new UnavailableException("Could not download " + label + ".", last);
    }

    private static void extractLibraries(File aar, String abi, Map<String, String> wanted,
                                         File destDir, String label) throws IOException {
        if (!destDir.isDirectory() && !destDir.mkdirs() && !destDir.isDirectory()) {
            throw new UnavailableException("Cannot create the " + label + " library directory.");
        }
        Map<String, String> remaining = new LinkedHashMap<>(wanted);
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(aar))) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                String libName = null;
                for (String candidate : remaining.keySet()) {
                    if (name.equals("jni/" + abi + "/" + candidate)) {
                        libName = candidate;
                        break;
                    }
                }
                if (libName == null) continue;
                File dest = new File(destDir, libName);
                File staging = new File(destDir, libName + ".part");
                MessageDigest digest = newSha256();
                long bytes = 0;
                try (FileOutputStream out = new FileOutputStream(staging)) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                        bytes += read;
                    }
                    out.getFD().sync();
                }
                if (bytes == 0 || !remaining.get(libName).equals(hex(digest.digest()))) {
                    deleteQuietly(staging);
                    deleteQuietly(aar);
                    throw new UnavailableException("The " + label + " library failed its "
                            + "integrity check and was discarded.");
                }
                deleteQuietly(dest);
                if (!staging.renameTo(dest)) {
                    deleteQuietly(staging);
                    throw new UnavailableException("Could not store the " + label
                            + " library in app storage.");
                }
                remaining.remove(libName);
                if (remaining.isEmpty()) break;
            }
        } catch (UnavailableException e) {
            throw e;
        } catch (IOException e) {
            deleteQuietly(aar);
            throw new UnavailableException("The " + label + " package is corrupted and was "
                    + "discarded. Try again.", e);
        }
        if (!remaining.isEmpty()) {
            throw new UnavailableException("The " + label + " package does not contain the "
                    + "libraries for this device (" + abi + ").");
        }
    }

    private static void copyVerified(File from, File to, String expectedSha) throws IOException {
        if (isFileWithHash(to, expectedSha)) return;
        File staging = new File(to.getParentFile(), to.getName() + ".part");
        try (InputStream in = new BufferedInputStream(new FileInputStream(from));
             FileOutputStream out = new FileOutputStream(staging)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            out.getFD().sync();
        }
        if (!isFileWithHash(staging, expectedSha)) {
            deleteQuietly(staging);
            throw new IOException("Prepared library copy failed verification");
        }
        deleteQuietly(to);
        if (!staging.renameTo(to)) {
            deleteQuietly(staging);
            throw new IOException("Could not store the prepared library copy");
        }
    }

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
        if (supportedAbis == null) return null;
        for (String abi : supportedAbis) {
            if (REALM_LIB_SHA256.containsKey(abi) || ROCKSDB_LIB_SHA256.containsKey(abi + "/librocksdb.so")) {
                return abi;
            }
        }
        return null;
    }

    /** File name RocksDB's loader hook expects for the JNI library on this device. */
    static String rocksJniFileName(String osArch) {
        String arch = osArch == null ? "" : osArch.toLowerCase(Locale.ROOT);
        return "librocksdbjni-linux-" + arch + ".so";
    }

    private static String joinAbis(String[] abis) {
        StringBuilder sb = new StringBuilder();
        for (String abi : abis) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(abi);
        }
        return sb.toString();
    }

    private static boolean isFileWithHash(File file, String expectedSha) {
        if (file == null || expectedSha == null || !file.isFile() || file.length() <= 0) {
            return false;
        }
        try {
            return expectedSha.equals(sha256(file));
        } catch (Exception e) {
            return false;
        }
    }

    static String sha256(File file) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return hex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    static boolean looksLikeElf(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (in.read(magic) != 4) return false;
            return magic[0] == 0x7F && magic[1] == 'E' && magic[2] == 'L' && magic[3] == 'F';
        } catch (IOException e) {
            return false;
        }
    }

    private static File makeReadOnly(File file) throws IOException {
        // Android 14+ only allows dynamically loaded code that is read-only.
        try {
            Os.chmod(file.getAbsolutePath(), 0444);
        } catch (Exception ignored) {
            // Fall back to File#setReadOnly below.
        }
        if (file.canWrite() && !file.setReadOnly()) {
            throw new UnavailableException("Cannot mark the downloaded library read-only "
                    + "before loading it.");
        }
        if (file.canWrite()) {
            throw new UnavailableException("The downloaded library is still writable; "
                    + "refusing to load it.");
        }
        return file;
    }

    private static boolean isMavenHost(String host) {
        return "repo1.maven.org".equalsIgnoreCase(host)
                || "repo.maven.apache.org".equalsIgnoreCase(host);
    }

    static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
        return result.toString();
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }
}
