package io.github.abdu.feature.apk;

import android.content.Context;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.abdu.feature.api.FeaturePortsHolder;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdu.domain.files.MenuOrderRules;
import io.github.abdu.feature.api.ResIds;
import io.github.abdurazaaqmohammed.plugins.ext.ApkMoreAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;

public final class ApkMoreMenuOrder {

    /** More-menu texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdu.domain.apk.ApkMoreMenuTexts> texts =
            () -> { throw new IllegalStateException("ApkMoreMenuTexts not bound"); };

    /** Binds the more-menu texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdu.domain.apk.ApkMoreMenuTexts> supplier) { texts = supplier; }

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
        return FeaturePortsHolder.get().appSettingsPrefs();
    }

    /**
     * Opens the default preference store by name for string-set keys. The name
     * matches the default settings file, so reads and writes stay byte-identical.
     */
    private static UiStorePort.Store defaultStore(Context context) {
        return FeaturePortsHolder.get().uiStore().open(context.getPackageName() + "_preferences");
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
            for (io.github.abdu.feature.apk.ApkExternalActionsPort.Entry e : io.github.abdu.util.misc.CorePortsHolder.apkExternalActions().apkEntries(context)) {
                if (e != null && e.id() != null) {
                    validIds.add(e.id());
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
        appSettingsPrefs().putString("apk_more_menu_order",
                android.text.TextUtils.join(",", order));
    }

    public static Set<String> getHiddenIds(Context context) {
        return loadStringSet(defaultStore(context), "apk_more_menu_hidden_ids");
    }

    public static void setHiddenIds(Context context, Set<String> hiddenIds) {
        saveStringSet(defaultStore(context), "apk_more_menu_hidden_ids", hiddenIds);
    }

    /** Reads a string-set under {@code key}; empty set when absent or unreadable. */
    public static Set<String> loadStringSet(UiStorePort.Store store, String key) {
        try {
            Set<String> set = store.getStringSet(key, null);
            if (set != null) return new HashSet<>(set);
        } catch (Exception ignored) {}
        return new HashSet<>();
    }

    /** Writes a string-set under {@code key}; a null set writes an empty set. */
    public static void saveStringSet(UiStorePort.Store store, String key, Set<String> values) {
        try {
            store.edit()
                    .putStringSet(key, values == null ? new HashSet<>() : new HashSet<>(values))
                    .apply();
        } catch (Exception ignored) {}
    }

    public static String labelFor(Context context, String id) {
        if (id == null) return "";
        switch (id) {
            case SIGN: return texts.get().signApk();
            case OPT: return texts.get().optimizeApk();
            case AAPT2_OPT: return texts.get().aapt2Optimize();
            case DECOMPILE: return texts.get().decompile();
            case JADX_JAVA: return texts.get().decompileToJavaJadx();
            case REFACTOR: return texts.get().refactorObfuscatedResourceNames();
            case PROTECT: return texts.get().protectReandroidApkeditor();
            case CLONE: return texts.get().cloneApk();
            case ADD_TOAST: return texts.get().addToastDialog();
            case REMOVE_TOASTS: return texts.get().removeAllToasts();
            case LOG_INJECT: return texts.get().logInjectTitle();
            case SIG_HEALTH: return texts.get().sigHealth();
            case QUICK_EDIT: return texts.get().quickEdit();
            case XML_TRANSLATION: return texts.get().xmlTranslationMode();
            case MANIFEST_TOGGLES: return texts.get().manifestToggles();
            case HARDEN: return texts.get().hardeningTitle();
            case PERMISSIONS: return texts.get().permissions();
            case XPOSED_PATCH: return texts.get().npatchIntegrated();
            case MULTIPLEX: return texts.get().multiplexApk();
            case IL2CPP: return texts.get().il2cppDumpNative();
            case PATCH_LIBS: return texts.get().patchNativeLibs();
            case FLUTTER: return texts.get().flutterTools();
            case FRIDA: return texts.get().fridaGadget();
            case JIAGU: return texts.get().jiaguUnpack();
            case PRIVACY: return texts.get().privacyAuditTitle();
            case ENDPOINTS: return texts.get().apkEndpointsTitle();
            default: {
                for (ApkMoreAction ext : ExtensionRegistry.apkActions()) {
                    if (ext != null && id.equals(ext.id())) {
                        return ext.title() == null || ext.title().isEmpty() ? ext.id() : ext.title();
                    }
                }
                for (io.github.abdu.feature.apk.ApkExternalActionsPort.Entry e : io.github.abdu.util.misc.CorePortsHolder.apkExternalActions().apkEntries(context)) {
                    if (e != null && id.equals(e.id())) {
                        return e.title() == null || e.title().isEmpty() ? e.id() : e.title();
                    }
                }
                return id;
            }
        }
    }

    public static int iconFor(String id) {
        android.content.Context ctx = FeaturePortsHolder.get().appContext();
        if (id == null) return ResIds.id(ctx, "drawable", "baseline_info_24");
        switch (id) {
            case SIGN: return ResIds.id(ctx, "drawable", "baseline_check_circle_24");
            case OPT: return ResIds.id(ctx, "drawable", "gavel_24px");
            case AAPT2_OPT: return ResIds.id(ctx, "drawable", "gavel_24px");
            case DECOMPILE: return ResIds.id(ctx, "drawable", "code_24px");
            case JADX_JAVA: return ResIds.id(ctx, "drawable", "code_24px");
            case REFACTOR: return ResIds.id(ctx, "drawable", "baseline_drive_file_rename_outline_24");
            case PROTECT: return ResIds.id(ctx, "drawable", "lock_24px");
            case CLONE: return ResIds.id(ctx, "drawable", "control_point_duplicate_24px");
            case ADD_TOAST: return ResIds.id(ctx, "drawable", "add_24px");
            case REMOVE_TOASTS: return ResIds.id(ctx, "drawable", "baseline_remove_circle_24");
            case LOG_INJECT: return ResIds.id(ctx, "drawable", "code_24px");
            case SIG_HEALTH: return ResIds.id(ctx, "drawable", "baseline_info_24");
            case QUICK_EDIT: return ResIds.id(ctx, "drawable", "edit_24px");
            case XML_TRANSLATION: return ResIds.id(ctx, "drawable", "ic_translate_mt");
            case MANIFEST_TOGGLES: return ResIds.id(ctx, "drawable", "baseline_settings_24");
            case HARDEN: return ResIds.id(ctx, "drawable", "ic_shield_24");
            case PERMISSIONS: return ResIds.id(ctx, "drawable", "baseline_info_24");
            case XPOSED_PATCH: return ResIds.id(ctx, "drawable", "tools_24px");
            case MULTIPLEX: return ResIds.id(ctx, "drawable", "stacks_24px");
            case IL2CPP: return ResIds.id(ctx, "drawable", "terminal_24px");
            case PATCH_LIBS: return ResIds.id(ctx, "drawable", "tools_24px");
            case FLUTTER: return ResIds.id(ctx, "drawable", "tools_24px");
            case FRIDA: return ResIds.id(ctx, "drawable", "terminal_24px");
            case JIAGU: return ResIds.id(ctx, "drawable", "terminal_24px");
            case PRIVACY: return ResIds.id(ctx, "drawable", "ic_shield_24");
            case ENDPOINTS: return ResIds.id(ctx, "drawable", "ic_link_24");
            default: return ResIds.id(ctx, "drawable", "baseline_info_24");
        }
    }
}
