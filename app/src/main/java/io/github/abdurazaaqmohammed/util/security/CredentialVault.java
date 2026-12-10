package io.github.abdurazaaqmohammed.util.security;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Encrypted credential store for archive passwords, signing-key passphrases
 * and saved network passwords.
 *
 * <p>All entries are serialised to JSON, sealed with the supplied
 * {@link SecretCodec} (AES-256-GCM in production, with a non-exportable
 * Android Keystore key) and written to one app-private file. Nothing is
 * stored in plaintext, and a modified or truncated file fails to open rather
 * than silently losing entries.
 *
 * <p>Writes go to a sibling temp file, are flushed to the device, then
 * renamed over the live file, so a crash cannot leave a half-written vault.
 * Operations are synchronised; the vault is small, so each call re-reads and
 * re-seals the file instead of keeping secrets cached for the process
 * lifetime.
 */
public final class CredentialVault {

    private static final String MAGIC = "MPVAULT1\n";
    private static final long MAX_FILE_BYTES = 8L * 1024 * 1024;
    private static final Gson GSON = new Gson();

    private final File file;
    private final SecretCodec codec;

    public CredentialVault(File file, SecretCodec codec) {
        if (file == null) throw new NullPointerException("file");
        if (codec == null) throw new NullPointerException("codec");
        this.file = file;
        this.codec = codec;
    }

    /** True when the vault file exists on disk. */
    public synchronized boolean exists() {
        return file.isFile();
    }

    /** All entries, sorted by kind then label. */
    public synchronized List<Credential> list() throws IOException {
        List<Credential> entries = new ArrayList<>(load());
        entries.sort(Comparator
                .comparing((Credential c) -> c.kind == null ? "" : c.kind)
                .thenComparing(c -> c.displayName().toLowerCase(java.util.Locale.ROOT)));
        return entries;
    }

    /** Entries of one kind, sorted by label. */
    public synchronized List<Credential> list(String kind) throws IOException {
        List<Credential> out = new ArrayList<>();
        for (Credential entry : list()) {
            if (entry.kind != null && entry.kind.equals(kind)) out.add(entry);
        }
        return out;
    }

    /** The entry with this id, or {@code null}. */
    public synchronized Credential find(String id) throws IOException {
        if (id == null) return null;
        for (Credential entry : load()) {
            if (id.equals(entry.id)) return entry;
        }
        return null;
    }

    /**
     * Creates or updates an entry. A blank id assigns one; an existing id keeps
     * its {@code createdAt} and refreshes {@code updatedAt}.
     *
     * @return the stored entry, including its assigned id and timestamps
     */
    public synchronized Credential put(Credential credential) throws IOException {
        if (credential == null) throw new NullPointerException("credential");
        String kind = trim(credential.kind);
        if (kind.isEmpty()) throw new IllegalArgumentException("kind required");
        String label = trim(credential.label);
        if (label.isEmpty()) label = trim(credential.username);
        if (label.isEmpty()) throw new IllegalArgumentException("label required");
        if (credential.secret == null) throw new IllegalArgumentException("secret required");

        long now = System.currentTimeMillis();
        List<Credential> entries = load();
        Credential stored;
        if (credential.id == null || credential.id.isEmpty()) {
            stored = new Credential(kind, label, trim(credential.username),
                    credential.secret, trim(credential.note));
            stored.id = UUID.randomUUID().toString();
            stored.createdAt = now;
            stored.updatedAt = now;
            entries.add(stored);
        } else {
            int index = indexOf(entries, credential.id);
            Credential previous = index >= 0 ? entries.get(index) : null;
            stored = new Credential(kind, label, trim(credential.username),
                    credential.secret, trim(credential.note));
            stored.id = credential.id;
            stored.createdAt = previous != null ? previous.createdAt : now;
            stored.updatedAt = now;
            if (index >= 0) entries.set(index, stored);
            else entries.add(stored);
        }
        save(entries);
        return stored;
    }

    /** Convenience wrapper around {@link #put(Credential)}. */
    public synchronized Credential put(String kind, String label, String username,
                                       String secret, String note) throws IOException {
        return put(new Credential(kind, label, username, secret, note));
    }

    /** Removes the entry with this id; returns whether anything was removed. */
    public synchronized boolean remove(String id) throws IOException {
        if (id == null) return false;
        List<Credential> entries = load();
        int index = indexOf(entries, id);
        if (index < 0) return false;
        entries.remove(index);
        save(entries);
        return true;
    }

    private static int indexOf(List<Credential> entries, String id) {
        for (int i = 0; i < entries.size(); i++) {
            if (id.equals(entries.get(i).id)) return i;
        }
        return -1;
    }

    private List<Credential> load() throws IOException {
        if (!file.isFile()) return new ArrayList<>();
        if (file.length() > MAX_FILE_BYTES) {
            throw new IOException("Credential vault is too large to open");
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(
                (int) Math.min(file.length(), MAX_FILE_BYTES));
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
                if (buffer.size() > MAX_FILE_BYTES) {
                    throw new IOException("Credential vault is too large to open");
                }
            }
        }
        String text = buffer.toString(StandardCharsets.UTF_8.name());
        if (!text.startsWith(MAGIC)) {
            throw new IOException("Not an MP credential vault file");
        }
        String sealed = text.substring(MAGIC.length()).trim();
        if (sealed.isEmpty()) throw new IOException("Credential vault is empty");
        String json;
        try {
            json = new String(codec.open(sealed), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IOException("Credential vault could not be decrypted", e);
        }
        try {
            List<Credential> entries = GSON.fromJson(json,
                    new TypeToken<List<Credential>>() {
                    }.getType());
            if (entries == null) throw new IOException("Credential vault is malformed");
            // Drop null records a damaged older file could contain.
            entries.removeIf(java.util.Objects::isNull);
            return entries;
        } catch (JsonParseException e) {
            throw new IOException("Credential vault is malformed", e);
        }
    }

    private void save(List<Credential> entries) throws IOException {
        String json = GSON.toJson(entries);
        String sealed;
        try {
            sealed = codec.seal(json.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IOException("Credential vault could not be encrypted", e);
        }
        byte[] bytes = (MAGIC + sealed).getBytes(StandardCharsets.UTF_8);

        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create credential vault directory");
        }
        File temp = new File(file.getAbsolutePath() + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(bytes);
                out.flush();
                out.getFD().sync();
            }
            if (!temp.renameTo(file)) {
                // Some filesystems refuse to rename over an existing file.
                if (file.exists() && !file.delete()) {
                    throw new IOException("Cannot replace the credential vault");
                }
                if (!temp.renameTo(file)) {
                    throw new IOException("Cannot save the credential vault");
                }
            }
        } finally {
            if (temp.exists() && !temp.delete()) {
                // Leftover temp is harmless; the next save overwrites it.
                temp.deleteOnExit();
            }
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
