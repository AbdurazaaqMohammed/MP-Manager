package io.github.abdurazaaqmohammed.plugins.ipc;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** An action result may request its own installed theme, never silently select one. */
public final class PluginThemeRequests {

    /** Theme request texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.plugins.PluginThemeTexts> texts =
            () -> { throw new IllegalStateException("PluginThemeTexts not bound"); };

    /** Binds the theme request texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.plugins.PluginThemeTexts> supplier) { texts = supplier; }
    // shortcut: ordered single-thread imports with a 4-entry abort-on-full
    // queue need its own executor; upgrade when AppExecutors supports
    // bounded queues with an abort policy.
    private static final ThreadPoolExecutor IMPORTS = new ThreadPoolExecutor(
            1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(4), runnable -> {
                Thread thread = new Thread(runnable, "plugin-theme-request");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    static {
        IMPORTS.allowCoreThreadTimeOut(true);
    }

    private PluginThemeRequests() {
    }

    public static void handle(Activity activity, ExternalActions.Entry source, Intent result) {
        if (source != null) handle(activity, source.plugin.packageName, result);
    }

    public static void handle(Activity activity, String packageName, Intent result) {
        if (activity == null || result == null || packageName == null) return;
        String id;
        try {
            id = result.getStringExtra(PluginContracts.EXTRA_APPLY_THEME_ID);
            if (id == null || id.isEmpty() || id.length() > 100
                    || !id.matches("[A-Za-z0-9._-]+")
                    || !PluginHost.isTrusted(activity, packageName)
                    || activity.isFinishing() || activity.isDestroyed()) return;
        } catch (Exception ignored) {
            return;
        }
        String digest = PluginHost.certDigest(activity, packageName);
        if (digest == null) return;
        AlertDialog applyDialog = DialogUtil.showStyled(BaseDialog.builder(activity).setTitle(texts.get().applyTheme())
                .setMessage(String.format(texts.get().applyThemeMessage(), packageName, id))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    Context app = activity.getApplicationContext();
                    try {
                        IMPORTS.execute(() -> {
                            boolean imported = false;
                            if (digest.equals(PluginHost.certDigest(app, packageName))
                                    && PluginHost.isTrusted(app, packageName)) {
                                List<ThemePacks.Entry> themes = ThemePacks.discover(app);
                                for (ThemePacks.Entry theme : themes) {
                                    if (packageName.equals(theme.packageName)) {
                                        imported = ThemePacks.importAndSelect(app, theme, id);
                                        break;
                                    }
                                }
                            }
                            boolean success = imported;
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                if (!success && !activity.isFinishing() && !activity.isDestroyed()) {
                                    MpFeedback.show(activity, texts.get().applyThemeFailed(), null);
                                }
                            });
                        });
                    } catch (Exception ignored) {
                        MpFeedback.show(activity, texts.get().applyThemeFailed(), null);
                    }
                }));
        DialogUtil.applyAppFont(applyDialog);
    }

}
