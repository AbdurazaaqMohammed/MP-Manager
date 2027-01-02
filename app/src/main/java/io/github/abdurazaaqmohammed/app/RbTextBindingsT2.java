package io.github.abdurazaaqmohammed.app;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.Aapt2DecompileTexts;
import io.github.abdurazaaqmohammed.domain.apk.Aapt2ProfileTexts;
import io.github.abdurazaaqmohammed.domain.apk.ApkMoreMenuTexts;
import io.github.abdurazaaqmohammed.domain.apk.ApkPermissionAnalysisTexts;
import io.github.abdurazaaqmohammed.domain.apk.DptShellTexts;
import io.github.abdurazaaqmohammed.domain.apk.OverlayInjectTexts;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPatchTexts;
import io.github.abdurazaaqmohammed.domain.files.OrganizerTexts;
import io.github.abdurazaaqmohammed.domain.network.FtpProfileTexts;
import io.github.abdurazaaqmohammed.domain.network.NetworkDiscoveryTexts;
import io.github.abdurazaaqmohammed.domain.plugins.PackDownloadTexts;
import io.github.abdurazaaqmohammed.domain.plugins.PackPromptTexts;
import io.github.abdurazaaqmohammed.domain.plugins.PluginHookTexts;
import io.github.abdurazaaqmohammed.domain.plugins.PluginThemeTexts;
import io.github.abdurazaaqmohammed.domain.tools.WebPreviewTexts;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsTexts;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ProfileManager;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ResourceDecompiler;
import io.github.abdurazaaqmohammed.feature.apk.ApkMoreMenuOrder;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis;
import io.github.abdurazaaqmohammed.feature.apk.DptShellProtector;
import io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil;
import io.github.abdurazaaqmohammed.feature.apk.OverlayPatchRunner;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkDiscovery;
import io.github.abdurazaaqmohammed.feature.ftp.ProfileManager;
import io.github.abdurazaaqmohammed.feature.organizer.OrganizerExecutor;
import io.github.abdurazaaqmohammed.feature.system.appops.AppOpsEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;
import io.github.abdurazaaqmohammed.plugins.ipc.HookOrder;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper;
import io.github.abdurazaaqmohammed.plugins.packs.PackPrompts;
import io.github.abdurazaaqmohammed.util.io.RenameUtil;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;
import io.github.abdurazaaqmohammed.util.io.StorageTexts;
import io.github.abdurazaaqmohammed.util.io.RenameTexts;
import io.github.abdurazaaqmohammed.util.misc.ErrorTexts;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.net.DnsManager;
import io.github.abdurazaaqmohammed.util.net.DnsTexts;

/**
 * Composition-root bindings for the RB tranche-2 text records: resolves the
 * app string resources once at init and hands the records to the consumers.
 */
final class RbTextBindingsT2 {

    private RbTextBindingsT2() {
    }

