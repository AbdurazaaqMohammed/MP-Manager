package io.github.abdurazaaqmohammed.util.security;

import android.content.Context;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Saved signing-key profiles on top of the shared encrypted vault.
 *
 * <p>Entries use {@link Credential#KIND_SIGNING}; the layout is:
 *
 * <ul>
 *   <li>{@code label} — profile name shown in the UI;</li>
 *   <li>{@code target} — absolute path of the key file (JKS/BKS/PKCS12 or
 *       PK8/PEM);</li>
 *   <li>{@code username} — keystore alias, empty for PK8/PEM;</li>
 *   <li>{@code secret} — keystore/key passphrase, empty when the key needs
 *       none;</li>
 *   <li>{@code note} — free text (unused today).</li>
 * </ul>
 *
 * <p>A profile is identified by key path plus alias, so saving the same key
 * again updates the stored passphrase and label instead of adding a duplicate.
 * Identity comparison trims and lower-cases both parts
 * ({@link #normalize(String)}), so paths that differ only by letter case are
 * the same profile even on a case-sensitive filesystem. Newest profiles come
 * first and the list is capped at {@link #MAX_SAVED}, silently evicting the
 * least recently updated signing entries beyond the cap.
 *
 * <p>The vault performs encryption, atomic writes and validation; this class
 * never touches the file format. All methods may throw {@link IOException}
 * when the vault cannot be read or written.
 */
public final class SigningKeyStore {

    /** Upper bound on saved signing profiles; least recently updated is dropped. */
    public static final int MAX_SAVED = 32;

    private final CredentialVault vault;

    public SigningKeyStore(CredentialVault vault) {
        if (vault == null) throw new NullPointerException("vault");
        this.vault = vault;
    }

    /** Opens the production vault (Keystore-backed AES-GCM). */
    public static SigningKeyStore open(Context context)
            throws GeneralSecurityException, IOException {
        return new SigningKeyStore(AndroidCredentialVault.open(context));
    }

    /** Saved profiles, newest first. Secrets are plaintext; never log them. */
    public List<Credential> saved() throws IOException {
        List<Credential> entries = new ArrayList<>(vault.list(Credential.KIND_SIGNING));
        entries.sort(Comparator
                .comparingLong((Credential c) -> c.updatedAt).reversed()
                .thenComparing(c -> keyPathOf(c).toLowerCase(Locale.ROOT))
                .thenComparing(c -> aliasOf(c).toLowerCase(Locale.ROOT)));
        return entries;
    }

    /** The profile that matches this key file and alias, or {@code null}. */
    public Credential find(String keyPath, String alias) throws IOException {
        String path = normalize(keyPath);
        String wantedAlias = normalize(alias);
        if (path.isEmpty()) return null;
        for (Credential entry : saved()) {
            if (normalize(keyPathOf(entry)).equals(path)
                    && normalize(aliasOf(entry)).equals(wantedAlias)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Creates or updates the profile for this key path and alias.
     *
     * @param label      profile name; blank falls back to the file name
     * @param keyPath    absolute key file path; required
     * @param alias      keystore alias; blank for PK8/PEM
     * @param passphrase key/store passphrase; may be blank
     * @return the stored profile, including id and timestamps
     */
    public Credential save(String label, String keyPath, String alias, String passphrase)
            throws IOException {
        String path = keyPath == null ? "" : keyPath.trim();
        if (path.isEmpty()) throw new IllegalArgumentException("key path required");
        String keyAlias = alias == null ? "" : alias.trim();
        String name = label == null ? "" : label.trim();
        if (name.isEmpty()) {
            int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
            name = slash >= 0 ? path.substring(slash + 1) : path;
            if (!keyAlias.isEmpty()) name = name + " (" + keyAlias + ")";
        }

        Credential existing = find(path, keyAlias);
        Credential entry = new Credential(Credential.KIND_SIGNING, name, keyAlias,
                passphrase == null ? "" : passphrase, "");
        entry.target = path;
        entry.id = existing == null ? "" : existing.id;
        Credential stored = vault.put(entry);
        enforceCap();
        return stored;
    }

    /** Removes a profile by id; returns whether anything was removed. */
    public boolean delete(String id) throws IOException {
        return vault.remove(id);
    }

    /**
     * Clears every stored passphrase while keeping profiles (labels, key
     * paths, aliases) intact. Used by the signing dialog's Reset so resetting
     * the active signing config also drops vault-held secrets (§8.71).
     *
     * @return how many profiles had a passphrase cleared
     */
    public int purgePassphrases() throws IOException {
        int purged = 0;
        for (Credential entry : saved()) {
            if (passphraseOf(entry).isEmpty()) continue;
            Credential cleared = new Credential(Credential.KIND_SIGNING, entry.label,
                    aliasOf(entry), "", entry.note);
            cleared.target = keyPathOf(entry);
            cleared.id = entry.id;
            vault.put(cleared);
            purged++;
        }
        return purged;
    }

    /** Key file path of a profile; never {@code null}. */
    public static String keyPathOf(Credential entry) {
        return entry == null || entry.target == null ? "" : entry.target;
    }

    /** Keystore alias of a profile; never {@code null}. */
    public static String aliasOf(Credential entry) {
        return entry == null || entry.username == null ? "" : entry.username;
    }

    /** Passphrase of a profile; never {@code null}. */
    public static String passphraseOf(Credential entry) {
        return entry == null || entry.secret == null ? "" : entry.secret;
    }

    private void enforceCap() throws IOException {
        List<Credential> entries = saved();
        for (int i = MAX_SAVED; i < entries.size(); i++) {
            vault.remove(entries.get(i).id);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
