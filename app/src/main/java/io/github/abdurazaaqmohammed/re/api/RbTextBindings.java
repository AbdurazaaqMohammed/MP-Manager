package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.re.ApkSignToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.DexDialogTexts;
import io.github.abdurazaaqmohammed.domain.re.DexToolsTexts;
import io.github.abdurazaaqmohammed.domain.re.FastDexPatchTexts;
import io.github.abdurazaaqmohammed.domain.re.NativeReTexts;
import io.github.abdurazaaqmohammed.domain.re.SignToolsTexts;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.re.dex.DexTools;
import io.github.abdurazaaqmohammed.re.impl.DexDialogApiImpl;

/**
 * Composition-root bindings for the re-side RB text records. Resolves the
 * app string resources once at init and hands the records to the consumers.
 * Lives in re.api so the binds reach re internals without growing RULE1.
 * Called only from app.RbTextBindings inside ServiceLocator.init.
 */
public final class RbTextBindings {

    private RbTextBindings() {
    }

    /** Binds the re-side texts. Never call from a consumer class. */
    public static void bind(Context context) {
        FastDexPatch.setTexts(() -> new FastDexPatchTexts(
                context.getString(R.string.logger_disassembled),
                context.getString(R.string.logger_assembling)));

        SignWrapper.setTexts(() -> new SignToolsTexts(
                context.getString(R.string.sig_default_key_failed),
                context.getString(R.string.signing_key_file_missing),
                context.getString(R.string.enter_password),
                context.getString(R.string.remember_password),
                context.getString(R.string.no_password_entered),
                context.getString(R.string.invalid_password),
                context.getString(R.string.sig_auth_error),
                context.getString(R.string.sig_auth_failed),
                context.getString(R.string.auth_sign),
                context.getString(R.string.auth_sign_msg)));

        ApkSignatureTools.setTexts(() -> new ApkSignToolsTexts(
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
                context.getString(R.string.sig_aligned_resign_required)));

        DexTools.setTexts(() -> new DexToolsTexts(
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
                context.getString(R.string.fo_merged_n)));

        DexDialogApiImpl.setTexts(() -> new DexDialogTexts(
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
                context.getString(R.string.dex_decrypted_n)));

        NativeReLibraries.texts = () -> new NativeReTexts(
                context.getString(R.string.re_native_download_title),
                context.getString(R.string.re_native_download_failed));
    }
}
