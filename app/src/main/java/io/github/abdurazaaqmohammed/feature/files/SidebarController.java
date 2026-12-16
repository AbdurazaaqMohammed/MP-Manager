package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.feature.ftp.FtpProfile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;

import androidx.preference.PreferenceManager;
import androidx.core.view.GravityCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.reflect.TypeToken;

import android.net.Uri;

import io.github.abdurazaaqmohammed.data.prefs.MinimizedEditors;
import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.system.SidebarToolSelection;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.views.MarqueeTextView;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.text.AppGson;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;

import io.github.abdurazaaqmohammed.ui.main.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.SidebarAdapter;
import io.github.abdurazaaqmohammed.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.feature.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.feature.system.ToolRunnerActivity;
import io.github.abdurazaaqmohammed.feature.system.DocumentsBrowserActivity;
import io.github.abdurazaaqmohammed.feature.system.ToolLauncher;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;
import io.github.abdurazaaqmohammed.feature.system.ToolShortcuts;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStore;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteSpace;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Sidebar drawer: setup, organize-mode drag & drop, section order,
 * storage refresh, tool shortcuts. Extracted from MainActivity;
 * bookmark-menu glue goes through MainActivity bookmark accessors
 * until the bookmarks UI slice moves.
 */
public class SidebarController {

    /** Built-in hideable bookmark pointing to the app's fast internal {@code code_cache} directory. */
    public static final String FAST_ENVIRONMENT_PIN_ID = "fast_environment";

    private final MainActivity activity;
    private SidebarAdapter sidebarAdapter;
    private RecyclerView sidebarList;
    private SwipeRefreshLayout sidebarRefresh;
    private ItemTouchHelper sidebarTouchHelper;
    private boolean sidebarOrganizeMode;
    private SidebarAdapter.EntryType activeDragType;
    private String activeDragSection;
    private BroadcastReceiver storageRefreshReceiver;
    /**
     * False until the first drawer open: gathering sidebar data costs
     * StorageManager/StatFs I/O, per-bookmark stats and PackageManager
     * queries, so it never runs on the cold-start path. See
     * {@link #ensureSidebarData()}.
     */
    private boolean sidebarDataReady;
    private boolean drawerVisible;
    private final List<TextView> minimizedMarqueeViews = new ArrayList<>();

    public SidebarController(MainActivity activity) {
        this.activity = activity;
    }

