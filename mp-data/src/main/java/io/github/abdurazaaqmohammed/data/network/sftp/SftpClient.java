package io.github.abdurazaaqmohammed.data.network.sftp;

import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteEntry;
import io.github.abdurazaaqmohammed.domain.network.common.RemotePath;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteSpace;
import io.github.abdurazaaqmohammed.domain.network.common.SftpHostKeys;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.Identity;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
import com.jcraft.jsch.SftpException;
import com.jcraft.jsch.SftpStatVFS;
import com.jcraft.jsch.UserInfo;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * SFTP over SSH with password or private-key authentication.
 *
 * <p>Paths stay relative to the login home directory: JSch only ever sees absolute
 * paths built from {@link ChannelSftp#getHome()}, so the working directory is never
 * changed and the connection root itself is never renamed or deleted.
 *
 * <p>Host keys are pinned trust-on-first-use: the first connection records the server
 * key fingerprint, later connections must present exactly the same key.
 */
public final class SftpClient implements RemoteClient {
    private static final int CONNECT_TIMEOUT_MS = 20000;
    private static final int SOCKET_TIMEOUT_MS = 60000;
    private static final int COPY_BUFFER = 65536;
    /** SFTP extension advertising atomic, no-overwrite hardlink creation. */
    public static final String HARDLINK_EXTENSION = "hardlink" + (char) 64 + "openssh.com";

    private final Session session;
    private final ChannelSftp channel;
    /** Absolute remote home without a trailing slash, or "/" for a chrooted account. */
    private final String home;
    private final PinRepository hostKeys;

    /**
     * Trust-on-first-use pinning. With no pinned value the first key seen is captured and
     * accepted; afterwards only that exact key is accepted, and a different key is reported
     * as {@link HostKeyRepository#CHANGED} so JSch fails the connection instead of trusting it.
     */
    static final class PinRepository implements HostKeyRepository {
        private final String pinned;
        private final boolean pinnedIsMd5;
        private String seenFingerprint;
        private boolean firstUse;

        PinRepository(String pinnedFingerprint) {
            pinned = pinnedFingerprint == null ? "" : pinnedFingerprint;
            firstUse = pinned.isEmpty();
            // A pre-existing profile may carry the legacy MD5 form; honour it instead of
            // silently rejecting a legitimate server or re-pinning it.
            pinnedIsMd5 = pinned.startsWith("MD5:");
        }

        /** Fingerprint learned by this connection, or the pinned one it was created with. */
        String fingerprint() {
            return seenFingerprint != null ? seenFingerprint : pinned;
        }

        /** True when this connection accepted a previously unseen key. */
        boolean learnedNewKey() {
            return firstUse && seenFingerprint != null;
        }

        @Override public int check(String host, byte[] key) {
            if (firstUse && seenFingerprint == null) {
                seenFingerprint = SftpClient.fingerprint(key);
                return OK;
            }
            String expected = pinned.isEmpty() ? seenFingerprint : pinned;
            if (expected == null) return HostKeyRepository.CHANGED;
            if (expected.equals(SftpClient.fingerprint(key))) return OK;
            // A pin stored in the legacy OpenSSH MD5 form still identifies one exact key;
            // honour it rather than locking the user out of their own server.
            if (pinnedIsMd5 && expected.equals(SftpClient.fingerprintMd5(key))) return OK;
            return HostKeyRepository.CHANGED;
        }

        @Override public void add(HostKey hostkey, UserInfo userinfo) {}

        @Override public void remove(String host, String type) {}

        @Override public void remove(String host, String type, byte[] key) {}

        @Override public String getKnownHostsRepositoryID() { return null; }

        @Override public HostKey[] getHostKey() { return new HostKey[0]; }

        @Override public HostKey[] getHostKey(String host, String type) { return new HostKey[0]; }
    }

    /** OpenSSH-style {@code SHA256:base64} fingerprint of a wire-format host key blob. */
    static String fingerprint(byte[] key) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(key);
            return "SHA256:" + java.util.Base64.getEncoder().withoutPadding().encodeToString(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    /** Legacy OpenSSH {@code MD5:aa:bb:...} fingerprint, for profiles pinned before SHA-256. */
    static String fingerprintMd5(byte[] key) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("MD5").digest(key);
            StringBuilder out = new StringBuilder("MD5:");
            for (byte b : digest) {
                if (out.length() > 4) out.append(':');
                out.append(Character.forDigit((b >> 4) & 0xf, 16))
                        .append(Character.forDigit(b & 0xf, 16));
            }
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 is unavailable", e);
        }
    }

    /** Pinned fingerprint this connection was opened with, empty on first use. */
    @Override public String hostKeyFingerprint() {
        return hostKeys.fingerprint();
    }

    /** True when this connection pinned a key for the first time. */
    @Override public boolean learnedHostKey() {
        return hostKeys.learnedNewKey();
    }

    public SftpClient(String host, int port, String username, String password) throws IOException {
        this(host, port, username, password, "");
    }

    public SftpClient(String host, int port, String username, String password,
                      String pinnedFingerprint) throws IOException {
        this(host, port, username, pinnedFingerprint, passwordBytes(password), null, null, null);
    }

    /**
     * Opens an SFTP session authenticated only with the given PEM private-key contents.
     * No password is offered: the passphrase merely deciphers the key locally before the
     * public-key handshake, and {@code keyName} is only a local display label.
     */
    public SftpClient(String host, int port, String username, byte[] privateKey, byte[] passphrase,
                      String keyName, String pinnedFingerprint) throws IOException {
        this(host, port, username, pinnedFingerprint, null, privateKey, passphrase, keyName);
    }

    private static byte[] passwordBytes(String password) {
        return password == null ? null : password.getBytes(StandardCharsets.UTF_8);
    }

    /** Single decision point for both authentication modes; null privateKey means password auth. */
    private SftpClient(String host, int port, String username, String pinnedFingerprint,
                       byte[] password, byte[] privateKey, byte[] passphrase, String keyName)
            throws IOException {
        if (host == null || host.isEmpty() || host.indexOf('/') >= 0 || host.indexOf('\\') >= 0
                || host.indexOf('@') >= 0 || port < 1 || port > 65535)
            throw new IllegalArgumentException("Invalid SFTP host or port");
        if (username == null || username.trim().isEmpty() || username.indexOf(':') >= 0
                || username.indexOf('@') >= 0)
            throw new IllegalArgumentException("An SFTP username is required");
        boolean keyAuth = privateKey != null;
        if (keyAuth) {
            if (privateKey.length == 0)
                throw new IllegalArgumentException("An SFTP private key is required");
        } else if (password == null || password.length == 0) {
            throw new IllegalArgumentException("An SFTP password is required");
        }
        // Fail on a malformed pin before any network activity rather than re-pinning silently.
        PinRepository pins = new PinRepository(SftpHostKeys.fingerprintOf(pinnedFingerprint));

        JSch jsch = new JSch();
        if (keyAuth) {
            String identityName = keyName == null || keyName.trim().isEmpty()
                    ? username + "@" + host : keyName;
            try {
                // Pass the public key as null so JSch derives it from the private key.
                jsch.addIdentity(identityName, privateKey, null, passphrase);
            } catch (JSchException e) {
                // Never surface the raw JSch message: a parser may echo key material for
                // some formats. Report only the two distinct, secret-free failure classes.
                throw privateKeyError(e);
            } finally {
                // JSch copies and clears the passphrase it uses; clear our copy too.
                if (passphrase != null) Arrays.fill(passphrase, (byte) 0);
            }
            // Without the right passphrase an encrypted key is added but cannot sign. Fail
            // here with a clear message instead of a generic authentication rejection.
            for (Identity identity : jsch.getIdentityRepository().getIdentities()) {
                if (identity.isEncrypted())
                    throw new IOException("SFTP private key is encrypted; its passphrase is required");
            }
        }

        Session opened = null;
        ChannelSftp openedChannel = null;
        String openedHome = "/";
        try {
            opened = jsch.getSession(username, host, port);
            // Reject any key that disagrees with the pin; ask/yes would prompt or refuse later.
            opened.setConfig("StrictHostKeyChecking", "ask");
            opened.setHostKeyRepository(pins);
            if (keyAuth) {
                // Key-only: never fall back to password or keyboard-interactive.
                opened.setConfig("PreferredAuthentications", "publickey");
            } else {
                opened.setConfig("PreferredAuthentications", "password,keyboard-interactive");
                // The byte[] overload avoids a long-lived immutable copy of the password.
                opened.setPassword(password);
            }
            opened.setTimeout(SOCKET_TIMEOUT_MS);
            opened.connect(CONNECT_TIMEOUT_MS);
            ChannelSftp sftp = (ChannelSftp) opened.openChannel("sftp");
            // Track the channel before the handshake: connect() can fail, and a half-open
            // channel must be disconnected rather than left attached to the session.
            openedChannel = sftp;
            sftp.connect(CONNECT_TIMEOUT_MS);
            String reported = sftp.getHome();
            if (reported != null && reported.length() > 1 && reported.endsWith("/"))
                reported = reported.substring(0, reported.length() - 1);
            if (reported == null || reported.isEmpty()) reported = "/";
            if (!reported.startsWith("/")) throw new IOException("SFTP home directory is not absolute");
            openedHome = reported;
        } catch (Exception e) {
            closeQuietly(openedChannel, opened);
            throw error("connect", e);
        }
        session = opened;
        channel = openedChannel;
        home = openedHome;
        hostKeys = pins;
    }

    /** Maps a key-parsing JSchException to a stable, secret-free message. */
    private static IOException privateKeyError(JSchException e) {
        String detail = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        if (detail.contains("passphrase"))
            return new IOException("SFTP private key passphrase is incorrect");
        return new IOException("SFTP private key could not be read (invalid format, type or cipher)");
    }

    private static void closeQuietly(ChannelSftp c, Session s) {
        if (c != null) try { c.disconnect(); } catch (Exception ignored) {}
        if (s != null) try { s.disconnect(); } catch (Exception ignored) {}
    }

    /** Absolute remote path for a normalized relative path. */
    String absolute(String path) {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) return home;
        return home.equals("/") ? "/" + normalized : home + "/" + normalized;
    }

    /**
     * Escapes {@code \}, {@code *} and {@code ?} so JSch treats the path as one literal name.
     *
     * <p>Most {@link ChannelSftp} methods run their argument through an internal
     * {@code glob_remote}/{@code isUnique} pass that unquotes backslash escapes and expands
     * {@code *}/{@code ?} against the parent directory. Passing a raw name therefore breaks
     * for files legitimately containing those characters, so every path handed to those
     * methods goes through here. {@code mkdir} is the exception: it sends the string
     * verbatim and must not be escaped.
     */
    static String escapeGlob(String absolutePath) {
        if (absolutePath.indexOf('*') < 0 && absolutePath.indexOf('?') < 0
                && absolutePath.indexOf('\\') < 0) return absolutePath;
        StringBuilder escaped = new StringBuilder(absolutePath.length() + 8);
        for (int i = 0; i < absolutePath.length(); i++) {
            char c = absolutePath.charAt(i);
            if (c == '\\' || c == '*' || c == '?') escaped.append('\\');
            escaped.append(c);
        }
        return escaped.toString();
    }

    /** Escaped absolute path for calls that glob, unquote or reject non-unique names. */
    private String literal(String path) {
        return escapeGlob(absolute(path));
    }

    static boolean isMissing(int id) {
        return id == ChannelSftp.SSH_FX_NO_SUCH_FILE;
    }

    static IOException error(String action, Exception e) {
        // A cancellation (InterruptedIOException) must reach the caller unwrapped so
        // transfers keep reporting cancellation rather than a protocol failure.
        if (e instanceof InterruptedIOException && !(e instanceof java.net.SocketTimeoutException))
            return (InterruptedIOException) e;
        // JSch's put/get wrap any stream exception in SftpException; unwrap our own cancellation
        // so an interrupted transfer is still reported as cancelled, not as a protocol failure.
        for (Throwable cause = e == null ? null : e.getCause(); cause != null;
             cause = cause.getCause()) {
            // A socket read timeout is also an InterruptedIOException but is a real failure.
            if (cause instanceof InterruptedIOException
                    && !(cause instanceof java.net.SocketTimeoutException))
                return (InterruptedIOException) cause;
        }
        String detail = e == null ? null : e.getMessage();
        if (e instanceof com.jcraft.jsch.JSchException && detail != null
                && (detail.startsWith("HostKey has been changed") || detail.startsWith("reject HostKey")))
            return new IOException("SFTP server host key does not match the pinned key for this "
                    + "connection. If the server was rebuilt or its key rotated, clear the saved "
                    + "host key before reconnecting.", e);
        if (e instanceof SftpException) {
            int id = ((SftpException) e).id;
            if (id == ChannelSftp.SSH_FX_PERMISSION_DENIED)
                return new IOException("SFTP " + action + " denied (check permissions)", e);
            if (id == ChannelSftp.SSH_FX_NO_SUCH_FILE)
                return new IOException("SFTP " + action + " failed: no such file or directory", e);
            if (id == ChannelSftp.SSH_FX_OP_UNSUPPORTED)
                return new IOException("SFTP " + action + " unsupported by the server", e);
            if (id == ChannelSftp.SSH_FX_NO_CONNECTION || id == ChannelSftp.SSH_FX_CONNECTION_LOST)
                return new IOException("SFTP connection lost during " + action, e);
            return new IOException("SFTP " + action + " failed"
                    + (detail == null || detail.isEmpty() ? "" : ": " + detail), e);
        }
        return new IOException("SFTP " + action + " failed"
                + (detail == null || detail.isEmpty() ? "" : ": " + detail), e);
    }

    @Override public synchronized List<RemoteEntry> list(String directory) throws IOException {
        String normalized = RemotePath.normalize(directory);
        try {
            List<RemoteEntry> result = new ArrayList<>();
            for (Object raw : channel.ls(literal(normalized))) {
                ChannelSftp.LsEntry entry = (ChannelSftp.LsEntry) raw;
                String name = entry.getFilename();
                if (name.equals(".") || name.equals("..")) continue;
                SftpATTRS attrs = entry.getAttrs();
                // Symlinks are skipped: following them can escape the home directory.
                if (attrs == null || attrs.isLink()) continue;
                try {
                    result.add(new RemoteEntry(RemotePath.child(normalized, name), attrs.isDir(),
                            attrs.getSize(), attrs.getMTime() * 1000L));
                } catch (IllegalArgumentException invalidName) {
                    // A server-side name this app cannot represent is not fatal for the listing.
                }
            }
            return result;
        } catch (Exception e) { throw error("list", e); }
    }

    @Override public synchronized RemoteEntry stat(String path) throws IOException {
        String normalized = RemotePath.normalize(path);
        try {
            // lstat: a symlink is reported as a symlink, never followed.
            SftpATTRS attrs = channel.lstat(literal(normalized));
            if (attrs == null) return null;
            if (attrs.isLink()) throw new IOException("SFTP symbolic links are not supported");
            return new RemoteEntry(normalized, attrs.isDir(), attrs.getSize(), attrs.getMTime() * 1000L);
        } catch (SftpException e) {
            if (isMissing(e.id)) return null;
            throw error("stat", e);
        } catch (Exception e) { throw error("stat", e); }
    }

    @Override public synchronized void download(String path, OutputStream destination) throws IOException {
        String target = literal(RemotePath.normalize(path));
        try {
            // Only regular files: a symlink or special file must not be streamed out.
            SftpATTRS attrs = channel.lstat(target);
            if (attrs == null || !attrs.isReg()) throw new IOException("SFTP download source is not a regular file");
            try (InputStream input = channel.get(target)) {
                byte[] buffer = new byte[COPY_BUFFER];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Transfer cancelled");
                    destination.write(buffer, 0, n);
                }
            }
        } catch (IOException e) { throw e; }
        catch (Exception e) { throw error("download", e); }
    }

    @Override public synchronized void upload(String path, InputStream source, long size) throws IOException {
        RemotePath.requireNonRoot(path);
        String normalized = RemotePath.normalize(path);
        String target = literal(normalized);
        // Refuse an existing destination (including a symlink) before any byte is sent: a
        // pre-existing file must never be truncated or replaced by this call.
        SftpATTRS existing = lstatOrNull(target);
        if (existing != null) throw new IOException(existing.isLink()
                ? "SFTP destination is a symbolic link" : "SFTP destination already exists");

        // JSch has no exclusive-create open (put always uses WRITE|CREAT|TRUNC and there is no
        // public SSH_FXF_EXCL), so data is streamed to a private staging name and published
        // afterwards. Data is published with a hardlink where supported, otherwise a rename.
        // A failed or cancelled transfer therefore never touches the destination, and cleanup
        // only ever removes this call's own staging file.
        String stagingName = ".mp-upload-" + java.util.UUID.randomUUID().toString().replace("-", "");
        String stagingDir = parentDirectory(absolute(normalized));
        // Built from the unescaped path, then escaped once: escaping an already-escaped prefix
        // would send doubled backslashes and the rename would not find the staging file.
        String staging = escapeGlob(stagingDir.endsWith("/") ? stagingDir + stagingName
                : stagingDir + "/" + stagingName);
        boolean published = false;
        try {
            channel.put(new CancelAwareInputStream(source), staging);
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedIOException("Transfer cancelled");
            // Prefer the hardlink extension: creating the link fails if the destination exists,
            // so the publish step cannot replace a file that appeared during the transfer.
            PublishMode mode = publishMode(channel.getExtension(HARDLINK_EXTENSION));
            if (mode == PublishMode.HARDLINK) {
                channel.hardlink(staging, target);
                published = true;
                // Drop the staging name; the destination keeps the same inode and data.
                try { channel.rm(staging); } catch (Exception ignored) {}
            } else {
                // Fallback, NOT atomic: JSch's rename becomes posix-rename (overwrite) when the
                // server advertises it, so a destination created between this re-check and the
                // single rename request would be replaced. Narrow, and only on servers without
                // the hardlink extension; JSch exposes no no-replace rename primitive.
                SftpATTRS appeared = lstatOrNull(target);
                if (appeared != null) throw new IOException(appeared.isLink()
                        ? "SFTP destination is a symbolic link" : "SFTP destination already exists");
                channel.rename(staging, target);
                published = true;
            }
        } catch (IOException e) {
            // Our own refusal (destination appeared) is already descriptive: pass it through.
            throw e;
        } catch (Exception e) {
            throw error("upload", e);
        } finally {
            // Only the staging name, unique to this call, is ever removed: on success the
            // destination is untouched and on failure no pre-existing file is at risk.
            if (!published) try { channel.rm(staging); } catch (Exception ignored) {}
        }
    }

    /** Directory part of an absolute path, without a trailing slash ("/" for a top-level file). */
    static String parentDirectory(String absolutePath) {
        int slash = absolutePath.lastIndexOf('/');
        return slash <= 0 ? "/" : absolutePath.substring(0, slash);
    }

    /**
     * Propagates thread interruption into JSch's blocking upload loop, which otherwise only
     * stops when the source returns EOF. Throwing {@link InterruptedIOException} here reaches
     * JSch as the cause of its wrapping {@code SftpException}, from where {@link #error} recovers
     * it so callers still see a cancellation rather than a protocol failure.
     */
    static final class CancelAwareInputStream extends java.io.FilterInputStream {
        CancelAwareInputStream(InputStream source) {
            super(source);
        }

        @Override public int read() throws IOException {
            checkCancelled();
            return super.read();
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            checkCancelled();
            int read = super.read(buffer, offset, length);
            // Interrupt while JSch is writing this chunk: report it before the next round-trip.
            checkCancelled();
            return read;
        }

        private static void checkCancelled() throws InterruptedIOException {
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedIOException("Transfer cancelled");
        }
    }

    /** lstat that maps "missing" to null and any other failure to a protocol error. */
    private SftpATTRS lstatOrNull(String target) throws IOException {
        try { return channel.lstat(target); }
        catch (SftpException e) {
            if (isMissing(e.id)) return null;
            throw error("stat", e);
        }
    }

    /**
     * How a staged upload should be published.
     *
     * @see #publishMode(String)
     */
    enum PublishMode {
        /** Server advertises the hardlink extension: link the staged inode, no overwrite race. */
        HARDLINK,
        /** No hardlink extension: fall back to a checked rename, which can still overwrite. */
        RENAME
    }

    /**
     * Chooses the publish strategy from the server's advertised extensions. The hardlink
     * extension fails when the destination exists, which is what makes it atomically safe;
     * only the exact {@code "1"} value advertises it.
     *
     * <p>Deliberately not a one-liner: it is the single decision point the tests exercise,
     * and the reason the fallback is unsafe is documented at the call site.
     */
    static PublishMode publishMode(String hardlinkExtension) {
        return "1".equals(hardlinkExtension) ? PublishMode.HARDLINK : PublishMode.RENAME;
    }

    @Override public synchronized void mkdir(String path) throws IOException {
        RemotePath.requireNonRoot(path);
        try {
            // mkdir sends the path verbatim: it neither globs nor unquotes, so it must NOT be
            // escaped here or the backslashes would become part of the folder name.
            channel.mkdir(absolute(RemotePath.normalize(path)));
        }
        catch (Exception e) { throw error("create folder", e); }
    }

    @Override public synchronized void rename(String path, String destination) throws IOException {
        RemotePath.requireNonRoot(path);
        RemotePath.requireNonRoot(destination);
        String from = literal(RemotePath.normalize(path));
        String to = literal(RemotePath.normalize(destination));
        // lstat, not stat: a dangling symlink at the destination must still count as occupied.
        // stat would report it missing and the rename would then replace the link itself.
        SftpATTRS existing = lstatOrNull(to);
        if (existing != null) throw new IOException("SFTP destination already exists");
        try {
            // Link sources are refused: renaming them could move the link outside the home.
            SftpATTRS attrs = channel.lstat(from);
            if (attrs == null) throw new IOException("SFTP rename source is missing");
            if (attrs.isLink()) throw new IOException("SFTP symbolic links are not supported");
            channel.rename(from, to);
        } catch (Exception e) { throw error("rename", e); }
    }

    @Override public synchronized void delete(String path, boolean directory) throws IOException {
        RemotePath.requireNonRoot(path);
        String target = literal(RemotePath.normalize(path));
        try {
            SftpATTRS attrs = channel.lstat(target);
            if (attrs == null) throw new IOException("SFTP delete source is missing");
            if (attrs.isLink() || (directory ? !attrs.isDir() : !attrs.isReg()))
                throw new IOException(directory ? "SFTP target is not a real folder"
                        : "SFTP target is not a regular file");
            if (!directory) { channel.rm(target); return; }
            // Enumerate ourselves so symlinks and special files are never followed or removed.
            for (Object raw : channel.ls(target)) {
                ChannelSftp.LsEntry entry = (ChannelSftp.LsEntry) raw;
                String name = entry.getFilename();
                if (name.equals(".") || name.equals("..")) continue;
                SftpATTRS childAttrs = entry.getAttrs();
                if (childAttrs == null || childAttrs.isLink()) continue;
                String child = RemotePath.child(RemotePath.normalize(path), name);
                delete(child, childAttrs.isDir());
            }
            channel.rmdir(target);
        } catch (Exception e) { throw error("delete", e); }
    }

    @Override public synchronized RemoteSpace space() throws IOException {
        try {
            SftpStatVFS vfs = channel.statVFS(escapeGlob(home));
            if (vfs == null) return null;
            long fragment = vfs.getFragmentSize();
            if (fragment <= 0) return null;
            long total = Math.multiplyExact(vfs.getBlocks(), fragment);
            long free = Math.multiplyExact(vfs.getAvailBlocks(), fragment);
            return RemoteSpace.fromTotalFree(total, free);
        } catch (SftpException e) {
            // The statvfs extension is optional; an unsupported server simply has no quota.
            if (e.id == ChannelSftp.SSH_FX_OP_UNSUPPORTED) return null;
            throw error("read free space", e);
        } catch (IllegalArgumentException | ArithmeticException invalid) { return null; }
        catch (Exception e) { throw error("read free space", e); }
    }

    @Override public void close() {
        closeQuietly(channel, session);
    }
}
