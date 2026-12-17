package io.github.abdurazaaqmohammed.re.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.compare.ElfComparer;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.re.elf.FileFacts;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Side-by-side structural comparison of two ELF files: headers, sections,
 * imported/exported symbols and functions. Matching is by name; addresses only
 * identify synthesized functions. Both inputs are analysed on device and never
 * executed.
 */
public class ElfCompareActivity extends BaseActivity {

    public static final String EXTRA_LEFT_PATH = "extra_left_path";
    public static final String EXTRA_LEFT_LABEL = "extra_left_label";

    private static final int REQ_LEFT_FILE = 11;
    private static final int REQ_RIGHT_FILE = 12;
    private static final int REQ_SAVE_REPORT = 13;
    private static final long MAX_IMPORT_BYTES = 512L * 1024 * 1024;

    private static final int TAB_SUMMARY = 0;
    private static final int TAB_SECTIONS = 1;
    private static final int TAB_SYMBOLS = 2;
    private static final int TAB_FUNCTIONS = 3;

    private static final String KEY_LEFT_PATH = "elfcmp_left_path";
    private static final String KEY_RIGHT_PATH = "elfcmp_right_path";
    private static final String KEY_LEFT_LABEL = "elfcmp_left_label";
    private static final String KEY_RIGHT_LABEL = "elfcmp_right_label";
    private static final String KEY_TAB = "elfcmp_tab";
    private static final String KEY_PICKER = "elfcmp_picker";

    private Toolbar toolbar;
    private TextView status;
    private ProgressBar progress;
    private TabLayout tabStrip;
    private RecyclerView list;
    private NativeReRowAdapter adapter;

