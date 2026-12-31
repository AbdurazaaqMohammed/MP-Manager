package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.os.Build;
import android.os.Process;

import org.videolan.libvlc.LibVLC;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Arrays;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** All disk, download and native-load operations must run off the main thread. */
public final class CodecPackManager {
    private static final String URL = "https://repo.maven.apache.org/maven2/org/videolan/android/libvlc-all/"
            + CodecPackFiles.VERSION + "/libvlc-all-" + CodecPackFiles.VERSION + ".aar";
    private static volatile boolean loaded;
    // A partially loaded native dependency cannot safely be replaced in this process.
    private static Throwable loadFailure;
    private static volatile SSLSocketFactory codecSslSocketFactory;

    public interface Progress { void update(long done, long total); }

    private CodecPackManager() {}

    static String abi() { return CodecPackFiles.chooseAbi(Build.SUPPORTED_ABIS, Process.is64Bit()); }

    public static File directory(Context context) {
        return new File(io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateDir(
                context, "codecs", new File(context.getNoBackupFilesDir(), "codecs")),
                "libvlc-" + CodecPackFiles.VERSION + "/" + abi());
    }

    public static boolean isLoaded() { return loaded; }

    public static long archiveBytes() { return CodecPackFiles.ARCHIVE_BYTES; }

    /** Cheap hint only; ensureLoaded always verifies every native library before execution. */
    public static boolean isInstalled(Context context) {
        if (abi() == null) return false;
        for (String name : CodecPackFiles.LIBRARIES) if (!new File(directory(context), name).isFile()) return false;
        return true;
    }

    public static synchronized void ensureLoaded(Context context, boolean allowDownload, Progress progress) throws Exception {
        checkCancelled();
        if (loaded) return;
        if (loadFailure != null) throw new IOException("Native codecs could not load. Restart the app before retrying.", loadFailure);
        String abi = abi();
        if (abi == null) throw new IOException("No software codec build for this app's architecture");
        File directory = directory(context);
        if (!CodecPackFiles.verified(directory, abi)) {
            if (!allowDownload) throw new IOException("Software codecs are missing or damaged. Download them again.");
            install(context, directory, abi, progress);
        }
        // LibVLC 3.7.8's default loader calls System.exit when bundled JNI is absent.
        // Resolve its pinned latch BEFORE loading anything. Keep rule protects this
        // field; no downloaded Java/Dex is executed, only these verified native files.
        Field latch = LibVLC.class.getDeclaredField("sLoaded");
        latch.setAccessible(true);
        if (latch.getType() != boolean.class) throw new IOException("Incompatible LibVLC Java bindings");
        checkCancelled();
        try {
            for (String name : CodecPackFiles.LIBRARIES) System.load(new File(directory, name).getAbsolutePath());
            latch.setBoolean(null, true);
            loaded = true;
        } catch (LinkageError | RuntimeException | IllegalAccessException e) {
            loadFailure = e;
            throw new IOException("Software codecs cannot load on this device", e);
        }
    }

    private static void install(Context context, File target, String abi, Progress progress) throws Exception {
        File parent = target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create codec storage");
        File archive = File.createTempFile("video-codecs-", ".aar", context.getCacheDir());
        File staging = new File(parent, abi + ".installing");
        CodecPackFiles.delete(staging);
        try {
            download(context, archive, progress);
            checkCancelled();
            if (!CodecPackFiles.matches(archive, CodecPackFiles.ARCHIVE_SHA256)) throw new IOException("Codec download failed checksum verification");
            checkCancelled();
            CodecPackFiles.extract(archive, staging, abi, progress);
            checkCancelled();
            if (!CodecPackFiles.verified(staging, abi)) throw new IOException("Extracted codecs failed checksum verification");
            for (String name : CodecPackFiles.LIBRARIES) {
                File file = new File(staging, name);
                if (!file.setReadOnly()) throw new IOException("Cannot protect downloaded codecs");
            }
            CodecPackFiles.delete(target);
            if (!staging.renameTo(target)) throw new IOException("Cannot install downloaded codecs");
        } finally {
            archive.delete();
            CodecPackFiles.delete(staging);
        }
    }

