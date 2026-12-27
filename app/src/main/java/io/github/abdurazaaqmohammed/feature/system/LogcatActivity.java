package io.github.abdurazaaqmohammed.feature.system;

import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashType;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Logcat viewer over {@link LogcatService}, plus a lite LogFox-style
 * crashes section (Java / JNI / ANR) and stream recording. The feature
 * keeps its "Logcat" name in MP Manager; LogFox is only the engine
 * reference (https://github.com/F0x1d/LogFox, GPL-3.0).
 */
public class LogcatActivity extends BaseActivity implements LogcatReader.Listener,
        LogcatService.CrashListener, LogcatService.RecordingListener {

    private static final String KEY_PAUSED = "logcat_paused";
    private static final String KEY_AUTOSCROLL = "logcat_autoscroll";
    private static final String KEY_QUERY = "logcat_query";
    private static final String KEY_LEVEL_POS = "logcat_level_pos";
    private static final String KEY_TAB = "logcat_tab";
    private static final String KEY_NOTIF_PROMPTED = "logcat_notif_prompted";

    private static final int MENU_ADD_SHORTCUT = 1;
    private static final int MENU_SETTINGS = 2;
    private static final int MENU_STOP_SERVICE = 3;

    /** Level colors, fixed per logcat convention (readable on both themes). */
    private static final int[] LEVEL_COLORS = {
            0xFF9E9E9E, // V
            0xFF26A2C5, // D
            0xFF43A047, // I
            0xFFFFA000, // W
            0xFFE53935, // E
            0xFFAB47BC, // F
            0xFF9E9E9E, // S
    };

    /** Fixed crash-type colors (switch, not ordinal indexing). */
    private static int crashColor(CrashType type) {
        return switch (type) {
            case JAVA -> 0xFFF9A02B;
            case JNI -> 0xFF8E44AD;
            case ANR -> 0xFFE53935;
        };
    }

    private final Handler handler = AppExecutors.mainHandler();
    private final List<LogcatReader.LogLine> visible = new ArrayList<>();
    private final LogcatAdapter adapter = new LogcatAdapter();

    private final List<AppCrash> visibleCrashes = new ArrayList<>();
    private final CrashAdapter crashAdapter = new CrashAdapter();

    /** Thread-safe date formatter: SimpleDateFormat is not thread-safe, and
     *  formatLine() is called from both the UI thread (live lines) and the
     *  IO thread (save/saveCrash). */
    private final ThreadLocal<SimpleDateFormat> timeFormat = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
        }
    };

    private FastScrollerRecyclerView list;
    private RecyclerView crashList;
    private LinearLayoutManager layoutManager;
    private MaterialToolbar toolbar;
    private TextView emptyView;
    private TextView emptyCrashesView;
    private TextView banner;
    private TextInputEditText searchBox;
    private MaterialButton pauseBtn;
    private MaterialButton crashTypesBtn;
    private MaterialButton recordBtn;
    private MaterialButton tabLogs;
    private MaterialButton tabCrashes;
    private View controlsBar;
    private int selectedTab = 0; // 0 = logs, 1 = crashes
    private boolean paused;
    private boolean autoScroll = true;
    private String query = "";
    /** Selected minimum level; -1 = all. Index into LogcatReader.LEVEL_LETTERS. */
    private int minLevel = -1;
    /** Highest line id already shown, so the snapshot + live batches don't overlap. */
    private long lastSeenId = -1;
    /** Crash id from a notification deep link, scrolled to once present; -1 = none. */
    private long pendingCrashId = -1;
    private final Runnable searchRunnable = () -> {
        applyFilters();
        applyCrashFilters();
    };
    private TextInputLayout levelField;
    private boolean notificationPermissionPrompted;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.sidebar_logcat, getString(modeSubtitle()));
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        int levelPos = Math.max(0, minLevel + 1);
        String q = searchBox != null && searchBox.getText() != null ? searchBox.getText().toString() : "";
        return new ParkedLogcatState(paused, autoScroll, q, levelPos, selectedTab);
    }

    private static final class ParkedLogcatState implements MinimizedEditors.ParkedState {
        final boolean paused;
        final boolean autoScroll;
        final String rawQuery;
        final int levelPos;
        final int tab;

        ParkedLogcatState(boolean paused, boolean autoScroll, String rawQuery, int levelPos, int tab) {
            this.paused = paused;
            this.autoScroll = autoScroll;
            this.rawQuery = rawQuery;
            this.levelPos = levelPos;
            this.tab = tab;
        }

        @Override
        public void discard() {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        LogcatService.refreshNotification();
                    } else {
                        showNotificationBlockedFeedback();
                    }
                });
        if (savedInstanceState != null) {
            notificationPermissionPrompted = savedInstanceState.getBoolean(KEY_NOTIF_PROMPTED, false);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurface, Color.WHITE));

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(getString(R.string.sidebar_logcat));
        toolbar.setSubtitle(modeSubtitle());
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        banner = new TextView(this);
        banner.setTextSize(12);
        banner.setPadding(dp(12), dp(4), dp(12), dp(4));
        banner.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(banner);
        banner.setText(R.string.logcat_starting);
        root.addView(banner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Tabs: Logs | Crashes - same feature ("Logcat"), two views.
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setPadding(dp(12), dp(8), dp(12), dp(8));
        tabLogs = tabButton(getString(R.string.logcat_tab_logs), true, v -> selectTab(0));
        tabCrashes = tabButton(getString(R.string.logcat_tab_crashes), false, v -> selectTab(1));
        tabRow.addView(tabLogs, rowWeight(false));
        tabRow.addView(tabCrashes, rowWeight(true));
        root.addView(tabRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        filterRow.setPadding(dp(12), 0, dp(12), dp(4));
        // Floor at the Logs-tab row height (the level select measures
        // ~61dp tall, plus this row's 4dp bottom padding) so hiding it on
        // the Crashes tab does not shift the list below. Floor only: both
        // fields can still grow past it at large font scales.
        filterRow.setMinimumHeight(dp(66));
        TextInputLayout box = UiFields.box(this, getString(R.string.logcat_search_hint));
        searchBox = UiFields.field(box, InputType.TYPE_CLASS_TEXT);
        searchBox.setHint(R.string.logcat_search_hint);
        searchBox.setSingleLine(true);
        AppFont.applyTo(searchBox);
        searchBox.setTextSize(13);
        box.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                handler.removeCallbacks(searchRunnable);
                handler.postDelayed(searchRunnable, 250);
            }
        });
        filterRow.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        levelField = MpFields.exposedSelect(this, null,
                levelLabels().toArray(new String[0]), 0, pos -> {
                    minLevel = pos - 1; // index 0 = "All levels"
                    applyFilters();
                    applyCrashFilters();
                });
        LinearLayout.LayoutParams levelLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.55f);
        levelLp.setMarginStart(dp(8));
        filterRow.addView(levelField, levelLp);
        root.addView(filterRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout listHost = new FrameLayout(this);
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        list = new FastScrollerRecyclerView(this);
        list.setLayoutManager(layoutManager);
        // Default add/remove animations re-layout every insert; during log
        // bursts they draw on top of each other. Kills the overlapping text.
        list.setItemAnimator(null);
        list.setAdapter(adapter);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                int last = layoutManager.findLastCompletelyVisibleItemPosition();
                autoScroll = last < 0 || last >= adapter.getItemCount() - 2;
            }
        });
        list.setId(View.generateViewId());
        listHost.addView(list, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        emptyView = new TextView(this);
        emptyView.setText(R.string.logcat_empty);
        emptyView.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(emptyView);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setId(View.generateViewId());
        emptyView.setVisibility(View.GONE);
        listHost.addView(emptyView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        crashList = new RecyclerView(this);
        crashList.setLayoutManager(new LinearLayoutManager(this));
        crashList.setItemAnimator(null);
        crashList.setAdapter(crashAdapter);
        crashList.setId(View.generateViewId());
        crashList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                // Keep auto-scroll in sync with the crashes list too.
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm != null) {
                    int last = lm.findLastCompletelyVisibleItemPosition();
                    autoScroll = last < 0 || last >= crashAdapter.getItemCount() - 2;
                }
            }
        });
        listHost.addView(crashList, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        crashList.setVisibility(View.GONE);
        emptyCrashesView = new TextView(this);
        emptyCrashesView.setText(R.string.logcat_crashes_empty);
        emptyCrashesView.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(emptyCrashesView);
        emptyCrashesView.setGravity(Gravity.CENTER);
        emptyCrashesView.setId(View.generateViewId());
        emptyCrashesView.setVisibility(View.GONE);
        listHost.addView(emptyCrashesView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(listHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controlsBar = controls;
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(12), dp(8), dp(12), dp(8));
        pauseBtn = controlButton(getString(R.string.logcat_pause), v -> togglePause());
        controls.addView(pauseBtn, rowWeight(false));
        crashTypesBtn = controlButton(getString(R.string.logcat_crash_types),
                v -> showCrashTypeSettingsDialog());
        crashTypesBtn.setVisibility(View.GONE); // Crashes tab only (see selectTab)
        controls.addView(crashTypesBtn, rowWeight(false));
        recordBtn = controlButton(getString(R.string.logcat_record), v -> toggleRecording());
        controls.addView(recordBtn, rowWeight(true));
        controls.addView(controlButton(getString(R.string.logcat_clear), v -> clearActiveTab()), rowWeight(true));
        controls.addView(controlButton(getString(R.string.logcat_save), v -> saveLogs()), rowWeight(true));
        root.addView(controls, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        ParkedLogcatState parked = takeParkedState(ParkedLogcatState.class);
        if (parked == null && savedInstanceState != null) {
            parked = new ParkedLogcatState(
                    savedInstanceState.getBoolean(KEY_PAUSED, false),
                    savedInstanceState.getBoolean(KEY_AUTOSCROLL, true),
                    savedInstanceState.getString(KEY_QUERY, ""),
                    savedInstanceState.getInt(KEY_LEVEL_POS, 0),
                    savedInstanceState.getInt(KEY_TAB, 0));
        }
        if (parked != null) {
            paused = parked.paused;
            autoScroll = parked.autoScroll;
            selectedTab = Math.max(0, Math.min(1, parked.tab));
            if (pauseBtn != null) {
                pauseBtn.setText(paused ? R.string.logcat_resume : R.string.logcat_pause);
            }
            if (searchBox != null && parked.rawQuery != null && !parked.rawQuery.isEmpty()) {
                searchBox.setText(parked.rawQuery);
                query = parked.rawQuery.trim().toLowerCase(Locale.ROOT);
            }
            if (levelField != null && parked.levelPos >= 0
                    && parked.levelPos < levelLabels().size()
                    && levelField.getEditText() instanceof MaterialAutoCompleteTextView levelInput) {
                levelInput.setText(levelLabels().get(parked.levelPos), false);
                minLevel = parked.levelPos - 1;
            }
        }
        // Crash notification may open this activity directly on the crashes tab.
        handleCrashDeepLink(getIntent(), false);
        EditorLongPressHints.showIfNeeded(this, "logcat", R.string.sidebar_logcat,
                EditorLongPressHints.minimizeHint(),
                EditorLongPressHints.hint(R.string.lp_target_logcat_row, R.string.lp_action_logcat_menu));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        ParkedLogcatState state = (ParkedLogcatState) createParkedStateForMinimize();
        outState.putBoolean(KEY_PAUSED, state.paused);
        outState.putBoolean(KEY_AUTOSCROLL, state.autoScroll);
        outState.putString(KEY_QUERY, state.rawQuery);
        outState.putInt(KEY_LEVEL_POS, state.levelPos);
        outState.putInt(KEY_TAB, state.tab);
        outState.putBoolean(KEY_NOTIF_PROMPTED, notificationPermissionPrompted);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleCrashDeepLink(intent, true);
    }

    /**
     * Crash-notification deep link: opens the Crashes tab and remembers the
     * crash id so it can be scrolled to once visible (immediately when the
     * activity is already started, otherwise from onStart after hydration).
     */
    private void handleCrashDeepLink(Intent intent, boolean applyNow) {
        if (intent == null || intent.getIntExtra(LogcatService.EXTRA_TAB, -1) != 1) return;
        selectedTab = 1;
        pendingCrashId = intent.getLongExtra(LogcatService.EXTRA_CRASH_ID, -1);
        if (applyNow) {
            selectTab(selectedTab);
            scrollToPendingCrash();
        }
    }

    private void scrollToPendingCrash() {
        if (pendingCrashId < 0) return;
        long targetId = pendingCrashId;
        pendingCrashId = -1;
        for (int i = 0; i < visibleCrashes.size(); i++) {
            if (visibleCrashes.get(i).id == targetId) {
                if (crashList != null) crashList.scrollToPosition(i);
                return;
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // The capture lives in the service: opening this screen is what
        // starts it (never at app launch unless the user turns that on).
        LogcatService.start(this);
        ensureNotificationsVisible();
        LogcatService.applyCrashTypePrefs(this);
        lastSeenId = -1;
        LogcatService.addListener(this);
        LogcatService.addCrashListener(this);
        LogcatService.addRecordingListener(this);
        hydrateFromService();
        hydrateCrashes();
        selectTab(selectedTab); // applies parked tab and refreshes the view
        scrollToPendingCrash();
        banner.setText(LogcatService.isRunning() ? R.string.logcat_live : R.string.logcat_starting);
        updateRecordButton();
    }

    @Override
    protected void onStop() {
        super.onStop();
        LogcatService.removeListener(this);
        LogcatService.removeCrashListener(this);
        LogcatService.removeRecordingListener(this);
        // Never stop capture while recording is active - the recording would be lost.
        if (!LogcatService.isRecording()) {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
            if (!prefs.getBoolean(LogcatService.PREF_KEEP_RUNNING, true)) {
                LogcatService.stop(this);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }

    /** Switches between the logs and crashes views. */
    private void selectTab(int tab) {
        selectedTab = tab;
        boolean logs = tab == 0;
        applyTabStyle(tabLogs, logs);
        applyTabStyle(tabCrashes, !logs);
        // Both tabs always tappable; the selected state carries the styling.
        tabLogs.setEnabled(true);
        tabCrashes.setEnabled(true);
        // Logs-only controls hide on the Crashes tab (and vice versa below).
        if (levelField != null) levelField.setVisibility(logs ? View.VISIBLE : View.GONE);
        if (pauseBtn != null) pauseBtn.setVisibility(logs ? View.VISIBLE : View.GONE);
        if (crashTypesBtn != null) crashTypesBtn.setVisibility(logs ? View.GONE : View.VISIBLE);
        list.setVisibility(logs ? View.VISIBLE : View.GONE);
        emptyView.setVisibility(logs && visible.isEmpty() ? View.VISIBLE : View.GONE);
        crashList.setVisibility(logs ? View.GONE : View.VISIBLE);
        emptyCrashesView.setVisibility(!logs && visibleCrashes.isEmpty() ? View.VISIBLE : View.GONE);
        if (!logs) {
            applyCrashFilters();
            if (!visibleCrashes.isEmpty()) crashList.scrollToPosition(visibleCrashes.size() - 1);
        } else if (autoScroll && !visible.isEmpty()) {
            list.scrollToPosition(visible.size() - 1);
        }
        updateControlLabels();
    }

    private List<String> levelLabels() {
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.logcat_level_all));
        labels.add(getString(R.string.logcat_level_verbose));
        labels.add(getString(R.string.logcat_level_debug));
        labels.add(getString(R.string.logcat_level_info));
        labels.add(getString(R.string.logcat_level_warning));
        labels.add(getString(R.string.logcat_level_error));
        labels.add(getString(R.string.logcat_level_fatal));
        labels.add(getString(R.string.logcat_level_silent));
        return labels;
    }

    private int modeSubtitle() {
        LogcatReader.Mode mode = LogcatService.determineMode(this);
        return switch (mode) {
            case ROOT -> R.string.logcat_mode_root;
            case SHIZUKU -> R.string.logcat_mode_shizuku;
            default -> R.string.logcat_mode_own;
        };
    }

    /** Pulls everything the service already captured, then only new lines flow in. */
    private void hydrateFromService() {
        visible.clear();
        List<LogcatReader.LogLine> snapshot = LogcatService.snapshotBuffer();
        for (LogcatReader.LogLine line : snapshot) {
            if (matches(line)) visible.add(line);
        }
        lastSeenId = snapshot.isEmpty() ? -1 : snapshot.get(snapshot.size() - 1).id;
        adapter.notifyDataSetChanged();
        if (!visible.isEmpty()) list.scrollToPosition(visible.size() - 1);
        refreshEmpty();
    }

    /** Pulls crashes already detected by the service. */
    private void hydrateCrashes() {
        applyCrashFilters();
        updateCrashBadge();
    }

    /** Crashes tab label: plain at zero, {@code Crashes (n)} above it. */
    private void updateCrashBadge() {
        if (tabCrashes == null) return;
        int count = LogcatService.snapshotCrashes().size();
        tabCrashes.setText(count > 0
                ? getString(R.string.logcat_tab_crashes_count, count)
                : getString(R.string.logcat_tab_crashes));
    }

    private void refreshEmpty() {
        boolean logs = selectedTab == 0;
        emptyView.setVisibility(logs && visible.isEmpty() ? View.VISIBLE : View.GONE);
        emptyCrashesView.setVisibility(!logs && visibleCrashes.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Equal-share button in a page row. Non-first buttons carry the row's
     * consistent 8dp gap (the same gap the filter row uses before the level
     * select); the swapped Pause/Crash-types pair both omit it as they share
     * the first slot. Vertical centering keeps row-mates aligned even if a
     * label's natural height grows.
     */
    private LinearLayout.LayoutParams rowWeight(boolean startMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.gravity = Gravity.CENTER_VERTICAL;
        if (startMargin) lp.setMarginStart(dp(8));
        return lp;
    }

    private MaterialButton tabButton(String text, boolean selected, View.OnClickListener onClick) {
        MaterialButton btn = UiButtons.create(this, text, UiButtons.Variant.OUTLINED);
        AppFont.applyTo(btn);
        // Tabs are half-width, so labels stay on one line at a uniform 48dp
        // height instead of wrapping taller than their row-mate.
        btn.setMaxLines(1);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        applyTabStyle(btn, selected);
        btn.setEnabled(true);
        btn.setOnClickListener(onClick);
        return btn;
    }

    /**
     * Selected tab is a filled pill; unselected is outlined. Both tabs start
     * from the same outlined variant and swap theme-token tints here, so the
     * fill follows {@link #selectTab(int)} instead of staying on whichever
     * tab was created selected.
     */
    private void applyTabStyle(MaterialButton btn, boolean selected) {
        btn.setSelected(selected);
        if (selected) {
            btn.setBackgroundTintList(ColorStateList.valueOf(MaterialColors.getColor(btn,
                    com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0)));
            btn.setStrokeWidth(0);
            btn.setTextColor(MaterialColors.getColor(btn,
                    com.google.android.material.R.attr.colorOnSecondaryContainer, Color.BLACK));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            btn.setStrokeWidth(dp(1));
            btn.setStrokeColor(ColorStateList.valueOf(MaterialColors.getColor(btn,
                    com.google.android.material.R.attr.colorOutline, Color.GRAY)));
            btn.setTextColor(MaterialColors.getColor(btn,
                    com.google.android.material.R.attr.colorPrimary, Color.BLUE));
        }
    }

    private MaterialButton controlButton(String text, View.OnClickListener onClick) {
        MaterialButton btn = UiButtons.create(this, text, UiButtons.Variant.OUTLINED);
        AppFont.applyTo(btn);
        // Bottom-row slots are quarter-width, so the longest labels
        // ("Crash types", "Stop recording") wrap to two lines. A shared
        // 56dp minimum height (above the 48dp target) gives every control
        // button that two-line height, keeping the row's pills level
        // instead of just the wrapping one dropping below its siblings.
        // Tighter horizontal padding frees text room within the slot
        // without changing the buttons' vertical padding.
        btn.setMinHeight(dp(56));
        btn.setMinimumHeight(dp(56));
        btn.setPaddingRelative(dp(8), btn.getPaddingTop(), dp(8), btn.getPaddingBottom());
        btn.setOnClickListener(onClick);
        return btn;
    }

    private void updateControlLabels() {
        if (pauseBtn != null) pauseBtn.setText(paused ? R.string.logcat_resume : R.string.logcat_pause);
        updateRecordButton();
    }

    @Override
    public void onLines(List<LogcatReader.LogLine> lines) {
        int added = 0;
        for (LogcatReader.LogLine line : lines) {
            if (line.id <= lastSeenId) continue;
            lastSeenId = line.id;
            if (paused) continue;
            if (matches(line)) {
                visible.add(line);
                added++;
            }
        }
        if (added > 0) {
            adapter.notifyItemRangeInserted(visible.size() - added, added);
            if (selectedTab == 0 && autoScroll) list.scrollToPosition(visible.size() - 1);
        }
        refreshEmpty();
    }

    @Override
    public void onCrash(AppCrash crash) {
        updateCrashBadge();
        // Like onLines: while paused the append is skipped; resuming
        // re-filters from the service snapshot (see togglePause).
        if (paused) {
            refreshEmpty();
            return;
        }
        if (matchesCrash(crash)) {
            visibleCrashes.add(crash);
            crashAdapter.notifyItemInserted(visibleCrashes.size() - 1);
            if (selectedTab == 1 && autoScroll) crashList.scrollToPosition(visibleCrashes.size() - 1);
        }
        refreshEmpty();
    }

    /** Recording finished (on the recording thread): toast the saved path or the failure. */
    @Override
    public void onRecordingStopped(File file, boolean failed, String error) {
        handler.post(() -> {
            updateRecordButton();
            if (failed) {
                feedback( getString(R.string.logcat_recording_failed));
            } else if (file != null) {
                feedback(
                        getString(R.string.logcat_recording_saved, file.getAbsolutePath()));
            }
        });
    }

    @Override
    public void onEof(String error) {
        if (isFinishing() || isDestroyed()) return;
        banner.setText(R.string.logcat_stream_ended);
        invalidateOptionsMenu();
    }

    /**
     * The filter bar searches every aspect of an entry - tag, message,
     * package, uid, pid, tid - which is what the long-press "search by"
     * actions rely on.
     */
    private boolean matches(LogcatReader.LogLine line) {
        if (minLevel >= 0 && line.levelIndex() < minLevel) return false;
        if (query.isEmpty()) return true;
        return (line.tag != null && line.tag.toLowerCase(Locale.ROOT).contains(query))
                || (line.content != null && line.content.toLowerCase(Locale.ROOT).contains(query))
                || (line.packageName != null && line.packageName.toLowerCase(Locale.ROOT).contains(query))
                || (line.uid != null && line.uid.toLowerCase(Locale.ROOT).contains(query))
                || (line.pid != null && line.pid.contains(query))
                || (line.tid != null && line.tid.contains(query));
    }

    private boolean matchesCrash(AppCrash crash) {
        if (query.isEmpty()) return true;
        String q = query;
        if (crash.packageName != null
                && crash.packageName.toLowerCase(Locale.ROOT).contains(q)) return true;
        if (crash.crashType != null
                && crash.crashType.readableName.toLowerCase(Locale.ROOT).contains(q)) return true;
        // Search every line of the dump, not just the first.
        for (LogcatReader.LogLine line : crash.lines) {
            if (line == null) continue;
            if ((line.content != null && line.content.toLowerCase(Locale.ROOT).contains(q))
                    || (line.tag != null && line.tag.toLowerCase(Locale.ROOT).contains(q))
                    || (line.packageName != null
                    && line.packageName.toLowerCase(Locale.ROOT).contains(q))
                    || (line.uid != null && line.uid.toLowerCase(Locale.ROOT).contains(q))
                    || (line.pid != null && line.pid.contains(q))
                    || (line.tid != null && line.tid.contains(q))) {
                return true;
            }
        }
        return false;
    }

    private void applyFilters() {
        visible.clear();
        for (LogcatReader.LogLine line : LogcatService.snapshotBuffer()) {
            if (matches(line)) visible.add(line);
        }
        adapter.notifyDataSetChanged();
        if (!paused && !visible.isEmpty() && selectedTab == 0) list.scrollToPosition(visible.size() - 1);
        refreshEmpty();
    }

    private void applyCrashFilters() {
        visibleCrashes.clear();
        for (AppCrash crash : LogcatService.snapshotCrashes()) {
            if (matchesCrash(crash)) visibleCrashes.add(crash);
        }
        crashAdapter.notifyDataSetChanged();
        refreshEmpty();
    }

    private void togglePause() {
        paused = !paused;
        pauseBtn.setText(paused ? R.string.logcat_resume : R.string.logcat_pause);
        if (!paused) {
            applyFilters();
            applyCrashFilters();
        }
    }

    private void toggleRecording() {
        if (LogcatService.isRecording()) {
            LogcatService.stopRecording();
        } else {
            LogcatService.startRecording(this);
            if (!LogcatService.isRecording()) {
                feedback( getString(R.string.logcat_recording_failed));
            }
        }
        updateRecordButton();
    }

    private void updateRecordButton() {
        if (recordBtn != null) {
            recordBtn.setText(LogcatService.isRecording()
                    ? R.string.logcat_record_stop : R.string.logcat_record);
        }
    }

    private void clearActiveTab() {
        if (selectedTab == 1) {
            AlertDialog clearDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.logcat_clear)
                    .setMessage(R.string.logcat_crashes_clear_confirm)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        LogcatService.clearCrashes();
                        visibleCrashes.clear();
                        crashAdapter.notifyDataSetChanged();
                        updateCrashBadge();
                        refreshEmpty();
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyChrome(clearDialog);
        } else {
            clearLogs();
        }
    }

    private void clearLogs() {
        LogcatService.clearBuffer();
        visible.clear();
        adapter.notifyDataSetChanged();
        refreshEmpty();
    }

    private void showEntryMenu(LogcatReader.LogLine line, View anchor) {
        String subject = line.packageName != null ? line.packageName
                : (line.uid != null ? line.uid : "?");
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, getString(R.string.logcat_filter_package, subject));
            menu.add(0, 2, 1, getString(R.string.logcat_filter_tag, line.tag));
            menu.add(0, 3, 2, getString(R.string.logcat_filter_uid, line.uid));
            menu.add(0, 4, 3, getString(R.string.logcat_filter_pid, line.pid));
            menu.add(0, 5, 4, getString(R.string.logcat_copy));
        }, item -> {
            switch (item.getItemId()) {
                case 1: setFilterText(subject); break;
                case 2: setFilterText(line.tag); break;
                case 3: setFilterText(line.uid); break;
                case 4: setFilterText(line.pid); break;
                case 5:
                    copyText(formatLine(line));
                    feedback( getString(R.string.logcat_copied));
                    break;
            }
            return true;
        });
    }

    private void showCrashMenu(AppCrash crash, View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, getString(R.string.logcat_filter_package, crash.packageName));
            menu.add(0, 2, 1, getString(R.string.logcat_crash_copy));
            menu.add(0, 3, 2, getString(R.string.logcat_crash_save));
            menu.add(0, 4, 3, getString(R.string.logcat_crash_delete));
        }, item -> {
            switch (item.getItemId()) {
                case 1: setFilterText(crash.packageName); break;
                case 2:
                    copyText(crashFormat(crash));
                    feedback( getString(R.string.logcat_copied));
                    break;
                case 3: saveCrash(crash); break;
                case 4:
                    AlertDialog deleteDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.logcat_crash_delete)
                            .setMessage(getString(R.string.logcat_crash_delete_confirm, crash.packageName))
                            .setPositiveButton(android.R.string.ok, (d, w) -> {
                                LogcatService.removeCrash(crash);
                                visibleCrashes.remove(crash);
                                crashAdapter.notifyDataSetChanged();
                                updateCrashBadge();
                                refreshEmpty();
                            })
                            .setNegativeButton(android.R.string.cancel, null));
                    applyChrome(deleteDialog);
                    break;
            }
            return true;
        });
    }

    private void setFilterText(String value) {
        if (value == null) return;
        searchBox.setText(value);
        searchBox.setSelection(searchBox.getText().length());
    }

    private String formatLine(LogcatReader.LogLine line) {
        return timeFormat.get().format(new Date(line.timeMs)) + " "
                + line.level + "/" + (line.packageName != null ? line.packageName : line.uid)
                + " " + line.pid + " " + line.tid + " " + line.tag + ": " + line.content;
    }

    /** Renders one crash as text for copy/save/detail. */
    private String crashFormat(AppCrash crash) {
        StringBuilder sb = new StringBuilder();
        sb.append("MP Manager - LogFox-style crash dump\n");
        sb.append("Package: ").append(crash.packageName).append("\n");
        sb.append("Type: ").append(crash.crashType.readableName).append("\n");
        sb.append("Time: ").append(timeFormat.get().format(new Date(crash.dateAndTime))).append("\n\n");
        for (LogcatReader.LogLine line : crash.lines) {
            sb.append(formatLine(line)).append('\n');
        }
        return sb.toString();
    }

    private void copyText(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("log", text));
        }
    }

    private void saveLogs() {
        AppExecutors.io().execute(() -> {
            String name = "mpmanager_logcat_"
                    + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
            File out = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), name);
            try {
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                        new FileOutputStream(out), StandardCharsets.UTF_8))) {
                    for (LogcatReader.LogLine line : LogcatService.snapshotBuffer()) {
                        w.write(formatLine(line));
                        w.newLine();
                    }
                }
                handler.post(() -> feedback(
                        getString(R.string.logcat_saved_to, out.getAbsolutePath())));
            } catch (Exception e) {
                handler.post(() -> feedback(
                        getString(R.string.logcat_save_failed, e.getMessage())));
            }
        });
    }

    private void saveCrash(AppCrash crash) {
        AppExecutors.io().execute(() -> {
            String safe = crash.packageName.replaceAll("[^A-Za-z0-9_.-]", "_");
            String name = "mpmanager_crash_" + safe + "_" + crash.dateAndTime + ".txt";
            File out = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), name);
            try {
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                        new FileOutputStream(out), StandardCharsets.UTF_8))) {
                    w.write(crashFormat(crash));
                }
                handler.post(() -> feedback(
                        getString(R.string.logcat_saved_to, out.getAbsolutePath())));
            } catch (Exception e) {
                handler.post(() -> feedback(
                        getString(R.string.logcat_save_failed, e.getMessage())));
            }
        });
    }

    /**
     * Bounded-scroll equivalent of UIHelper's dialog precedent (48dp minimum
     * viewport, 55% screen cap): AppCompat replaces custom-view LayoutParams
     * during attachment, so measurement is bounded instead, respecting the
     * space left by the title/actions.
     */
    private NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(dp(48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private void showCrashDetail(AppCrash crash) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView info = new TextView(dialogContext);
        info.setTextSize(13);
        info.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        AppFont.applyTo(info);
        info.setText(crash.packageName + "  ·  " + crash.crashType.readableName + "  ·  "
                + timeFormat.get().format(new Date(crash.dateAndTime)));
        box.addView(info);

        TextView divider = new TextView(dialogContext);
        divider.setTextSize(10);
        divider.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(divider);
        divider.setText("------------------------------");
        box.addView(divider);

        String crashText = crashFormat(crash);

        TextView content = new TextView(dialogContext);
        content.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        content.setTextSize(12);
        content.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        AppFont.applyTo(content);
        content.setText(crashText);
        // Bounded scroll (UIHelper.boundedScroll precedent): a wrap-content
        // dialog would measure a weighted/0-height ScrollView to zero.
        NestedScrollView scroll = boundedScroll(dialogContext, content);
        box.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog detailDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.logcat_crash_detail)
                .setView(box)
                .setPositiveButton(R.string.logcat_crash_copy, (d, w) -> {
                    copyText(crashText);
                    feedback(getString(R.string.logcat_copied));
                })
                .setNegativeButton(R.string.logcat_crash_save, (d, w) -> saveCrash(crash))
                .setNeutralButton(android.R.string.cancel, null));
        applyChrome(detailDialog);
    }

    private void createHomeShortcut() {
        if (Build.VERSION.SDK_INT < 26) {
            feedback( getString(R.string.logcat_shortcut_old_android));
            return;
        }
        try {
            ShortcutManager sm = getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                feedback( getString(R.string.logcat_shortcut_unsupported));
                return;
            }
            Intent intent = new Intent(this, LogcatActivity.class);
            intent.setAction(Intent.ACTION_MAIN);
            ShortcutInfo info =
                    new ShortcutInfo.Builder(this, "logcat_viewer")
                            .setShortLabel(getString(R.string.sidebar_logcat))
                            .setIcon(io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons.create(
                                    this, R.drawable.terminal_24px, ToolShortcuts.activeAppIconRes(this)))
                            .setIntent(intent)
                            .build();
            sm.requestPinShortcut(info, null);
        } catch (Exception e) {
            feedback( getString(R.string.logcat_save_failed, e.getMessage()));
        }
    }

    /**
     * Per-type crash collection toggles (LogFox parity). Each toggle persists
     * and applies to the detector immediately; the service re-applies the
     * stored prefs on start.
     */
    private void showCrashTypeSettingsDialog() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 20);
        box.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, 0);
        box.addView(MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.logcat_collect_java),
                prefs.getBoolean(LogcatService.PREF_CRASH_JAVA, true),
                checked -> LogcatService.setCrashTypeEnabled(this, CrashType.JAVA, checked)));
        box.addView(MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.logcat_collect_jni),
                prefs.getBoolean(LogcatService.PREF_CRASH_JNI, true),
                checked -> LogcatService.setCrashTypeEnabled(this, CrashType.JNI, checked)));
        box.addView(MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.logcat_collect_anr),
                prefs.getBoolean(LogcatService.PREF_CRASH_ANR, true),
                checked -> LogcatService.setCrashTypeEnabled(this, CrashType.ANR, checked)));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.logcat_crash_types)
                .setView(box)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void showSettingsDialog() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 20);
        box.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, 0);
        MaterialCheckBox keepRunning = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.logcat_keep_running),
                prefs.getBoolean(LogcatService.PREF_KEEP_RUNNING, true), null);
        box.addView(keepRunning);
        MaterialCheckBox autoStart = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.logcat_auto_start),
                prefs.getBoolean(LogcatService.PREF_AUTO_START, false), null);
        box.addView(autoStart);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.logcat_settings)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    boolean keep = keepRunning.isChecked();
                    boolean auto = autoStart.isChecked();
                    prefs.edit()
                            .putBoolean(LogcatService.PREF_KEEP_RUNNING, keep)
                            .putBoolean(LogcatService.PREF_AUTO_START, auto)
                            .apply();
                    if ((keep || auto) && !LogcatService.canPostNotifications(this)) {
                        notificationPermissionPrompted = false;
                        ensureNotificationsVisible();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void ensureNotificationsVisible() {
        if (LogcatService.canPostNotifications(this)) {
            if (LogcatService.isNotificationSuppressed()) {
                LogcatService.refreshNotification();
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            if (!notificationPermissionPrompted) {
                notificationPermissionPrompted = true;
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
            return;
        }
        if (!notificationPermissionPrompted) {
            notificationPermissionPrompted = true;
            showNotificationBlockedFeedback();
        }
    }

    private void showNotificationBlockedFeedback() {
        if (controlsBar != null) {
            controlsBar.post(this::postNotificationBlockedSnackbar);
        } else {
            postNotificationBlockedSnackbar();
        }
    }

    private void postNotificationBlockedSnackbar() {
        if (isFinishing() || isDestroyed()) return;
        View content = findViewById(android.R.id.content);
        View rootView = content != null ? content : getWindow().getDecorView();
        // Keep this Snackbar. The action button needs a direct Snackbar.
        Snackbar snackbar = Snackbar.make(rootView,
                R.string.logcat_notification_permission, Snackbar.LENGTH_LONG);
        if (controlsBar != null && controlsBar.isShown()) {
            snackbar.setAnchorView(controlsBar);
        }
        snackbar.setAction(R.string.logcat_settings, v -> openAppNotificationSettings());
        snackbar.show();
    }

    private void openAppNotificationSettings() {
        Intent intent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        try {
            startActivity(intent);
        } catch (Exception fallback) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            } catch (Exception ignored) {
            }
        }
    }

    private void stopBackgroundCapture() {
        LogcatService.stop(this);
        MpFeedback.show(this, getString(R.string.logcat_service_stopped), null);
        finish();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_ADD_SHORTCUT, Menu.NONE, R.string.logcat_add_shortcut);
        menu.add(Menu.NONE, MENU_SETTINGS, Menu.NONE, R.string.logcat_settings);
        menu.add(Menu.NONE, MENU_STOP_SERVICE, Menu.NONE, R.string.logcat_stop_service);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem stopItem = menu.findItem(MENU_STOP_SERVICE);
        if (stopItem != null) {
            stopItem.setVisible(LogcatService.isRunning() || LogcatService.isRecording());
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == MENU_ADD_SHORTCUT) createHomeShortcut();
        else if (id == MENU_SETTINGS) showSettingsDialog();
        else if (id == MENU_STOP_SERVICE) stopBackgroundCapture();
        else return super.onOptionsItemSelected(item);
        return true;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void feedback(CharSequence message) {
        MpFeedback.show(this, message, controlsBar);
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

    private final class LogcatAdapter extends RecyclerView.Adapter<LogcatAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout box = new LinearLayout(LogcatActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(8), dp(3), dp(8), dp(3));

            LinearLayout head = new LinearLayout(LogcatActivity.this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            TextView time = monoText(11, false);
            time.setId(View.generateViewId());
            head.addView(time, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView level = monoText(11, true);
            level.setId(View.generateViewId());
            level.setPadding(dp(6), 0, dp(6), 0);
            head.addView(level, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView tag = monoText(12, true);
            tag.setId(View.generateViewId());
            tag.setTextColor(MaterialColors.getColor(LogcatActivity.this,
                    android.R.attr.colorPrimary, Color.BLUE));
            head.addView(tag, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(head, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView content = monoText(12, false);
            content.setId(View.generateViewId());
            content.setTextColor(MaterialColors.getColor(LogcatActivity.this,
                    com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            box.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new Holder(box, time, level, tag, content);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            LogcatReader.LogLine line = visible.get(position);
            h.currentLine = line;
            h.time.setText(timeFormat.get().format(new Date(line.timeMs)));
            h.level.setText(String.valueOf(line.level));
            h.level.setTextColor(LEVEL_COLORS[line.levelIndex()]);
            h.tag.setText(line.tag);
            h.content.setText(line.content);
        }

        @Override
        public int getItemCount() {
            return visible.size();
        }

        // Intentional monospace log data, not app-font chrome.
        private TextView monoText(int sp, boolean bold) {
            TextView tv = new TextView(LogcatActivity.this);
            tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextSize(sp);
            return tv;
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView time, level, tag, content;
            LogcatReader.LogLine currentLine;

            Holder(View root, TextView time, TextView level, TextView tag, TextView content) {
                super(root);
                this.time = time;
                this.level = level;
                this.tag = tag;
                this.content = content;
                root.setOnLongClickListener(v -> {
                    if (currentLine != null) showEntryMenu(currentLine, root);
                    return true;
                });
            }
        }
    }

    private final class CrashAdapter extends RecyclerView.Adapter<CrashAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout box = new LinearLayout(LogcatActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(8), dp(3), dp(8), dp(3));

            LinearLayout head = new LinearLayout(LogcatActivity.this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            TextView time = monoText(11, false);
            time.setId(View.generateViewId());
            head.addView(time, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView type = monoText(11, true);
            type.setId(View.generateViewId());
            type.setPadding(dp(6), 0, dp(6), 0);
            head.addView(type, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(head, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView pkg = monoText(12, false);
            pkg.setId(View.generateViewId());
            pkg.setTextColor(MaterialColors.getColor(LogcatActivity.this,
                    com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            box.addView(pkg, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new Holder(box, time, type, pkg);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            AppCrash crash = visibleCrashes.get(position);
            h.currentCrash = crash;
            h.time.setText(timeFormat.get().format(new Date(crash.dateAndTime)));
            h.type.setText(crash.crashType.readableName);
            h.type.setTextColor(crashColor(crash.crashType));
            h.pkg.setText(crash.packageName);
        }

        @Override
        public int getItemCount() {
            return visibleCrashes.size();
        }

        private TextView monoText(int sp, boolean bold) {
            TextView tv = new TextView(LogcatActivity.this);
            tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextSize(sp);
            return tv;
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView time, type, pkg;
            AppCrash currentCrash;

            Holder(View root, TextView time, TextView type, TextView pkg) {
                super(root);
                this.time = time;
                this.type = type;
                this.pkg = pkg;
                root.setOnClickListener(v -> {
                    if (currentCrash != null) showCrashDetail(currentCrash);
                });
                root.setOnLongClickListener(v -> {
                    if (currentCrash != null) showCrashMenu(currentCrash, root);
                    return true;
                });
            }
        }
    }
}
