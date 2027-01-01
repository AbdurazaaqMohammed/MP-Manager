package io.github.abdurazaaqmohammed.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdurazaaqmohammed.domain.re.ApkSignToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.DexDialogTexts;
import io.github.abdurazaaqmohammed.domain.re.DexToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.FastDexPatchTexts;
import io.github.abdurazaaqmohammed.domain.re.NativeReTexts;
import io.github.abdurazaaqmohammed.domain.re.SignToolsTexts;
import io.github.abdurazaaqmohammed.re.api.FridaConfig;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.apk.SignatureInfoDialog;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetDialog;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaModuleDialog;
import io.github.abdurazaaqmohammed.ui.apk.loginjection.LogInjectionDialog;
import io.github.abdurazaaqmohammed.ui.apk.privacy.PrivacyAuditDialog;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguDumpDialog;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguUnpackDialog;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.dex.DexBrowserActivity;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;

/**
 * Composition-root bind target for the re files. Called only through
 * {@code re.impl.ReAppBinds} by reflection, so the re files stay free of
 * app and ui imports. Method names are the bind keys; keep them stable.
 * Every method takes or returns module-visible types only.
 */
public final class ReUiBinds {

    private ReUiBinds() {
    }

    // ------------------------------------------------------------- dialog widgets

    /** Builds the standard styled material dialog builder. */
    public static MaterialAlertDialogBuilder dialogBuilder(Context context) {
        return BaseDialog.builder(context);
    }

    /** Shows one dialog through the standard styled path. */
    public static androidx.appcompat.app.AlertDialog styledShow(MaterialAlertDialogBuilder builder) {
        return DialogUtil.showStyled(builder);
    }

    /** Builds one outlined text field row. */
    public static com.google.android.material.textfield.TextInputLayout outlinedText(
            Context context, CharSequence label, CharSequence hint, boolean multiLine) {
        return MpFields.outlinedText(context, label, hint, multiLine);
    }

    /** Builds one material check box row. The listener stays unbound here. */
    public static com.google.android.material.checkbox.MaterialCheckBox checkBox(
            Context context, CharSequence label, boolean checked, Object ignoredListener) {
        return MpFields.checkBox(context, label, checked, null);
    }

    /** Builds the multi-choice picker panel body. */
    public static android.widget.LinearLayout multiChoicePanel(
            Context context, List<String> items, boolean[] selectedItems,
            CharSequence selectAllLabel, CharSequence invertLabel) {
        return UiButtons.createMultiChoicePanel(context, items, selectedItems,
                selectAllLabel, invertLabel);
    }

    /** Converts one density-independent value to pixels. */
    public static int dp(Context context, int value) {
        return UiButtons.dp(context, value);
    }

    /** Applies the app font to one text view. */
    public static void applyFont(android.widget.TextView view) {
        AppFont.applyTo(view);
    }

