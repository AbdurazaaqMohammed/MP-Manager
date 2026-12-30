package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.apk.KeystoreInspector;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Adapter over SignWrapper and KeystoreInspector. See ApkSigningApi.
 *
 * <p>Each engine call keeps IOException and RuntimeException untouched.
 * Every other checked exception arrives wrapped in IOException with the
 * original message and cause.
 */
public final class ApkSigningApiImpl implements ApkSigningApi {

    @Override
    public boolean requiresPassword(File keyFile) {
        return SignWrapper.requiresPassword(keyFile);
    }

    @Override
    public boolean verifyKeyPassword(File keyFile, String password) {
        return SignWrapper.verifySigningKeyPassword(keyFile, password);
    }

    @Override
    @Nullable
    public String resolveVerifiedPassword(File keyFile, String password) {
        return SignWrapper.resolveVerifiedPassword(keyFile, password);
    }

    @Override
    public boolean isKeystore(File keyFile) {
        return KeystoreInspector.isKeystore(keyFile);
    }

    @Override
    public List<String> listKeyAliases(File keyFile, @Nullable String storePassword)
            throws IOException {
        try {
            List<String> names = new ArrayList<>();
            for (KeystoreInspector.KeyAlias alias
                    : KeystoreInspector.listKeyAliases(keyFile, storePassword)) {
                names.add(alias.alias);
            }
            return names;
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw wrapped(e);
        }
    }

    @Override
    public SigningKey createSigningKey(File keyFile, @Nullable String password,
                                       boolean v1Enabled, boolean v2Enabled,
                                       boolean v3Enabled, boolean v4Enabled,
                                       @Nullable String signedBy, boolean zipalign,
                                       @Nullable String keyAlias) {
        return new Session(new SignWrapper(keyFile, password, v1Enabled, v2Enabled,
                v3Enabled, v4Enabled, signedBy, zipalign, keyAlias));
    }

    @Override
    public void requireSigningKey(androidx.appcompat.app.AppCompatActivity activity, KeyAuthCallback callback) {
        SignWrapper.requireAuth(activity, sw -> callback.onAuthenticated(new Session(sw)));
    }

    @Override
    public void requireSigningKey(androidx.appcompat.app.AppCompatActivity activity, KeyAuthCallback callback,
                                  Runnable onAbandoned) {
        SignWrapper.requireAuth(activity, sw -> callback.onAuthenticated(new Session(sw)),
                onAbandoned);
    }

    /** One engine wrapper behind the interface session. */
    private static final class Session implements SigningKey {
        private final SignWrapper wrapper;

        Session(SignWrapper wrapper) {
            this.wrapper = wrapper;
        }

        @Override
        public void signApkPreAligned(File inputApk, File output) throws Exception {
            wrapper.signApkPreAligned(inputApk, output);
        }

        @Override
        public void signApkPreAligned(File inputApk, File output, ProgressManager pm,
                                      int startPct, int endPct) throws Exception {
            wrapper.signApkPreAligned(inputApk, output, pm, startPct, endPct);
        }

        @Override
        public void setControl(@Nullable TransferControl control) {
            wrapper.setControl(control);
        }

        @Override
        public void signApk(File inputApk, @Nullable ProgressManager pm) throws IOException {
            try {
                wrapper.signApk(inputApk, pm);
            } catch (IOException | RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw wrapped(e);
            }
        }

        @Override
        public void signApk(File inputApk, @Nullable ProgressManager pm,
                            int startPct, int endPct) throws IOException {
            try {
                wrapper.signApk(inputApk, pm, startPct, endPct);
            } catch (IOException | RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw wrapped(e);
            }
        }

        @Override
        public void signApk(File inputApk, File outputApk, @Nullable ProgressManager pm,
                            int startPct, int endPct) throws IOException {
            try {
                wrapper.signApk(inputApk, outputApk, pm, startPct, endPct);
            } catch (IOException | RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw wrapped(e);
            }
        }

        @Override
        public void signApk(File inputApk, File outputApk, @Nullable ProgressManager pm)
                throws IOException {
            try {
                wrapper.signApk(inputApk, outputApk, pm);
            } catch (IOException | RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw wrapped(e);
            }
        }
    }

    /** Builds the wrapping IOException and keeps the message and cause. */
    private static IOException wrapped(Exception e) {
        String message = e.getMessage() == null ? e.toString() : e.getMessage();
        return new IOException(message, e);
    }
}
