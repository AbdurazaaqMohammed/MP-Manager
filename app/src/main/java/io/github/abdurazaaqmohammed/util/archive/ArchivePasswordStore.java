package io.github.abdurazaaqmohammed.util.archive;

import android.content.Context;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.abdurazaaqmohammed.util.security.AndroidCredentialVault;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.CredentialVault;

/**
 * Saved archive passwords on top of the shared encrypted vault.
 *
 * <p>Entries use {@link Credential#KIND_ARCHIVE}; the label is the archive
 * name (or any name the user chooses) and the secret is the password. The
 * store owns archive-specific rules only:
 *
 * <ul>
 *   <li>one entry per label, case-insensitive — remembering the same archive
 *       again updates the password instead of adding a duplicate;</li>
 *   <li>newest entries first, so autofill tries recently used passwords before
 *       older ones;</li>
 *   <li>the saved list is capped, evicting the least recently updated entry.</li>
 * </ul>
 *
 * <p>The vault performs encryption, atomic writes and validation; this class
 * never touches the file format. All methods may throw {@link IOException}
 * when the vault cannot be read or written.
 */
public final class ArchivePasswordStore {

    /** Upper bound on saved archive passwords; least recently updated is dropped. */
    public static final int MAX_SAVED = 64;

    private final CredentialVault vault;

    public ArchivePasswordStore(CredentialVault vault) {
        if (vault == null) throw new NullPointerException("vault");
        this.vault = vault;
    }

    /** Opens the production vault (Keystore-backed AES-GCM). */
    public static ArchivePasswordStore open(Context context)
            throws GeneralSecurityException, IOException {
        return new ArchivePasswordStore(AndroidCredentialVault.open(context));
    }

    /**
     * Saved archive passwords, newest first.
     *
     * <p>The returned secrets are plaintext: callers must not log or persist
     * them. The list is a snapshot; later vault writes do not change it.
     */
    public List<Credential> saved() throws IOException {
        List<Credential> entries = new ArrayList<>(vault.list(Credential.KIND_ARCHIVE));
        entries.sort(Comparator
                .comparingLong((Credential c) -> c.updatedAt).reversed()
                .thenComparing(c -> c.label == null ? "" : c.label.toLowerCase(java.util.Locale.ROOT)));
        return entries;
    }

    /** Saved passwords only, newest first, skipping blank secrets. */
    public List<String> candidates() throws IOException {
        List<String> passwords = new ArrayList<>();
        for (Credential entry : saved()) {
            if (entry.secret != null && !entry.secret.isEmpty()) passwords.add(entry.secret);
        }
        return Collections.unmodifiableList(passwords);
    }

    /**
     * Saved passwords for autofill against the archive named {@code label}:
     * the matching label's password first (case-insensitive), then the rest
     * newest first. Secrets are de-duplicated across labels so the same
     * password saved for several archives does not burn multiple attempts.
     * A null/blank label yields the plain newest-first order (de-duplicated).
     */
    public List<String> candidatesFor(String label) throws IOException {
        List<Credential> entries = saved();
        List<String> passwords = new ArrayList<>();
        if (label != null && !label.trim().isEmpty()) {
            String wanted = label.trim();
            for (Credential entry : entries) {
                addCandidate(passwords, entry, wanted);
            }
        }
        for (Credential entry : entries) {
            addCandidate(passwords, entry, null);
        }
        return Collections.unmodifiableList(passwords);
    }

    private static void addCandidate(List<String> passwords, Credential entry, String wantedLabel) {
        if (entry.secret == null || entry.secret.isEmpty()) return;
        if (wantedLabel != null && !wantedLabel.equalsIgnoreCase(entry.label)) return;
        if (!passwords.contains(entry.secret)) passwords.add(entry.secret);
    }

    /**
     * Stores {@code password} under {@code label}, replacing an existing entry
     * with the same label (case-insensitive).
     *
     * @throws IllegalArgumentException when the label or password is blank
     */
    public Credential remember(String label, String password, String note) throws IOException {
        String name = label == null ? "" : label.trim();
        if (name.isEmpty()) throw new IllegalArgumentException("A name is required");
        if (password == null || password.isEmpty())
            throw new IllegalArgumentException("A password is required");

        Credential existing = findByLabel(name);
        Credential entry;
        if (existing != null) {
            existing.secret = password;
            existing.note = note == null ? "" : note.trim();
            entry = vault.put(existing);
        } else {
            entry = vault.put(Credential.KIND_ARCHIVE, name, "", password,
                    note == null ? "" : note.trim());
        }
        trimToMax();
        return entry;
    }

    /** Removes one entry; returns whether it existed. */
    public boolean forget(String id) throws IOException {
        return vault.remove(id);
    }

    /** Looks up a saved entry by its exact label, case-insensitive. */
    public Credential findByLabel(String label) throws IOException {
        if (label == null) return null;
        String wanted = label.trim();
        if (wanted.isEmpty()) return null;
        for (Credential entry : vault.list(Credential.KIND_ARCHIVE)) {
            if (wanted.equalsIgnoreCase(entry.label)) return entry;
        }
        return null;
    }

    private void trimToMax() throws IOException {
        List<Credential> entries = saved();
        if (entries.size() <= MAX_SAVED) return;
        for (int i = MAX_SAVED; i < entries.size(); i++) {
            vault.remove(entries.get(i).id);
        }
    }
}
