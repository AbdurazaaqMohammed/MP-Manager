package io.github.abdurazaaqmohammed.util.security;

import java.util.Objects;

/**
 * One stored credential. The secret field is whatever the feature needs:
 * an archive password, a signing-key passphrase, or a network password.
 *
 * <p>Instances are plain data for Gson; {@link CredentialVault} owns
 * persistence and never logs a credential. The secret is only decrypted in
 * memory and must not be written anywhere else by callers.
 */
public final class Credential {

    /** Archive password entry. */
    public static final String KIND_ARCHIVE = "archive";
    /** Signing-key passphrase entry. */
    public static final String KIND_SIGNING = "signing";
    /** Saved network password entry. */
    public static final String KIND_NETWORK = "network";

    public String id = "";
    public String kind = "";
    public String label = "";
    public String username = "";
    public String secret = "";
    public String note = "";
    /**
     * Where the credential applies, when the feature needs a location as well
     * as a name: the key file for a signing profile, the archive path for a
     * saved archive password. Empty when not applicable.
     */
    public String target = "";
    public long createdAt;
    public long updatedAt;

    public Credential() {
    }

    public Credential(String kind, String label, String username, String secret, String note) {
        this.kind = kind;
        this.label = label;
        this.username = username;
        this.secret = secret;
        this.note = note;
    }

    /** Stable display name: the label, or the username when the label is empty. */
    public String displayName() {
        if (label != null && !label.isEmpty()) return label;
        if (username != null && !username.isEmpty()) return username;
        return kind == null ? "" : kind;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Credential)) return false;
        Credential that = (Credential) other;
        return Objects.equals(id, that.id)
                && Objects.equals(kind, that.kind)
                && Objects.equals(label, that.label)
                && Objects.equals(username, that.username)
                && Objects.equals(secret, that.secret)
                && Objects.equals(note, that.note)
                && Objects.equals(target, that.target)
                && createdAt == that.createdAt
                && updatedAt == that.updatedAt;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, kind, label, username, secret, note, target, createdAt, updatedAt);
    }

    @Override
    public String toString() {
        // Never include the secret in logs or debugger output.
        return "Credential{" + kind + "/" + label + " id=" + id + "}";
    }
}
