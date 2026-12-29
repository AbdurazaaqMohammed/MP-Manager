package io.github.abdurazaaqmohammed.ui.system;
import io.github.abdurazaaqmohammed.feature.system.ToolsHubActivity;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.os.Build;

import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.packs.PackDescriptor;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.system.ToolShortcutActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public final class ToolShortcuts {
    public static final String EXTRA_TOOL_ID = "tool_id";
    private static final String TOOL_PREFIX = "tool_";
    private static final String DNS_PREFIX = "dns_";
    private static final String LOGCAT_SHORTCUT_ID = "logcat_viewer";
    private static volatile int sLastRefreshedEpoch = Integer.MIN_VALUE;

    private ToolShortcuts() {}

    public static void pin(Activity activity, ToolRegistry.ToolItem tool) {
        pin(activity, tool.id(), tool.title(), tool.subtitle(), tool.iconRes());
    }

    public static void pin(Activity activity, PackDescriptor.ToolMeta tool) {
        pin(activity, tool.id, ToolsHubActivity.packToolTitle(tool),
                ToolsHubActivity.packToolSubtitle(tool), R.drawable.tools_24px);
    }

    public static int activeAppIconRes(Context context) {
        try {
            String currentId = LauncherIcons.currentIdentifier(context);
            for (LauncherIcons.Choice choice : LauncherIcons.choices()) {
                if (choice.id.equals(currentId)) {
                    return choice.iconRes;
                }
            }
        } catch (Exception ignored) {
        }
        return R.mipmap.ic_launcher;
    }

    /** Refreshes pinned shortcut icons once per theme epoch change. */
    public static void syncPinnedShortcutsWithTheme(Context context, int themeEpoch) {
        if (Build.VERSION.SDK_INT < 26 || context == null) return;
        if (sLastRefreshedEpoch == themeEpoch) return;
        sLastRefreshedEpoch = themeEpoch;
        refreshPinnedToolShortcuts(context);
    }

    public static void refreshPinnedToolShortcuts(Context context) {
        if (Build.VERSION.SDK_INT < 26 || context == null) return;
        final Context app = context.getApplicationContext();
        final int bgColor = ShortcutIcons.resolveBgColor(context);
        final int fgColor = ShortcutIcons.resolveFgColor(context);
        final int badgeRes = activeAppIconRes(context);
        final boolean showBadge = ShortcutIcons.showAppBadge(context);
        AppExecutors.io().execute(() -> {
            try {
                ShortcutManager manager = app.getSystemService(ShortcutManager.class);
                if (manager == null) return;
                List<ShortcutInfo> updates = new ArrayList<>();
                for (ShortcutInfo existing : manager.getPinnedShortcuts()) {
                    String shortcutId = existing.getId();
                    if (shortcutId == null) continue;
                    if (shortcutId.startsWith(TOOL_PREFIX)) {
                        String toolId = shortcutId.substring(TOOL_PREFIX.length());
                        ToolRegistry.ToolItem tool = ToolRegistry.findById(app, toolId);
                        int glyphRes = tool != null ? tool.iconRes() : R.drawable.tools_24px;
                        ShortcutInfo.Builder builder = new ShortcutInfo.Builder(app, shortcutId)
                                .setIcon(ShortcutIcons.create(
                                        app, glyphRes, badgeRes, bgColor, fgColor, showBadge));
                        if (tool != null) {
                            Intent intent = new Intent(app, ToolShortcutActivity.class)
                                    .setAction(Intent.ACTION_VIEW)
                                    .putExtra(EXTRA_TOOL_ID, tool.id());
                            builder.setShortLabel(tool.title())
                                    .setLongLabel(tool.title())
                                    .setIntent(intent);
                        } else {
                            if (existing.getShortLabel() != null) {
                                builder.setShortLabel(existing.getShortLabel());
                            }
                            if (existing.getLongLabel() != null) {
                                builder.setLongLabel(existing.getLongLabel());
                            }
                            if (existing.getIntent() != null) {
                                builder.setIntent(existing.getIntent());
                            }
                        }
                        updates.add(builder.build());
                    } else if (LOGCAT_SHORTCUT_ID.equals(shortcutId)) {
                        ShortcutInfo.Builder builder = new ShortcutInfo.Builder(app, shortcutId)
                                .setIcon(ShortcutIcons.create(
                                        app, R.drawable.terminal_24px, badgeRes, bgColor, fgColor, showBadge));
                        if (existing.getShortLabel() != null) {
                            builder.setShortLabel(existing.getShortLabel());
                        }
                        if (existing.getLongLabel() != null) {
                            builder.setLongLabel(existing.getLongLabel());
                        }
                        if (existing.getIntent() != null) {
                            builder.setIntent(existing.getIntent());
                        }
                        updates.add(builder.build());
                    } else if (shortcutId.startsWith(DNS_PREFIX)) {
                        ShortcutInfo.Builder builder = new ShortcutInfo.Builder(app, shortcutId)
                                .setIcon(ShortcutIcons.create(
                                        app, R.drawable.wifi_24px, badgeRes, bgColor, fgColor, showBadge));
                        if (existing.getShortLabel() != null) {
                            builder.setShortLabel(existing.getShortLabel());
                        }
                        if (existing.getLongLabel() != null) {
                            builder.setLongLabel(existing.getLongLabel());
                        }
                        if (existing.getIntent() != null) {
                            builder.setIntent(existing.getIntent());
                        }
                        updates.add(builder.build());
                    }
                }
                if (!updates.isEmpty()) {
                    manager.updateShortcuts(updates);
                }
            } catch (Exception ignored) {
            }
        });
    }

    private static void pin(Activity activity, String id, String title, String subtitle, int icon) {
        if (Build.VERSION.SDK_INT < 26) {
            feedback(activity, R.string.plugin_shortcut_old_android);
            return;
        }
        ShortcutManager manager = activity.getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) {
            feedback(activity, R.string.plugin_shortcut_unsupported);
            return;
        }
        try {
            String shortcutId = TOOL_PREFIX + id;
            Intent intent = new Intent(activity, ToolShortcutActivity.class)
                    .setAction(Intent.ACTION_VIEW).putExtra(EXTRA_TOOL_ID, id);
            ShortcutInfo shortcut = new ShortcutInfo.Builder(activity, shortcutId)
                    .setShortLabel(title)
                    .setLongLabel(title)
                    .setIcon(ShortcutIcons.create(activity, icon, activeAppIconRes(activity)))
                    .setIntent(intent)
                    .build();
            for (ShortcutInfo existing : manager.getPinnedShortcuts()) {
                if (shortcutId.equals(existing.getId())) {
                    manager.updateShortcuts(Collections.singletonList(shortcut));
                    break;
                }
            }
            boolean requested = manager.requestPinShortcut(shortcut, null);
            feedback(activity, requested ? R.string.plugin_shortcut_done
                    : R.string.plugin_shortcut_unsupported);
        } catch (Exception error) {
            feedback(activity, R.string.plugin_shortcut_unsupported);
        }
    }

    private static void feedback(Activity activity, @StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, activity.getString(resId),
                activity.findViewById(R.id.bottomBar));
    }
}
