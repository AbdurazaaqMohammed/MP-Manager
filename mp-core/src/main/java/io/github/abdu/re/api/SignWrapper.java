package io.github.abdu.re.api;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import io.github.abdu.util.io.FileUtils;
import io.github.abdu.domain.io.ProgressMath;
import io.github.abdu.util.io.ProgressPort;
import io.github.abdu.util.io.TransferControl;

import android.content.SharedPreferences;
import android.text.TextUtils;

import io.github.abdu.domain.re.SignToolsTexts;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.android.apksig.ApkSigner;

import mt.signature.generate.BouncyCastleKeystoreGenerator;
import mt.signature.generate.Pk8KeyLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.function.Supplier;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

public class SignWrapper {

    public interface SignKeyCallback {
        void onAuthenticated(SignWrapper signWrapper);
    }

    static final String DEFAULT_SIGNED_BY = "Android Gradle 8.0.2";

    private final File key;
    private final char[] password;
    private final boolean v1;
    private final boolean v2;
    private final boolean v3;
    private final boolean v4;
    private final boolean zipalign;
    private final String signedBy;
    /** Keystore alias to sign with; {@code null}/blank keeps the first key entry. */
    private final String keyAlias;
    /** Optional stop token from a controllable progress dialog. */
    private TransferControl control;

    /** Lets a controllable progress dialog stop signing between stages. */
    public void setControl(TransferControl control) {
        this.control = control;
    }

