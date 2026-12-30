package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Operation-level API over the APK signing engine.
 *
 * <p>Screen code obtains one instance from {@link ReGateway} and calls these
 * methods instead of the engine classes. The engine stays inside the re
 * domain. Signatures expose files, strings, booleans, and the progress types
 * that {@link ReGateway} already publishes.
 *
 * <p>The engine raises checked exceptions other than IOException. Each
 * signing call keeps IOException and RuntimeException untouched. The adapter
 * wraps every other checked exception in IOException. The wrapper preserves
 * the message and the cause.
 */
public interface ApkSigningApi {

    /**
     * Returns true when the key file needs a password.
     * Debug keystores and unencrypted PK8 or PEM files do not need one.
     */
    boolean requiresPassword(File keyFile);

    /** Returns true when the password opens the key file. */
    boolean verifyKeyPassword(File keyFile, String password);

    /**
     * Returns the variant of the password that opens the key file.
     * Returns null when no variant works. The engine retries with edge
     * whitespace stripped.
     */
    @Nullable
    String resolveVerifiedPassword(File keyFile, String password);

    /** Returns true when the file is a keystore with aliases, not PK8 or PEM. */
    boolean isKeystore(File keyFile);

    /**
     * Lists the alias names of the private-key entries in a keystore.
     * The entries arrive sorted by alias. PK8 and PEM files return an empty
     * list. The engine raises checked exceptions. This method keeps
     * IOException and RuntimeException and wraps the rest in IOException.
     */
    List<String> listKeyAliases(File keyFile, @Nullable String storePassword)
            throws IOException;

    /**
     * Creates a signing session from an explicit key file.
     * Use a null or blank keyAlias to let the engine pick the first entry.
     * Use a null password for unencrypted PK8 or PEM keys.
     */
    SigningKey createSigningKey(File keyFile, @Nullable String password,
                                boolean v1Enabled, boolean v2Enabled,
                                boolean v3Enabled, boolean v4Enabled,
                                @Nullable String signedBy, boolean zipalign,
                                @Nullable String keyAlias);

    /**
     * Starts the signing-key authentication flow.
     * The flow shows the stored-key dialog, the password prompt, or the
     * biometric prompt. The callback receives a ready session.
     */
    void requireSigningKey(androidx.appcompat.app.AppCompatActivity activity, KeyAuthCallback callback);

    /**
     * Starts the signing-key authentication flow with an abandon hook.
     * The engine runs the hook when the user cancels the flow.
     */
    void requireSigningKey(androidx.appcompat.app.AppCompatActivity activity, KeyAuthCallback callback,
                           Runnable onAbandoned);

    /** Receives the ready signing session after authentication succeeds. */
    interface KeyAuthCallback {

        /** Delivers the ready signing session. */
        void onAuthenticated(SigningKey key);
    }

    /**
     * One authenticated signing session bound to one key file.
     * Each method keeps IOException and RuntimeException untouched and wraps
     * every other checked exception in IOException.
     */
    interface SigningKey {

        /**
         * Lets a controllable progress dialog stop the signing work between
         * stages. Pass the control of the same ProgressManager that the
         * sign calls receive.
         */
        void setControl(@Nullable TransferControl control);

        /**
         * Signs the APK in place and reports progress from startPct to
         * endPct.
         */
        void signApk(File inputApk, @Nullable ProgressManager pm) throws IOException;

        void signApk(File inputApk, @Nullable ProgressManager pm,
                     int startPct, int endPct) throws IOException;

        /**
         * Signs inputApk into outputApk and reports progress from startPct
         * to endPct. Equal paths sign in place.
         */
        void signApk(File inputApk, File outputApk, @Nullable ProgressManager pm,
                     int startPct, int endPct) throws IOException;

        /** Signs inputApk into outputApk over the full progress range. */
        void signApk(File inputApk, File outputApk, @Nullable ProgressManager pm)
                throws IOException;

        /** Signs an aligned APK without a new alignment pass. */
        void signApkPreAligned(File inputApk, File output) throws Exception;

        /** Signs an aligned APK and reports progress from startPct to endPct. */
        void signApkPreAligned(File inputApk, File output, @Nullable ProgressManager pm,
                               int startPct, int endPct) throws Exception;
    }
}
