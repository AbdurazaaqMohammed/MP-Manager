package io.github.abdurazaaqmohammed.feature.system;

import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Live RAM & Process Monitor displaying real-time PSS, VmRSS, and Java Heap usage,
 * User/System/Visible process filters, Root/Shizuku privilege indicators, and force-stop controls.
 */
public class ProcessMonitorActivity extends BaseActivity {

    private static final long AUTO_REFRESH_MS = 2500L;
    private static final String KEY_SCROLL_STATE = "process_monitor_scroll_state";
    private static final String KEY_SCROLL_POS = "process_monitor_scroll_pos";
    private static final String KEY_QUERY = "process_monitor_query";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ProcessMetricsReader.ProcessEntry> allEntries = new ArrayList<>();
    private final List<ProcessMetricsReader.ProcessEntry> displayedEntries = new ArrayList<>();

    private TextView ramSummaryText;
    private TextView ramSubText;
    private LinearProgressIndicator ramProgress;
    private Chip permissionChip;
    private MaterialSwitch autoRefreshSwitch;
    private ProcessMetricsReader.ProcessFilter currentFilter = ProcessMetricsReader.ProcessFilter.ALL;
    private String currentQuery = "";
    private String pendingQuery;
    private RecyclerView list;
    private android.os.Parcelable pendingScrollState;
    private int pendingScrollPosition = -1;
    private ProcessAdapter adapter;
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private volatile PrivilegeManager.Backend cachedBackend = PrivilegeManager.Backend.NONE;
    private boolean isResumedActivity = false;