    public void setupSidebar() {
        activity.findViewById(R.id.storageContainer).setVisibility(View.GONE);
        sidebarList = activity.findViewById(R.id.sidebarList);
        sidebarAdapter = new SidebarAdapter(activity, new SidebarAdapter.Callbacks() {
            @Override
            public void onEntryClicked(SidebarAdapter.SidebarEntry entry, View view) {
                if (sidebarOrganizeMode) return;
                openSidebarEntry(entry);
            }

            @Override
            public void onHeaderToggle(SidebarAdapter.SidebarEntry entry) {
                boolean collapsed = !sidebarAdapter.isCollapsed(entry.section());
                sidebarAdapter.setCollapsed(entry.section(), collapsed);
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
                Set<String> saved = new HashSet<>(prefs.getStringSet("sidebar_collapsed_sections", Collections.emptySet()));
                if (collapsed) saved.add(entry.section());
                else saved.remove(entry.section());
                prefs.edit().putStringSet("sidebar_collapsed_sections", saved).apply();
            }

            @Override
            public void onEntryStorageLongPressed(SidebarAdapter.SidebarEntry entry, View view) {
                String path = entry.storage() != null ? entry.storage().path : null;
                if (path == null && FAST_ENVIRONMENT_PIN_ID.equals(entry.id())) {
                    File dir = ensureFastEnvironmentDir();
                    if (dir != null) path = dir.getAbsolutePath();
                }
                final String targetPath = path;
                PopupMenus.show(view, menu -> {
                    menu.add(0, R.string.manage_storage, 0, R.string.manage_storage);
                    menu.add(0, R.string.open_location, 1, R.string.open_location);
                }, item -> {
                    if (item.getItemId() == R.string.manage_storage) {
                        activity.runFromDrawer(GravityCompat.START, () ->
                                activity.startActivity(new Intent(activity, StorageManagerActivity.class)));
                    } else if (targetPath != null) {
                        activity.runFromDrawer(GravityCompat.START, () ->
                                activity.loadFolderInPane(new File(targetPath), activity.lastPaneSelected == 1));
                    }
                    return true;
                });
            }

            @Override
            public void onEntryLongPressed(SidebarAdapter.SidebarEntry entry, View view) {
                if (!sidebarOrganizeMode && FAST_ENVIRONMENT_PIN_ID.equals(entry.id())) {
                    ensureFastEnvironmentDir();
                    onEntryStorageLongPressed(entry, view);
                } else if (!sidebarOrganizeMode && entry.type() == SidebarAdapter.EntryType.BOOKMARK) {
                    showSidebarBookmarkMenu(entry, view);
                } else if (!sidebarOrganizeMode && "recycle_bin".equals(entry.id())) {
                    showRecycleBinOptionsDialog();
                } else if (!sidebarOrganizeMode && entry.type() == SidebarAdapter.EntryType.PIN) {
                    showPinMenu(entry, view);
                } else if (!sidebarOrganizeMode && entry.type() == SidebarAdapter.EntryType.TOOL) {
                    ToolRegistry.ToolItem tool = ToolRegistry.findById(activity, entry.id());
                    if (tool != null) {
                        PopupMenus.show(view, menu -> menu.add(R.string.plugin_create_shortcut),
                                item -> {
                                    ToolShortcuts.pin(activity, tool);
                                    return true;
                                });
                    }
                }
            }

            @Override
            public void onEntryDragHandleTouched(SidebarAdapter.SidebarEntry entry, RecyclerView.ViewHolder holder) {
                if (sidebarOrganizeMode && sidebarTouchHelper != null && holder != null
                        && entry != null && entry.type() != SidebarAdapter.EntryType.STORAGE) {
                    sidebarTouchHelper.startDrag(holder);
                }
            }

            @Override
            public void onEntryHideRequested(SidebarAdapter.SidebarEntry entry) {
                if (entry.type() == SidebarAdapter.EntryType.HEADER) {
                    sidebarAdapter.setCollapsed(entry.section(), true);
                    return;
                }
                if (sidebarAdapter.isHidden(entry)) sidebarAdapter.unhideEntry(entry);
                else sidebarAdapter.hideEntry(entry);
                PreferenceManager.getDefaultSharedPreferences(activity).edit()
                        .putStringSet("sidebar_hidden_items", sidebarAdapter.getHiddenItems()).apply();
            }
        });
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        List<String> sectionOrder = new ArrayList<>();
        try {
            List<String> saved = AppGson.get().fromJson(prefs.getString("sidebar_section_order", "[]"),
                    new TypeToken<List<String>>() {}.getType());
            if (saved != null) sectionOrder.addAll(saved);
        } catch (Exception ignored) {
        }
        for (String section : new String[]{"storage", "bookmarks", "tools", "plugins"}) {
            if (!sectionOrder.contains(section)) sectionOrder.add(section);
        }
        if (prefs.getBoolean("sidebar_show_bookmark_groups", false)) {
            for (String group : activity.bookmarkGroups()) {
                String section = "bookmark_group:" + group;
                if (!sectionOrder.contains(section)) sectionOrder.add(section);
            }
        }
        List<String> toolOrder = new ArrayList<>();
        try {
            List<String> saved = AppGson.get().fromJson(prefs.getString("sidebar_tool_order", "[]"),
                    new TypeToken<List<String>>() {}.getType());
            if (saved != null) toolOrder.addAll(saved);
        } catch (Exception ignored) {
        }
        sidebarAdapter.setToolOrder(toolOrder);
        sidebarAdapter.setAddedTools(prefs.getStringSet(
                SidebarToolSelection.PREF_ADDED_TOOLS, Collections.emptySet()));
        sidebarAdapter.setHiddenItems(normalizeHiddenItems(
                prefs.getStringSet("sidebar_hidden_items", Collections.emptySet())));
        Set<String> collapsed = prefs.getStringSet("sidebar_collapsed_sections", Collections.emptySet());
        for (String section : new String[]{"storage", "bookmarks", "tools", "plugins"}) {
            sidebarAdapter.setCollapsedState(section, collapsed.contains(section));
        }
        // Data intentionally NOT loaded here: ensureSidebarData() fills the
        // adapter on first drawer open (async), keeping cold start free of
        // storage stats and PackageManager queries.
        sidebarList.setLayoutManager(new LinearLayoutManager(activity));
        final int sectionGapPx = Math.round(2 * activity.getResources().getDisplayMetrics().density);
        sidebarList.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull android.graphics.Rect outRect, @NonNull View view,
                    @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                int pos = parent.getChildAdapterPosition(view);
                if (pos > 0 && pos < sidebarAdapter.getItemCount()
                        && sidebarAdapter.getItemViewType(pos) == 0) {
                    outRect.top = sectionGapPx;
                }
            }
        });
        sidebarList.setAdapter(sidebarAdapter);
        attachSidebarTouchHelper();
        sidebarRefresh = activity.findViewById(R.id.sidebarRefresh);
        if (sidebarRefresh != null) {
            sidebarRefresh.setOnRefreshListener(() -> {
                refreshSidebar(getSidebarSectionOrder());
                sidebarRefresh.setRefreshing(false);
            });
        }
        ImageButton organizeButton = activity.findViewById(R.id.sidebarOrganizeButton);
        organizeButton.setOnLongClickListener(v -> {
            MpFeedback.show(activity, activity.getString(R.string.organize_sidebar), null);
            return false;
        });
        organizeButton.setOnClickListener(v -> setSidebarOrganizeMode(!sidebarOrganizeMode));
        View.OnClickListener onClickListener = v ->
                activity.runFromDrawer(GravityCompat.START, activity::showSettingsDialog);
        // Fixed Settings entry at the very bottom of the drawer (footer row).
        View settingsFooter = activity.findViewById(R.id.sidebarSettingsFooter);
        if (settingsFooter != null) settingsFooter.setOnClickListener(onClickListener);
        MarqueeTextHelper.configure(activity.findViewById(R.id.sidebarSettingsText));

        ImageButton settingsHideBtn = activity.findViewById(R.id.sidebarSettingsHideButton);
        if (settingsHideBtn != null) {
            settingsHideBtn.setOnClickListener(v -> {
                SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(activity);
                Set<String> hidden = new HashSet<>(p.getStringSet("sidebar_hidden_items", Collections.emptySet()));
                boolean isHidden = hidden.contains("settings");
                if (isHidden) hidden.remove("settings");
                else hidden.add("settings");
                p.edit().putStringSet("sidebar_hidden_items", hidden).apply();
                updateSettingsFooterVisibility(sidebarOrganizeMode);
            });
        }
        updateSettingsFooterVisibility(false);
        updateMinimizedProcessesVisibility();
        registerStorageRefreshReceiver();
    }

    /**
     * Renders or hides the Left-drawer Minimized Processes card depending on
     * {@link UiPrefs#isMinimizedProcessesInLeftMenu} and display mode (grouped card + popup
     * vs individual process rows).
     */
    public void updateMinimizedProcessesVisibility() {
        View card = activity.findViewById(R.id.sidebarMinimizedCard);
        LinearLayout container = activity.findViewById(R.id.sidebarMinimizedContainer);
        if (card == null || container == null) return;

        List<MinimizedEditors.Item> items = MinimizedEditors.getItems();
        minimizedMarqueeViews.clear();
        if (!UiPrefs.isMinimizedProcessesInLeftMenu(activity) || items.isEmpty()) {
            container.removeAllViews();
            card.setVisibility(View.GONE);
            return;
        }

        card.setVisibility(View.VISIBLE);
        container.removeAllViews();

        float density = activity.getResources().getDisplayMetrics().density;
        int pad12 = (int) (12 * density);
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int colorOnSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int colorOnSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);

        TypedValue ripple = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        TypedValue borderlessRipple = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderlessRipple, true);

        if (!UiPrefs.isMinimizedProcessesIndividual(activity)) {
            LinearLayout row = new LinearLayout(activity);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight((int) (48 * density));
            row.setPadding(pad12, pad12, pad12, pad12);
            if (ripple.resourceId != 0) row.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(activity);
            int iconSize = (int) (24 * density);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd((int) (16 * density));
            icon.setLayoutParams(iconLp);
            icon.setImageResource(R.drawable.ic_arrow_up_mt);
            icon.setImageTintList(ColorStateList.valueOf(colorPrimary));
            row.addView(icon);

            TextView title = new MarqueeTextView(activity);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MarqueeTextHelper.configure(title);
            title.setText(R.string.minimized_processes);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            AppFont.applyTo(title);
            title.setTextColor(colorOnSurface);
            MarqueeTextHelper.setActive(title, drawerVisible);
            minimizedMarqueeViews.add(title);
            row.addView(title);

            TextView countTv = new TextView(activity);
            countTv.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            countTv.setText(String.valueOf(items.size()));
            countTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            countTv.setTypeface(null, Typeface.BOLD);
            AppFont.applyTo(countTv);
            countTv.setTextColor(colorOnSurfaceVariant);
            countTv.setPadding((int) (8 * density), 0, (int) (4 * density), 0);
            row.addView(countTv);

            row.setOnClickListener(v ->
                    activity.runFromDrawer(GravityCompat.START, () -> MinimizedEditors.showListDialog(activity)));
            container.addView(row);
            return;
        }

        LinearLayout header = new LinearLayout(activity);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(pad12, (int) (10 * density), pad12, (int) (4 * density));

        TextView headerTitle = new TextView(activity);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerTitle.setText(R.string.minimized_processes);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        headerTitle.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(headerTitle);
        headerTitle.setTextColor(colorPrimary);
        header.addView(headerTitle);

        TextView closeAllTv = new TextView(activity);
        closeAllTv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        closeAllTv.setText(R.string.minimized_close_all);
        closeAllTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        AppFont.applyTo(closeAllTv);
        closeAllTv.setTextColor(colorOnSurfaceVariant);
        closeAllTv.setMinimumHeight((int) (48 * density));
        closeAllTv.setPadding((int) (12 * density), (int) (2 * density), (int) (12 * density), (int) (2 * density));
        if (ripple.resourceId != 0) closeAllTv.setBackgroundResource(ripple.resourceId);
        closeAllTv.setOnClickListener(v -> {
            MinimizedEditors.closeAll();
            updateMinimizedProcessesVisibility();
        });
        header.addView(closeAllTv);
        container.addView(header);

        for (MinimizedEditors.Item item : items) {
            LinearLayout row = new LinearLayout(activity);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight((int) (48 * density));
            row.setPadding(pad12, (int) (4 * density), (int) (4 * density), (int) (4 * density));
            if (ripple.resourceId != 0) row.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(activity);
            int iconSize = (int) (20 * density);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd((int) (12 * density));
            icon.setLayoutParams(iconLp);
            icon.setImageResource(R.drawable.ic_arrow_up_mt);
            icon.setImageTintList(ColorStateList.valueOf(colorPrimary));
            row.addView(icon);

            TextView title = new MarqueeTextView(activity);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MarqueeTextHelper.configure(title);
            title.setText(item.title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            AppFont.applyTo(title);
            title.setTextColor(colorOnSurface);
            MarqueeTextHelper.setActive(title, drawerVisible);
            minimizedMarqueeViews.add(title);
            row.addView(title);

            ImageButton closeBtn = new ImageButton(activity);
            int btnSize = (int) (48 * density);
            closeBtn.setLayoutParams(new LinearLayout.LayoutParams(btnSize, btnSize));
            int btnPad = (int) (12 * density);
            closeBtn.setPadding(btnPad, btnPad, btnPad, btnPad);
            closeBtn.setImageResource(R.drawable.close_24px);
            closeBtn.setImageTintList(ColorStateList.valueOf(colorOnSurfaceVariant));
            closeBtn.setContentDescription(activity.getString(R.string.close));
            if (borderlessRipple.resourceId != 0) closeBtn.setBackgroundResource(borderlessRipple.resourceId);
            closeBtn.setOnClickListener(v -> {
                MinimizedEditors.closeItem(item);
                updateMinimizedProcessesVisibility();
            });
            row.addView(closeBtn);

            row.setOnClickListener(v ->
                    activity.runFromDrawer(GravityCompat.START, () -> {
                        MinimizedEditors.restore(activity, item);
                        activity.refreshMinimizedProcessesUi();
                    }));
            container.addView(row);
        }
    }

    public void setDrawerVisible(boolean visible) {
        drawerVisible = visible;
        if (sidebarAdapter != null) {
            sidebarAdapter.setMarqueeActive(visible, sidebarList);
        }
        TextView settingsText = activity.findViewById(R.id.sidebarSettingsText);
        MarqueeTextHelper.setActive(settingsText, visible);
        for (TextView tv : minimizedMarqueeViews) {
            MarqueeTextHelper.setActive(tv, visible);
        }
    }

    private void updateSettingsFooterVisibility(boolean organizeMode) {
        View card = activity.findViewById(R.id.sidebarSettingsCard);
        if (card == null) return;
        SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(activity);
        Set<String> hidden = p.getStringSet("sidebar_hidden_items", Collections.emptySet());
        boolean isHidden = hidden != null && hidden.contains("settings");

        if (organizeMode) {
            card.setVisibility(View.VISIBLE);
            card.setAlpha(isHidden ? 0.7f : 1.0f);
            ImageButton hideBtn = activity.findViewById(R.id.sidebarSettingsHideButton);
            if (hideBtn != null) {
                hideBtn.setVisibility(View.VISIBLE);
                hideBtn.setContentDescription(activity.getString(isHidden ? R.string.restore_sidebar_item : R.string.hide));
            }
            TextView text = activity.findViewById(R.id.sidebarSettingsText);
            if (text != null) {
                text.setEnabled(!isHidden);
                text.setAlpha(isHidden ? 0.55f : 1.0f);
            }
            View icon = activity.findViewById(R.id.sidebarSettingsFooter);
            if (icon instanceof ViewGroup vg && vg.getChildCount() > 0) {
                View iconView = vg.getChildAt(0);
                if (iconView instanceof ImageView iv) {
                    iv.setImageResource(isHidden ? R.drawable.visibility_off_24px : R.drawable.baseline_settings_24);
                    iv.setEnabled(!isHidden);
                    iv.setAlpha(isHidden ? 0.55f : 1.0f);
                }
            }
        } else {
            card.setVisibility(isHidden ? View.GONE : View.VISIBLE);
            card.setAlpha(1.0f);
            ImageButton hideBtn = activity.findViewById(R.id.sidebarSettingsHideButton);
            if (hideBtn != null) hideBtn.setVisibility(View.GONE);
            TextView text = activity.findViewById(R.id.sidebarSettingsText);
            if (text != null) {
                text.setEnabled(true);
                text.setAlpha(1.0f);
            }
            View icon = activity.findViewById(R.id.sidebarSettingsFooter);
            if (icon instanceof ViewGroup vg && vg.getChildCount() > 0) {
                View iconView = vg.getChildAt(0);
                if (iconView instanceof ImageView iv) {
                    iv.setImageResource(R.drawable.baseline_settings_24);
                    iv.setEnabled(true);
                    iv.setAlpha(1.0f);
                }
            }
        }
    }

    private void attachSidebarTouchHelper() {
        final float density = activity.getResources().getDisplayMetrics().density;
        sidebarTouchHelper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                if (!sidebarOrganizeMode || sidebarAdapter == null) return 0;
                SidebarAdapter.SidebarEntry entry = sidebarAdapter.getEntry(viewHolder.getBindingAdapterPosition());
                if (entry == null || entry.type() == SidebarAdapter.EntryType.STORAGE) return 0;
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean canDropOver(@NonNull RecyclerView recyclerView,
                                       @NonNull RecyclerView.ViewHolder current,
                                       @NonNull RecyclerView.ViewHolder target) {
                if (sidebarAdapter == null) return false;
                return sidebarAdapter.canDragMove(
                        sidebarAdapter.getEntry(current.getBindingAdapterPosition()),
                        sidebarAdapter.getEntry(target.getBindingAdapterPosition()));
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                if (sidebarAdapter == null) return false;
                return sidebarAdapter.dragMoveEntry(
                        viewHolder.getBindingAdapterPosition(),
                        target.getBindingAdapterPosition());
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return sidebarOrganizeMode;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView,
                                                    int viewSize, int viewSizeOutOfBounds,
                                                    int totalSize, long msSinceStartScroll) {
                return ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(
                        viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    SidebarAdapter.SidebarEntry entry = sidebarAdapter != null
                            ? sidebarAdapter.getEntry(viewHolder.getBindingAdapterPosition()) : null;
                    activeDragType = entry != null ? entry.type() : null;
                    activeDragSection = entry != null ? entry.section() : null;
                    Haptics.perform(viewHolder.itemView, Haptics.Event.LONG_PRESS);
                    viewHolder.itemView.setElevation(8f * density);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setElevation(0f);
                SidebarAdapter.EntryType type = activeDragType;
                String section = activeDragSection;
                activeDragType = null;
                activeDragSection = null;
                persistSidebarOrderAfterDrag(type, section);
            }
        });
        sidebarTouchHelper.attachToRecyclerView(sidebarList);
    }

    private void persistSidebarOrderAfterDrag(SidebarAdapter.EntryType type, String section) {
        if (sidebarAdapter == null || type == null) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        if (type == SidebarAdapter.EntryType.HEADER) {
            prefs.edit().putString("sidebar_section_order", AppGson.get().toJson(sidebarAdapter.getSectionOrder())).apply();
        } else if (type == SidebarAdapter.EntryType.PIN) {
            SidebarPins.saveOrder(activity, filterUserPinnedIds(sidebarAdapter.getPinnedOrderIds()));
        } else if (type == SidebarAdapter.EntryType.TOOL) {
            prefs.edit().putString("sidebar_tool_order", AppGson.get().toJson(sidebarAdapter.getToolOrder())).apply();
        } else if (type == SidebarAdapter.EntryType.BOOKMARK && section != null) {
            String groupKey = "bookmarks".equals(section)
                    ? "bookmarks"
                    : (section.startsWith("bookmark_group:") ? section.substring("bookmark_group:".length()) : null);
            if (groupKey != null) {
                activity.saveBookmarkOrder(groupKey, sidebarAdapter.getBookmarkListForGroup(groupKey));
            }
        }
    }

    private void setSidebarOrganizeMode(boolean enabled) {
        sidebarOrganizeMode = enabled;
        if (sidebarAdapter != null) sidebarAdapter.setOrganizeMode(enabled);
        if (sidebarRefresh != null) {
            sidebarRefresh.setRefreshing(false);
            sidebarRefresh.setEnabled(!enabled);
        }
        if (sidebarList != null) {
            sidebarList.setAlpha(1.0f);
        }
        if (!enabled) {
            activeDragType = null;
            activeDragSection = null;
        }
        ImageButton organizeButton = activity.findViewById(R.id.sidebarOrganizeButton);
        if (organizeButton != null) {
            organizeButton.setImageResource(enabled ? R.drawable.baseline_check_circle_24 : R.drawable.edit_24px);
            String msg = activity.getString(enabled ? R.string.organize_sidebar : R.string.done_organizing_sidebar);
            organizeButton.setContentDescription(msg);
        }
        updateSettingsFooterVisibility(enabled);
        if (drawerVisible && sidebarAdapter != null) {
            sidebarAdapter.setMarqueeActive(true, sidebarList);
        }
    }

    public void exitOrganizeModeIfActive() {
        if (sidebarOrganizeMode) {
            setSidebarOrganizeMode(false);
        }
    }

    public List<String> getSidebarSectionOrder() {
        List<String> order = new ArrayList<>();
        try {
            List<String> saved = AppGson.get().fromJson(PreferenceManager.getDefaultSharedPreferences(activity)
                    .getString("sidebar_section_order", "[]"), new TypeToken<List<String>>() {}.getType());
            if (saved != null) order.addAll(saved);
        } catch (Exception ignored) {
        }
        for (String section : new String[]{"storage", "bookmarks", "tools", "plugins"}) {
            if (!order.contains(section)) order.add(section);
        }
        if (PreferenceManager.getDefaultSharedPreferences(activity)
                .getBoolean("sidebar_show_bookmark_groups", false)) {
            for (String group : activity.bookmarkGroups()) {
                String section = "bookmark_group:" + group;
                if (!order.contains(section)) order.add(section);
            }
        }
        return order;
    }

    public void refreshSidebar(List<String> sectionOrder) {
        if (sidebarAdapter == null || !sidebarDataReady) return;
        try {
            SidebarData data = loadSidebarData(sectionOrder);
            if (data == null) return;
            bindSidebarData(data);
        } catch (Exception ignored) {
        }
    }

    /**
     * Surprise-arrival refresh (resume, media broadcast, root probe): same as
     * {@link #refreshSidebar} but the I/O runs off the main thread. Explicit
     * user actions (pull-to-refresh, organize) keep the synchronous variant.
     */
    public void refreshSidebarAsync(List<String> sectionOrder) {
        if (sidebarAdapter == null || !sidebarDataReady) return;
        AppExecutors.io().execute(() -> {
            final SidebarData data;
            try {
                data = loadSidebarData(sectionOrder);
            } catch (Exception ignored) {
                return;
            }
            if (data == null) return;
            try {
                activity.handler.post(() -> {
                    try {
                        if (sidebarAdapter == null || activity.isFinishing() || activity.isDestroyed()) return;
                        bindSidebarData(data);
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * First-open path: marks data ready immediately (coalescing concurrent
     * triggers), gathers everything off the main thread, then binds on it.
     * The drawer opens right away; rows populate moments later.
     */
    public void ensureSidebarData() {
        if (sidebarAdapter == null || sidebarDataReady) return;
        sidebarDataReady = true;
        AppExecutors.io().execute(() -> {
            try {
                // Warm the plugin caches off-main so the bind below rarely
                // hits PackageManager on the UI thread.
                try {
                    ExternalActions.sidebarEntries(activity);
                } catch (Exception ignored) {
                }
                try {
                    ExtensionRegistry.sidebarActions();
                } catch (Exception ignored) {
                }
            } catch (Exception ignored) {
            }
            final SidebarData data;
            try {
                data = loadSidebarData(getSidebarSectionOrder());
            } catch (Exception ignored) {
                return;
            }
            if (data == null) return;
            try {
                activity.handler.post(() -> {
                    try {
                        if (sidebarAdapter == null || activity.isFinishing() || activity.isDestroyed()) return;
                        bindSidebarData(data);
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Applies a freshly gathered snapshot on the main thread. Tool order,
     * hidden items and explicitly added tools are re-read with the rest of
     * the data so changes made in the Tools Hub (add/remove/reorder) are
     * picked up when the user returns here.
     */
    private void bindSidebarData(SidebarData data) {
        sidebarAdapter.setToolOrder(data.toolOrder);
        sidebarAdapter.setAddedTools(data.addedTools);
        sidebarAdapter.setHiddenItems(data.hiddenItems);
        sidebarAdapter.setBuiltinBookmarks(data.builtinBookmarks);
        sidebarAdapter.setHideSectionHeaders(data.hideSectionHeaders);
        sidebarAdapter.setData(data.order, data.showBookmarks, data.showGroups,
                data.storage, data.bookmarks, data.groups, data.labels,
                data.showPlugins);
        sidebarAdapter.setPinned(data.pinned);
        updateMinimizedProcessesVisibility();
    }

    /** Raw sidebar inputs; safe on any thread, never touches views. */
    private SidebarData loadSidebarData(List<String> sectionOrder) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        SidebarData data = new SidebarData();
        data.order = sectionOrder;
        List<String> toolOrder = new ArrayList<>();
        try {
            List<String> saved = AppGson.get().fromJson(prefs.getString("sidebar_tool_order", "[]"),
                    new TypeToken<List<String>>() {}.getType());
            if (saved != null) toolOrder.addAll(saved);
        } catch (Exception ignored) {
        }
        data.toolOrder = toolOrder;
        data.addedTools = prefs.getStringSet(SidebarToolSelection.PREF_ADDED_TOOLS, Collections.emptySet());
        data.hiddenItems = normalizeHiddenItems(prefs.getStringSet("sidebar_hidden_items", Collections.emptySet()));
        try {
            data.showBookmarks = prefs.getBoolean("sidebar_show_bookmarks", true);
        } catch (Exception ignored) {
            data.showBookmarks = true;
        }
        try {
            data.showGroups = prefs.getBoolean("sidebar_show_bookmark_groups", false);
        } catch (Exception ignored) {
            data.showGroups = false;
        }
        try {
            data.showPlugins = prefs.getBoolean("sidebar_show_plugins", false);
        } catch (Exception ignored) {
            data.showPlugins = true;
        }
        try {
            data.hideSectionHeaders = prefs.getBoolean("sidebar_hide_section_headers", false);
        } catch (Exception ignored) {
            data.hideSectionHeaders = false;
        }
        data.groups = new LinkedHashMap<>();
        try {
            for (String group : activity.bookmarkGroups()) data.groups.put(group, activity.groupBookmarks(group));
        } catch (Exception ignored) {
        }
        data.storage = new ArrayList<>();
        try {
            List<StorageUtil.StorageInfo> infos = StorageUtil.getStorageInfos(activity);
            if (infos != null) data.storage = infos;
        } catch (Exception ignored) {
        }
        data.bookmarks = new ArrayList<>();
        try {
            ArrayList<File> marks = activity.getBookmarks();
            if (marks != null) data.bookmarks = marks;
        } catch (Exception ignored) {
        }
        data.labels = new LinkedHashMap<>();
        try {
            Map<String, String> labels = activity.bookmarkLabels();
            if (labels != null) data.labels.putAll(labels);
        } catch (Exception ignored) {
        }
        // Pinned provider locations and FTP profiles, shown after the volumes.
        // Resolves names here: this runs on the sidebar-load background thread,
        // where the DocumentsContract lookup is allowed.
        data.builtinBookmarks = new ArrayList<>();
        SidebarAdapter.SidebarEntry fastEnv = fastEnvironmentBookmark();
        if (fastEnv != null) data.builtinBookmarks.add(fastEnv);
        data.pinned = new ArrayList<>();
        Map<String, NetworkProfile> networkProfiles = new LinkedHashMap<>();
        try {
            for (NetworkProfile profile : new NetworkProfileStore(activity).load()) networkProfiles.put(profile.pinId(), profile);
        } catch (Exception ignored) { /* Keystore failures must not hide local/provider storage. */ }
        Map<String, FtpProfile> ftpProfiles = new LinkedHashMap<>();
        try {
            for (FtpProfile profile : activity.getFtp().clientProfiles())
                ftpProfiles.put(profile.getName(), profile);
        } catch (Exception ignored) {}
        try {
            Map<String, String> customLabels = SidebarPins.getLabels(activity);
            for (String pin : SidebarPins.get(activity)) {
                if (pin.startsWith(SidebarPins.SAF_PREFIX)) {
                    String uri = pin.substring(SidebarPins.SAF_PREFIX.length());
                    String label = customLabels.get(pin);
                    if (label == null || label.isEmpty()) {
                        try {
                            label = DocumentsBrowserActivity.treeDisplayName(activity, Uri.parse(uri));
                        } catch (Exception ignored) {
                            label = uri;
                        }
                    }
                    if (label == null || label.isEmpty()) label = uri;
                    data.pinned.add(new SidebarAdapter.SidebarEntry(SidebarAdapter.EntryType.PIN,
                            "storage", pin, label, R.drawable.folder_24px, null, null));
                } else if (pin.startsWith(SidebarPins.FTP_PREFIX)) {
                    String name = pin.substring(SidebarPins.FTP_PREFIX.length());
                    FtpProfile profile = ftpProfiles.get(name);
                    if (profile != null) data.pinned.add(networkPin(pin, name, "FTP",
                            activity.getFtp().spaceForProfile(profile), activity.getFtp().hasCheckedSpace(profile)));
                } else if (pin.startsWith(SidebarPins.SFTP_PREFIX) || pin.startsWith(SidebarPins.WEBDAV_PREFIX)
                        || pin.startsWith(SidebarPins.SMB_PREFIX)) {
                    NetworkProfile profile = networkProfiles.get(pin);
                    if (profile != null) data.pinned.add(networkPin(pin, profile.name,
                            profile.protocol.equals("smb") ? "SMB" : profile.protocol.equals("sftp") ? "SFTP" : "WebDAV",
                            activity.getNetwork().spaceForProfile(profile),
                            activity.getNetwork().hasCheckedSpace(profile)));
                }
            }
        } catch (Exception ignored) {
        }
        return data;
    }

    private SidebarAdapter.SidebarEntry networkPin(String id, String name, String protocol, RemoteSpace space, boolean checked) {
        StorageUtil.StorageInfo info = new StorageUtil.StorageInfo();
        info.name = name;
        info.path = id; // An identifier, never a local filesystem path.
        info.totalBytes = space == null ? -1 : space.totalBytes;
        info.usedBytes = space == null ? -1 : space.usedBytes;
        info.freeBytes = space == null ? -1 : space.freeBytes;
        if (checked) info.description = activity.getString(R.string.network_storage_unavailable, protocol);
        else info.description = "";
        return new SidebarAdapter.SidebarEntry(SidebarAdapter.EntryType.PIN, "storage", id,
                name, R.drawable.cloud_download_24px, null, info);
    }

    private File ensureFastEnvironmentDir() {
        File dir = activity.getCodeCacheDir();
        if (dir == null) {
            File cache = activity.getCacheDir();
            dir = cache != null ? new File(cache.getParentFile(), "code_cache") : null;
        }
        if (dir != null && !dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private SidebarAdapter.SidebarEntry fastEnvironmentBookmark() {
        File dir = ensureFastEnvironmentDir();
        if (dir == null) return null;
        String title = activity.getString(R.string.fast_environment);
        return new SidebarAdapter.SidebarEntry(
                SidebarAdapter.EntryType.BOOKMARK,
                "bookmarks",
                FAST_ENVIRONMENT_PIN_ID,
                title,
                R.drawable.folder_24px,
                dir,
                null);
    }

    /** Moves a legacy Fast Environment hide key from the old PIN type to the bookmark type. */
    static Set<String> normalizeHiddenItems(Set<String> items) {
        Set<String> normalized = new HashSet<>();
        if (items == null) return normalized;
        for (String item : items) {
            if (item == null) continue;
            if (("PIN\u0001" + FAST_ENVIRONMENT_PIN_ID).equals(item)) {
                normalized.add("BOOKMARK\u0001" + FAST_ENVIRONMENT_PIN_ID);
            } else {
                normalized.add(item);
            }
        }
        return normalized;
    }

    static List<String> filterUserPinnedIds(List<String> ids) {
        List<String> filtered = new ArrayList<>();
        if (ids == null) return filtered;
        for (String id : ids) {
            if (id != null && !id.isEmpty() && !FAST_ENVIRONMENT_PIN_ID.equals(id)) {
                filtered.add(id);
            }
        }
        return filtered;
    }

    private static final class SidebarData {
        List<String> order;
        List<String> toolOrder;
        Set<String> addedTools;
        Set<String> hiddenItems;
        boolean showBookmarks;
        boolean showGroups;
        boolean showPlugins = true;
        boolean hideSectionHeaders;
        List<StorageUtil.StorageInfo> storage;
        List<File> bookmarks;
        Map<String, List<File>> groups;
        Map<String, String> labels;
        List<SidebarAdapter.SidebarEntry> builtinBookmarks;
        List<SidebarAdapter.SidebarEntry> pinned;
    }

    private void openSidebarEntry(SidebarAdapter.SidebarEntry entry) {
        if (sidebarOrganizeMode) return;
        if (entry == null || entry.type() == SidebarAdapter.EntryType.HEADER) return;
        activity.runFromDrawer(GravityCompat.START, () -> {
            if (FAST_ENVIRONMENT_PIN_ID.equals(entry.id())) {
                showFastEnvironmentDialog();
            } else if (entry.type() == SidebarAdapter.EntryType.STORAGE) {
                activity.loadFolderInPaneAsync(new File(entry.storage().path), activity.lastPaneSelected == 1, true);
            } else if (entry.type() == SidebarAdapter.EntryType.BOOKMARK) {
                File file = entry.file();
                activity.loadFolderInPaneAsync(file.isFile() ? file.getParentFile() : file, activity.lastPaneSelected == 1, true);
            } else if (entry.type() == SidebarAdapter.EntryType.PIN) {
                openPinnedEntry(entry.id());
            } else {
                openSidebarTool(entry.id());
            }
        });
    }

    private boolean openPinnedEntry(String id) {
        if (id == null) return false;
        if (FAST_ENVIRONMENT_PIN_ID.equals(id)) {
            File dir = ensureFastEnvironmentDir();
            if (dir != null) {
                activity.loadFolderInPaneAsync(dir, activity.lastPaneSelected == 1, true);
                return true;
            }
            return false;
        }
        if (id.startsWith(SidebarPins.SAF_PREFIX)) {
            activity.openSafTree(id.substring(SidebarPins.SAF_PREFIX.length()));
            return true;
        }
        if (id.startsWith(SidebarPins.FTP_PREFIX)) {
            activity.getFtp().connectProfile(id.substring(SidebarPins.FTP_PREFIX.length()),
                    activity.lastPaneSelected == 1);
            return true;
        }
        if (id.startsWith(SidebarPins.SFTP_PREFIX)
                || id.startsWith(SidebarPins.WEBDAV_PREFIX)
                || id.startsWith(SidebarPins.SMB_PREFIX)) {
            activity.getNetwork().connectProfile(id, activity.lastPaneSelected == 1);
            return true;
        }
        return false;
    }

    private void showFastEnvironmentDialog() {
        File dir = ensureFastEnvironmentDir();
        if (dir == null) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        DialogUtil.showHorizontal(builder
                .setTitle(R.string.fast_environment)
                .setMessage(R.string.fast_environment_explanation)
                .setPositiveButton(R.string.open_in_pane, (d, w) ->
                        activity.loadFolderInPaneAsync(dir, activity.lastPaneSelected == 1, true))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Executes any Left-Menu shortcut target encoded via {@link io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts}. */
    public boolean executeShortcut(String payload) {
        if (payload == null || payload.isEmpty()) return false;
        if (io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.LEFT_EXPAND_PAYLOAD.equals(payload)) {
            activity.openSidebarDrawer();
            return true;
        }
        String storagePath = io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.LEFT_STORAGE_PREFIX);
        if (storagePath != null) {
            activity.loadFolderInPaneAsync(new File(storagePath), activity.lastPaneSelected == 1, true);
            return true;
        }
        String bookmarkPath = io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.LEFT_BOOKMARK_PREFIX);
        if (bookmarkPath != null) {
            File target = new File(bookmarkPath);
            activity.loadFolderInPaneAsync(target.isFile() ? target.getParentFile() : target,
                    activity.lastPaneSelected == 1, true);
            return true;
        }
        String pinId = io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.LEFT_PIN_PREFIX);
        if (pinId != null) {
            if (!openPinnedEntry(pinId)) {
                MpFeedback.show(activity, activity.getString(R.string.shortcut_action_unavailable), null);
            }
            return true;
        }
        String toolId = io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.LEFT_TOOL_PREFIX);
        if (toolId != null) {
            if (!openSidebarToolChecked(toolId)) {
                MpFeedback.show(activity, activity.getString(R.string.shortcut_action_unavailable), null);
            }
            return true;
        }
        return false;
    }

    /** Long-press on a pinned row: edit, move, shortcut, unpin, or manage providers. */
    private void showPinMenu(SidebarAdapter.SidebarEntry entry, View view) {
        String id = entry.id();
        if (id == null) return;
        Haptics.perform(view, Haptics.Event.LONG_PRESS);
        List<String> pins = SidebarPins.get(activity);
        boolean pinnedNow = pins.contains(id);
        boolean isSaf = id.startsWith(SidebarPins.SAF_PREFIX);

        PopupMenus.show(view, menu -> {
        int order = 0;
        if (isSaf) {
            menu.add(0, 2, order++, R.string.edit).setIcon(R.drawable.edit_24px);
            if (pins.size() > 1) {
                menu.add(0, 3, order++, R.string.move).setIcon(R.drawable.drag_handle_24px);
            }
            if (pins.indexOf(id) > 0) {
                menu.add(0, 4, order++, R.string.move_to_top).setIcon(R.drawable.ic_arrow_up_mt);
            }
            menu.add(0, 5, order++, R.string.plugin_create_shortcut).setIcon(R.drawable.baseline_open_in_new_24);
            if (pinnedNow) {
                menu.add(0, 1, order++, R.string.unpin_from_sidebar).setIcon(R.drawable.keep_24px);
            }
            menu.add(0, 6, order, R.string.sidebar_documents).setIcon(R.drawable.folder_24px);
        } else {
            menu.add(0, 2, order++, R.string.edit).setIcon(R.drawable.edit_24px);
            if (pins.size() > 1) {
                menu.add(0, 3, order++, R.string.move).setIcon(R.drawable.drag_handle_24px);
            }
            if (pins.indexOf(id) > 0) {
                menu.add(0, 4, order++, R.string.move_to_top).setIcon(R.drawable.ic_arrow_up_mt);
            }
            if (pinnedNow) {
                menu.add(0, 1, order, R.string.unpin_from_sidebar).setIcon(R.drawable.keep_24px);
            }
        }
        }, item -> {
            Haptics.perform(view, Haptics.Event.ACTION);
            int itemId = item.getItemId();
            if (itemId == 1) {
                SidebarPins.remove(activity, id);
                refreshSidebarAsync(getSidebarSectionOrder());
                return true;
            }
            if (itemId == 2) {
                if (isSaf) {
                    showEditPinLabelDialog(id, entry.label());
                } else if (id.startsWith(SidebarPins.FTP_PREFIX)) {
                    activity.runFromDrawer(GravityCompat.START, () ->
                            activity.getNetwork().editFtpProfile(id.substring(SidebarPins.FTP_PREFIX.length())));
                } else {
                    activity.runFromDrawer(GravityCompat.START, () ->
                            activity.getNetwork().editProfile(id));
                }
                return true;
            }
            if (itemId == 3) {
                showPinnedReorderDialog();
                return true;
            }
            if (itemId == 4) {
                if (SidebarPins.moveToTop(activity, id)) {
                    refreshSidebarAsync(getSidebarSectionOrder());
                }
                return true;
            }
            if (itemId == 5 && isSaf) {
                Uri treeUri = Uri.parse(id.substring(SidebarPins.SAF_PREFIX.length()));
                activity.runFromDrawer(GravityCompat.START, () ->
                        new BookmarkShortcutDialog(activity, SafFs.treeRoot(treeUri), entry.label()).show());
                return true;
            }
            if (itemId == 6 && isSaf) {
                activity.runFromDrawer(GravityCompat.START, () ->
                        activity.startActivity(new Intent(activity, DocumentsBrowserActivity.class)));
                return true;
            }
            return false;
        });
    }

    private void showEditPinLabelDialog(String pinId, String currentLabel) {
        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();
        TextInputLayout labelField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.name), null, false);
        EditText input = labelField.getEditText();
        if (input == null) return;
        input.setSingleLine(true);
        if (currentLabel != null) {
            input.setText(currentLabel);
            input.setSelection(currentLabel.length());
        }

        builder
                .setTitle(R.string.edit)
                .setView(labelField)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String next = input.getText() == null ? "" : input.getText().toString().trim();
                    SidebarPins.setCustomLabel(activity, pinId, next);
                    refreshSidebarAsync(getSidebarSectionOrder());
                })
                .setNeutralButton(R.string.reset, (d, w) -> {
                    SidebarPins.setCustomLabel(activity, pinId, null);
                    refreshSidebarAsync(getSidebarSectionOrder());
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showPinnedReorderDialog() {
        List<SidebarAdapter.SidebarEntry> rows = new ArrayList<>();
        if (sidebarAdapter != null) {
            for (int i = 0; i < sidebarAdapter.getItemCount(); i++) {
                SidebarAdapter.SidebarEntry se = sidebarAdapter.getEntry(i);
                if (se != null && se.type() == SidebarAdapter.EntryType.PIN
                        && !FAST_ENVIRONMENT_PIN_ID.equals(se.id())) rows.add(se);
            }
        }
        if (rows.size() <= 1) return;

        final float density = activity.getResources().getDisplayMetrics().density;
        RecyclerView rv = new RecyclerView(activity);
        rv.setLayoutManager(new LinearLayoutManager(activity));
        rv.setClipToPadding(false);
        int pad = (int) (12 * density);
        rv.setPadding(pad, pad, pad, pad);

        class PinVH extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView name;
            final ImageView handle;

            PinVH(View itemView) {
                super(itemView);
                icon = itemView.findViewById(R.id.bookmarkIcon);
                name = itemView.findViewById(R.id.bookmarkName);
                handle = itemView.findViewById(R.id.bookmarkDragHandle);
            }
        }

        class PinAdapter extends RecyclerView.Adapter<PinVH> {
            @NonNull
            @Override
            public PinVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View view = activity.getLayoutInflater().inflate(R.layout.item_bookmark, parent, false);
                return new PinVH(view);
            }

            @Override
            public void onBindViewHolder(@NonNull PinVH holder, int position) {
                SidebarAdapter.SidebarEntry entry = rows.get(position);
                holder.name.setText(entry.label());
                if (entry.id() != null && entry.id().startsWith(SidebarPins.SAF_PREFIX)) {
                    holder.icon.setColorFilter(null);
                    holder.icon.setImageDrawable(FileIconSpec.FOLDER.drawable(activity));
                } else {
                    holder.icon.setImageResource(entry.icon() != 0 ? entry.icon() : R.drawable.folder_24px);
                }
                holder.handle.setVisibility(View.VISIBLE);
            }

            @Override
            public int getItemCount() {
                return rows.size();
            }
        }

        PinAdapter pinAdapter = new PinAdapter();
        rv.setAdapter(pinAdapter);

        ItemTouchHelper helper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder vh,
                                  @NonNull RecyclerView.ViewHolder target) {
                int from = vh.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from < 0 || to < 0 || from == to) return false;
                Collections.swap(rows, from, to);
                pinAdapter.notifyItemMoved(from, to);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    Haptics.perform(viewHolder.itemView, Haptics.Event.LONG_PRESS);
                    viewHolder.itemView.setElevation(8f * density);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setElevation(0f);
            }
        });
        helper.attachToRecyclerView(rv);

        activity.dialogUtil.getDialogBuilder()
                .setTitle(R.string.reorder_pinned_items)
                .setMessage(R.string.drag_to_reorder)
                .setView(rv)
                .setPositiveButton(R.string.close, null)
                .setOnDismissListener(d -> {
                    List<String> newIds = new ArrayList<>(rows.size());
                    for (SidebarAdapter.SidebarEntry se : rows) {
                        if (se.id() != null) newIds.add(se.id());
                    }
                    SidebarPins.saveOrder(activity, filterUserPinnedIds(newIds));
                    refreshSidebarAsync(getSidebarSectionOrder());
                })
                .show();
    }

    private void openSidebarTool(String id) {
        openSidebarToolChecked(id);
    }

    private boolean openSidebarToolChecked(String id) {
        if (ToolLauncher.open(activity, id)) return true;
        if (id == null) return false;
        if (id.startsWith(SidebarAdapter.PACK_TOOL_PREFIX)) {
            return openPackTool(id.substring(SidebarAdapter.PACK_TOOL_PREFIX.length()));
        } else if (id.startsWith(SidebarToolSelection.CUSTOM_TOOL_PREFIX)) {
            return openCustomTool(id.substring(SidebarToolSelection.CUSTOM_TOOL_PREFIX.length()));
        } else if (id.startsWith("ext:")) {
            return openExternalSidebar(id);
        } else {
            SidebarAction extension = ExtensionRegistry.findSidebar(id);
            if (extension != null) {
                try {
                    extension.open(activity);
                    return true;
                } catch (Exception ignored) {
                }
            }
        }
        return false;
    }

    /** Main-activity-owned dialogs used by the shared hub/shortcut launcher. */
    public boolean openBuiltInTool(String id) {
        switch (id) {
            case "recycle_bin": showRecycleBinDialog(); break;
            case "ftp_server": activity.showFtpServerDialog(); break;
            case "network_client": activity.getNetwork().showConnections(); break;
            case "archive_passwords":
                io.github.abdurazaaqmohammed.ui.common.ArchivePasswordsDialog.show(activity);
                break;
            case "color_picker": activity.openColorPickerTool(); break;
            case "layout": activity.openLayoutInspectorTool(); break;
            default: return false;
        }
        return true;
    }

    /** Launches an installed pack tool in the shared runner activity. */
    private boolean openPackTool(String packAndToolId) {
        int dot = packAndToolId.indexOf('.');
        if (dot <= 0) return false;
        String toolId = packAndToolId.substring(dot + 1);
        ToolPlugin tool = PluginRegistry.findCustom(toolId);
        if (tool == null) return false;
        String title = tool.title(activity);
        if (title == null || title.isEmpty()) title = toolId;
        Intent intent = new Intent(activity, ToolRunnerActivity.class);
        intent.putExtra("tool_id", toolId);
        intent.putExtra("tool_title", title);
        activity.startActivity(intent);
        return true;
    }

    /** Launches a host-registered custom plugin tool added from the hub. */
    private boolean openCustomTool(String pluginId) {
        ToolPlugin tool = PluginRegistry.findCustom(pluginId);
        if (tool == null) return false;
        String title = tool.title(activity);
        if (title == null || title.isEmpty()) title = pluginId;
        Intent intent = new Intent(activity, ToolRunnerActivity.class);
        intent.putExtra("tool_id", pluginId);
        intent.putExtra("tool_title", title);
        activity.startActivity(intent);
        return true;
    }

    /**
     * Launches an external (out-of-process) sidebar plugin after consent.
     * Covers both legacy SIDEBAR_OPEN entries and generic sidebar.footer hook
     * entries: the shared builder picks the entry's own public action plus
     * plugin/hook/contract and theme extras; hook ids carry the stable
     * {@code ext:pkg/pluginId@sidebar.footer} form, so saved drag order and
     * hidden state apply to hook rows like built-ins.
     */
    private boolean openExternalSidebar(String id) {
        try {
            ExternalActions.Entry found = ExternalActions.findById(
                    ExternalActions.sidebarEntries(activity), id);
            if (found == null) return false;
            Intent intent = ExternalActions.intent(activity, found,
                    PluginContracts.ACTION_SIDEBAR_OPEN);
            PluginTrust.ensureTrusted(activity, found.plugin, () -> {
                try {
                    activity.startActivity(intent);
                } catch (Exception ignored) {
                }
            });
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void showSidebarBookmarkMenu(SidebarAdapter.SidebarEntry entry, View anchor) {
        String[] parts = entry.id().split("\\u0001", -1);
        if (parts.length < 3) return;
        int index = activity.findBookmarkIndex(parts[1], parts[2]);
        if (index < 0) return;
        activity.showBookmarkMenu(parts[1], index, anchor);
    }

    public void unregister() {
        try {
            if (storageRefreshReceiver != null) {
                activity.unregisterReceiver(storageRefreshReceiver);
                storageRefreshReceiver = null;
            }
        } catch (Exception ignored) {
        }
    }

    private void registerStorageRefreshReceiver() {
        try {
            if (storageRefreshReceiver != null) return;
            storageRefreshReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    try {
                        refreshSidebarAsync(getSidebarSectionOrder());
                    } catch (Exception ignored) {
                    }
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_MEDIA_MOUNTED);
            filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            filter.addAction(Intent.ACTION_MEDIA_REMOVED);
            filter.addAction(Intent.ACTION_MEDIA_EJECT);
            filter.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL);
            filter.addDataScheme("file");
            if (Build.VERSION.SDK_INT > 32) activity.registerReceiver(storageRefreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else activity.registerReceiver(storageRefreshReceiver, filter);
        } catch (Exception ignored) {
        }
    }

    private int recycleBinSortMode = 0; // 0 = Deletion time (desc), 1 = Modified time (desc), 2 = Name (asc)
    private final SimpleDateFormat recycleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    public void showRecycleBinDialog() {
        List<RecycleBin.Entry> allEntries = RecycleBin.entries(activity);
        List<RecycleBin.Entry> filteredEntries = new ArrayList<>(allEntries);
        Set<RecycleBin.Entry> selectedEntries = new HashSet<>();

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        float density = dialogContext.getResources().getDisplayMetrics().density;
        int pad = (int) (12 * density);
        int rowPadH = (int) (8 * density);
        int rowPadV = (int) (8 * density);
        int cbGap = (int) (4 * density);
        int textGap = (int) (8 * density);

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        // Header view
        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(pad, rowPadV, pad, rowPadV);

        TextView titleText = new TextView(dialogContext);
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setMaxLines(2);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        titleText.setText(activity.getString(R.string.recycle_bin) + " (" + allEntries.size() + ")");
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, activity.getString(R.string.filter));
        header.addView(filterBtn);

        MaterialButton selectionToggleBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_select_all_24, activity.getString(R.string.menu_select_all));
        header.addView(selectionToggleBtn);

        MaterialButton sortBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_sort_24, activity.getString(R.string.sort_by));
        header.addView(sortBtn);

        root.addView(header);

        // Filter / search input row
        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, activity.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        filterField.setStartIconDrawable(R.drawable.baseline_search_24);
        filterField.setPadding(pad, 0, pad, 0);
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, false);

        MaterialButton actionLeftBtn = UiButtons.create(
                dialogContext, activity.getString(R.string.empty_recycle_bin), R.drawable.baseline_delete_24, UiButtons.Variant.OUTLINED);
        android.content.res.ColorStateList defaultLeftText = actionLeftBtn.getTextColors();
        android.content.res.ColorStateList defaultLeftStroke = actionLeftBtn.getStrokeColor();
        UiButtons.applyErrorStyle(actionLeftBtn, true);
        bottomBar.addView(actionLeftBtn);

        MaterialButton actionRightBtn = UiButtons.create(
                dialogContext, activity.getString(R.string.close), 0, UiButtons.Variant.TONAL);
        android.content.res.ColorStateList defaultRightText = actionRightBtn.getTextColors();
        bottomBar.addView(actionRightBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        final RecyclerView.Adapter<?>[] adapterHolder = new RecyclerView.Adapter<?>[1];

        Runnable sortAndRefresh = () -> {
            Collections.sort(filteredEntries, (a, b) -> {
                if (recycleBinSortMode == 0) { // Deletion time (newest first)
                    return Long.compare(b.deletedAt, a.deletedAt);
                } else if (recycleBinSortMode == 1) { // Modified time (newest first)
                    return Long.compare(b.lastModified, a.lastModified);
                } else { // Name (alphabetical)
                    return a.displayName().compareToIgnoreCase(b.displayName());
                }
            });
            if (adapterHolder[0] != null) adapterHolder[0].notifyDataSetChanged();
            if (selectedEntries.isEmpty()) {
                titleText.setText(activity.getString(R.string.recycle_bin) + " (" + filteredEntries.size() + ")");
                actionLeftBtn.setText(activity.getString(R.string.empty_recycle_bin));
                actionLeftBtn.setIconResource(R.drawable.baseline_delete_24);
                UiButtons.applyErrorStyle(actionLeftBtn, true);
                actionRightBtn.setText(activity.getString(R.string.close));
                actionRightBtn.setTextColor(defaultRightText);
                selectionToggleBtn.setIconResource(R.drawable.baseline_select_all_24);
                selectionToggleBtn.setContentDescription(activity.getString(R.string.menu_select_all));
                boolean hasVisible = !filteredEntries.isEmpty();
                selectionToggleBtn.setEnabled(hasVisible);
                selectionToggleBtn.setAlpha(hasVisible ? 1.0f : 0.4f);
            } else {
                titleText.setText(activity.getString(R.string.selected_count, selectedEntries.size()));
                actionLeftBtn.setText(activity.getString(R.string.restore_all));
                actionLeftBtn.setIconResource(R.drawable.baseline_refresh_24);
                actionLeftBtn.setTextColor(defaultLeftText);
                actionLeftBtn.setIconTint(defaultLeftText);
                actionLeftBtn.setStrokeColor(defaultLeftStroke);
                actionRightBtn.setText(activity.getString(R.string.delete_all));
                UiButtons.applyErrorStyle(actionRightBtn, false);
                selectionToggleBtn.setIconResource(R.drawable.ic_close);
                selectionToggleBtn.setContentDescription(activity.getString(R.string.select_none));
                selectionToggleBtn.setEnabled(true);
                selectionToggleBtn.setAlpha(1.0f);
            }
        };

        selectionToggleBtn.setOnClickListener(v -> {
            if (!selectedEntries.isEmpty()) {
                selectedEntries.clear();
                sortAndRefresh.run();
            } else if (!filteredEntries.isEmpty()) {
                selectedEntries.addAll(filteredEntries);
                sortAndRefresh.run();
            }
        });

        selectionToggleBtn.setOnLongClickListener(v -> {
            if (filteredEntries.isEmpty()) {
                return true;
            }
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            for (RecycleBin.Entry entry : filteredEntries) {
                if (!selectedEntries.remove(entry)) {
                    selectedEntries.add(entry);
                }
            }
            sortAndRefresh.run();
            return true;
        });

        sortBtn.setOnClickListener(v -> PopupMenus.show(sortBtn, menu -> {
            menu.add(0, 0, 0, activity.getString(R.string.sort_by_deletion_time));
            menu.add(0, 1, 1, activity.getString(R.string.sort_by_modified_time));
            menu.add(0, 2, 2, activity.getString(R.string.sort_by_name));
        }, item -> {
            recycleBinSortMode = item.getItemId();
            sortAndRefresh.run();
            return true;
        }));

        actionLeftBtn.setOnClickListener(v -> {
            if (!selectedEntries.isEmpty()) {
                // Restore selected
                List<RecycleBin.Entry> toRestore = new ArrayList<>(selectedEntries);
                for (RecycleBin.Entry e : toRestore) {
                    RecycleBin.restoreEntry(activity, e);
                }
                selectedEntries.clear();
                allEntries.clear();
                allEntries.addAll(RecycleBin.entries(activity));
                filterList(searchInput.getText().toString(), allEntries, filteredEntries, adapterHolder[0], dialog, titleText);
                sortAndRefresh.run();
                MpFeedback.show(activity, activity.getString(R.string.restored), null);
            } else {
                // Empty bin
                AlertDialog emptyBinDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.empty_recycle_bin)
                        .setMessage(R.string.empty_recycle_bin_confirm)
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            List<RecycleBin.Entry> toDel = new ArrayList<>(allEntries);
                            deleteBinEntriesAsync(toDel, () -> {
                                selectedEntries.clear();
                                allEntries.clear();
                                allEntries.addAll(RecycleBin.entries(activity));
                                filterList(searchInput.getText().toString(), allEntries, filteredEntries, adapterHolder[0], dialog, titleText);
                                sortAndRefresh.run();
                                if (allEntries.isEmpty()) {
                                    MpFeedback.show(activity, activity.getString(R.string.recycle_bin_emptied), null);
                                }
                            });
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                applyChrome(emptyBinDialog);
            }
        });

        actionRightBtn.setOnClickListener(v -> {
            if (!selectedEntries.isEmpty()) {
                // Delete selected
                AlertDialog deleteSelectionDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.delete_forever)
                        .setMessage(activity.getString(R.string.confirm_delete_f, selectedEntries.size() + " items"))
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            List<RecycleBin.Entry> toDel = new ArrayList<>(selectedEntries);
                            deleteBinEntriesAsync(toDel, () -> {
                                selectedEntries.clear();
                                allEntries.clear();
                                allEntries.addAll(RecycleBin.entries(activity));
                                filterList(searchInput.getText().toString(), allEntries, filteredEntries, adapterHolder[0], dialog, titleText);
                                sortAndRefresh.run();
                                MpFeedback.show(activity, activity.getString(R.string.item_deleted), null);
                            });
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                applyChrome(deleteSelectionDialog);
            } else {
                dialog.dismiss();
            }
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPaddingRelative(rowPadH, rowPadV, rowPadH, rowPadV);

                MaterialCheckBox cb = MpFields.checkBox(dialogContext, null, false, null);
                // The row owns selection; the checkbox only reflects that state.
                cb.setClickable(false);
                cb.setFocusable(false);
                cb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cb.setVisibility(View.GONE);
                cb.setMinWidth(0);
                cb.setMinimumWidth(0);
                cb.setMinHeight(0);
                cb.setMinimumHeight(0);
                cb.setPadding(0, 0, 0, 0);
                LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cbLp.setMarginEnd(cbGap);
                cb.setLayoutParams(cbLp);
                row.addView(cb);

                ImageView icon = new ImageView(dialogContext);
                int iconSize = (int) (32 * density);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
                icon.setLayoutParams(iconLp);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
                textLp.setMarginStart(textGap);
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(false);
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                sub.setTextSize(11);
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                RecycleBin.Entry entry = filteredEntries.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                MaterialCheckBox cb = (MaterialCheckBox) row.getChildAt(0);
                ImageView icon = (ImageView) row.getChildAt(1);
                LinearLayout textCol = (LinearLayout) row.getChildAt(2);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                title.setText(entry.displayName());

                // Subtitle: modified date in supporting text color, deleted date in error color.
                String modStr = recycleDateFormat.format(new Date(entry.lastModified));
                String delStr = recycleDateFormat.format(new Date(entry.deletedAt));
                SpannableStringBuilder ssb = new SpannableStringBuilder();
                int modStart = 0;
                ssb.append(modStr);
                ssb.setSpan(new ForegroundColorSpan(MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, sub.getCurrentTextColor())),
                        modStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.append("    ");
                int delStart = ssb.length();
                ssb.append(delStr);
                ssb.setSpan(new ForegroundColorSpan(MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorError, sub.getCurrentTextColor())),
                        delStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sub.setText(ssb);

                icon.setColorFilter(null);
                icon.setImageDrawable(FileIconSpec.forPath(
                        entry.displayName(), entry.file.isDirectory(), activity.theme).drawable(activity));

                row.setSelected(selectedEntries.contains(entry));
                if (!selectedEntries.isEmpty()) {
                    cb.setVisibility(View.VISIBLE);
                    cb.setChecked(selectedEntries.contains(entry));
                    cb.jumpDrawablesToCurrentState();
                } else {
                    cb.setVisibility(View.GONE);
                }

                row.setOnClickListener(v -> {
                    if (!selectedEntries.isEmpty()) {
                        if (selectedEntries.contains(entry)) {
                            selectedEntries.remove(entry);
                        } else {
                            selectedEntries.add(entry);
                        }
                        sortAndRefresh.run();
                    } else {
                        showRecycleBinItemActions(entry, dialog, () -> {
                            allEntries.clear();
                            allEntries.addAll(RecycleBin.entries(activity));
                            filterList(searchInput.getText().toString(), allEntries, filteredEntries, adapterHolder[0], dialog, titleText);
                            sortAndRefresh.run();
                        });
                    }
                });

                row.setOnLongClickListener(v -> {
                    if (selectedEntries.contains(entry)) {
                        selectedEntries.remove(entry);
                    } else {
                        selectedEntries.add(entry);
                    }
                    sortAndRefresh.run();
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredEntries.size();
            }
        };
        adapterHolder[0] = adapter;
        list.setAdapter(adapter);

        // Apply initial sort (by deletion time desc)
        sortAndRefresh.run();

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                filterList(s.toString(), allEntries, filteredEntries, adapter, dialog, titleText);
                sortAndRefresh.run();
            }
        });

        activity.dialogUtil.styleAlertDialog(dialog);
    }

    private void filterList(String query, List<RecycleBin.Entry> all, List<RecycleBin.Entry> filtered,
                            RecyclerView.Adapter<?> adapter, AlertDialog dialog, TextView titleText) {
        filtered.clear();
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        for (RecycleBin.Entry e : all) {
            if (q.isEmpty() || e.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || (e.originPath != null && e.originPath.toLowerCase(Locale.ROOT).contains(q))) {
                filtered.add(e);
            }
        }
        if (titleText != null) {
            titleText.setText(activity.getString(R.string.recycle_bin) + " (" + filtered.size() + ")");
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void showRecycleBinItemActions(RecycleBin.Entry entry, AlertDialog parentRecycleBinDialog, Runnable onUpdated) {
        String modStr = recycleDateFormat.format(new Date(entry.lastModified));
        String delStr = recycleDateFormat.format(new Date(entry.deletedAt));
        String reasonStr = "overwrite".equals(entry.reason)
                ? activity.getString(R.string.recycle_bin_reason_overwrite)
                : activity.getString(R.string.recycle_bin_reason_delete);

        StringBuilder details = new StringBuilder();
        if (entry.originPath != null && !entry.originPath.isEmpty()) {
            details.append(activity.getString(R.string.deleted_from_x, entry.originPath)).append("\n");
        }
        details.append(activity.getString(R.string.status_label)).append(": ").append(reasonStr).append("\n");
        details.append(activity.getString(R.string.show_last_updated)).append(": ").append(modStr).append("\n");
        details.append(activity.getString(R.string.sort_by_deletion_time)).append(": ").append(delStr);

        AlertDialog itemDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(entry.displayName())
                .setMessage(details.toString())
                .setNeutralButton(R.string.delete, (d, w) -> {
                    d.dismiss();
                    deleteBinEntriesAsync(Collections.singletonList(entry), () -> {
                        MpFeedback.show(activity, activity.getString(R.string.item_deleted), null);
                        if (onUpdated != null) onUpdated.run();
                    });
                })
                .setPositiveButton(R.string.action_jump, (d, w) -> {
                    d.dismiss();
                    if (parentRecycleBinDialog != null && parentRecycleBinDialog.isShowing()) {
                        parentRecycleBinDialog.dismiss();
                    }
                    File binFolder = RecycleBin.binDir(activity);
                    if (binFolder != null && binFolder.exists()) {
                        boolean p1 = activity.lastPaneSelected == 1;
                        activity.loadFolderInPaneAsync(binFolder, p1, true, () -> {
                            activity.handler.postDelayed(() -> activity.highlightAndFocusItem(p1, entry.file.getName()), 150);
                        });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(itemDialog);
    }

    private void deleteBinEntriesAsync(List<RecycleBin.Entry> toDel, Runnable onUiDone) {
        if (toDel == null || toDel.isEmpty()) return;
        ProgressManager pm = new ProgressManager(activity, false);
        pm.setText(activity.getString(R.string.deleting));
        pm.setOperation(R.string.op_deleting);
        pm.setControllable(true);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int total = 0;
            try {
                PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(activity);
                if (backend == PrivilegeManager.Backend.ROOT) {
                    List<String> paths = new ArrayList<>(toDel.size());
                    for (RecycleBin.Entry e : toDel) {
                        if (e != null && e.file != null) paths.add(e.file.getAbsolutePath());
                    }
                    if (!paths.isEmpty()) {
                        List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                                activity, paths, pm.control(), 15_000L);
                        if (stats != null) {
                            long sum = 0L;
                            boolean exact = true;
                            for (DirectoryStats ds : stats) {
                                sum += ds.entries();
                                exact &= ds.complete();
                            }
                            if (exact && sum > 0 && sum <= Integer.MAX_VALUE) {
                                total = (int) sum;
                                pm.setProgress(0, total);
                            }
                        }
                    }
                }
                final int knownTotal = total;
                final boolean entryProgress = backend != PrivilegeManager.Backend.SHIZUKU
                        || PrivilegeManager.Native.isShizukuNativeReady(activity);
                ShellProgress.Listener listener = new ShellProgress.Listener() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone) {
                        if (entryProgress && knownTotal > 0) {
                            pm.setProgress(Math.min(filesDone, knownTotal), knownTotal);
                        }
                    }

                    @Override
                    public void onProgress(int filesDone, long bytesDone, String currentItem) {
                        if (currentItem != null && !currentItem.isEmpty()) {
                            pm.setFile(currentItem);
                            pm.setPaths(currentItem, null);
                        }
                        onProgress(filesDone, bytesDone);
                    }
                };
                RecycleBin.deleteEntries(activity, toDel, listener, pm.control());
                if (knownTotal > 0) pm.setProgress(knownTotal, knownTotal);
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (onUiDone != null) onUiDone.run();
                });
            }
        });
        pm.bindFuture(future);
    }

    private void showRenameBinnedItemDialog(RecycleBin.Entry entry, Runnable onUpdated) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        TextInputLayout nameField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.name), null, false);
        EditText input = nameField.getEditText();
        if (input == null) return;
        input.setText(entry.displayName());
        input.setSingleLine(true);
        input.setSelection(0, entry.displayName().lastIndexOf('.') > 0 ? entry.displayName().lastIndexOf('.') : entry.displayName().length());
        DialogUtil.showHorizontal(builder
                .setTitle(R.string.rename)
                .setView(nameField)
                .setPositiveButton(R.string.rename, (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty() && !newName.equals(entry.displayName())) {
                        if (RecycleBin.renameEntry(activity, entry, newName)) {
                            MpFeedback.show(activity, activity.getString(R.string.renamed), null);
                            if (onUpdated != null) onUpdated.run();
                        } else {
                            MpFeedback.show(activity, activity.getString(R.string.failed), null);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    public void showRecycleBinOptionsDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);

        TextView modeLabel = new TextView(dialogContext);
        modeLabel.setText(activity.getString(R.string.recycle_bin));
        modeLabel.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(modeLabel);
        modeLabel.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 4));
        layout.addView(modeLabel);

        String[] modeChoices = {RecycleBin.MODE_ASK, RecycleBin.MODE_ALWAYS, RecycleBin.MODE_NEVER};
        String[] modeLabels = {
                activity.getString(R.string.ask),
                activity.getString(R.string.always),
                activity.getString(R.string.never)
        };
        String currentMode = RecycleBin.mode(activity);
        int checkedModeIdx = RecycleBin.MODE_ALWAYS.equals(currentMode) ? 1
                : RecycleBin.MODE_NEVER.equals(currentMode) ? 2 : 0;

        RadioGroup modeGroup = new RadioGroup(dialogContext);
        for (int i = 0; i < modeChoices.length; i++) {
            MaterialRadioButton rb = new MaterialRadioButton(dialogContext);
            rb.setText(modeLabels[i]);
            rb.setId(100 + i);
            rb.setMinimumHeight(UiButtons.dp(dialogContext, 48));
            rb.setUseMaterialThemeColors(true);
            AppFont.applyTo(rb);
            if (i == checkedModeIdx) rb.setChecked(true);
            modeGroup.addView(rb);
        }
        modeGroup.setOnCheckedChangeListener((g, checkedId) -> {
            int idx = checkedId - 100;
            if (idx >= 0 && idx < modeChoices.length) {
                RecycleBin.setMode(activity, modeChoices[idx]);
            }
        });
        layout.addView(modeGroup);

        TextView retentionLabel = new TextView(dialogContext);
        retentionLabel.setText(activity.getString(R.string.recycle_bin_retention));
        retentionLabel.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(retentionLabel);
        retentionLabel.setPadding(0, UiButtons.dp(dialogContext, 12), 0, UiButtons.dp(dialogContext, 4));
        layout.addView(retentionLabel);

        int[] dayOptions = {1, 7, 30, 0};
        String[] dayLabels = {
                activity.getString(R.string.days_x, 1),
                activity.getString(R.string.days_x, 7),
                activity.getString(R.string.days_x, 30),
                activity.getString(R.string.forever)
        };
        int currentDays = RecycleBin.retentionDays(activity);
        int checkedDaysIdx = 2; // default 30
        for (int i = 0; i < dayOptions.length; i++) {
            if (dayOptions[i] == currentDays) {
                checkedDaysIdx = i;
                break;
            }
        }

        RadioGroup retentionGroup = new RadioGroup(dialogContext);
        for (int i = 0; i < dayOptions.length; i++) {
            MaterialRadioButton rb = new MaterialRadioButton(dialogContext);
            rb.setText(dayLabels[i]);
            rb.setId(200 + i);
            rb.setMinimumHeight(UiButtons.dp(dialogContext, 48));
            rb.setUseMaterialThemeColors(true);
            AppFont.applyTo(rb);
            if (i == checkedDaysIdx) rb.setChecked(true);
            retentionGroup.addView(rb);
        }
        retentionGroup.setOnCheckedChangeListener((g, checkedId) -> {
            int idx = checkedId - 200;
            if (idx >= 0 && idx < dayOptions.length) {
                RecycleBin.setRetentionDays(activity, dayOptions[idx]);
            }
        });
        layout.addView(retentionGroup);

        MaterialButton purgeBtn = UiButtons.create(
                dialogContext, R.string.recycle_bin_purge_expired, R.drawable.baseline_delete_24, UiButtons.Variant.TONAL);
        UiButtons.applyErrorStyle(purgeBtn, false);
        purgeBtn.setOnClickListener(v -> {
            int purged = RecycleBin.purgeExpired(activity);
            MpFeedback.show(activity, activity.getString(R.string.recycle_bin_purged_x, purged), null);
        });
        LinearLayout.LayoutParams purgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        purgeLp.topMargin = UiButtons.dp(dialogContext, 8);
        layout.addView(purgeBtn, purgeLp);

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(layout);
        DialogUtil.showHorizontal(builder
                .setTitle(R.string.recycle_bin_options)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null));
    }
}