    private void checkpoint() {
        if (control != null) control.checkpoint();
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy, boolean zipalign) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, signedBy, zipalign, null);
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy, boolean zipalign, String keyAlias) {
        this.key = signatureKeyFile;
        this.password = password == null ? new char[0] : password.toCharArray();
        this.v1 = v1Enabled;
        this.v2 = v2Enabled;
        this.v3 = v3Enabled;
        this.v4 = v4Enabled;
        this.zipalign = zipalign;
        this.signedBy = signedBy == null ? null : signedBy.toString();
        this.keyAlias = keyAlias == null || keyAlias.trim().isEmpty() ? null : keyAlias.trim();
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, signedBy, true);
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, null);
    }

    public SignWrapper(String pathToSignatureFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled) {
        this(new File(pathToSignatureFile), password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, null);
    }

    public SignWrapper(String pathToSignatureFile, String password, AppCompatActivity context) {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        this.key = new File(pathToSignatureFile);
        this.password = password == null ? new char[0] : password.toCharArray();
        this.v1 = settings.getBoolean("v1", true);
        this.v2 = settings.getBoolean("v2", true);
        this.v3 = settings.getBoolean("v3", true);
        this.v4 = settings.getBoolean("v4", false);
        this.zipalign = settings.getBoolean("zipalign", true);
        this.signedBy = settings.getString("signedBy", DEFAULT_SIGNED_BY);
        String alias = settings.getString("keyAlias", null);
        this.keyAlias = alias == null || alias.trim().isEmpty() ? null : alias.trim();
    }

    public SignWrapper(String pathToSignatureFile, String password) {
        this(pathToSignatureFile, password, true, true, true, false);
    }

    /** Dialog texts; the composition root binds them via {@link #setTexts}. */
    public static void setTexts(Supplier<SignToolsTexts> supplier) { SignAuthOps.setTexts(supplier); }

    public static String resolveVerifiedPassword(File keyFile, String password) {
        return SignKeyOps.resolveVerifiedPassword(keyFile, password);
    }

    public static void requireAuth(AppCompatActivity activity, SignKeyCallback callback) {
        SignAuthOps.requireAuth(activity, callback);
    }

    public static void requireAuth(AppCompatActivity activity, SignKeyCallback callback, Runnable onAbandoned) {
        SignAuthOps.requireAuth(activity, callback, onAbandoned);
    }

    public static boolean requiresPassword(File keyFile) {
        return SignKeyOps.requiresPassword(keyFile);
    }

    public static boolean verifySigningKeyPassword(File keyFile, String password) {
        return SignKeyOps.verifySigningKeyPassword(keyFile, password);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                        ProgressPort pm) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                        ProgressPort pm, int startPct, int endPct) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct, zipalign);
    }

    /** Signs an APK that the caller already aligned, skipping the align rebuild. */
    public void signApkPreAligned(File inputApk, File output) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, null, 0, 100, false);
    }

    public void signApkPreAligned(File inputApk, File output, ProgressPort pm,
                                  int startPct, int endPct) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct, false);
    }

    private void signApkInternal(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                                 ProgressPort pm, int startPct, int endPct, boolean doZipalign) throws Exception {
        checkpoint();
        if (pm != null) pm.control().checkpoint();
        boolean inPlace = inputApk.equals(output);
        File actualOutput = inPlace ? resolveSibling(output, output.getName() + ".tmp") : output;
        boolean outputPreExisted = !inPlace && actualOutput.exists();

        File actualInput = inputApk;
        File alignedCopy = null;
        if (doZipalign) {
            alignedCopy = alignedCopyOf(inputApk, actualOutput);
            if (alignedCopy != null) actualInput = alignedCopy;
        }
        File v4File = v4 ? getV4SignatureOutputFile(inputApk, actualOutput) : null;

        try {
            try {
                signWithApkSigner(actualInput, actualOutput, v4File, v1, v2, v3, v4, pm, startPct, endPct);
            } catch (Throwable t) {
                if (alignedCopy == null && isZipHeaderMismatch(t)) {
                    alignedCopy = alignedCopyOf(inputApk, actualOutput);
                    if (alignedCopy != null) {
                        signWithApkSigner(alignedCopy, actualOutput, v4File, v1, v2, v3, v4, pm, startPct, endPct);
                    } else {
                        throw t;
                    }
                } else {
                    throw t;
                }
            }
        } catch (Throwable t) {
            if (inPlace || !outputPreExisted) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    actualOutput.delete();
                } catch (Exception ignored) {
                }
            }
            if (v4File != null) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    v4File.delete();
                } catch (Exception ignored) {
                }
            }
            throw t;
        } finally {
            if (alignedCopy != null) {
                try {
                    if (!alignedCopy.delete()) alignedCopy.deleteOnExit();
                } catch (Exception ignored) {
                }
            }
        }

        if (inPlace) {
            finishInPlaceSign(inputApk, actualOutput);
        }
    }

    private void signWithApkSigner(File inputApk, File outputApk, File v4File,
                                   boolean v1, boolean v2, boolean v3, boolean v4,
                                   ProgressPort pm, int startPct, int endPct) throws Exception {
        checkpoint();
        if (pm != null) pm.control().checkpoint();
        ApkSigner.Builder builder = new ApkSigner.Builder(Collections.singletonList(createSignerConfig()))
                .setInputApk(inputApk)
                .setOutputApk(outputApk)
                .setCreatedBy(TextUtils.isEmpty(signedBy) ? DEFAULT_SIGNED_BY : signedBy)
                .setV1SigningEnabled(v1)
                .setV2SigningEnabled(v2)
                .setV3SigningEnabled(v3)
                .setV4SigningEnabled(v4);
        if (pm != null) {
            builder.setProgressCallback((done, total) -> {
                checkpoint();
                pm.control().checkpoint();
                pm.setProgress(ProgressMath.scaledPercent(done, Math.max(1, total), startPct, endPct), 100);
            });
        }
        if (v4File != null) {
            builder.setV4SignatureOutputFile(v4File);
        }
        // apksig uses RandomAccessFile directly, so repair a previously
        // root-deleted destination before handing it to the signer.
        FileUtils.createNewFile(outputApk);
        checkpoint();
        builder.build().sign();
        if (pm != null) pm.control().checkpoint();
    }

    private static boolean isZipHeaderMismatch(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof com.android.apksig.zip.ZipFormatException
                    || cur instanceof com.android.apksig.apk.ApkFormatException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Writes the configured signing key + certificate chain into a BKS keystore
     * the vendored Xposed-patcher engines can consume via their -k option. The
     * engines sign their (data-multiplexed) output in place with this key; a
     * post-hoc apksig pass would re-serialize the zip, materialize the engines'
     * entry links and roughly double the file size.
     */
    /**
     * Writes the configured signing key + certificate chain into a keystore of
     * the given type that the vendored Xposed-patcher engines can consume via
     * their -k option. The engines sign their (data-multiplexed) output in
     * place with this key; a post-hoc apksig pass would re-serialize the zip,
     * materialize the engines' entry links and roughly double the file size.
     * The write is verified with a read-back of the same type (the engines read
     * exactly this way), because BKS/JKS provider support differs per Android
     * version — e.g. KeyStore.getDefaultType() is JKS on some Android 12
     * builds but BKS on others.
     */
    public void exportKey(File outFile, String storeType, String password, String alias) throws Exception {
        ApkSigner.SignerConfig config = createSignerConfig();
        char[] pass = password.toCharArray();
        KeyStore ks = KeyStore.getInstance(storeType);
        ks.load(null, null);
        ks.setKeyEntry(alias, config.getPrivateKey(), pass,
                config.getCertificates().toArray(new X509Certificate[0]));
        try (FileOutputStream out = new FileOutputStream(outFile)) {
            ks.store(out, pass);
        }
        // Read-back verification with the same instance type the engine uses.
        KeyStore check = KeyStore.getInstance(storeType);
        try (InputStream in = new FileInputStream(outFile)) {
            check.load(in, pass);
        }
        if (check.getEntry(alias, new KeyStore.PasswordProtection(pass)) == null) {
            throw new IOException("Exported " + storeType + " keystore failed verification");
        }
    }

    /** The configured signing key material, for signers that take a
     *  PrivateKey + certificate chain directly. Call only after
     *  {@link #requireAuth} succeeded. */
    public ApkSigner.SignerConfig signerConfig() throws Exception {
        return createSignerConfig();
    }

    private static File alignedCopyOf(File inputApk, File output) {
        File parent = output.getParentFile() != null ? output.getParentFile() : inputApk.getParentFile();
        if (parent == null) return null;
        File tmp = new File(parent, inputApk.getName() + ".align" + System.nanoTime() + ".tmp");
        try {
            ApkZipAlignUtil.rebuildApk(inputApk, tmp, null, null, null, null);
            return tmp;
        } catch (Exception e) {
            try {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            } catch (Exception ignored) {
            }
            return null;
        }
    }

    public void signApk(File inputApk, File output) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, File output, ProgressPort pm) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, File output, ProgressPort pm, int startPct, int endPct) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct);
    }

    public void signApk(File inputApk) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, ProgressPort pm) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, ProgressPort pm, int startPct, int endPct) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, pm, startPct, endPct);
    }

    private ApkSigner.SignerConfig createSignerConfig() throws Exception {
        if (isPk8OrPemKey()) {
            return createPk8SignerConfig();
        }
        return createKeyStoreSignerConfig();
    }

    private ApkSigner.SignerConfig createPk8SignerConfig() throws Exception {
        File pk8 = SignKeyOps.findPk8File(key);
        File pem = SignKeyOps.findPemFile(key);
        if (pk8 != null && pem != null) {
            return buildSignerConfig(SignKeyOps.readPrivateKey(pk8, password), SignKeyOps.readCertificate(pem));
        }
        if (pem != null) {
            byte[] pemBytes = SignKeyOps.readAllBytes(pem);
            if (Pk8KeyLoader.hasPrivateKey(pemBytes) && Pk8KeyLoader.hasCertificate(pemBytes)) {
                return buildSignerConfig(SignKeyOps.readPrivateKey(pem, password), SignKeyOps.readCertificate(pem));
            }
        }
        throw new IOException("Could not load pk8/pem signing key from " + key.getPath()
                + ". Expected a .pk8 and a .pem file with the same name in the same directory.");
    }

    private ApkSigner.SignerConfig createKeyStoreSignerConfig() throws Exception {
        Exception lastError = null;
        String[] types = {"PKCS12", "JKS", "BKS"};
        for (String type : types) {
            try {
                return loadKeyStoreConfig(type);
            } catch (Exception e) {
                lastError = e;
            }
        }
        throw new IOException("Failed to load signing key from " + key.getPath(), lastError);
    }

    private ApkSigner.SignerConfig loadKeyStoreConfig(String type) throws Exception {
        try (InputStream in = FileUtils.getInputStream(key)) {
            KeyStore keyStore = BouncyCastleKeystoreGenerator.newKeyStore(type);
            keyStore.load(in, password);
            KeyStore.PrivateKeyEntry entry = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(keyStore, password, keyAlias);
            return buildSignerConfig(entry.getPrivateKey(), (X509Certificate) entry.getCertificate());
        }
    }

    private static ApkSigner.SignerConfig buildSignerConfig(PrivateKey privateKey, X509Certificate certificate) {
        return new ApkSigner.SignerConfig.Builder("CERT", privateKey, Collections.singletonList(certificate)).build();
    }

    private boolean isPk8OrPemKey() {
        return SignKeyOps.isPk8OrPemPath(key.getName());
    }

    public static boolean isPk8OrPemPath(String path) {
        return SignKeyOps.isPk8OrPemPath(path);
    }

    private File getV4SignatureOutputFile(File inputApk, File output) {
        String fileName = inputApk.getName();
        String formattedName = fileName.replaceFirst("\\.(xapk|aspk|apk[sm]|apk)$", ".idsig");
        String idsigName;
        if (fileName.equals(formattedName)) {
            int lastDot = fileName.lastIndexOf('.');
            if (lastDot == -1) {
                idsigName = fileName + "_signed";
            } else {
                idsigName = fileName.substring(0, lastDot) + "_signed." + fileName.substring(lastDot + 1);
            }
        } else {
            idsigName = formattedName;
        }
        return resolveSibling(output, idsigName);
    }

    static void finishInPlaceSign(File inputApk, File output) throws IOException {
        // Never delete the original before the signed copy is in place: a
        // failed rename after the delete would leave the user without either
        // file. Back the original up first and restore it if the swap fails.
        File backup = resolveSibling(inputApk, inputApk.getName() + ".signbak");
        if (!inputApk.renameTo(backup)) {
            throw new IOException("Failed to back up original file " + inputApk.getPath());
        }
        if (!output.renameTo(inputApk)) {
            if (!backup.renameTo(inputApk)) {
                throw new IOException("Failed to move signed file to " + inputApk.getPath()
                        + ", original kept at " + backup.getPath());
            }
            throw new IOException("Failed to move signed file to " + inputApk.getPath());
        }
        if (!backup.delete()) {
            backup.deleteOnExit();
        }
    }

    /** Package-visible for SignKeyOps.resolveSiblingIgnoreCase. */
    static File resolveSibling(File file, String name) {
        File parent = file.getParentFile();
        return parent == null ? new File(name) : new File(parent, name);
    }
}
