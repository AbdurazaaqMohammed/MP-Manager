package io.github.abdurazaaqmohammed.ui.main;

import android.app.Activity;
import android.content.Intent;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.HookRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Native toolbar.actions hook button, moved verbatim from MainActivity
 * (app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java:4221-4354).
 * Host and launcher based so the Activity keeps only the button field and the
 * consented-launch method.
 */
public final class PluginToolbarHelper {

    private PluginToolbarHelper() {
    }

    /**
     * Adds the native plugin-actions button to the top toolbar: metrics
     * identical to the more-options icon (44dp, 10dp padding), inserted
     * immediately before it so existing icons are never moved, restyled or
     * removed. Ships GONE; {@link #refreshPluginToolbarButton()} makes it
     * visible only when toolbar.actions hook entries exist, so hosts without
     * such plugins render the toolbar exactly as before.
     */
    public static ImageView setupPluginToolbarButton(MainActivity host, ImageView existingButton,
                                                     BiConsumer<Intent, Consumer<ActivityResult>> launchExternalFile) {
        if (existingButton != null) return existingButton;
        try {
            LinearLayout topBar = host.findViewById(R.id.topBar);
            View moreOptions = host.findViewById(R.id.moreOptionsMenu);
            if (topBar == null || moreOptions == null) return existingButton;
            float density = host.getResources().getDisplayMetrics().density;
            ImageView button = new ImageView(host);
            button.setDuplicateParentStateEnabled(false);
            int pad = (int) (10 * density + 0.5f);
            button.setPadding(pad, pad, pad, pad);
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            TypedValue outValue = new TypedValue();
            host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
            if (outValue.resourceId != 0) button.setBackgroundResource(outValue.resourceId);
            button.setImageResource(R.drawable.tools_24px);
            button.setContentDescription(host.getString(R.string.plugin_hook_actions));
            button.setVisibility(View.GONE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    (int) (44 * density + 0.5f), (int) (44 * density + 0.5f));
            int index = topBar.indexOfChild(moreOptions);
            if (index < 0) index = topBar.getChildCount();
            topBar.addView(button, index, lp);
            button.setOnClickListener(v -> showToolbarActionsMenu(host, v, launchExternalFile));
            button.setOnLongClickListener(v -> BottomBarLongPressHelper.showMsgOnLongPress(host, v));
            return button;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Visibility refresh driven off the UI thread: discovery goes through the
     * parent registry (cached, bounded, PackageManager only on a worker), then
     * the view update posts back to the main thread. Called from onResume so
     * installs/uninstalls are picked up when the host is shown again.
     */
    public static void refreshPluginToolbarButton(MainActivity host,
                                                  Supplier<ImageView> getPluginToolbarButton,
                                                  Consumer<ImageView> setPluginToolbarButton,
                                                  BiConsumer<Intent, Consumer<ActivityResult>> launchExternalFile) {
        AppExecutors.io().execute(() -> {
            final boolean hasEntries;
            try {
                hasEntries = !HookRegistry.visibleEntries(host,
                        PluginContracts.HOOK_TOOLBAR_ACTIONS).isEmpty();
            } catch (Exception e) {
                return;
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                try {
                    if (getPluginToolbarButton.get() == null) {
                        setPluginToolbarButton.accept(
                                setupPluginToolbarButton(host, null, launchExternalFile));
                    }
                    if (getPluginToolbarButton.get() != null) {
                        getPluginToolbarButton.get().setVisibility(
                                hasEntries ? View.VISIBLE : View.GONE);
                    }
                } catch (Exception ignored) {
                }
            });
        });
    }

    /**
     * Native popup listing toolbar.actions hook entries. Order, hiding and
     * disabled-package filtering already come from the parent registry, so the
     * popup only dedups by stable id and dispatches via
     * {@link ExternalActions#intent} (hook's own public action plus
     * plugin/hook/contract extras — never raw paths or legacy string actions).
     */
    public static void showToolbarActionsMenu(MainActivity host, View anchor,
                                              BiConsumer<Intent, Consumer<ActivityResult>> launchExternalFile) {
        if (HookRegistry.isCacheFresh()) {
            presentToolbarActionsMenu(host, anchor,
                    HookRegistry.visibleEntries(host, PluginContracts.HOOK_TOOLBAR_ACTIONS),
                    launchExternalFile);
            return;
        }
        AppExecutors.io().execute(() -> {
            List<ExternalActions.Entry> entries;
            try {
                entries = HookRegistry.visibleEntries(host, PluginContracts.HOOK_TOOLBAR_ACTIONS);
            } catch (Exception ignored) {
                return;
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (anchor.isAttachedToWindow()) {
                    presentToolbarActionsMenu(host, anchor, entries, launchExternalFile);
                }
            });
        });
    }

    /**
     * Dedups toolbar.actions entries by stable id, keeping the first of each.
     * Rows 4318-4325 of the origin body, carved verbatim.
     */
    public static List<ExternalActions.Entry> distinctEntries(List<ExternalActions.Entry> entries) {
        List<ExternalActions.Entry> shown = new ArrayList<>();
        if (entries == null || entries.isEmpty()) return shown;
        Set<String> seen = new HashSet<>();
        for (ExternalActions.Entry entry : entries) {
            if (entry == null || entry.id == null || entry.plugin == null) continue;
            if (!seen.add(entry.id)) continue;
            shown.add(entry);
        }
        return shown;
    }

    /** Presents the deduped entries as a native popup over the anchor. */
    public static void presentToolbarActionsMenu(MainActivity host, View anchor,
                                                 List<ExternalActions.Entry> entries,
                                                 BiConsumer<Intent, Consumer<ActivityResult>> launchExternalFile) {
        try {
            List<ExternalActions.Entry> shown = distinctEntries(entries);
            if (shown.isEmpty()) return;
            PopupMenus.show(anchor, menu -> {
                for (int i = 0; i < shown.size(); i++) {
                    ExternalActions.Entry entry = shown.get(i);
                    String label = entry.title == null || entry.title.isEmpty()
                            ? entry.id : entry.title;
                    menu.add(0, i, i, label);
                }
            }, item -> {
                dispatchHookEntry(host, launchExternalFile, shown.get(item.getItemId()));
                return true;
            });
        } catch (Exception ignored) {
        }
    }

    /** Consented launch of one hook entry; optional theme apply on its result. */
    public static void dispatchHookEntry(MainActivity host,
                                         BiConsumer<Intent, Consumer<ActivityResult>> launchExternalFile,
                                         ExternalActions.Entry entry) {
        if (entry == null || entry.plugin == null) return;
        try {
            Intent intent = ExternalActions.intent(host, entry, PluginContracts.ACTION_HOOK);
            PluginTrust.ensureTrusted(host, entry.plugin, () ->
                    launchExternalFile.accept(intent, result -> {
                        if (result != null && result.getResultCode() == Activity.RESULT_OK) {
                            PluginThemeRequests.handle(host, entry, result.getData());
                        }
                    }));
        } catch (Exception ignored) {
        }
    }
}