    private static void download(Context context, File target, Progress progress) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(URL).openConnection();
        if (connection instanceof HttpsURLConnection) {
            // Android 7.0's system store predates the ISRG Root X1 used by
            // Maven Central. Supplement it without disabling TLS validation.
            ((HttpsURLConnection) connection).setSSLSocketFactory(codecSslSocketFactory(context));
        }
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Codec download HTTP " + connection.getResponseCode());
            // The artifact is below 2 GiB; getContentLengthLong requires API 24.
            long announced = connection.getContentLength();
            if (announced >= 0 && announced != CodecPackFiles.ARCHIVE_BYTES) {
                throw new IOException("Unexpected codec download size");
            }
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(target)) {
                byte[] buffer = new byte[65536];
                long done = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Codec download cancelled");
                    done += count;
                    if (done > CodecPackFiles.ARCHIVE_BYTES) throw new IOException("Codec download exceeds size limit");
                    output.write(buffer, 0, count);
                    if (progress != null) progress.update(done, CodecPackFiles.ARCHIVE_BYTES);
                }
                if (done != CodecPackFiles.ARCHIVE_BYTES) throw new IOException("Incomplete codec download");
                output.getFD().sync();
            }
        } finally { connection.disconnect(); }
    }

    private static SSLSocketFactory codecSslSocketFactory(Context context) throws IOException {
        SSLSocketFactory cached = codecSslSocketFactory;
        if (cached != null) return cached;
        synchronized (CodecPackManager.class) {
            if (codecSslSocketFactory != null) return codecSslSocketFactory;
            try {
                TrustManagerFactory platformFactory = TrustManagerFactory.getInstance(
                        TrustManagerFactory.getDefaultAlgorithm());
                platformFactory.init((KeyStore) null);
                X509TrustManager platform = onlyTrustManager(platformFactory.getTrustManagers());

                CertificateFactory certificates = CertificateFactory.getInstance("X.509");
                KeyStore bundled = KeyStore.getInstance(KeyStore.getDefaultType());
                bundled.load(null, null);
                try (InputStream input = context.getResources().openRawResource(
                        io.github.abdurazaaqmohammed.MPManager.R.raw.isrg_root_x1)) {
                    Certificate root = certificates.generateCertificate(input);
                    bundled.setCertificateEntry("isrg-root-x1", root);
                }
                TrustManagerFactory bundledFactory = TrustManagerFactory.getInstance(
                        TrustManagerFactory.getDefaultAlgorithm());
                bundledFactory.init(bundled);
                X509TrustManager extra = onlyTrustManager(bundledFactory.getTrustManagers());

                X509TrustManager combined = new X509TrustManager() {
                    @Override public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType)
                            throws java.security.cert.CertificateException {
                        platform.checkClientTrusted(chain, authType);
                    }

                    @Override public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType)
                            throws java.security.cert.CertificateException {
                        try {
                            platform.checkServerTrusted(chain, authType);
                        } catch (java.security.cert.CertificateException platformFailure) {
                            extra.checkServerTrusted(chain, authType);
                        }
                    }

                    @Override public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        java.security.cert.X509Certificate[] first = platform.getAcceptedIssuers();
                        java.security.cert.X509Certificate[] second = extra.getAcceptedIssuers();
                        java.security.cert.X509Certificate[] all = Arrays.copyOf(first, first.length + second.length);
                        System.arraycopy(second, 0, all, first.length, second.length);
                        return all;
                    }
                };
                SSLContext ssl = SSLContext.getInstance("TLS");
                ssl.init(null, new TrustManager[]{combined}, null);
                codecSslSocketFactory = ssl.getSocketFactory();
                return codecSslSocketFactory;
            } catch (GeneralSecurityException | IOException e) {
                throw new IOException("Cannot initialize secure codec download", e);
            }
        }
    }

    private static X509TrustManager onlyTrustManager(TrustManager[] managers) throws GeneralSecurityException {
        for (TrustManager manager : managers) if (manager instanceof X509TrustManager) {
            return (X509TrustManager) manager;
        }
        throw new GeneralSecurityException("No X.509 trust manager available");
    }

    private static void checkCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Codec download cancelled");
    }
}