    private File leftFile;
    private File rightFile;
    private String leftLabel = "A";
    private String rightLabel = "B";
    private ElfComparer.Diff diff;
    private boolean running;
    private boolean pickerLaunched;
    private int selectedTab = TAB_SUMMARY;
    /**
     * Tab restored from the instance bundle, applied when the recomputed
     * comparison finishes so recreation does not clobber the restored tab
     * back to TAB_SUMMARY. -1 when none is pending; a manual tab selection
     * clears it.
     */
    private int pendingSelectedTab = -1;
    private String pendingReport;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String savedLeftPath = savedInstanceState.getString(KEY_LEFT_PATH);
            if (savedLeftPath != null && !savedLeftPath.isEmpty()) {
                File file = new File(savedLeftPath);
                if (file.isFile()) leftFile = file;
            }
            String savedRightPath = savedInstanceState.getString(KEY_RIGHT_PATH);
            if (savedRightPath != null && !savedRightPath.isEmpty()) {
                File file = new File(savedRightPath);
                if (file.isFile()) rightFile = file;
            }
            String savedLeftLabel = savedInstanceState.getString(KEY_LEFT_LABEL);
            if (savedLeftLabel != null && !savedLeftLabel.isEmpty()) {
                leftLabel = savedLeftLabel;
            }
            String savedRightLabel = savedInstanceState.getString(KEY_RIGHT_LABEL);
            if (savedRightLabel != null && !savedRightLabel.isEmpty()) {
                rightLabel = savedRightLabel;
            }
            selectedTab = Math.max(TAB_SUMMARY,
                    Math.min(TAB_FUNCTIONS, savedInstanceState.getInt(KEY_TAB, TAB_SUMMARY)));
            pickerLaunched = savedInstanceState.getBoolean(KEY_PICKER, false);
        }
        if (leftFile == null) {
            String path = getIntent().getStringExtra(EXTRA_LEFT_PATH);
            String label = getIntent().getStringExtra(EXTRA_LEFT_LABEL);
            if (path != null && !path.isEmpty()) {
                File file = new File(path);
                if (file.isFile()) {
                    leftFile = file;
                    if (label != null && !label.trim().isEmpty()) leftLabel = label.trim();
                }
            }
        }
        buildUi();
        if (selectedTab != TAB_SUMMARY) {
            TabLayout.Tab tab = tabStrip.getTabAt(selectedTab);
            if (tab != null) tab.select();
        }
        if (savedInstanceState != null) {
            // Recorded after the programmatic select above so the tab
            // listener does not consume it; startComparison honours it
            // instead of forcing TAB_SUMMARY when the recomputation lands.
            pendingSelectedTab = selectedTab;
        }
        if (leftFile == null) {
            setStatus(getString(R.string.elf_compare_pick_left), false, 0);
            pickFile(REQ_LEFT_FILE);
        } else if (rightFile == null) {
            setStatus(getString(R.string.elf_compare_pick_right), false, 0);
            pickFile(REQ_RIGHT_FILE);
        } else {
            startComparison();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_LEFT_PATH,
                leftFile != null ? leftFile.getAbsolutePath() : null);
        outState.putString(KEY_RIGHT_PATH,
                rightFile != null ? rightFile.getAbsolutePath() : null);
        outState.putString(KEY_LEFT_LABEL, leftLabel);
        outState.putString(KEY_RIGHT_LABEL, rightLabel);
        outState.putInt(KEY_TAB, Math.max(TAB_SUMMARY,
                Math.min(TAB_FUNCTIONS, selectedTab)));
        outState.putBoolean(KEY_PICKER, pickerLaunched);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int bg = MaterialColors.getColor(root, android.R.attr.colorBackground, 0xFF121212);
        root.setBackgroundColor(bg);

        toolbar = new Toolbar(this);
        toolbar.setTitle(R.string.elf_compare_title);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> finish());
        setSupportActionBar(toolbar);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(8), dp(16), dp(4));
        status = new TextView(this);
        status.setTextSize(12);
        // Programmatic views aren't reached by the inflater factory.
        AppFont.applyTo(status);
        status.setTextColor(MaterialColors.getColor(status, android.R.attr.textColorSecondary,
                0xFF9E9E9E));
        head.addView(status);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        head.addView(progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)));
        root.addView(head);

        tabStrip = new TabLayout(this);
        tabStrip.setTabGravity(TabLayout.GRAVITY_FILL);
        tabStrip.setTabMode(TabLayout.MODE_SCROLLABLE);
        tabStrip.addTab(tabStrip.newTab().setText(R.string.elf_compare_tab_summary));
        tabStrip.addTab(tabStrip.newTab().setText(R.string.elf_compare_tab_sections));
        tabStrip.addTab(tabStrip.newTab().setText(R.string.elf_compare_tab_symbols));
        tabStrip.addTab(tabStrip.newTab().setText(R.string.elf_compare_tab_functions));
        tabStrip.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                pendingSelectedTab = -1;
                selectedTab = tab.getPosition();
                render();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        root.addView(tabStrip);

        int titleColor = MaterialColors.getColor(root, android.R.attr.textColorPrimary, 0xFFFFFFFF);
        int dim = MaterialColors.getColor(root, android.R.attr.textColorSecondary, 0xFF9E9E9E);
        adapter = new NativeReRowAdapter(this, titleColor, dim);
        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    // --------------------------------------------------------------- picker

    private void pickFile(int requestCode) {
        if (pickerLaunched) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            pickerLaunched = true;
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            pickerLaunched = false;
            toast(getString(R.string.native_re_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LEFT_FILE || requestCode == REQ_RIGHT_FILE) {
            pickerLaunched = false;
        }
        if (resultCode != Activity.RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        if (requestCode == REQ_LEFT_FILE || requestCode == REQ_RIGHT_FILE) {
            final int code = requestCode;
            setStatus(getString(R.string.native_re_copying_file), true, 0);
            AppExecutors.io().execute(() -> {
                File local = copyToCache(uri);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (local == null) {
                        setStatus(getString(R.string.native_re_could_not_read_file), false, 0);
                        return;
                    }
                    if (code == REQ_LEFT_FILE) {
                        leftFile = local;
                        if ("A".equals(leftLabel)) leftLabel = local.getName();
                        setStatus(getString(R.string.elf_compare_pick_right), false, 0);
                        pickFile(REQ_RIGHT_FILE);
                    } else {
                        rightFile = local;
                        startComparison();
                    }
                });
            });
        } else if (requestCode == REQ_SAVE_REPORT) {
            final String text = pendingReport != null ? pendingReport
                    : diff == null ? "" : diff.report();
            AppExecutors.io().execute(() -> writeReport(uri, text));
        }
    }

    private File copyToCache(Uri uri) {
        File out = null;
        try {
            File dir = new File(getCacheDir(), "compare");
            if (!dir.exists() && !dir.mkdirs()) return null;
            out = new File(dir, "compare_" + System.currentTimeMillis() + ".elf");
            long total = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(out)) {
                if (in == null) return null;
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    total += read;
                    if (total > MAX_IMPORT_BYTES) {
                        out.delete();
                        return null;
                    }
                    os.write(buffer, 0, read);
                }
            }
            return out;
        } catch (Exception e) {
            if (out != null) out.delete();
            return null;
        }
    }

    // ------------------------------------------------------------ comparison

    private void startComparison() {
        if (running || leftFile == null || rightFile == null) return;
        running = true;
        setStatus(getString(R.string.elf_compare_analyzing), true, 0);
        final File a = leftFile;
        final File b = rightFile;
        final String labelA = leftLabel;
        final String labelB = rightLabel;
        AppExecutors.io().execute(() -> {
            String error = null;
            ElfComparer.Diff result = null;
            try {
                ElfComparer.Snapshot left = snapshot(a, labelA);
                postStatus(R.string.elf_compare_analyzing, 55);
                ElfComparer.Snapshot right = snapshot(b, labelB);
                postStatus(R.string.elf_compare_comparing, 90);
                result = ElfComparer.compare(left, right);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final ElfComparer.Diff computed = result;
            final String failure = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                running = false;
                if (failure != null) {
                    setStatus(getString(R.string.elf_compare_failed, failure), false, 0);
                    return;
                }
                diff = computed;
                int targetTab = pendingSelectedTab >= 0 ? pendingSelectedTab : TAB_SUMMARY;
                pendingSelectedTab = -1;
                selectedTab = targetTab;
                if (tabStrip.getSelectedTabPosition() != targetTab) {
                    TabLayout.Tab tab = tabStrip.getTabAt(targetTab);
                    if (tab != null) tab.select();
                }
                setStatus(summaryLine(), false, 100);
                render();
            });
        });
    }

    private ElfComparer.Snapshot snapshot(File file, String label) throws Exception {
        ElfAnalysis analysis = null;
        try {
            analysis = new ElfAnalysis(file);
            FileFacts facts = null;
            try {
                facts = FileFacts.compute(file);
            } catch (Exception ignored) {
                // hashes are informative; comparison continues without them
            }
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(analysis, null, null);
            return ElfComparer.snapshot(label, file, analysis, result, facts);
        } finally {
            if (analysis != null) {
                try {
                    analysis.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private String summaryLine() {
        if (diff == null) return "";
        return getString(R.string.elf_compare_done,
                diff.sections.size(), diff.symbols.size(), diff.functions.size());
    }

    private void postStatus(int textRes, int percent) {
        AppExecutors.runOnUiIfAlive(this, () -> setStatus(getString(textRes), true, percent));
    }

    private void setStatus(String text, boolean busy, int percent) {
        if (status != null) status.setText(text == null ? "" : text);
        if (progress != null) {
            progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            if (busy && percent > 0) {
                progress.setIndeterminate(false);
                progress.setProgress(percent);
            } else if (busy) {
                progress.setIndeterminate(true);
            }
        }
    }

    // ---------------------------------------------------------------- render

    private void render() {
        if (adapter == null) return;
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (diff == null) {
            rows.add(new NativeReRowAdapter.Row(getString(R.string.elf_compare_no_result),
                    getString(R.string.elf_compare_pick_right), null, 0, false, null, null));
            adapter.setRows(rows);
            return;
        }
        switch (selectedTab) {
            case TAB_SECTIONS:
                rows.addAll(changeRows(diff.sections, getString(R.string.elf_compare_section)));
                break;
            case TAB_SYMBOLS:
                rows.addAll(changeRows(diff.symbols, getString(R.string.elf_compare_symbol)));
                break;
            case TAB_FUNCTIONS:
                rows.addAll(changeRows(diff.functions, getString(R.string.elf_compare_function)));
                break;
            case TAB_SUMMARY:
            default:
                rows.addAll(summaryRows());
                break;
        }
        if (rows.isEmpty()) {
            rows.add(new NativeReRowAdapter.Row(getString(R.string.elf_compare_identical),
                    getString(R.string.elf_compare_static_note), null, 0, false, null, null));
        }
        adapter.setRows(rows);
    }

    private List<NativeReRowAdapter.Row> summaryRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        rows.add(new NativeReRowAdapter.Row(
                leftLabel + "  vs  " + rightLabel,
                getString(R.string.elf_compare_files_line,
                        leftFile == null ? "-" : leftFile.getName(),
                        rightFile == null ? "-" : rightFile.getName()),
                getString(R.string.elf_compare_tag_pair), 0xFF3B82F6, false, null, null));
        for (ElfComparer.FieldChange field : diff.summary) {
            String value = field.changed()
                    ? field.left + "  →  " + field.right : field.left;
            rows.add(new NativeReRowAdapter.Row(field.label, value,
                    field.changed() ? getString(R.string.elf_compare_tag_changed) : null,
                    field.changed() ? 0xFFF59E0B : 0, true, null, null));
        }
        rows.add(new NativeReRowAdapter.Row(getString(R.string.elf_compare_totals),
                getString(R.string.elf_compare_totals_line,
                        diff.addedCount(diff.sections), diff.removedCount(diff.sections),
                        diff.changedCount(diff.sections), diff.addedCount(diff.symbols),
                        diff.removedCount(diff.symbols), diff.changedCount(diff.symbols),
                        diff.addedCount(diff.functions), diff.removedCount(diff.functions),
                        diff.changedCount(diff.functions)),
                null, 0, false, null, null));
        if (diff.truncated) {
            rows.add(new NativeReRowAdapter.Row(getString(R.string.native_re_limitation),
                    getString(R.string.elf_compare_truncated, ElfComparer.MAX_STORED_CHANGES),
                    null, 0, false, null, null));
        }
        rows.add(new NativeReRowAdapter.Row(getString(R.string.elf_compare_static_note), null,
                null, 0, false, null, null));
        return rows;
    }

    private List<NativeReRowAdapter.Row> changeRows(List<ElfComparer.Change> changes,
                                                    String kindLabel) {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        for (ElfComparer.Change change : changes) {
            int color = change.kind == ElfComparer.Kind.ADDED ? 0xFF22C55E
                    : change.kind == ElfComparer.Kind.REMOVED ? 0xFFEF4444 : 0xFFF59E0B;
            String tag = change.kind == ElfComparer.Kind.ADDED
                    ? getString(R.string.elf_compare_tag_added)
                    : change.kind == ElfComparer.Kind.REMOVED
                    ? getString(R.string.elf_compare_tag_removed)
                    : getString(R.string.elf_compare_tag_changed);
            rows.add(new NativeReRowAdapter.Row(change.key,
                    shortText(change.detail),
                    tag + " " + kindLabel, color, true, null,
                    change.key + (change.detail.isEmpty() ? "" : " · " + change.detail)));
        }
        return rows;
    }

    private static String shortText(String text) {
        if (text == null) return "";
        String clean = text.replace('\n', ' ').trim();
        return clean.length() <= 240 ? clean : clean.substring(0, 239) + "\u2026";
    }

    // ----------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_elf_compare, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.elf_compare_pick) {
            setStatus(getString(R.string.elf_compare_pick_right), false, 0);
            pickFile(REQ_RIGHT_FILE);
            return true;
        }
        if (id == R.id.elf_compare_copy) {
            copyReport(diff == null ? "" : diff.report());
            return true;
        }
        if (id == R.id.elf_compare_export) {
            exportReport();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void copyReport(String text) {
        if (text == null || text.isEmpty()) {
            toast(getString(R.string.native_re_nothing_to_copy));
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ELF comparison", text));
            toast(getString(R.string.copied));
        }
    }

    private void exportReport() {
        if (diff == null) {
            toast(getString(R.string.elf_compare_no_result));
            return;
        }
        pendingReport = diff.report();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "elf-comparison.txt");
        try {
            startActivityForResult(intent, REQ_SAVE_REPORT);
        } catch (Exception e) {
            toast(getString(R.string.native_re_no_document_provider));
        }
    }

    private void writeReport(Uri uri, String text) {
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException("no stream");
            out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            AppExecutors.runOnUiIfAlive(this,
                    () -> toast(getString(R.string.native_re_report_saved)));
        } catch (Exception e) {
            AppExecutors.runOnUiIfAlive(this,
                    () -> toast(getString(R.string.native_re_could_not_save_report)));
        }
    }

    // This programmatic layout has no bottom bar, so feedback is unanchored.
    private void toast(String text) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, text, null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
