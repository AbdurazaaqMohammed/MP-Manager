package io.github.abdurazaaqmohammed.feature.files;

import static android.app.Activity.RESULT_OK;


import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Build;
import android.provider.DocumentsContract;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;

import androidx.core.view.GravityCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.reflect.TypeToken;

import android.net.Uri;

import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import io.github.abdurazaaqmohammed.feature.system.SidebarToolSelection;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.views.MarqueeTextView;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.text.AppGson;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.SidebarAdapter;
import io.github.abdurazaaqmohammed.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.ui.system.ToolRunnerActivity;
import io.github.abdurazaaqmohammed.ui.system.DocumentsBrowserActivity;
import io.github.abdurazaaqmohammed.ui.system.ToolLauncher;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;
import io.github.abdurazaaqmohammed.ui.system.ToolShortcuts;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStore;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteSpace;
import io.github.abdurazaaqmohammed.ui.files.RecycleBinActivity;
import io.github.abdurazaaqmohammed.ui.files.RecycleBinDialog;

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

/** Sidebar drawer controller; host operations go through the Host port. */
public class SidebarController {

    /** Host operations the sidebar drawer needs; MainActivity implements it. */
    public interface Host {
        Context hostContext();
        android.os.Handler mainHandler();
        boolean uiAlive();
        int shownPane();
        <T extends View> T hostViewById(int id);
        MaterialAlertDialogBuilder hostDialogBuilder();
        void runFromDrawer(int drawerGravity, Runnable action);
        void launchExternalSetting(Intent intent, java.util.function.Consumer<androidx.activity.result.ActivityResult> callback);
        void openSafTree(String treeUri);
        void openSidebarDrawer();
        void loadFolderInPane(File folder, boolean pane1);
        void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory);
        void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory, Runnable afterBind);
        void reloadCurrentFolder();
        void highlightAndFocusItem(boolean pane1, String name);
        void showSettingsDialog();
        void showFtpServerDialog();
        void openColorPickerTool();
        void openLayoutInspectorTool();
        void refreshMinimizedProcessesUi();
        List<String> bookmarkGroups();
        Map<String, String> bookmarkLabels();
        ArrayList<File> groupBookmarks(String group);
        ArrayList<File> getBookmarks();
        int findBookmarkIndex(String key, String path);
        void showBookmarkMenu(String key, int index, View anchor);
        void saveBookmarkOrder(String key, List<File> ordered);
        io.github.abdurazaaqmohammed.ui.files.FtpController getFtp();
        io.github.abdurazaaqmohammed.feature.files.network.NetworkController getNetwork();
        boolean openToolLauncher(String toolId);
        void pinToolShortcut(ToolRegistry.ToolItem tool);
        void showMinimizedProcessesList();
        void showMenuEditTip();
        void showBookmarkShortcut(File file, String label);
        void showArchivePasswords();
        void ensurePluginTrusted(io.github.abdurazaaqmohammed.plugins.ipc.PluginHost.ExternalPlugin plugin, Runnable onTrusted);
        void showRecycleBinDialog(java.util.function.Consumer<String> onJump, Runnable onChanged);
        androidx.appcompat.app.AppCompatActivity hostActivity();
    }

    /** Built-in hideable bookmark pointing to the app's fast internal {@code code_cache} directory. */
    public static final String FAST_ENVIRONMENT_PIN_ID = "fast_environment";

    private final Host host;
    private SidebarAdapter sidebarAdapter;
    private RecyclerView sidebarList;
    private SwipeRefreshLayout sidebarRefresh;
    private ItemTouchHelper sidebarTouchHelper;
    private boolean sidebarOrganizeMode;
    private SidebarAdapter.EntryType activeDragType;
    private String activeDragSection;
    private BroadcastReceiver storageRefreshReceiver;
    private boolean sidebarDataReady;
    private boolean drawerVisible;
    private final List<TextView> minimizedMarqueeViews = new ArrayList<>();

    public SidebarController(Host host) {
        this.host = host;
    }

    public void setupSidebar() {
        host.hostViewById(R.id.storageContainer).setVisibility(View.GONE);
        sidebarList = host.hostViewById(R.id.sidebarList);
        sidebarAdapter = new SidebarAdapter(host.hostContext(), new SidebarAdapter.Callbacks() {
            @Override
            public void onEntryClicked(SidebarAdapter.SidebarEntry entry, View view) {
                if (sidebarOrganizeMode) {
                    if (entry != null && entry.type() != SidebarAdapter.EntryType.STORAGE
                            && entry.type() != SidebarAdapter.EntryType.HEADER) {
                        onEntryHideRequested(entry);
                    }
                    return;
                }
                openSidebarEntry(entry);
            }

            @Override
            public void onHeaderToggle(SidebarAdapter.SidebarEntry entry) {
                if (sidebarOrganizeMode) {
                    onEntryHideRequested(entry);
                    return;
                }
                boolean collapsed = !sidebarAdapter.isCollapsed(entry.section());
                sidebarAdapter.setCollapsed(entry.section(), collapsed);
                UiStorePort.Store prefs = defaultStore();
                Set<String> saved = new HashSet<>(prefs.getStringSet("sidebar_collapsed_sections", Collections.emptySet()));
                if (collapsed) saved.add(entry.section());
                else saved.remove(entry.section());
                prefs.edit().putStringSet("sidebar_collapsed_sections", saved).apply();
            }

            @Override
            public void onStorageHeaderLongPressed(View view) {
                showStorageHeaderMenu(view);
            }

            @Override
            public void onEntryStorageLongPressed(SidebarAdapter.SidebarEntry entry, View view) {
                String path = entry.storage() != null ? entry.storage().path : null;
                if (path == null && FAST_ENVIRONMENT_PIN_ID.equals(entry.id())) {
                    File dir = ensureFastEnvironmentDir();
                    if (dir != null) path = dir.getAbsolutePath();
                }
                final String targetPath = path;
                final StorageUtil.StorageInfo storageInfo = entry.storage();
                PopupMenus.show(view, menu -> {
                    menu.add(0, R.string.add_storage, 0, R.string.add_storage);
                    menu.add(0, R.string.manage_storage, 1, R.string.manage_storage);
                    menu.add(0, R.string.open_location, 2, R.string.open_location);
                    menu.add(0, R.string.sidebar_documents, 3, R.string.sidebar_documents);
                }, item -> {
                    int id = item.getItemId();
                    if (id == R.string.add_storage) {
                        String volumeUuid = storageInfo != null ? storageInfo.volumeUuid : null;
                        host.runFromDrawer(GravityCompat.START,
                                () -> launchAddStoragePicker(volumeUuid, true));
                    } else if (id == R.string.manage_storage) {
                        host.runFromDrawer(GravityCompat.START, () ->
                                host.hostContext().startActivity(new Intent(host.hostContext(), StorageManagerActivity.class)));
                    } else if (id == R.string.sidebar_documents) {
                        host.runFromDrawer(GravityCompat.START, () ->
                                host.hostContext().startActivity(new Intent(host.hostContext(), DocumentsBrowserActivity.class)));
                    } else if (id == R.string.open_location) {
                        if (storageInfo != null) {
                            host.runFromDrawer(GravityCompat.START, () -> openStorageInfo(storageInfo));
                        } else if (targetPath != null) {
                            host.runFromDrawer(GravityCompat.START, () ->
                                    host.loadFolderInPane(new File(targetPath), host.shownPane() == 1));
                        }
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
                } else if (!sidebarOrganizeMode && entry.type() == SidebarAdapter.EntryType.PIN) {
                    showPinMenu(entry, view);
                } else if (!sidebarOrganizeMode && entry.type() == SidebarAdapter.EntryType.TOOL) {
                    ToolRegistry.ToolItem tool = ToolRegistry.findById(host.hostContext(), entry.id());
                    if (tool != null) {
                        PopupMenus.show(view, menu -> menu.add(R.string.plugin_create_shortcut),
                                item -> {
                                    host.pinToolShortcut(tool);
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
                if (sidebarAdapter.isHidden(entry)) sidebarAdapter.unhideEntry(entry);
                else sidebarAdapter.hideEntry(entry);
                defaultStore().edit()
                        .putStringSet("sidebar_hidden_items", sidebarAdapter.getHiddenItems()).apply();
            }
        });
        UiStorePort.Store prefs = defaultStore();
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
            for (String group : host.bookmarkGroups()) {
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
        sidebarList.setLayoutManager(new LinearLayoutManager(host.hostContext()));
        final int sectionGapPx = Math.round(2 * host.hostContext().getResources().getDisplayMetrics().density);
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
        sidebarRefresh = host.hostViewById(R.id.sidebarRefresh);
        if (sidebarRefresh != null) {
            sidebarRefresh.setOnRefreshListener(() -> {
                refreshSidebar(getSidebarSectionOrder());
                sidebarRefresh.setRefreshing(false);
            });
        }
        ImageButton organizeButton = host.hostViewById(R.id.sidebarOrganizeButton);
        organizeButton.setOnLongClickListener(v -> {
            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.organize_sidebar), null);
            return false;
        });
        organizeButton.setOnClickListener(v -> setSidebarOrganizeMode(!sidebarOrganizeMode));
        View.OnClickListener onClickListener = v -> {
            if (sidebarOrganizeMode) {
                UiStorePort.Store p = defaultStore();
                Set<String> hidden = new HashSet<>(p.getStringSet("sidebar_hidden_items", Collections.emptySet()));
                if (hidden.contains("settings")) hidden.remove("settings");
                else hidden.add("settings");
                p.edit().putStringSet("sidebar_hidden_items", hidden).apply();
                updateSettingsFooterVisibility(true);
            } else {
                host.runFromDrawer(GravityCompat.START, host::showSettingsDialog);
            }
        };
        // Fixed Settings entry at the very bottom of the drawer (footer row).
        View settingsFooter = host.hostViewById(R.id.sidebarSettingsFooter);
        if (settingsFooter != null) settingsFooter.setOnClickListener(onClickListener);
        MarqueeTextHelper.configure(host.hostViewById(R.id.sidebarSettingsText));

        ImageButton settingsHideBtn = host.hostViewById(R.id.sidebarSettingsHideButton);
        if (settingsHideBtn != null) {
            settingsHideBtn.setOnClickListener(v -> {
                UiStorePort.Store p = defaultStore();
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

    public void updateMinimizedProcessesVisibility() {
        View card = host.hostViewById(R.id.sidebarMinimizedCard);
        LinearLayout container = host.hostViewById(R.id.sidebarMinimizedContainer);
        if (card == null || container == null) return;

        List<MinimizedEditors.Item> items = MinimizedEditors.getItems();
        minimizedMarqueeViews.clear();
        if (!io.github.abdurazaaqmohammed.app.ServiceLocator.get().minimizedProcessesInLeftMenu() || items.isEmpty()) {
            container.removeAllViews();
            card.setVisibility(View.GONE);
            return;
        }

        card.setVisibility(View.VISIBLE);
        container.removeAllViews();

        float density = host.hostContext().getResources().getDisplayMetrics().density;
        int pad12 = (int) (12 * density);
        int colorPrimary = MaterialColors.getColor(host.hostContext(), com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int colorOnSurface = MaterialColors.getColor(host.hostContext(), com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int colorOnSurfaceVariant = MaterialColors.getColor(host.hostContext(), com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);

        TypedValue ripple = new TypedValue();
        host.hostContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        TypedValue borderlessRipple = new TypedValue();
        host.hostContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderlessRipple, true);

        if (!io.github.abdurazaaqmohammed.app.ServiceLocator.get().minimizedProcessesIndividual()) {
            LinearLayout row = new LinearLayout(host.hostContext());
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight((int) (48 * density));
            row.setPadding(pad12, pad12, pad12, pad12);
            if (ripple.resourceId != 0) row.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(host.hostContext());
            int iconSize = (int) (24 * density);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd((int) (16 * density));
            icon.setLayoutParams(iconLp);
            icon.setImageResource(R.drawable.ic_arrow_up_mt);
            icon.setImageTintList(ColorStateList.valueOf(colorPrimary));
            row.addView(icon);

            TextView title = new MarqueeTextView(host.hostContext());
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MarqueeTextHelper.configure(title);
            title.setText(R.string.minimized_processes);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            AppFont.applyTo(title);
            title.setTextColor(colorOnSurface);
            MarqueeTextHelper.setActive(title, drawerVisible);
            minimizedMarqueeViews.add(title);
            row.addView(title);

            TextView countTv = new TextView(host.hostContext());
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
                    host.runFromDrawer(GravityCompat.START, () -> host.showMinimizedProcessesList()));
            container.addView(row);
            return;
        }

        LinearLayout header = new LinearLayout(host.hostContext());
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(pad12, (int) (10 * density), pad12, (int) (4 * density));

        TextView headerTitle = new TextView(host.hostContext());
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerTitle.setText(R.string.minimized_processes);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        headerTitle.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(headerTitle);
        headerTitle.setTextColor(colorPrimary);
        header.addView(headerTitle);

        TextView closeAllTv = new TextView(host.hostContext());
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
            LinearLayout row = new LinearLayout(host.hostContext());
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight((int) (48 * density));
            row.setPadding(pad12, (int) (4 * density), (int) (4 * density), (int) (4 * density));
            if (ripple.resourceId != 0) row.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(host.hostContext());
            int iconSize = (int) (20 * density);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd((int) (12 * density));
            icon.setLayoutParams(iconLp);
            icon.setImageResource(R.drawable.ic_arrow_up_mt);
            icon.setImageTintList(ColorStateList.valueOf(colorPrimary));
            row.addView(icon);

            TextView title = new MarqueeTextView(host.hostContext());
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MarqueeTextHelper.configure(title);
            title.setText(item.title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            AppFont.applyTo(title);
            title.setTextColor(colorOnSurface);
            MarqueeTextHelper.setActive(title, drawerVisible);
            minimizedMarqueeViews.add(title);
            row.addView(title);

            ImageButton closeBtn = new ImageButton(host.hostContext());
            int btnSize = (int) (48 * density);
            closeBtn.setLayoutParams(new LinearLayout.LayoutParams(btnSize, btnSize));
            int btnPad = (int) (12 * density);
            closeBtn.setPadding(btnPad, btnPad, btnPad, btnPad);
            closeBtn.setImageResource(R.drawable.close_24px);
            closeBtn.setImageTintList(ColorStateList.valueOf(colorOnSurfaceVariant));
            closeBtn.setContentDescription(host.hostContext().getString(R.string.close));
            if (borderlessRipple.resourceId != 0) closeBtn.setBackgroundResource(borderlessRipple.resourceId);
            closeBtn.setOnClickListener(v -> {
                MinimizedEditors.closeItem(item);
                updateMinimizedProcessesVisibility();
            });
            row.addView(closeBtn);

            row.setOnClickListener(v ->
                    host.runFromDrawer(GravityCompat.START, () -> {
                        MinimizedEditors.restore(host.hostContext(), item);
                        host.refreshMinimizedProcessesUi();
                    }));
            container.addView(row);
        }
    }

    public void setDrawerVisible(boolean visible) {
        drawerVisible = visible;
        if (sidebarAdapter != null) {
            sidebarAdapter.setMarqueeActive(visible, sidebarList);
        }
        TextView settingsText = host.hostViewById(R.id.sidebarSettingsText);
        MarqueeTextHelper.setActive(settingsText, visible);
        for (TextView tv : minimizedMarqueeViews) {
            MarqueeTextHelper.setActive(tv, visible);
        }
    }

    private void updateSettingsFooterVisibility(boolean organizeMode) {
        View card = host.hostViewById(R.id.sidebarSettingsCard);
        if (card == null) return;
        UiStorePort.Store p = defaultStore();
        Set<String> hidden = p.getStringSet("sidebar_hidden_items", Collections.emptySet());
        boolean isHidden = hidden != null && hidden.contains("settings");

        if (organizeMode) {
            card.setVisibility(View.VISIBLE);
            card.setAlpha(isHidden ? 0.7f : 1.0f);
            ImageButton hideBtn = host.hostViewById(R.id.sidebarSettingsHideButton);
            if (hideBtn != null) {
                hideBtn.setVisibility(View.GONE);
            }
            TextView text = host.hostViewById(R.id.sidebarSettingsText);
            if (text != null) {
                text.setEnabled(!isHidden);
                text.setAlpha(isHidden ? 0.55f : 1.0f);
            }
            View icon = host.hostViewById(R.id.sidebarSettingsFooter);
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
            ImageButton hideBtn = host.hostViewById(R.id.sidebarSettingsHideButton);
            if (hideBtn != null) hideBtn.setVisibility(View.GONE);
            TextView text = host.hostViewById(R.id.sidebarSettingsText);
            if (text != null) {
                text.setEnabled(true);
                text.setAlpha(1.0f);
            }
            View icon = host.hostViewById(R.id.sidebarSettingsFooter);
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
        final float density = host.hostContext().getResources().getDisplayMetrics().density;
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
        if (type == SidebarAdapter.EntryType.HEADER) {
            appSettings().putString("sidebar_section_order", AppGson.get().toJson(sidebarAdapter.getSectionOrder()));
        } else if (type == SidebarAdapter.EntryType.PIN) {
            sidebarPins().saveOrder(filterUserPinnedIds(sidebarAdapter.getPinnedOrderIds()));
        } else if (type == SidebarAdapter.EntryType.TOOL) {
            appSettings().putString("sidebar_tool_order", AppGson.get().toJson(sidebarAdapter.getToolOrder()));
        } else if (type == SidebarAdapter.EntryType.BOOKMARK && section != null) {
            String groupKey = "bookmarks".equals(section)
                    ? "bookmarks"
                    : (section.startsWith("bookmark_group:") ? section.substring("bookmark_group:".length()) : null);
            if (groupKey != null) {
                host.saveBookmarkOrder(groupKey, sidebarAdapter.getBookmarkListForGroup(groupKey));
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
        ImageButton organizeButton = host.hostViewById(R.id.sidebarOrganizeButton);
        if (organizeButton != null) {
            organizeButton.setImageResource(enabled ? R.drawable.baseline_check_circle_24 : R.drawable.edit_24px);
            String msg = host.hostContext().getString(enabled ? R.string.organize_sidebar : R.string.done_organizing_sidebar);
            organizeButton.setContentDescription(msg);
        }
        updateSettingsFooterVisibility(enabled);
        if (drawerVisible && sidebarAdapter != null) {
            sidebarAdapter.setMarqueeActive(true, sidebarList);
        }
        if (enabled) {
            host.showMenuEditTip();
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
            List<String> saved = AppGson.get().fromJson(appSettings()
                    .getString("sidebar_section_order", "[]"), new TypeToken<List<String>>() {}.getType());
            if (saved != null) order.addAll(saved);
        } catch (Exception ignored) {
        }
        for (String section : new String[]{"storage", "bookmarks", "tools", "plugins"}) {
            if (!order.contains(section)) order.add(section);
        }
        if (appSettings().getBoolean("sidebar_show_bookmark_groups", false)) {
            for (String group : host.bookmarkGroups()) {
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
                host.mainHandler().post(() -> {
                    try {
                        if (sidebarAdapter == null || !host.uiAlive()) return;
                        bindSidebarData(data);
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    public void ensureSidebarData() {
        if (sidebarAdapter == null || sidebarDataReady) return;
        sidebarDataReady = true;
        AppExecutors.io().execute(() -> {
            try {
                // Warm the plugin caches off-main so the bind below rarely
                // hits PackageManager on the UI thread.
                try {
                    ExternalActions.sidebarEntries(host.hostContext());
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
                host.mainHandler().post(() -> {
                    try {
                        if (sidebarAdapter == null || !host.uiAlive()) return;
                        bindSidebarData(data);
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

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
        UiStorePort.Store prefs = defaultStore();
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
            for (String group : host.bookmarkGroups()) data.groups.put(group, host.groupBookmarks(group));
        } catch (Exception ignored) {
        }
        data.storage = new ArrayList<>();
        try {
            List<StorageUtil.StorageInfo> infos = StorageUtil.getStorageInfos(host.hostContext());
            if (infos != null) data.storage = infos;
        } catch (Exception ignored) {
        }
        data.bookmarks = new ArrayList<>();
        try {
            ArrayList<File> marks = host.getBookmarks();
            if (marks != null) data.bookmarks = marks;
        } catch (Exception ignored) {
        }
        data.labels = new LinkedHashMap<>();
        try {
            Map<String, String> labels = host.bookmarkLabels();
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
            for (NetworkProfile profile : new NetworkProfileStore(host.hostContext()).load()) networkProfiles.put(profile.pinId(), profile);
        } catch (Exception ignored) { /* Keystore failures must not hide local/provider storage. */ }
        Map<String, FtpProfile> ftpProfiles = new LinkedHashMap<>();
        try {
            for (FtpProfile profile : host.getFtp().clientProfiles())
                ftpProfiles.put(profile.getName(), profile);
        } catch (Exception ignored) {}
        Set<String> volumeTreeGrants = new HashSet<>();
        for (StorageUtil.StorageInfo info : data.storage) {
            if (info != null && info.grantedTreeUri != null) volumeTreeGrants.add(info.grantedTreeUri);
        }
        try {
            Map<String, String> customLabels = sidebarPins().labels();
            for (String pin : sidebarPins().pins()) {
                if (pin.startsWith(SidebarPinsPort.SAF_PREFIX)) {
                    String uri = pin.substring(SidebarPinsPort.SAF_PREFIX.length());
                    if (volumeTreeGrants.contains(uri)) continue;
                    String label = customLabels.get(pin);
                    if (label == null || label.isEmpty()) {
                        try {
                            label = DocumentsBrowserActivity.treeDisplayName(host.hostContext(), Uri.parse(uri));
                        } catch (Exception ignored) {
                            label = uri;
                        }
                    }
                    if (label == null || label.isEmpty()) label = uri;
                    data.pinned.add(new SidebarAdapter.SidebarEntry(SidebarAdapter.EntryType.PIN,
                            "storage", pin, label, R.drawable.folder_24px, null, null));
                } else if (pin.startsWith(SidebarPinsPort.FTP_PREFIX)) {
                    String name = pin.substring(SidebarPinsPort.FTP_PREFIX.length());
                    FtpProfile profile = ftpProfiles.get(name);
                    if (profile != null) data.pinned.add(networkPin(pin, name, "FTP",
                            host.getFtp().spaceForProfile(profile), host.getFtp().hasCheckedSpace(profile)));
                } else if (pin.startsWith(SidebarPinsPort.SFTP_PREFIX) || pin.startsWith(SidebarPinsPort.WEBDAV_PREFIX)
                        || pin.startsWith(SidebarPinsPort.SMB_PREFIX)) {
                    NetworkProfile profile = networkProfiles.get(pin);
                    if (profile != null) data.pinned.add(networkPin(pin, profile.name,
                            profile.protocol.equals("smb") ? "SMB" : profile.protocol.equals("sftp") ? "SFTP" : "WebDAV",
                            host.getNetwork().spaceForProfile(profile),
                            host.getNetwork().hasCheckedSpace(profile)));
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
        if (checked) info.description = host.hostContext().getString(R.string.network_storage_unavailable, protocol);
        else info.description = "";
        return new SidebarAdapter.SidebarEntry(SidebarAdapter.EntryType.PIN, "storage", id,
                name, R.drawable.cloud_download_24px, null, info);
    }

    private File ensureFastEnvironmentDir() {
        File dir = host.hostContext().getCodeCacheDir();
        if (dir == null) {
            File cache = host.hostContext().getCacheDir();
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
        String title = host.hostContext().getString(R.string.fast_environment);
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
        host.runFromDrawer(GravityCompat.START, () -> {
            if (FAST_ENVIRONMENT_PIN_ID.equals(entry.id())) {
                showFastEnvironmentDialog();
            } else if (entry.type() == SidebarAdapter.EntryType.STORAGE) {
                openStorageInfo(entry.storage());
            } else if (entry.type() == SidebarAdapter.EntryType.BOOKMARK) {
                File file = io.github.abdurazaaqmohammed.util.io.PathCaseResolver.resolve(entry.file());
                host.loadFolderInPaneAsync(file.isFile() ? file.getParentFile() : file, host.shownPane() == 1, true);
            } else if (entry.type() == SidebarAdapter.EntryType.PIN) {
                openPinnedEntry(entry.id());
            } else {
                openSidebarTool(entry.id());
            }
        });
    }

    private void showStorageHeaderMenu(View view) {
        PopupMenus.show(view, menu -> {
            menu.add(0, R.string.add_storage, 0, R.string.add_storage);
            menu.add(0, R.string.sidebar_documents, 1, R.string.sidebar_documents);
            menu.add(0, R.string.manage_storage, 2, R.string.manage_storage);
        }, item -> {
            int id = item.getItemId();
            if (id == R.string.add_storage) {
                host.runFromDrawer(GravityCompat.START, () -> launchAddStoragePicker(null, true));
            } else if (id == R.string.sidebar_documents) {
                host.runFromDrawer(GravityCompat.START, () ->
                        host.hostContext().startActivity(new Intent(host.hostContext(), DocumentsBrowserActivity.class)));
            } else if (id == R.string.manage_storage) {
                host.runFromDrawer(GravityCompat.START, () ->
                        host.hostContext().startActivity(new Intent(host.hostContext(), StorageManagerActivity.class)));
            }
            return true;
        });
    }

    private void openStorageInfo(StorageUtil.StorageInfo info) {
        if (info == null) return;
        if (info.path != null && !SafFs.isSafPath(info.path)) {
            File local = new File(info.path);
            if (StorageUtil.isDirectFolderUsable(local) || PrivilegeManager.Files.fileOpsOn(host.hostContext())) {
                host.loadFolderInPaneAsync(local, host.shownPane() == 1, true);
                return;
            }
        } else if (info.path != null && SafFs.isSafPath(info.path)) {
            host.loadFolderInPaneAsync(new File(info.path), host.shownPane() == 1, true);
            return;
        }
        if (info.grantedTreeUri != null) {
            SafFs.init(host.hostContext());
            host.openSafTree(info.grantedTreeUri);
            return;
        }
        if (info.volumeUuid != null) {
            launchAddStoragePicker(info.volumeUuid, false);
            return;
        }
        if (info.path != null) {
            host.loadFolderInPaneAsync(new File(info.path), host.shownPane() == 1, true);
        }
    }

    private void launchAddStoragePicker(String volumeUuid, boolean pinInSidebar) {
        Intent intent = buildTreePickerIntent(volumeUuid);
        launchTreePicker(intent, pinInSidebar);
    }

    private Intent buildTreePickerIntent(String volumeUuid) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (volumeUuid != null && Build.VERSION.SDK_INT >= 26) {
            try {
                Uri initial = DocumentsContract.buildDocumentUri(
                        StorageUtil.EXTERNAL_STORAGE_AUTHORITY, volumeUuid + ":");
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial);
            } catch (Exception ignored) {
            }
        }
        return intent;
    }

    private void launchTreePicker(Intent intent, boolean pinInSidebar) {
        host.launchExternalSetting(intent, result -> {
            if (result == null) {
                // An OEM picker can reject EXTRA_INITIAL_URI; retry once without it.
                if (intent.hasExtra(DocumentsContract.EXTRA_INITIAL_URI)) {
                    host.mainHandler().post(() -> launchTreePicker(
                            buildTreePickerIntent(null), pinInSidebar));
                } else {
                    MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.docs_no_picker), null);
                }
                return;
            }
            if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
            Intent data = result.getData();
            Uri uri = data.getData();
            if (uri == null) return;
            int readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            int grantedFlags = data.getFlags() & readWrite;
            try {
                host.hostContext().getContentResolver().takePersistableUriPermission(uri, grantedFlags);
            } catch (Exception e) {
                try {
                    host.hostContext().getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
            }
            DocumentsBrowserActivity.recordGrantedTree(host.hostContext(), uri);
            if (pinInSidebar) {
                sidebarPins().add(SidebarPinsPort.SAF_PREFIX + uri);
            }
            SafFs.init(host.hostContext());
            refreshSidebarAsync(getSidebarSectionOrder());
            host.runFromDrawer(GravityCompat.START, () -> host.openSafTree(uri.toString()));
        });
    }

    private boolean openPinnedEntry(String id) {
        if (id == null) return false;
        if (FAST_ENVIRONMENT_PIN_ID.equals(id)) {
            File dir = ensureFastEnvironmentDir();
            if (dir != null) {
                host.loadFolderInPaneAsync(dir, host.shownPane() == 1, true);
                return true;
            }
            return false;
        }
        if (id.startsWith(SidebarPinsPort.SAF_PREFIX)) {
            host.openSafTree(id.substring(SidebarPinsPort.SAF_PREFIX.length()));
            return true;
        }
        if (id.startsWith(SidebarPinsPort.FTP_PREFIX)) {
            host.getFtp().connectProfile(id.substring(SidebarPinsPort.FTP_PREFIX.length()),
                    host.shownPane() == 1);
            return true;
        }
        if (id.startsWith(SidebarPinsPort.SFTP_PREFIX)
                || id.startsWith(SidebarPinsPort.WEBDAV_PREFIX)
                || id.startsWith(SidebarPinsPort.SMB_PREFIX)) {
            host.getNetwork().connectProfile(id, host.shownPane() == 1);
            return true;
        }
        return false;
    }

    private static SidebarPinsPort sidebarPins() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().sidebarPins();
    }

    private static AppSettingsPrefsPort appSettings() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().appSettingsPrefs();
    }

    private UiStorePort.Store defaultStore() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get()
                .uiStore().open(host.hostContext().getPackageName() + "_preferences");
    }

    private void showFastEnvironmentDialog() {
        File dir = ensureFastEnvironmentDir();
        if (dir == null) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        DialogUtil.showStyled(builder
                .setTitle(R.string.fast_environment)
                .setMessage(R.string.fast_environment_explanation)
                .setPositiveButton(R.string.open_in_pane, (d, w) ->
                        host.loadFolderInPaneAsync(dir, host.shownPane() == 1, true))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Executes any Left-Menu shortcut target encoded via {@link io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort}. */
    public boolean executeShortcut(String payload) {
        if (payload == null || payload.isEmpty()) return false;
        if (io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.LEFT_EXPAND_PAYLOAD.equals(payload)) {
            host.openSidebarDrawer();
            return true;
        }
        String storagePath = io.github.abdurazaaqmohammed.app.ServiceLocator.get().bottomBarShortcuts().stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.LEFT_STORAGE_PREFIX);
        if (storagePath != null) {
            host.loadFolderInPaneAsync(new File(storagePath), host.shownPane() == 1, true);
            return true;
        }
        String bookmarkPath = io.github.abdurazaaqmohammed.app.ServiceLocator.get().bottomBarShortcuts().stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.LEFT_BOOKMARK_PREFIX);
        if (bookmarkPath != null) {
            File target = io.github.abdurazaaqmohammed.util.io.PathCaseResolver.resolve(bookmarkPath);
            host.loadFolderInPaneAsync(target.isFile() ? target.getParentFile() : target,
                    host.shownPane() == 1, true);
            return true;
        }
        String pinId = io.github.abdurazaaqmohammed.app.ServiceLocator.get().bottomBarShortcuts().stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.LEFT_PIN_PREFIX);
        if (pinId != null) {
            if (!openPinnedEntry(pinId)) {
                MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.shortcut_action_unavailable), null);
            }
            return true;
        }
        String toolId = io.github.abdurazaaqmohammed.app.ServiceLocator.get().bottomBarShortcuts().stripLeftPrefix(
                payload, io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.LEFT_TOOL_PREFIX);
        if (toolId != null) {
            if (!openSidebarToolChecked(toolId)) {
                MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.shortcut_action_unavailable), null);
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
        List<String> pins = sidebarPins().pins();
        boolean pinnedNow = pins.contains(id);
        boolean isSaf = id.startsWith(SidebarPinsPort.SAF_PREFIX);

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
            menu.add(0, 6, order++, R.string.sidebar_documents).setIcon(R.drawable.folder_24px);
            menu.add(0, 7, order, R.string.add_storage).setIcon(R.drawable.folder_24px);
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
            menu.add(0, 7, order, R.string.add_storage).setIcon(R.drawable.folder_24px);
        }
        }, item -> {
            Haptics.perform(view, Haptics.Event.ACTION);
            int itemId = item.getItemId();
            if (itemId == 1) {
                sidebarPins().remove(id);
                refreshSidebarAsync(getSidebarSectionOrder());
                return true;
            }
            if (itemId == 2) {
                if (isSaf) {
                    showEditPinLabelDialog(id, entry.label());
                } else if (id.startsWith(SidebarPinsPort.FTP_PREFIX)) {
                    host.runFromDrawer(GravityCompat.START, () ->
                            host.getNetwork().editFtpProfile(id.substring(SidebarPinsPort.FTP_PREFIX.length())));
                } else {
                    host.runFromDrawer(GravityCompat.START, () ->
                            host.getNetwork().editProfile(id));
                }
                return true;
            }
            if (itemId == 3) {
                showPinnedReorderDialog();
                return true;
            }
            if (itemId == 4) {
                if (sidebarPins().moveToTop(id)) {
                    refreshSidebarAsync(getSidebarSectionOrder());
                }
                return true;
            }
            if (itemId == 5 && isSaf) {
                Uri treeUri = Uri.parse(id.substring(SidebarPinsPort.SAF_PREFIX.length()));
                host.runFromDrawer(GravityCompat.START, () ->
                        host.showBookmarkShortcut(SafFs.treeRoot(treeUri), entry.label()));
                return true;
            }
            if (itemId == 6 && isSaf) {
                host.runFromDrawer(GravityCompat.START, () ->
                        host.hostContext().startActivity(new Intent(host.hostContext(), DocumentsBrowserActivity.class)));
                return true;
            }
            if (itemId == 7) {
                launchAddStoragePicker(null, true);
                return true;
            }
            return false;
        });
    }

    private void showEditPinLabelDialog(String pinId, String currentLabel) {
        MaterialAlertDialogBuilder builder = host.hostDialogBuilder();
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
                    sidebarPins().setCustomLabel(pinId, next);
                    refreshSidebarAsync(getSidebarSectionOrder());
                })
                .setNeutralButton(R.string.reset, (d, w) -> {
                    sidebarPins().setCustomLabel(pinId, null);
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

        final float density = host.hostContext().getResources().getDisplayMetrics().density;
        RecyclerView rv = new RecyclerView(host.hostContext());
        rv.setLayoutManager(new LinearLayoutManager(host.hostContext()));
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
                View view = android.view.LayoutInflater.from(host.hostContext()).inflate(R.layout.item_bookmark, parent, false);
                if (view instanceof MaterialCardView card) {
                    card.setCardBackgroundColor(MaterialColors.getColor(
                            view, com.google.android.material.R.attr.colorSurfaceContainerHighest, Color.TRANSPARENT));
                }
                return new PinVH(view);
            }

            @Override
            public void onBindViewHolder(@NonNull PinVH holder, int position) {
                SidebarAdapter.SidebarEntry entry = rows.get(position);
                holder.name.setText(entry.label());
                if (entry.id() != null && entry.id().startsWith(SidebarPinsPort.SAF_PREFIX)) {
                    holder.icon.setColorFilter(null);
                    holder.icon.setImageDrawable(FileIconSpec.FOLDER.drawable(host.hostContext()));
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

        host.hostDialogBuilder()
                .setTitle(R.string.reorder_pinned_items)
                .setMessage(R.string.drag_to_reorder)
                .setView(rv)
                .setPositiveButton(R.string.close, null)
                .setOnDismissListener(d -> {
                    List<String> newIds = new ArrayList<>(rows.size());
                    for (SidebarAdapter.SidebarEntry se : rows) {
                        if (se.id() != null) newIds.add(se.id());
                    }
                    sidebarPins().saveOrder(filterUserPinnedIds(newIds));
                    refreshSidebarAsync(getSidebarSectionOrder());
                })
                .show();
    }

    private void openSidebarTool(String id) {
        openSidebarToolChecked(id);
    }

    private boolean openSidebarToolChecked(String id) {
        if (host.openToolLauncher(id)) return true;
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
                    extension.open(host.hostContext());
                    return true;
                } catch (Exception ignored) {
                }
            }
        }
        return false;
    }

    /** Main-host.hostContext()-owned dialogs used by the shared hub/shortcut launcher. */
    public boolean openBuiltInTool(String id) {
        switch (id) {
            case "recycle_bin": showRecycleBinDialog(); break;
            case "ftp_server": host.showFtpServerDialog(); break;
            case "network_client": host.getNetwork().showConnections(); break;
            case "archive_passwords":
                host.showArchivePasswords();
                break;
            case "color_picker": host.openColorPickerTool(); break;
            case "layout": host.openLayoutInspectorTool(); break;
            default: return false;
        }
        return true;
    }

    /** Launches an installed pack tool in the shared runner host.hostContext(). */
    private boolean openPackTool(String packAndToolId) {
        int dot = packAndToolId.indexOf('.');
        if (dot <= 0) return false;
        String toolId = packAndToolId.substring(dot + 1);
        ToolPlugin tool = PluginRegistry.findCustom(toolId);
        if (tool == null) return false;
        String title = tool.title(host.hostContext());
        if (title == null || title.isEmpty()) title = toolId;
        Intent intent = new Intent(host.hostContext(), ToolRunnerActivity.class);
        intent.putExtra("tool_id", toolId);
        intent.putExtra("tool_title", title);
        host.hostContext().startActivity(intent);
        return true;
    }

    /** Launches a host-registered custom plugin tool added from the hub. */
    private boolean openCustomTool(String pluginId) {
        ToolPlugin tool = PluginRegistry.findCustom(pluginId);
        if (tool == null) return false;
        String title = tool.title(host.hostContext());
        if (title == null || title.isEmpty()) title = pluginId;
        Intent intent = new Intent(host.hostContext(), ToolRunnerActivity.class);
        intent.putExtra("tool_id", pluginId);
        intent.putExtra("tool_title", title);
        host.hostContext().startActivity(intent);
        return true;
    }

    private boolean openExternalSidebar(String id) {
        try {
            ExternalActions.Entry found = ExternalActions.findById(
                    ExternalActions.sidebarEntries(host.hostContext()), id);
            if (found == null) return false;
            Intent intent = ExternalActions.intent(host.hostContext(), found,
                    PluginContracts.ACTION_SIDEBAR_OPEN);
            host.ensurePluginTrusted(found.plugin, () -> {
                try {
                    host.hostContext().startActivity(intent);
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
        int index = host.findBookmarkIndex(parts[1], parts[2]);
        if (index < 0) return;
        host.showBookmarkMenu(parts[1], index, anchor);
    }

    public void unregister() {
        try {
            if (storageRefreshReceiver != null) {
                host.hostContext().unregisterReceiver(storageRefreshReceiver);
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
            if (Build.VERSION.SDK_INT > 32) host.hostContext().registerReceiver(storageRefreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else host.hostContext().registerReceiver(storageRefreshReceiver, filter);
        } catch (Exception ignored) {
        }
    }

    private final SimpleDateFormat recycleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    public void showRecycleBinDialog() {
        if (RecycleBin.isFloating(host.hostContext())) {
            host.showRecycleBinDialog(jumpName -> {
                if (jumpName != null && !jumpName.isEmpty()) {
                    File binFolder = RecycleBin.binDir(host.hostContext());
                    if (binFolder != null && binFolder.exists()) {
                        boolean p1 = host.shownPane() == 1;
                        host.loadFolderInPaneAsync(binFolder, p1, true, () ->
                                host.mainHandler().postDelayed(
                                        () -> host.highlightAndFocusItem(p1, jumpName), 150));
                    }
                }
            }, host::reloadCurrentFolder);
            return;
        }
        Intent intent = new Intent(host.hostContext(), RecycleBinActivity.class);
        host.launchExternalSetting(intent, result -> {
            if (result == null || result.getData() == null) return;
            Intent data = result.getData();
            String jumpName = data.getStringExtra(RecycleBinActivity.EXTRA_JUMP_FILENAME);
            boolean changed = data.getBooleanExtra(RecycleBinActivity.EXTRA_CHANGED, false);
            if (jumpName != null && !jumpName.isEmpty()) {
                File binFolder = RecycleBin.binDir(host.hostContext());
                if (binFolder != null && binFolder.exists()) {
                    boolean p1 = host.shownPane() == 1;
                    host.loadFolderInPaneAsync(binFolder, p1, true, () ->
                            host.mainHandler().postDelayed(
                                    () -> host.highlightAndFocusItem(p1, jumpName), 150));
                }
            } else if (changed) {
                host.reloadCurrentFolder();
            }
        });
    }


    private void showRecycleBinItemActions(RecycleBin.Entry entry, androidx.appcompat.app.AlertDialog parentRecycleBinDialog, Runnable onUpdated) {
        String modStr = recycleDateFormat.format(new Date(entry.lastModified));
        String delStr = recycleDateFormat.format(new Date(entry.deletedAt));
        String reasonStr = "overwrite".equals(entry.reason)
                ? host.hostContext().getString(R.string.recycle_bin_reason_overwrite)
                : host.hostContext().getString(R.string.recycle_bin_reason_delete);

        StringBuilder details = new StringBuilder();
        if (entry.originPath != null && !entry.originPath.isEmpty()) {
            details.append(host.hostContext().getString(R.string.deleted_from_x, entry.originPath)).append("\n");
        }
        details.append(host.hostContext().getString(R.string.status_label)).append(": ").append(reasonStr).append("\n");
        details.append(host.hostContext().getString(R.string.show_last_updated)).append(": ").append(modStr).append("\n");
        details.append(host.hostContext().getString(R.string.sort_by_deletion_time)).append(": ").append(delStr);

        var itemDialog = DialogUtil.showStyled(BaseDialog.builder(host.hostContext())
                .setTitle(entry.displayName())
                .setMessage(details.toString())
                .setNeutralButton(R.string.delete, (d, w) -> {
                    d.dismiss();
                    deleteBinEntriesAsync(Collections.singletonList(entry), () -> {
                        MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.item_deleted), null);
                        if (onUpdated != null) onUpdated.run();
                    });
                })
                .setPositiveButton(R.string.action_jump, (d, w) -> {
                    d.dismiss();
                    if (parentRecycleBinDialog != null && parentRecycleBinDialog.isShowing()) {
                        parentRecycleBinDialog.dismiss();
                    }
                    File binFolder = RecycleBin.binDir(host.hostContext());
                    if (binFolder != null && binFolder.exists()) {
                        boolean p1 = host.shownPane() == 1;
                        host.loadFolderInPaneAsync(binFolder, p1, true, () -> {
                            host.mainHandler().postDelayed(() -> host.highlightAndFocusItem(p1, entry.file.getName()), 150);
                        });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(itemDialog);
    }

    private void deleteBinEntriesAsync(List<RecycleBin.Entry> toDel, Runnable onUiDone) {
        if (toDel == null || toDel.isEmpty()) return;
        ProgressManager pm = new ProgressManager(host.hostActivity(), false);
        pm.setText(host.hostContext().getString(R.string.deleting));
        pm.setOperation(R.string.op_deleting);
        pm.setControllable(true);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int total = 0;
            try {
                PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(host.hostContext());
                if (backend == PrivilegeManager.Backend.ROOT) {
                    List<String> paths = new ArrayList<>(toDel.size());
                    for (RecycleBin.Entry e : toDel) {
                        if (e != null && e.file != null) paths.add(e.file.getAbsolutePath());
                    }
                    if (!paths.isEmpty()) {
                        List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                                host.hostContext(), paths, pm.control(), 15_000L);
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
                        || PrivilegeManager.Native.isShizukuNativeReady(host.hostContext());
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
                RecycleBin.deleteEntries(host.hostContext(), toDel, listener, pm.control());
                if (knownTotal > 0) pm.setProgress(knownTotal, knownTotal);
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(host.hostContext(), () -> {
                    if (onUiDone != null) onUiDone.run();
                });
            }
        });
        pm.bindFuture(future);
    }

    private void showRenameBinnedItemDialog(RecycleBin.Entry entry, Runnable onUpdated) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        Context dialogContext = builder.getContext();
        TextInputLayout nameField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.name), null, false);
        EditText input = nameField.getEditText();
        if (input == null) return;
        input.setText(entry.displayName());
        input.setSingleLine(true);
        input.setSelection(0, entry.displayName().lastIndexOf('.') > 0 ? entry.displayName().lastIndexOf('.') : entry.displayName().length());
        DialogUtil.showStyled(builder
                .setTitle(R.string.rename)
                .setView(nameField)
                .setPositiveButton(R.string.rename, (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty() && !newName.equals(entry.displayName())) {
                        if (RecycleBin.renameEntry(host.hostContext(), entry, newName)) {
                            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.renamed), null);
                            if (onUpdated != null) onUpdated.run();
                        } else {
                            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.failed), null);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    public void showRecycleBinOptionsDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);

        TextView modeLabel = new TextView(dialogContext);
        modeLabel.setText(host.hostContext().getString(R.string.recycle_bin));
        modeLabel.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(modeLabel);
        modeLabel.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 4));
        layout.addView(modeLabel);

        String[] modeChoices = {RecycleBin.MODE_ASK, RecycleBin.MODE_ALWAYS, RecycleBin.MODE_NEVER};
        String[] modeLabels = {
                host.hostContext().getString(R.string.ask),
                host.hostContext().getString(R.string.always),
                host.hostContext().getString(R.string.never)
        };
        String currentMode = RecycleBin.mode(host.hostContext());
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
                RecycleBin.setMode(host.hostContext(), modeChoices[idx]);
            }
        });
        layout.addView(modeGroup);

        TextView retentionLabel = new TextView(dialogContext);
        retentionLabel.setText(host.hostContext().getString(R.string.recycle_bin_retention));
        retentionLabel.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(retentionLabel);
        retentionLabel.setPadding(0, UiButtons.dp(dialogContext, 12), 0, UiButtons.dp(dialogContext, 4));
        layout.addView(retentionLabel);

        int[] dayOptions = {1, 7, 30, 0};
        String[] dayLabels = {
                host.hostContext().getString(R.string.days_x, 1),
                host.hostContext().getString(R.string.days_x, 7),
                host.hostContext().getString(R.string.days_x, 30),
                host.hostContext().getString(R.string.forever)
        };
        int currentDays = RecycleBin.retentionDays(host.hostContext());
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
                RecycleBin.setRetentionDays(host.hostContext(), dayOptions[idx]);
            }
        });
        layout.addView(retentionGroup);

        MaterialButton purgeBtn = UiButtons.create(
                dialogContext, R.string.recycle_bin_purge_expired, R.drawable.baseline_delete_24, UiButtons.Variant.TONAL);
        UiButtons.applyErrorStyle(purgeBtn, false);
        purgeBtn.setOnClickListener(v -> {
            int purged = RecycleBin.purgeExpired(host.hostContext());
            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.recycle_bin_purged_x, purged), null);
        });
        LinearLayout.LayoutParams purgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        purgeLp.topMargin = UiButtons.dp(dialogContext, 8);
        layout.addView(purgeBtn, purgeLp);

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(layout);
        var optionsDialog = DialogUtil.showStyled(builder
                .setTitle(R.string.recycle_bin_options)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null));
        DialogUtil.applyAppFont(optionsDialog);
    }
}
