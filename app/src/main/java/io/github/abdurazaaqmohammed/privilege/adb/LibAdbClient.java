package io.github.abdurazaaqmohammed.privilege.adb;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.security.KeystoreSecretCodec;
import io.github.abdurazaaqmohammed.util.security.SecretCodec;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbAuthenticationFailedException;
import io.github.muntashirakon.adb.AdbPairingRequiredException;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;

/** {@link AdbClient} over libadb-android. Only Android 11+ has Wireless debugging. */
@RequiresApi(Build.VERSION_CODES.R)
public final class LibAdbClient implements AdbClient {

    private static final long DISCOVERY_MILLIS = 8000;
    private static final String PORT = "port";

    private final Context context;
    private final ExecutorService io = AppExecutors.dedicatedWorker();
    private volatile Manager manager;

    public LibAdbClient(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public synchronized void pair(int port, String code) throws IOException {
        Manager m = manager();
        int target = port > 0 ? port : discover(AdbMdns.SERVICE_TYPE_TLS_PAIRING);
        try {
            m.pair("127.0.0.1", target, code);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Pairing failed", e);
        }
    }

    private int discover(String serviceType) throws ServiceNotFound {
        CountDownLatch found = new CountDownLatch(1);
        AtomicInteger port = new AtomicInteger();
        AdbMdns mdns = new AdbMdns(context, serviceType, (host, value) -> {
            if (value > 0) {
                port.set(value);
                found.countDown();
            }
        });
        mdns.start();
        try {
            if (!found.await(DISCOVERY_MILLIS, TimeUnit.MILLISECONDS)) throw new ServiceNotFound(null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceNotFound(e);
        } finally {
            mdns.stop();
        }
        return port.get();
    }

    @Override
    public synchronized void connect() throws IOException {
        Manager m = manager();
        // The port stays the same while Wireless debugging stays on, and discovery
        // sometimes finds nothing after an app restart, so try the last one first.
        int last = ports().getInt(PORT, 0);
        if (last > 0) {
            try {
                connectTo(m, last);
                return;
            } catch (PairingRequired e) {
                throw e;
            } catch (IOException stale) {
                disconnect();
            }
        }
        int port;
        try {
            port = discover(AdbMdns.SERVICE_TYPE_TLS_CONNECT);
        } catch (ServiceNotFound first) {
            // The first search can start the system discovery service too late.
            port = discover(AdbMdns.SERVICE_TYPE_TLS_CONNECT);
        }
        connectTo(m, port);
        ports().edit().putInt(PORT, port).apply();
    }

    private static void connectTo(Manager m, int port) throws IOException {
        try {
            if (!m.connect("127.0.0.1", port) && !m.isConnected()) {
                throw new IOException("Connection refused");
            }
        } catch (AdbPairingRequiredException | AdbAuthenticationFailedException e) {
            throw new PairingRequired(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    private SharedPreferences ports() {
        return context.getSharedPreferences("adb_port", Context.MODE_PRIVATE);
    }

    @Override
    public boolean isConnected() {
        Manager m = manager;
        return m != null && m.getAdbConnection() != null && m.getAdbConnection().isConnected();
    }

    @Override
    public AdbChannel open(String destination) throws IOException {
        Manager m = manager();
        Future<AdbStream> opening = io.submit(() -> m.openStream(destination));
        AdbStream stream;
        try {
            stream = opening.get(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        } catch (ExecutionException e) {
            throw new IOException("Cannot open ADB stream", e.getCause());
        } catch (TimeoutException e) {
            disconnect();
            throw new IOException("ADB stream timed out", e);
        }
        InputStream in = stream.openInputStream();
        OutputStream out = stream.openOutputStream();
        return new AdbChannel() {
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                return in.read(buffer, offset, length);
            }

            @Override
            public void write(byte[] data) throws IOException {
                out.write(data);
                out.flush();
            }

            @Override
            public void close() {
                io.execute(() -> {
                    try {
                        stream.close();
                    } catch (IOException ignored) {
                    }
                });
            }
        };
    }

    @Override
    public void disconnect() {
        Manager m = manager;
        if (m == null) return;
        try {
            m.disconnect();
        } catch (IOException ignored) {
        }
    }

    @Override
    public synchronized void forgetIdentity() {
        disconnect();
        manager = null;
        ports().edit().clear().apply();
        File dir = identityDir();
        new File(dir, "key").delete();
        new File(dir, "cert").delete();
    }

    private File identityDir() {
        // Never part of a backup: a restored key would be useless without its Keystore key.
        return new File(context.getNoBackupFilesDir(), "adb");
    }

    private synchronized Manager manager() throws IOException {
        if (manager != null) return manager;
        try {
            manager = new Manager(loadIdentity());
        } catch (GeneralSecurityException e) {
            throw new IOException("Cannot prepare the ADB key", e);
        }
        return manager;
    }

    private AdbIdentity loadIdentity() throws IOException, GeneralSecurityException {
        File dir = identityDir();
        File key = new File(dir, "key");
        File cert = new File(dir, "cert");
        SecretCodec codec = KeystoreSecretCodec.create("mp_adb_identity");
        if (key.isFile() && cert.isFile()) {
            try {
                return AdbIdentity.decode(codec.open(new String(read(key), StandardCharsets.US_ASCII)), read(cert));
            } catch (Exception unreadable) {
                // Fall through: replace the damaged identity; the user pairs again.
            }
        }
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        AdbIdentity identity = AdbIdentity.create("MP Manager");
        write(key, codec.seal(identity.key.getEncoded()).getBytes(StandardCharsets.US_ASCII));
        write(cert, identity.certificate.getEncoded());
        return identity;
    }

    private static byte[] read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            FileUtils.copyFile(in, out);
            return out.toByteArray();
        }
    }

    private static void write(File file, byte[] data) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
    }

    private static final class Manager extends AbsAdbConnectionManager {
        private final AdbIdentity identity;

        Manager(AdbIdentity identity) {
            this.identity = identity;
            setApi(Build.VERSION.SDK_INT);
            setTimeout(10, TimeUnit.SECONDS);
            setThrowOnUnauthorised(true);
        }

        @NonNull
        @Override
        protected PrivateKey getPrivateKey() {
            return identity.key;
        }

        @NonNull
        @Override
        protected Certificate getCertificate() {
            return identity.certificate;
        }

        @NonNull
        @Override
        protected String getDeviceName() {
            return "MP Manager";
        }
    }
}