    static void bind(Context context) {
        ErrorUtil.setTexts(() -> new ErrorTexts(
                context.getString(R.string.err_title_permission),
                context.getString(R.string.err_summary_permission),
                context.getString(R.string.err_title_no_space),
                context.getString(R.string.err_summary_no_space),
                context.getString(R.string.err_title_not_found),
                context.getString(R.string.err_summary_not_found),
                context.getString(R.string.err_title_path_issue),
                context.getString(R.string.err_summary_path_issue),
                context.getString(R.string.err_title_archive_format),
                context.getString(R.string.err_summary_archive_format),
                context.getString(R.string.err_title_network),
                context.getString(R.string.err_summary_network),
                context.getString(R.string.err_title_memory),
                context.getString(R.string.err_summary_memory),
                context.getString(R.string.err_title_no_app),
                context.getString(R.string.err_summary_no_app),
                context.getString(R.string.err_title_cancelled),
                context.getString(R.string.err_summary_cancelled),
                context.getString(R.string.err_title_generic),
                context.getString(R.string.err_summary_generic),
                context.getString(R.string.failed),
                context.getString(R.string.copied),
                context.getString(R.string.error),
                context.getString(R.string.copy_log)));
        DnsManager.setTexts(() -> new DnsTexts(
                context.getString(R.string.dns_shortcut_o),
                context.getString(R.string.dns_pinned_unsupported),
                context.getString(R.string.dns_applied),
                context.getString(R.string.qs_private_dns_x),
                context.getString(R.string.dns_shortcut_failed)));
        RenameUtil.texts = () -> new RenameTexts(
                context.getString(R.string.rename_no_files_selected),
                context.getString(R.string.rename_numitems),
                context.getString(R.string.preview),
                context.getString(R.string.rename),
                context.getString(R.string.rename_preview),
                context.getString(R.string.invalid_names),
                context.getString(R.string.no_files_need_renaming),
                context.getString(R.string.renaming),
                context.getString(R.string.rename_failed),
                context.getString(R.string.cancelled),
                context.getString(R.string.signing_card),
                context.getString(R.string.signing),
                context.getString(R.string.archive_staged_notice),
                context.getString(R.string.invalid_regex_at_index),
                context.getString(R.string.invalid_regex),
                context.getString(R.string.batch_replace_invalid_replacement),
                context.getString(R.string.rename_taken_title),
                context.getString(R.string.rename_taken_msg),
                context.getString(R.string.swap_names),
                context.getString(R.string.batch_rename_reorder_item),
                context.getString(R.string.plugin_move_up),
                context.getString(R.string.plugin_move_down),
                context.getString(R.string.rename_failed_generic),
                context.getString(R.string.error_x),
                context.getString(R.string.x_unchanged),
                context.getString(R.string.newName));
        StorageUtil.setTexts(() -> new StorageTexts(
                context.getString(R.string.storage),
                context.getString(R.string.storage_documents_backed),
                context.getString(R.string.storage_grant_access_hint),
                context.getString(R.string.internal_storage),
                context.getString(R.string.system),
                context.getString(R.string.no_mounted_storage_found),
                context.getString(R.string.manage_storage),
                context.getString(R.string.open_location),
                context.getString(R.string.used),
                context.getString(R.string.usedpt)));
        HookOrder.setTexts(() -> new PluginHookTexts(
                context.getString(R.string.plugin_action_hidden),
                context.getString(R.string.plugin_action_slot),
                context.getString(R.string.plugin_hook_actions),
                context.getString(R.string.plugin_show_action),
                context.getString(R.string.plugin_hide_action),
                context.getString(R.string.plugin_move_up),
                context.getString(R.string.plugin_move_down)));
        PluginThemeRequests.setTexts(() -> new PluginThemeTexts(
                context.getString(R.string.plugin_apply_theme),
                context.getString(R.string.plugin_apply_theme_message),
                context.getString(R.string.plugin_apply_theme_failed)));
        PackDownloadHelper.setTexts(() -> new PackDownloadTexts(
                context.getString(R.string.packs_nothing_missing),
                context.getString(R.string.packs_item_mupdf),
                context.getString(R.string.packs_item_aapt2),
                context.getString(R.string.packs_item_codec),
                context.getString(R.string.packs_section_tools),
                context.getString(R.string.packs_section_languages),
                context.getString(R.string.packs_select_title),
                context.getString(R.string.packs_download_selected),
                context.getString(R.string.packs_none_selected),
                context.getString(R.string.packs_downloading_all),
                context.getString(R.string.packs_download_cancelled),
                context.getString(R.string.packs_download_finished),
                context.getString(R.string.packs_settings_title),
                context.getString(R.string.packs_download_finished_failed)));
        PackPrompts.setTexts(() -> new PackPromptTexts(
                context.getString(R.string.tools_hub_min_sdk)));
        NetworkDiscovery.setTexts(() -> new NetworkDiscoveryTexts(
                context.getString(R.string.network_discovery_unavailable),
                context.getString(R.string.network_discovery_no_lan),
                context.getString(R.string.network_discovery_scanning),
                context.getString(R.string.network_discovery_finished)));
        OrganizerExecutor.setTexts(() -> new OrganizerTexts(
                context.getString(R.string.organizer_log_fail),
                context.getString(R.string.organizer_skip_exists),
                context.getString(R.string.organizer_skip_name_clash),
                context.getString(R.string.organizer_skip_conflict_limit),
                context.getString(R.string.organizer_log_conflict_limit),
                context.getString(R.string.organizer_log_trash),
                context.getString(R.string.organizer_log_delete),
                context.getString(R.string.organizer_log_same),
                context.getString(R.string.organizer_log_skip),
                context.getString(R.string.organizer_log_move),
                context.getString(R.string.organizer_log_copy),
                context.getString(R.string.organizer_log_rename)));
        AppOpsEngine.texts = () -> new AppOpsTexts(
                context.getString(R.string.privilege_status_root_disabled),
                context.getString(R.string.privilege_status_root_ready),
                context.getString(R.string.privilege_status_root_unavailable),
                context.getString(R.string.privilege_status_shizuku_disabled),
                context.getString(R.string.privilege_status_shizuku_not_ready),
                context.getString(R.string.privilege_status_shizuku_ready),
                context.getString(R.string.privilege_status_dhizuku_not_installed),
                context.getString(R.string.privilege_status_dhizuku_disabled),
                context.getString(R.string.privilege_status_dhizuku_not_granted),
                context.getString(R.string.privilege_status_dhizuku_owner_only));
        ApkMoreMenuOrder.setTexts(() -> new ApkMoreMenuTexts(
                context.getString(R.string.sign_apk),
                context.getString(R.string.optimize_apk),
                context.getString(R.string.aapt2_optimize),
                context.getString(R.string.decompile),
                context.getString(R.string.decompile_to_java_jadx),
                context.getString(R.string.refactor_obfuscated_resource_names),
                context.getString(R.string.protect_reandroid_apkeditor),
                context.getString(R.string.clone_apk),
                context.getString(R.string.add_toast_dialog),
                context.getString(R.string.remove_all_toasts),
                context.getString(R.string.log_inject_title),
                context.getString(R.string.signature_health),
                context.getString(R.string.quick_edit),
                context.getString(R.string.xml_translation_mode),
                context.getString(R.string.manifest_toggles),
                context.getString(R.string.hardening_title),
                context.getString(R.string.permissions),
                context.getString(R.string.npatch_integrated),
                context.getString(R.string.multiplex_apk),
                context.getString(R.string.il2cpp_dump_native),
                context.getString(R.string.patch_native_libs),
                context.getString(R.string.flutter_tools),
                context.getString(R.string.frida_gadget),
                context.getString(R.string.jiagu_unpack),
                context.getString(R.string.privacy_audit_title),
                context.getString(R.string.apk_endpoints_title)));
        ApkPermissionAnalysis.setTexts(() -> new ApkPermissionAnalysisTexts(
                context.getString(R.string.perm_desc_foreground_service),
                context.getString(R.string.perm_desc_dynamic_receiver),
                context.getString(R.string.perm_desc_push),
                context.getString(R.string.perm_desc_badge),
                context.getString(R.string.perm_desc_hardware),
                context.getString(R.string.perm_desc_declared_by_apk),
                context.getString(R.string.perm_desc_custom_fallback),
                context.getString(R.string.perm_prot_apk_declared),
                context.getString(R.string.perm_prot_custom),
                context.getString(R.string.perm_prot_dangerous),
                context.getString(R.string.perm_prot_signature),
                context.getString(R.string.perm_prot_normal),
                context.getString(R.string.perm_prot_privileged),
                context.getString(R.string.perm_prot_appop)));
        OverlayInjectorUtil.setTexts(() -> new OverlayInjectTexts(
                context.getString(R.string.logger_embedding_fonts),
                context.getString(R.string.logger_embedding_video),
                context.getString(R.string.logger_embedding_audio),
                context.getString(R.string.logger_injected_overlay),
                context.getString(R.string.logger_saved_to)));
        OverlayPatchRunner.setTexts(() -> new OverlayPatchTexts(
                context.getString(R.string.logger_generated),
                context.getString(R.string.logger_skipped_patched),
                context.getString(R.string.logger_skipped_abstract),
                context.getString(R.string.logger_no_oncreate),
                context.getString(R.string.logger_injected_overlay),
                context.getString(R.string.logger_target_dex)));
        DptShellProtector.setTexts(() -> new DptShellTexts(
                context.getString(R.string.dpt_output_exists),
                context.getString(R.string.dpt_pack_missing)));
        Aapt2ResourceDecompiler.setTexts(() -> new Aapt2DecompileTexts(
                context.getString(R.string.aapt2_decompile_no_resources)));
        Aapt2ProfileManager.setTexts(() -> new Aapt2ProfileTexts(
                context.getString(R.string.aapt2_profile_this_device)));
        WebPreviewEligibilityChecker.setTexts(() -> new WebPreviewTexts(
                context.getString(R.string.wp_open_incomplete_warning)));
        ProfileManager.setTexts(() -> new FtpProfileTexts(
                context.getString(R.string.default_server),
                context.getString(R.string.default_client)));
    }
}