    /** Shows one feedback message above the host bottom bar. */
    public static void feedback(Activity activity, CharSequence message) {
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    // ------------------------------------------------------------- composition root reads

    /** Returns the gen-backup preference through the composition root. */
    public static boolean genBackup() {
        return ServiceLocator.get().genBackup();
    }

    /** Returns the dex workspace repository through the composition root. */
    public static DexWorkspaceRepository dexWorkspaceRepository() {
        return ServiceLocator.get().dexWorkspaceRepository();
    }

    /** Returns the application context through the composition root. */
    public static Context appContext() {
        return ServiceLocator.get().appContext();
    }

    /** Returns the retained ARSC translation session data for one session. */
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort arscSessionData(long sessionId) {
        return ArscTranslationActivity.getSessionData(sessionId);
    }

    /** Marks one retained ARSC translation session dirty after a write back. */
    public static void arscMarkSessionDirty(long sessionId) {
        ArscTranslationActivity.markSessionDirty(sessionId);
    }

    // ------------------------------------------------------------- host intents and handoffs

    /** Builds the ARSC translation screen intent for one file. */
    public static Intent arscTranslateFileIntent(
            Context context, String path, String apkPath, String zipEntryPath) {
        return new Intent(context, ArscTranslationActivity.class)
                .putExtra("path", path)
                .putExtra("apkPath", apkPath)
                .putExtra("zipEntryPath", zipEntryPath);
    }

    /** Builds the dex browser screen intent for one archive or dex file. */
    public static Intent dexBrowserIntent(Context context, String apkPath) {
        return new Intent(context, DexBrowserActivity.class)
                .putExtra(DexBrowserActivity.EXTRA_APK, apkPath);
    }

    /** Builds the text editor screen intent with optional ARSC resources. */
    public static Intent textEditorIntent(
            Context context, String zf, String zipEntryPath, String path,
            String rssPath, boolean axml) {
        Intent intent = new Intent(context, TextEditorActivity.class)
                .putExtra("zf", zf)
                .putExtra("zipEntryPath", zipEntryPath)
                .putExtra("path", path);
        if (rssPath != null) {
            intent.putExtra("rssPath", rssPath).putExtra("axml", true);
        }
        return intent;
    }

    /** Extracts one archive entry, prompting for a password when needed. */
    public static void extractArchiveEntry(
            Activity activity, File archive, String entryPath, File outFile) throws java.io.IOException {
        ArchivePasswordPrompt.extractEntry(activity, archive, entryPath, outFile);
    }

    /** Runs the zip checksum verify dialog for one archive entry. */
    public static void zipChecksumVerifyDialog(Activity activity, File archive, String entryPath) {
        new ChecksumDialogs(activity, new DialogUtil(activity))
                .showZipChecksumVerifyDialog(archive, entryPath);
    }

    /** Discards the retained session of a detached minimized editor entry. */
    public static void discardArscSession(Intent intent) {
        ArscTextActivity.discardSession(intent);
    }

    // ------------------------------------------------------------- signature dialog port

    /** Shows the signature info dialog for one host pane. */
    public static void signShowSignatureInfo(ReHost context, Object paneDialogs, File apkFile) {
        SignatureInfoDialog.show(
                (AppCompatActivity) context.context(), (DialogUtil) paneDialogs, apkFile);
    }

    /** Shows the signature key dialog for one host pane. */
    public static void signShowSignatureKeyDialog(ReHost context, Object ignored, File apk, boolean flag) {
        SignatureKeyDialog.show((AppCompatActivity) context.context(), apk, flag);
    }

    /** Shows one signature feedback message on the host pane. */
    public static void signShowFeedback(ReHost context, CharSequence message) {
        feedback((Activity) context.context(), message);
    }

    /** Returns the shared material dialog builder for one host pane. */
    public static MaterialAlertDialogBuilder signDialogBuilder(Object paneDialogs) {
        return ((DialogUtil) paneDialogs).getDialogBuilder();
    }

    /** Shows and styles one alert dialog for the host pane. */
    public static void signStyledDialog(Object paneDialogs, MaterialAlertDialogBuilder builder) {
        ((DialogUtil) paneDialogs).styleAlertDialog(builder.show());
    }

    // ------------------------------------------------------------- apk tools dialogs

    /** Shows the log-injection dialog for one APK. */
    public static void apkShowLogInjection(ReHost context, File file) {
        LogInjectionDialog.show(context, file);
    }

    /** Shows the Frida gadget dialog for one APK. */
    public static void apkShowFridaGadget(ReHost context, File apkFile, String fileName) {
        FridaGadgetDialog.showForApk(context, apkFile, fileName);
    }

    /** Shows the Jiagu unpack dialog for one APK. */
    public static void apkShowJiaguUnpack(ReHost context, File file) {
        JiaguUnpackDialog.show(context, file);
    }

    /** Shows the privacy audit dialog for one APK. */
    public static void apkShowPrivacyAudit(ReHost context, File apkFile, String fileName) {
        PrivacyAuditDialog.showForApk(context, apkFile, fileName);
    }

    /** Shows the certificate and scheme report for one APK. */
    public static void apkShowSignatureInfo(ReHost context, File apk) {
        SignatureInfoDialog.show((AppCompatActivity) context.context(), apk);
    }

    // ------------------------------------------------------------- frida and jiagu actions

    /** Shows the Frida module editor dialog. */
    public static void showFridaModuleDialog(Activity activity, FridaConfig config, Runnable onChanged) {
        FridaModuleDialog.show(activity, config, onChanged);
    }

    /** Shows the Jiagu dump dialog. */
    public static void showJiaguDumpDialog(AppCompatActivity activity) {
        JiaguDumpDialog.show(activity);
    }

    // ------------------------------------------------------------- re text records

    /** Resolves the fast dex patch texts. */
    public static FastDexPatchTexts fastDexPatchTexts(Context context) {
        return new FastDexPatchTexts(
                context.getString(R.string.logger_disassembled),
                context.getString(R.string.logger_assembling));
    }

    /** Resolves the sign tools texts. */
    public static SignToolsTexts signToolsTexts(Context context) {
        return new SignToolsTexts(
                context.getString(R.string.sig_default_key_failed),
                context.getString(R.string.signing_key_file_missing),
                context.getString(R.string.enter_password),
                context.getString(R.string.remember_password),
                context.getString(R.string.no_password_entered),
                context.getString(R.string.invalid_password),
                context.getString(R.string.sig_auth_error),
                context.getString(R.string.sig_auth_failed),
                context.getString(R.string.auth_sign),
                context.getString(R.string.auth_sign_msg));
    }

    /** Resolves the APK signature tools texts. */
    public static ApkSignToolsTexts apkSignToolsTexts(Context context) {
        return new ApkSignToolsTexts(
                context.getString(R.string.signing_card),
                context.getString(R.string.signing),
                context.getString(R.string.signed),
                context.getString(R.string.op_cancelled),
                context.getString(R.string.cancelled),
                context.getString(R.string.signature),
                context.getString(R.string.loading),
                context.getString(R.string.signature_removed),
                context.getString(R.string.failed_to_remove_signature),
                context.getString(R.string.signature_health),
                context.getString(R.string.re_sign),
                context.getString(R.string.fix_alignment),
                context.getString(R.string.sig_aligned_resign_required));
    }

    /** Resolves the dex tools texts. */
    public static DexToolsTexts dexToolsTexts(Context context) {
        return new DexToolsTexts(
                context.getString(R.string.arsc_editor_plus),
                context.getString(R.string.arsc_editor),
                context.getString(R.string.translation_mode),
                context.getString(R.string.querier_title),
                context.getString(R.string.open_with),
                context.getString(R.string.dex_editor_plus),
                context.getString(R.string.repair_dex),
                context.getString(R.string.dex_properties),
                context.getString(R.string.dex_to_smali),
                context.getString(R.string.dex_to_java),
                context.getString(R.string.dex_replace_strings),
                context.getString(R.string.dex_decrypt_strings),
                context.getString(R.string.dex_merge),
                context.getString(R.string.dex_browser),
                context.getString(R.string.no_files_found),
                context.getString(R.string.loading),
                context.getString(R.string.extracting),
                context.getString(R.string.op_cancelled),
                context.getString(R.string.file_no_longer_available),
                context.getString(R.string.repaired_to),
                context.getString(R.string.dex_not_dex),
                context.getString(R.string.smali_saved_to),
                context.getString(R.string.fo_need_dex),
                context.getString(R.string.dex_need_two_to_merge),
                context.getString(R.string.fo_merged_n));
    }

    /** Resolves the dex dialog texts. */
    public static DexDialogTexts dexDialogTexts(Context context) {
        return new DexDialogTexts(
                context.getString(R.string.invert_selection),
                context.getString(R.string.fo_multidex),
                context.getString(R.string.find),
                context.getString(R.string.replace_with),
                context.getString(R.string.match_case),
                context.getString(R.string.replace),
                context.getString(R.string.fo_enter_find),
                context.getString(R.string.dex_decrypt_strings),
                context.getString(R.string.loading),
                context.getString(R.string.dex_anti_confuse_noop),
                context.getString(R.string.apply),
                context.getString(R.string.fo_replacements_apply),
                context.getString(R.string.saving),
                context.getString(R.string.fo_replaced),
                context.getString(R.string.cancelled),
                context.getString(R.string.dex_no_strings_decrypted),
                context.getString(R.string.dex_decrypted_n));
    }

    /** Resolves the native RE texts. */
    public static NativeReTexts nativeReTexts(Context context) {
        return new NativeReTexts(
                context.getString(R.string.re_native_download_title),
                context.getString(R.string.re_native_download_failed));
    }

    /** Builds the Frida module table with the app string ids. */
    public static FridaConfig.Module[] fridaModules() {
        return new FridaConfig.Module[]{
                new FridaConfig.Module("sslPinningBypassEnabled", R.string.frida_mod_ssl, R.string.frida_mod_ssl_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("vpnProxyBypassEnabled", R.string.frida_mod_vpn, R.string.frida_mod_vpn_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("pairipLicenseBypassEnabled", R.string.frida_mod_pairip, R.string.frida_mod_pairip_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("flagSecureBypassEnabled", R.string.frida_mod_flag_secure, R.string.frida_mod_flag_secure_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("installerSpoofEnabled", R.string.frida_mod_installer, R.string.frida_mod_installer_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("adbDevSettingsBypassEnabled", R.string.frida_mod_adb, R.string.frida_mod_adb_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("mockLocationBypassEnabled", R.string.frida_mod_mock_location, R.string.frida_mod_mock_location_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("autoTimeSpoofEnabled", R.string.frida_mod_auto_time, R.string.frida_mod_auto_time_desc, null, FridaConfig.Editor.NONE),
                new FridaConfig.Module("geoRestrictionBypassEnabled", R.string.frida_mod_geo, R.string.frida_mod_geo_desc, "geoSpoofValues", FridaConfig.Editor.MAP_FIXED),
                new FridaConfig.Module("localeSpoofEnabled", R.string.frida_mod_locale, R.string.frida_mod_locale_desc, "localeSpoofValues", FridaConfig.Editor.MAP_FIXED),
                new FridaConfig.Module("suspiciousPackageSpoofEnabled", R.string.frida_mod_suspicious, R.string.frida_mod_suspicious_desc, "suspiciousPackagesCustom", FridaConfig.Editor.LIST),
                new FridaConfig.Module("installedPackageSpoofEnabled", R.string.frida_mod_installed, R.string.frida_mod_installed_desc, "installedPackageSpoofValues", FridaConfig.Editor.JSON),
                new FridaConfig.Module("deviceIdSpoofEnabled", R.string.frida_mod_device_id, R.string.frida_mod_device_id_desc, "deviceIdSpoofValues", FridaConfig.Editor.DEVICE_ID),
                new FridaConfig.Module("buildPropSpoofEnabled", R.string.frida_mod_build_prop, R.string.frida_mod_build_prop_desc, "buildPropSpoofValues", FridaConfig.Editor.MAP_FIXED),
                new FridaConfig.Module("systemPropertySpoofEnabled", R.string.frida_mod_sys_prop, R.string.frida_mod_sys_prop_desc, "systemPropertySpoofValues", FridaConfig.Editor.MAP_OPEN),
                new FridaConfig.Module("hardwareFeatureSpoofEnabled", R.string.frida_mod_hw_feature, R.string.frida_mod_hw_feature_desc, "spoofedHardwareFeatures", FridaConfig.Editor.LIST),
                new FridaConfig.Module("contentProviderSpoofEnabled", R.string.frida_mod_content_provider, R.string.frida_mod_content_provider_desc, "contentProviderSpoofValues", FridaConfig.Editor.JSON),
                new FridaConfig.Module("javaHooksEnabled", R.string.frida_mod_java_hooks, R.string.frida_mod_java_hooks_desc, "javaHooks", FridaConfig.Editor.JSON),
                new FridaConfig.Module("nativeHooksEnabled", R.string.frida_mod_native_hooks, R.string.frida_mod_native_hooks_desc, "nativeHooks", FridaConfig.Editor.JSON),
                new FridaConfig.Module("nativePatchesEnabled", R.string.frida_mod_native_patches, R.string.frida_mod_native_patches_desc, "nativePatches", FridaConfig.Editor.JSON),
                new FridaConfig.Module("registerNativesLogEnabled", R.string.frida_mod_register_natives, R.string.frida_mod_register_natives_desc, null, FridaConfig.Editor.REGISTER_NATIVES),
        };
    }
}