    private final Runnable autoRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && autoRefreshSwitch != null && autoRefreshSwitch.isChecked()) {
                refreshProcesses();
                handler.postDelayed(this, AUTO_REFRESH_MS);
            }
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingQuery = savedInstanceState.getString(KEY_QUERY);
            pendingScrollState = savedInstanceState.getParcelable(KEY_SCROLL_STATE);
            pendingScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.process_monitor_title);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        root.addView(toolbar);

        int pad = dp(12);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, dp(4), pad, pad);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        MaterialCardView summaryCard = new MaterialCardView(this);
        summaryCard.setUseCompatPadding(true);
        LinearLayout summaryBox = new LinearLayout(this);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        summaryBox.setPadding(pad, pad, pad, pad);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        ramSummaryText = new TextView(this);
        ramSummaryText.setTextSize(15f);
        ramSummaryText.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headerRow.addView(ramSummaryText, sumLp);

        permissionChip = new Chip(this);
        permissionChip.setClickable(false);
        headerRow.addView(permissionChip);
        summaryBox.addView(headerRow);

        ramProgress = new LinearProgressIndicator(this);
        ramProgress.setMax(100);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progLp.topMargin = dp(6);
        progLp.bottomMargin = dp(6);
        summaryBox.addView(ramProgress, progLp);

        ramSubText = new TextView(this);
        ramSubText.setTextSize(12.5f);
        summaryBox.addView(ramSubText);

        LinearLayout controlsRow = new LinearLayout(this);
        controlsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ctrlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctrlLp.topMargin = dp(8);

        autoRefreshSwitch = new MaterialSwitch(this);
        autoRefreshSwitch.setText(R.string.process_monitor_auto_refresh);
        autoRefreshSwitch.setChecked(true);
        autoRefreshSwitch.setOnCheckedChangeListener((b, checked) -> {
            handler.removeCallbacks(autoRefreshTask);
            if (checked && isResumedActivity) handler.postDelayed(autoRefreshTask, AUTO_REFRESH_MS);
        });
        controlsRow.addView(autoRefreshSwitch, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton refreshBtn = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        refreshBtn.setText(R.string.process_refresh);
        refreshBtn.setOnClickListener(v -> refreshProcesses());
        controlsRow.addView(refreshBtn);
        summaryBox.addView(controlsRow, ctrlLp);

        summaryCard.addView(summaryBox);
        content.addView(summaryCard);

        ChipGroup filterGroup = new ChipGroup(this);
        filterGroup.setSingleSelection(true);
        filterGroup.setSelectionRequired(true);

        Chip allChip = createFilterChip(R.string.process_filter_all, true);
        Chip userChip = createFilterChip(R.string.process_filter_user, false);
        Chip systemChip = createFilterChip(R.string.process_filter_system, false);
        filterGroup.addView(allChip);
        filterGroup.addView(userChip);
        filterGroup.addView(systemChip);
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(userChip.getId())) {
                currentFilter = ProcessMetricsReader.ProcessFilter.USER;
            } else if (checkedIds.contains(systemChip.getId())) {
                currentFilter = ProcessMetricsReader.ProcessFilter.SYSTEM;
            } else {
                currentFilter = ProcessMetricsReader.ProcessFilter.ALL;
            }
            applyFilter();
        });
        content.addView(filterGroup);

        TextView visibilityNotice = new TextView(this);
        visibilityNotice.setText(R.string.process_visibility_notice);
        visibilityNotice.setTextSize(12f);
        visibilityNotice.setAlpha(0.75f);
        content.addView(visibilityNotice);

        TextInputLayout searchLayout = new TextInputLayout(this);
        searchLayout.setHint(getString(R.string.search));
        TextInputEditText searchInput = new TextInputEditText(this);
        searchInput.setSingleLine(true);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s == null ? "" : s.toString();
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchLayout.addView(searchInput);
        content.addView(searchLayout);

        RecyclerView rv = new RecyclerView(this);
        list = rv;
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ProcessAdapter();
        rv.setAdapter(adapter);
        LinearLayout.LayoutParams rvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rvLp.topMargin = dp(6);
        content.addView(rv, rvLp);

        if (pendingQuery != null && !pendingQuery.isEmpty()) {
            searchInput.setText(pendingQuery);
            pendingQuery = null;
        }

        root.addView(content);
        setContentView(root);

        permissionChip.setText(R.string.process_priv_standard);
        refreshProcesses();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_QUERY, currentQuery);
        if (list != null && list.getLayoutManager() instanceof LinearLayoutManager manager) {
            outState.putParcelable(KEY_SCROLL_STATE, manager.onSaveInstanceState());
            outState.putInt(KEY_SCROLL_POS, manager.findFirstVisibleItemPosition());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isResumedActivity = true;
        refreshProcesses();
        if (autoRefreshSwitch != null && autoRefreshSwitch.isChecked()) {
            handler.removeCallbacks(autoRefreshTask);
            handler.postDelayed(autoRefreshTask, AUTO_REFRESH_MS);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        isResumedActivity = false;
        handler.removeCallbacks(autoRefreshTask);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private Chip createFilterChip(int textRes, boolean checked) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(textRes);
        chip.setCheckable(true);
        chip.setChecked(checked);
        return chip;
    }

    private void applyPrivilegeBadge(PrivilegeManager.Backend backend) {
        if (backend == PrivilegeManager.Backend.ROOT) {
            permissionChip.setText(R.string.process_priv_root);
        } else if (backend == PrivilegeManager.Backend.SHIZUKU) {
            permissionChip.setText(R.string.process_priv_shizuku);
        } else {
            permissionChip.setText(R.string.process_priv_standard);
        }
    }

    private void refreshProcesses() {
        if (!refreshing.compareAndSet(false, true)) return;
        AppExecutors.io().execute(() -> {
            try {
                PrivilegeManager.Backend backend = PrivilegeManager.active(this);
                cachedBackend = backend;

                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo sysMem = new ActivityManager.MemoryInfo();
                if (am != null) {
                    try {
                        am.getMemoryInfo(sysMem);
                    } catch (RuntimeException ignored) {
                        // Restricted or unavailable services fall back to /proc/meminfo.
                    }
                }
                long totalKb = sysMem.totalMem > 0 ? sysMem.totalMem / 1024L : 0L;
                long availKb = sysMem.availMem > 0 ? sysMem.availMem / 1024L : 0L;
                if (totalKb <= 0L || availKb <= 0L) {
                    ProcessMetricsReader.MemSummary procMem = ProcessMetricsReader.readSystemMemInfo();
                    if (totalKb <= 0L) totalKb = procMem.totalKb;
                    if (availKb <= 0L) availKb = procMem.availableKb;
                }
                ProcessMetricsReader.MemSummary summary = new ProcessMetricsReader.MemSummary(totalKb, availKb);

                List<ProcessMetricsReader.ProcessEntry> collected = collectRunningProcesses(am, backend);
                long appHeapUsedKb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024L;
                long appHeapMaxKb = Runtime.getRuntime().maxMemory() / 1024L;

                AppExecutors.runOnUiIfAlive(this, () -> {
                    applyPrivilegeBadge(backend);
                    allEntries.clear();
                    allEntries.addAll(collected);
                    int pct = summary.totalKb > 0
                            ? (int) Math.min(100L, (summary.usedKb * 100L) / summary.totalKb) : 0;
                    ramProgress.setProgress(pct);
                    ramSummaryText.setText(getString(R.string.process_ram_summary,
                            ProcessMetricsReader.formatKb(summary.usedKb),
                            ProcessMetricsReader.formatKb(summary.totalKb),
                            pct));
                    ramSubText.setText(getString(R.string.process_heap_summary,
                            ProcessMetricsReader.formatKb(appHeapUsedKb),
                            ProcessMetricsReader.formatKb(appHeapMaxKb),
                            collected.size()));
                    applyFilter();
                });
            } finally {
                refreshing.set(false);
            }
        });
    }

    @NonNull
    private List<ProcessMetricsReader.ProcessEntry> collectRunningProcesses(
            @Nullable ActivityManager am, @NonNull PrivilegeManager.Backend backend) {
        if (backend == PrivilegeManager.Backend.ROOT || backend == PrivilegeManager.Backend.SHIZUKU) {
            List<ProcessMetricsReader.ProcessEntry> privileged = collectPrivilegedProcesses(backend);
            if (!privileged.isEmpty()) {
                return privileged;
            }
        }
        return collectStandardProcesses(am);
    }

    @NonNull
    private List<ProcessMetricsReader.ProcessEntry> collectPrivilegedProcesses(@NonNull PrivilegeManager.Backend backend) {
        String psOutput = null;
        try {
            String cmd = "ps -A -o PID,UID,RSS,NAME 2>/dev/null";
            if (backend == PrivilegeManager.Backend.ROOT) {
                ShellSession.ShellResult res = PrivilegeManager.Root.execute(this, cmd, 10);
                if (res != null && res.isSuccess()) psOutput = res.output();
            } else {
                ShellSession.Result res = PrivilegeManager.shell().exec(cmd, 10L);
                if (res != null && res.success) psOutput = res.stdout;
            }
        } catch (Exception ignored) {
        }
        List<ProcessMetricsReader.RawProcess> rawList = ProcessMetricsReader.parsePsOutput(psOutput);
        if (rawList.isEmpty()) return Collections.emptyList();

        PackageManager pm = getPackageManager();
        Map<String, ApplicationInfo> appCache = new HashMap<>();
        List<ProcessMetricsReader.ProcessEntry> out = new ArrayList<>(rawList.size());
        for (ProcessMetricsReader.RawProcess raw : rawList) {
            String processName = raw.name;
            if ("ps".equals(processName) || "sh".equals(processName) || "su".equals(processName)) {
                continue;
            }
            int slash = processName.lastIndexOf('/');
            String baseName = slash >= 0 ? processName.substring(slash + 1) : processName;
            int colon = baseName.indexOf(':');
            String pkg = colon >= 0 ? baseName.substring(0, colon) : baseName;
            if (pkg.isEmpty()) continue;

            String label = baseName;
            boolean isSystem = raw.uid >= 0 ? ProcessMetricsReader.isSystemUid(raw.uid) : slash >= 0;
            if (pkg.indexOf('.') >= 0 || "android".equals(pkg)) {
                ApplicationInfo ai;
                if (appCache.containsKey(pkg)) {
                    ai = appCache.get(pkg);
                } else {
                    try {
                        ai = pm.getApplicationInfo(pkg, 0);
                    } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                        ai = null;
                    }
                    appCache.put(pkg, ai);
                }
                if (ai != null) {
                    CharSequence cs = pm.getApplicationLabel(ai);
                    if (cs != null && cs.length() > 0) label = cs.toString();
                    isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                            || (raw.uid >= 0 && ProcessMetricsReader.isSystemUid(raw.uid));
                }
            }
            long pssKb = ProcessMetricsReader.readProcPssKb(raw.pid);
            out.add(new ProcessMetricsReader.ProcessEntry(
                    raw.pid, raw.uid, processName, pkg, label,
                    pssKb, raw.rssKb, 0L, isSystem));
        }
        return out;
    }

    @NonNull
    private List<ProcessMetricsReader.ProcessEntry> collectStandardProcesses(@Nullable ActivityManager am) {
        if (am == null) return Collections.emptyList();
        List<ActivityManager.RunningAppProcessInfo> running;
        try {
            running = am.getRunningAppProcesses();
        } catch (RuntimeException ignored) {
            return Collections.emptyList();
        }
        if (running == null || running.isEmpty()) return Collections.emptyList();

        List<ActivityManager.RunningAppProcessInfo> procs = new ArrayList<>(running.size());
        for (ActivityManager.RunningAppProcessInfo info : running) {
            if (info != null && info.pid > 0) procs.add(info);
        }
        if (procs.isEmpty()) return Collections.emptyList();

        int[] pids = new int[procs.size()];
        for (int i = 0; i < procs.size(); i++) pids[i] = procs.get(i).pid;
        Debug.MemoryInfo[] memInfos = null;
        try {
            memInfos = am.getProcessMemoryInfo(pids);
        } catch (RuntimeException ignored) {
            // A process can exit or its memory details can be restricted between reads.
        }

        PackageManager pm = getPackageManager();
        List<ProcessMetricsReader.ProcessEntry> out = new ArrayList<>(procs.size());
        for (int i = 0; i < procs.size(); i++) {
            ActivityManager.RunningAppProcessInfo info = procs.get(i);
            String processName = info.processName != null ? info.processName : "";
            String pkg = (info.pkgList != null && info.pkgList.length > 0)
                    ? info.pkgList[0] : null;
            if (pkg == null || pkg.isEmpty()) {
                int separator = processName.indexOf(':');
                pkg = separator >= 0 ? processName.substring(0, separator) : processName;
            }
            if (pkg.isEmpty()) continue;
            String label = pkg;
            boolean isSystem = ProcessMetricsReader.isSystemUid(info.uid);
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence cs = pm.getApplicationLabel(ai);
                if (cs != null && cs.length() > 0) label = cs.toString();
                isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        || ProcessMetricsReader.isSystemUid(info.uid);
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            }

            long pssKb = 0L;
            long javaHeapKb = 0L;
            if (memInfos != null && i < memInfos.length && memInfos[i] != null) {
                pssKb = memInfos[i].getTotalPss();
                String javaHeapStat = memInfos[i].getMemoryStat("summary.java-heap");
                if (javaHeapStat != null) {
                    try {
                        javaHeapKb = Long.parseLong(javaHeapStat);
                    } catch (NumberFormatException ignored) {
                    }
                } else {
                    javaHeapKb = memInfos[i].dalvikPss;
                }
            }
            if (pssKb <= 0L) {
                pssKb = ProcessMetricsReader.readProcPssKb(info.pid);
            }
            long vmRssKb = ProcessMetricsReader.readProcVmRssKb(info.pid);

            out.add(new ProcessMetricsReader.ProcessEntry(
                    info.pid, info.uid, processName, pkg, label,
                    pssKb, vmRssKb, javaHeapKb, isSystem));
        }
        return out;
    }

    private void applyFilter() {
        displayedEntries.clear();
        displayedEntries.addAll(ProcessMetricsReader.filterAndSort(allEntries, currentFilter, currentQuery));
        adapter.notifyDataSetChanged();
        if (pendingScrollState != null && pendingScrollPosition >= 0
                && displayedEntries.size() > pendingScrollPosition && list != null) {
            // Restore through the LayoutManager's own saved-state path
            // once a populate can actually reach the saved position;
            // shorter interim lists keep the pending state intact.
            list.getLayoutManager().onRestoreInstanceState(pendingScrollState);
            pendingScrollState = null;
            pendingScrollPosition = -1;
            list.requestLayout();
        }
    }

    private void confirmForceStop(@NonNull ProcessMetricsReader.ProcessEntry entry) {
        if (getPackageName().equals(entry.packageName)) {
            feedback(getString(R.string.process_cannot_stop_self));
            return;
        }
        boolean hasPrivilege = cachedBackend != PrivilegeManager.Backend.NONE;
        if (!hasPrivilege) {
            androidx.appcompat.app.AlertDialog unprivilegedDialog =
                    DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(entry.displayName)
                    .setMessage(R.string.process_force_stop_unprivileged_msg)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.process_open_app_info, (d, w) -> {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + entry.packageName));
                        try {
                            startActivity(intent);
                        } catch (ActivityNotFoundException | SecurityException ignored) {
                            feedback(getString(R.string.process_app_info_unavailable));
                        }
                    }));
            applyChrome(unprivilegedDialog);
            return;
        }
        androidx.appcompat.app.AlertDialog confirmDialog =
                DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.process_force_stop_title, entry.displayName))
                .setMessage(getString(R.string.process_force_stop_confirm, entry.packageName, entry.pid))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.process_force_stop_btn, (d, w) -> executeForceStop(entry)));
        applyChrome(confirmDialog);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    private void executeForceStop(@NonNull ProcessMetricsReader.ProcessEntry entry) {
        AppExecutors.io().execute(() -> {
            // Android reserves 100000 UIDs per user; only stop this entry's profile when UID is known.
            String userArg = entry.uid >= 0 ? ("--user " + (entry.uid / 100000) + " ") : "";
            String cmd = "am force-stop " + userArg + ShellQuote.escapeShellArg(entry.packageName);
            boolean ok = false;
            try {
                PrivilegeManager.Backend backend = PrivilegeManager.active(this);
                if (backend == PrivilegeManager.Backend.ROOT) {
                    ShellSession.ShellResult res = PrivilegeManager.Root.execute(this, cmd, 15);
                    ok = res != null && res.isSuccess();
                } else if (backend == PrivilegeManager.Backend.SHIZUKU) {
                    ShellSession.Result res = PrivilegeManager.shell().exec(cmd, 15L);
                    ok = res != null && res.success;
                }
            } catch (Exception ignored) {
            }
            boolean stopped = ok;
            AppExecutors.runOnUiIfAlive(this, () -> {
                feedback(stopped ? getString(R.string.process_stopped_ok, entry.displayName)
                        : getString(R.string.process_stopped_fail, entry.displayName));
                refreshProcesses();
            });
        });
    }

    @NonNull
    private static String formatProcessMetric(long kb) {
        return kb > 0L ? ProcessMetricsReader.formatKb(kb) : "—";
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private final class ProcessAdapter extends RecyclerView.Adapter<ProcessHolder> {
        @NonNull
        @Override
        public ProcessHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(parent.getContext());
            card.setUseCompatPadding(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            card.setLayoutParams(lp);

            LinearLayout box = new LinearLayout(parent.getContext());
            box.setOrientation(LinearLayout.HORIZONTAL);
            int p = dp(12);
            box.setPadding(p, p, p, p);

            LinearLayout textCol = new LinearLayout(parent.getContext());
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(parent.getContext());
            title.setTextSize(15f);
            title.setTextColor(MaterialColors.getColor(
                    parent.getContext(), com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            textCol.addView(title);

            TextView meta = new TextView(parent.getContext());
            meta.setTextSize(12f);
            meta.setTextColor(MaterialColors.getColor(
                    parent.getContext(), com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY));
            textCol.addView(meta);

            TextView mem = new TextView(parent.getContext());
            mem.setTextSize(12.5f);
            mem.setPadding(0, dp(4), 0, 0);
            textCol.addView(mem);

            box.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            MaterialButton stopBtn = new MaterialButton(parent.getContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            stopBtn.setText(R.string.process_force_stop_btn);
            box.addView(stopBtn);

            card.addView(box);
            return new ProcessHolder(card, title, meta, mem, stopBtn);
        }

        @Override
        public void onBindViewHolder(@NonNull ProcessHolder h, int position) {
            ProcessMetricsReader.ProcessEntry e = displayedEntries.get(position);
            h.title.setText(e.displayName);
            String kind = getString(e.systemProcess ? R.string.process_filter_system : R.string.process_filter_user);
            h.meta.setText(String.format(Locale.US, "%s • PID %d • UID %d • %s",
                    e.packageName, e.pid, e.uid, kind));
            h.mem.setText(String.format(Locale.US, "PSS: %s  |  VmRSS: %s  |  Java Heap: %s",
                    formatProcessMetric(e.pssKb),
                    formatProcessMetric(e.vmRssKb),
                    formatProcessMetric(e.javaHeapKb)));
            h.stopBtn.setOnClickListener(v -> confirmForceStop(e));
        }

        @Override
        public int getItemCount() {
            return displayedEntries.size();
        }
    }

    private static final class ProcessHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView meta;
        final TextView mem;
        final MaterialButton stopBtn;

        ProcessHolder(View itemView, TextView title, TextView meta, TextView mem, MaterialButton stopBtn) {
            super(itemView);
            this.title = title;
            this.meta = meta;
            this.mem = mem;
            this.stopBtn = stopBtn;
        }
    }
}
