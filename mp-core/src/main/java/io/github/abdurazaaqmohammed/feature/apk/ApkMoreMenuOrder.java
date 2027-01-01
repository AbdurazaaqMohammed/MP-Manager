package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.domain.files.MenuOrderRules;

public final class ApkMoreMenuOrder {

    public static final String SIGN = "sign";
    public static final String OPT = "opt";
    public static final String AAPT2_OPT = "aapt2_opt";
    public static final String DECOMPILE = "decompile";
    public static final String JADX_JAVA = "jadx_java";
    public static final String REFACTOR = "refactor";
    public static final String PROTECT = "protect";
    public static final String CLONE = "clone";
    public static final String ADD_TOAST = "add_toast";
    public static final String REMOVE_TOASTS = "remove_toasts";
    public static final String LOG_INJECT = "log_inject";
    public static final String SIG_HEALTH = "sig_health";
    public static final String QUICK_EDIT = "quick_edit";
    public static final String XML_TRANSLATION = "xml_translation";
    public static final String MANIFEST_TOGGLES = "manifest_toggles";
    public static final String HARDEN = "harden";
    public static final String PERMISSIONS = "permissions";
    public static final String XPOSED_PATCH = "npatch";
    public static final String MULTIPLEX = "multiplex";
    public static final String IL2CPP = "il2cpp";
    public static final String PATCH_LIBS = "patch_libs";
    public static final String FLUTTER = "flutter";
    public static final String FRIDA = "frida";
    public static final String JIAGU = "jiagu";
    public static final String PRIVACY = "privacy";
    public static final String ENDPOINTS = "endpoints";

    // AAPT2 resource optimization is its own entry; the Decompile entry's
    // engine chooser offers REAndroid vs AAPT2 resource decoding. The
    // signature strip entry was removed altogether; stored user orders
    // naming it are filtered out by load()'s valid-id check.
    public static final String[] DEFAULT_ORDER = {
            SIGN, OPT, AAPT2_OPT, DECOMPILE, JADX_JAVA, REFACTOR, PROTECT, CLONE,
            ADD_TOAST, REMOVE_TOASTS, LOG_INJECT, SIG_HEALTH,
            QUICK_EDIT, XML_TRANSLATION, MANIFEST_TOGGLES, HARDEN, PERMISSIONS, XPOSED_PATCH, MULTIPLEX,
            IL2CPP, PATCH_LIBS, FLUTTER, FRIDA, JIAGU, PRIVACY, ENDPOINTS
    };

    public record MenuItem(String id, String label) {}

    private ApkMoreMenuOrder() {}

    private static AppSettingsPrefsPort appSettingsPrefs() {
        return ServiceLocator.get().appSettingsPrefs();
    }

    /**
     * Opens the default preference store by name for string-set keys. The name
     * matches the default settings file, so reads and writes stay byte-identical.
     */
    private static UiStorePort.Store defaultStore(Context context) {
        return ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
    }

    public static List<String> load(Context context) {
        Set<String> validIds = new LinkedHashSet<>();
        for (String id : DEFAULT_ORDER) {
            validIds.add(id);
        }
        try {
            for (ApkMoreAction ext : ExtensionRegistry.apkActions()) {
                if (ext != null && ext.id() != null) {
                    validIds.add(ext.id());
                }
            }
        } catch (Exception ignored) {}

        try {
            for (ExternalActions.Entry e : ExternalActions.apkEntries(context)) {
                if (e != null && e.id != null) {
                    validIds.add(e.id);
                }
            }
        } catch (Exception ignored) {}

        try {
            String saved = appSettingsPrefs().getString("apk_more_menu_order", "");
            return MenuOrderRules.defaultInstance.mergeOrder(saved, validIds);
        } catch (Exception ignored) {
            return MenuOrderRules.defaultInstance.mergeOrder(null, validIds);
        }
    }

