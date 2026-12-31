package io.github.abdurazaaqmohammed.domain.database;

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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.domain.database.RuntimeLibCatalog.UnavailableException;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;

/**
 * Provisioning rules: download, extract, copy, and verify library artifacts.
 *
 * <p>Extracted verbatim from
 * {@code feature/database/DatabaseRuntimeLibs.java}</p>
 *
 * <ul>
 *   <li>{@code downloadVerified} — origin lines 394–499</li>
 *   <li>{@code extractLibraries} — origin lines 501–559</li>
 *   <li>{@code copyVerified} — origin lines 561–577</li>
 *   <li>{@code isFileWithHash} — origin lines 614–623 (delegates to {@link RuntimeLibCatalog#sha256(File)})</li>
 *   <li>{@code isMavenHost} — origin lines 657–660</li>
 *   <li>{@code deleteQuietly} — origin lines 662–666; body appended to {@code util/io/FileUtils} (report below)</li>
 * </ul>
 */
public class RuntimeLibProvisionRules {

    // ------------------------------------------------------------- download

    /**
     * Body verbatim from origin lines 394–499.
     *
     * @throws UnavailableException if the download fails or integrity check fails
     */
    public static void downloadVerified(String urlText, File dest, String expectedSha,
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
                MessageDigest digest = HashUtil.newSha256();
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
                if (!expectedSha.equals(HashUtil.toHex(digest.digest()))) {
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

    // ---------------------------------------------------------- extraction

    /**
     * Body verbatim from origin lines 501–559.
     *
     * @throws UnavailableException if extraction or integrity check fails
     */
    public static void extractLibraries(File aar, String abi, Map<String, String> wanted,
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
                MessageDigest digest = HashUtil.newSha256();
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
                if (bytes == 0 || !remaining.get(libName).equals(HashUtil.toHex(digest.digest()))) {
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

    // -------------------------------------------------------------- copy+verify

    /**
     * Body verbatim from origin lines 561–577.
     */
    public static void copyVerified(File from, File to, String expectedSha) throws IOException {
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
            throw new IOException("Could not store the library copy");
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Body verbatim from origin lines 614–623.  Delegates to {@link RuntimeLibCatalog#sha256(File)}. */
    public static boolean isFileWithHash(File file, String expectedSha) {
        if (file == null || expectedSha == null || !file.isFile() || file.length() <= 0) {
            return false;
        }
        try {
            return expectedSha.equals(RuntimeLibCatalog.sha256(file));
        } catch (Exception e) {
            return false;
        }
    }

    /** Body verbatim from origin lines 657–660. */
    private static boolean isMavenHost(String host) {
        return "repo1.maven.org".equalsIgnoreCase(host)
                || "repo.maven.apache.org".equalsIgnoreCase(host);
    }

    /** Body verbatim from origin lines 662–666.  Also appended to {@code util/io/FileUtils}. */
    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }

    // ------------------------------------------------------------- load markers

    /**
     * Body verbatim from origin lines 205–214 (A2.md row 3).
     *
     * <p>Uses java.lang.reflect only; no Android types.</p>
     */
    public static void markRealmCoreLoaded() {
        try {
            Class<?> core = Class.forName("io.realm.internal.RealmCore");
            Field field = core.getDeclaredField("libraryIsLoaded");
            field.setAccessible(true);
            field.setBoolean(null, true);
        } catch (Exception ignored) {
            // Realm.init will surface its own error if the flag could not be set.
        }
    }

    /**
     * Body verbatim from origin lines 315–330 (A2.md row 4).
     *
     * <p>Uses java.lang.reflect only; no Android types.</p>
     *
     * @throws Exception when the RocksDB state class cannot be reflected
     */
    public static void markRocksDbLoaded() throws Exception {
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
}
