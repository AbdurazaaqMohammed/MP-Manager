package io.github.abdurazaaqmohammed.util.security;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Opens the production credential vault: app-private file, Android Keystore
 * AES-256-GCM key. The key alias is stable across updates.
 */
public final class AndroidCredentialVault {

    private static final String KEY_ALIAS = "mp_credential_vault_v1";
    private static final String FILE_NAME = "credentials.bin";

    private AndroidCredentialVault() {
    }

    public static CredentialVault open(Context context)
            throws GeneralSecurityException, IOException {
        if (context == null) throw new NullPointerException("context");
        Context app = context.getApplicationContext();
        File dir = new File(app.getFilesDir(), "vault");
        return new CredentialVault(new File(dir, FILE_NAME),
                KeystoreSecretCodec.create(KEY_ALIAS));
    }
}