    public static void save(Context context, List<String> order) {
        if (order == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        appSettingsPrefs().putString("apk_more_menu_order", sb.toString());
    }

    public static Set<String> getHiddenIds(Context context) {
        try {
            Set<String> set = defaultStore(context).getStringSet("apk_more_menu_hidden_ids", null);
            if (set != null) return new HashSet<>(set);
        } catch (Exception ignored) {}
        return new HashSet<>();
    }

    public static void setHiddenIds(Context context, Set<String> hiddenIds) {
        try {
            defaultStore(context).edit()
                    .putStringSet("apk_more_menu_hidden_ids", hiddenIds == null ? new HashSet<>() : new HashSet<>(hiddenIds))
                    .apply();
        } catch (Exception ignored) {}
    }

    public static String labelFor(Context context, String id) {
        if (id == null) return "";
        switch (id) {
            case SIGN: return context.getString(R.string.sign_apk);
            case OPT: return context.getString(R.string.optimize_apk);
            case AAPT2_OPT: return context.getString(R.string.aapt2_optimize);
            case DECOMPILE: return context.getString(R.string.decompile);
            case JADX_JAVA: return context.getString(R.string.decompile_to_java_jadx);
            case REFACTOR: return context.getString(R.string.refactor_obfuscated_resource_names);
            case PROTECT: return context.getString(R.string.protect_reandroid_apkeditor);
            case CLONE: return context.getString(R.string.clone_apk);
            case ADD_TOAST: return context.getString(R.string.add_toast_dialog);
            case REMOVE_TOASTS: return context.getString(R.string.remove_all_toasts);
            case LOG_INJECT: return context.getString(R.string.log_inject_title);
            case SIG_HEALTH: return context.getString(R.string.signature_health);
            case QUICK_EDIT: return context.getString(R.string.quick_edit);
            case XML_TRANSLATION: return context.getString(R.string.xml_translation_mode);
            case MANIFEST_TOGGLES: return context.getString(R.string.manifest_toggles);
            case HARDEN: return context.getString(R.string.hardening_title);
            case PERMISSIONS: return context.getString(R.string.permissions);
            case XPOSED_PATCH: return context.getString(R.string.npatch_integrated);
            case MULTIPLEX: return context.getString(R.string.multiplex_apk);
            case IL2CPP: return context.getString(R.string.il2cpp_dump_native);
            case PATCH_LIBS: return context.getString(R.string.patch_native_libs);
            case FLUTTER: return context.getString(R.string.flutter_tools);
            case FRIDA: return context.getString(R.string.frida_gadget);
            case JIAGU: return context.getString(R.string.jiagu_unpack);
            case PRIVACY: return context.getString(R.string.privacy_audit_title);
            case ENDPOINTS: return context.getString(R.string.apk_endpoints_title);
            default: {
                for (ApkMoreAction ext : ExtensionRegistry.apkActions()) {
                    if (ext != null && id.equals(ext.id())) {
                        return ext.title() == null || ext.title().isEmpty() ? ext.id() : ext.title();
                    }
                }
                for (ExternalActions.Entry e : ExternalActions.apkEntries(context)) {
                    if (e != null && id.equals(e.id)) {
                        return e.title == null || e.title.isEmpty() ? e.id : e.title;
                    }
                }
                return id;
            }
        }
    }

    public static int iconFor(String id) {
        if (id == null) return R.drawable.baseline_info_24;
        switch (id) {
            case SIGN: return R.drawable.baseline_check_circle_24;
            case OPT: return R.drawable.gavel_24px;
            case AAPT2_OPT: return R.drawable.gavel_24px;
            case DECOMPILE: return R.drawable.code_24px;
            case JADX_JAVA: return R.drawable.code_24px;
            case REFACTOR: return R.drawable.baseline_drive_file_rename_outline_24;
            case PROTECT: return R.drawable.lock_24px;
            case CLONE: return R.drawable.control_point_duplicate_24px;
            case ADD_TOAST: return R.drawable.add_24px;
            case REMOVE_TOASTS: return R.drawable.baseline_remove_circle_24;
            case LOG_INJECT: return R.drawable.code_24px;
            case SIG_HEALTH: return R.drawable.baseline_info_24;
            case QUICK_EDIT: return R.drawable.edit_24px;
            case XML_TRANSLATION: return R.drawable.ic_translate_mt;
            case MANIFEST_TOGGLES: return R.drawable.baseline_settings_24;
            case HARDEN: return R.drawable.ic_shield_24;
            case PERMISSIONS: return R.drawable.baseline_info_24;
            case XPOSED_PATCH: return R.drawable.tools_24px;
            case MULTIPLEX: return R.drawable.stacks_24px;
            case IL2CPP: return R.drawable.terminal_24px;
            case PATCH_LIBS: return R.drawable.tools_24px;
            case FLUTTER: return R.drawable.tools_24px;
            case FRIDA: return R.drawable.terminal_24px;
            case JIAGU: return R.drawable.terminal_24px;
            case PRIVACY: return R.drawable.ic_shield_24;
            case ENDPOINTS: return R.drawable.ic_link_24;
            default: return R.drawable.baseline_info_24;
        }
    }
}
