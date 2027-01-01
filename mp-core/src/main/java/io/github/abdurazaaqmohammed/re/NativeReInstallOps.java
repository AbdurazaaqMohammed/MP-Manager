package io.github.abdurazaaqmohammed.re;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.re.NativeReLibraries.Progress;
import io.github.abdurazaaqmohammed.re.NativeReLibraries.UnavailableException;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import static io.github.abdurazaaqmohammed.util.io.FileUtils.deleteQuietly;

/**
 * Download/install/extract flow for {@link NativeReLibraries}: fetch the pinned
 * per-ABI {@code native-re-<abi>.zip} over HTTPS, verify its SHA-256, extract
 * the allowlisted entries into the install directory and re-verify every file.
 * Package-private collaborators of the {@code NativeReLibraries} facade.
 */
final class NativeReInstallOps {

    private NativeReInstallOps() {
    }

    static void install(Context app, String abi, Map<String, String> expected,
                        Progress progress) throws IOException {
        File dir = NativeReLibraries.installDirectory(app, abi);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the native RE libraries directory.");
        }
        File cacheDir = new File(app.getCacheDir(), "native-re");
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs() && !cacheDir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the native RE download cache directory.");
        }
        File archive = new File(cacheDir, NativeReFiles.zipFileNameForAbi(abi));
        try {
            downloadVerifiedZip(cacheDir, archive, abi, progress);
            RiveRuntimeLibs.checkCancelled("Native RE");
            extractEntries(archive, abi, dir, expected);
        } finally {
            deleteQuietly(archive);
        }
    }

    static void downloadVerifiedZip(File dir, File dest, String abi, Progress progress)
            throws IOException {
        String expectedSha = NativeReFiles.zipSha256ForAbi(abi);
        long expectedSize = NativeReFiles.zipSizeForAbi(abi);
        String urlText = NativeReFiles.zipUrlForAbi(abi);
        File partial = new File(dir, dest.getName() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection connection = null;
            try {
                RiveRuntimeLibs.checkCancelled("Native RE");
                URL url = new URL(urlText);
                for (int redirect = 0; redirect <= 5; redirect++) {
                    if (!"https".equalsIgnoreCase(url.getProtocol())) {
                        throw new IOException("Native RE download requires HTTPS");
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
                            throw new IOException("Too many native RE download redirects");
                        }
                        URL next = new URL(url, location);
                        if (!"https".equalsIgnoreCase(next.getProtocol())
                                || !isTrustedDownloadHost(next.getHost())) {
                            throw new IOException(
                                    "Native RE download redirected to an untrusted host");
                        }
                        url = next;
                        continue;
                    }
                    if (status != 200) throw new IOException("Server returned HTTP " + status);
                    break;
                }
                // getContentLengthLong requires API 24; the pinned zips fit an int.
                long announced = connection.getContentLength();
                if (announced >= 0 && announced != expectedSize) {
                    throw new IOException("Unexpected native RE download size");
                }
                if (announced > 0 && dir.getUsableSpace() < announced + 2L * 1024 * 1024) {
                    throw new UnavailableException(UnavailableException.Reason.STORAGE,
                            "Not enough free storage to download the native RE libraries.");
                }
                MessageDigest digest = HashUtil.newSha256();
                long bytes = 0;
                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream out = new FileOutputStream(partial)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        RiveRuntimeLibs.checkCancelled("Native RE");
                        bytes += read;
                        if (bytes > expectedSize) {
                            throw new IOException("Native RE download exceeds size limit");
                        }
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                        if (progress != null) progress.update(bytes, expectedSize);
                    }
                    out.getFD().sync();
                }
                if (bytes != expectedSize) {
                    throw new IOException("Native RE download was incomplete");
                }
                if (!expectedSha.equals(HashUtil.toHex(digest.digest()))) {
                    deleteQuietly(partial);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The downloaded native RE package failed its integrity check "
                                    + "and was discarded.");
                }
                deleteQuietly(dest);
                if (!partial.renameTo(dest)) {
                    throw new IOException("Could not store the native RE package");
                }
                return;
            } catch (SocketTimeoutException e) {
                // Subclass of InterruptedIOException: must precede it. A
                // timeout is retryable; a true interrupt (below) is not.
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "The native RE library download timed out. "
                                    + "Check the connection and try again.", e);
                }
            } catch (TransferCancelledException e) {
                deleteQuietly(partial);
                Thread.currentThread().interrupt();
                InterruptedIOException cancelled = new InterruptedIOException(
                        "Native RE download cancelled");
                cancelled.initCause(e);
                throw cancelled;
            } catch (InterruptedIOException e) {
                deleteQuietly(partial);
                throw e;
            } catch (UnavailableException e) {
                deleteQuietly(partial);
                throw e;
            } catch (UnknownHostException | java.net.ConnectException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "Native RE libraries are needed for full-speed disassembly "
                                    + "and are not downloaded yet. No network connection "
                                    + "is available; connect and try again.", e);
                }
            } catch (IOException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "Could not download the native RE libraries: " + e.getMessage()
                                    + ". Check the connection and try again.", e);
                }
            } finally {
                if (connection != null) connection.disconnect();
                if (attempt == 2) deleteQuietly(partial);
            }
        }
        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                "Could not download the native RE libraries.", last);
    }

    static void extractEntries(File archive, String abi, File destDir,
                               Map<String, String> expected) throws IOException {
        Set<String> found = new java.util.HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                // Exact allowlist: never use an archive-supplied path as an output path.
                String entryName = entry.getName();
                String expectedSha = expected.get(entryName);
                if (expectedSha == null) continue;
                if (entry.isDirectory() || !found.add(entryName)) {
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The native RE package contains a duplicate or invalid entry.");
                }
                File dest = new File(destDir, entryName);
                File parent = dest.getParentFile();
                if (parent != null && !parent.isDirectory()
                        && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new UnavailableException(UnavailableException.Reason.STORAGE,
                            "Could not create the native RE libraries directory.");
                }
                // Staging in the destination directory so the final rename is atomic.
                File staging = new File(parent, dest.getName() + ".part");
                try {
                    MessageDigest digest = HashUtil.newSha256();
                    long bytes = 0;
                    try (FileOutputStream out = new FileOutputStream(staging)) {
                        int read;
                        while ((read = zip.read(buffer)) != -1) {
                            RiveRuntimeLibs.checkCancelled("Native RE");
                            bytes += read;
                            if (bytes > 64L * 1024 * 1024) {
                                throw new IOException("Native RE entry exceeds size limit");
                            }
                            out.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                        }
                        out.getFD().sync();
                    }
                    if (bytes == 0 || !expectedSha.equals(HashUtil.toHex(digest.digest()))) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                                "A file in the native RE package failed its integrity "
                                        + "check and was discarded.");
                    }
                    if (entryName.endsWith(".so")
                            && !NativeReFiles.looksLikeElf(staging)) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                                "A library in the native RE package is not a valid ELF "
                                        + "object and was discarded.");
                    }
                    deleteQuietly(dest);
                    if (!staging.renameTo(dest)) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.STORAGE,
                                "Could not store a file from the native RE package.");
                    }
                } catch (UnavailableException e) {
                    deleteQuietly(staging);
                    throw e;
                } catch (InterruptedIOException e) {
                    deleteQuietly(staging);
                    throw e;
                } catch (IOException e) {
                    deleteQuietly(staging);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The native RE package is corrupted and was discarded. "
                                    + "Try again.", e);
                }
            }
        } catch (UnavailableException e) {
            throw e;
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The native RE package is corrupted and was discarded. Try again.", e);
        }
        if (!found.equals(expected.keySet())) {
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The native RE package does not contain the expected files for this "
                            + "device (" + abi + ").");
        }
    }

    private static boolean isTrustedDownloadHost(String host) {
        return "github.com".equalsIgnoreCase(host)
                || "objects.githubusercontent.com".equalsIgnoreCase(host)
                || "release-assets.githubusercontent.com".equalsIgnoreCase(host);
    }

}
