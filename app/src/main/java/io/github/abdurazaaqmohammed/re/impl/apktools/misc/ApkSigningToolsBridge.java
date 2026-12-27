package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSignOptions;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSigningTools;
import io.github.abdurazaaqmohammed.re.apk.ApkSignaturePreserver;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.File;
import java.util.Locale;

/** Bridge to APK signing, key password checks, and signature-block preservation. */
public final class ApkSigningToolsBridge implements ApkSigningTools {

    private final Context context;

    public ApkSigningToolsBridge() {
        this(null);
    }

    public ApkSigningToolsBridge(Context context) {
        this.context = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public ApkSignOptions defaultSignOptions() {
        ApkSignOptions.Builder b = ApkSignOptions.builder();
        if (context == null) return b.build();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String keyPath = prefs.getString("keyPath", null);
        if (keyPath == null || keyPath.trim().isEmpty()) {
            try {
                keyPath = FileUtils.getDebugKeystore(context).getPath();
            } catch (Exception ignored) {
            }
        }
        File keyFile = keyPath != null ? new File(keyPath) : null;
        boolean v1 = prefs.getBoolean("v1", true);
        boolean v2 = prefs.getBoolean("v2", true);
        boolean v3 = prefs.getBoolean("v3", true);
        boolean v4 = prefs.getBoolean("v4", false);
        boolean zipalign = prefs.getBoolean("zipalign", true);
        String signedBy = prefs.getString("signedBy", null);
        String keyAlias = prefs.getString("keyAlias", null);
        String password = "";
        if (keyPath != null && keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore")) {
            password = "android";
        }
        return b.keyFile(keyFile).password(password)
                .v1(v1).v2(v2).v3(v3).v4(v4).zipalign(zipalign)
                .signedBy(signedBy).keyAlias(keyAlias).build();
    }

    @Override
    public boolean defaultAutoSign() {
        if (context == null) return true;
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean("autosign", true);
    }

    @Override
    public boolean requiresPassword(File keyFile) {
        if (keyFile == null || !keyFile.isFile()) return false;
        try {
            return SignWrapper.requiresPassword(keyFile);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean verifyKeyPassword(File keyFile, String password) {
        if (keyFile == null || !keyFile.isFile() || password == null) return false;
        try {
            return SignWrapper.verifySigningKeyPassword(keyFile, password);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String resolveVerifiedPassword(File keyFile, String password) {
        if (keyFile == null || !keyFile.isFile()) return null;
        try {
            return SignWrapper.resolveVerifiedPassword(keyFile, password);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean isPk8OrPemPath(String path) {
        return path != null && SignWrapper.isPk8OrPemPath(path);
    }

    @Override
    public File signApk(File inputApk, File outputApk, ApkSignOptions options) throws Exception {
        if (inputApk == null || options == null || options.keyFile() == null) {
            throw new IllegalArgumentException("Input APK and signing key file are required");
        }
        SignWrapper signer = new SignWrapper(options.keyFile(), options.password(),
                options.v1(), options.v2(), options.v3(), options.v4(),
                options.signedBy(), options.zipalign(), options.keyAlias());
        File target = outputApk != null ? outputApk : inputApk;
        signer.signApk(inputApk, target);
        return target;
    }

    @Override
    public byte[] extractSigningBlock(File apk) {
        return apk != null ? ApkSignaturePreserver.extractSigningBlock(apk) : null;
    }

    @Override
    public boolean injectSigningBlock(File apk, byte[] block) {
        return apk != null && block != null && ApkSignaturePreserver.injectSigningBlock(apk, block);
    }
}
