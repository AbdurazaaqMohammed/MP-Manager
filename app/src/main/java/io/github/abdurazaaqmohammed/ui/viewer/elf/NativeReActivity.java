package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfJniSymbolInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfProbeInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfRelocationInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSectionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSegmentInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfStringInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSymbolInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfVersionDefinitionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfVersionNeedInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.FunctionCode;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.JniNameInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeAnalysisResult;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFileFacts;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFunctionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeXrefInfo;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.ui.FunctionDetailDialog;
import io.github.abdurazaaqmohammed.re.ui.SOEditorActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.NativeReRowAdapter;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Native Reverse Engineering inspector. Static analysis only: the imported
 * file is parsed and decoded, never loaded or executed. All heavy work runs on
 * a background pool with progress reporting and a cancel token.
 */
public class NativeReActivity extends BaseActivity {

    public static final String EXTRA_PATH = "re_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    private static final int REQ_OPEN_FILE = 4101;
    private static final int REQ_SAVE_REPORT = 4102;
    private static final int REQ_EDIT_FILE = 757;
    private static final int MAX_SHOWN_ROWS = 5000;
    /** Upper bound for a SAF import copied into the cache directory. */
    private static final long MAX_IMPORT_BYTES = 256L * 1024 * 1024;

    private static final String KEY_PATH = "re_path";
    private static final String KEY_TAB = "re_tab";
    private static final String KEY_SEARCH = "re_search";
    private static final String KEY_PICKER = "re_picker_launched";
    private static final String KEY_EDIT_RESULT = "re_edit_result";

    /**
     * Analysis result retained across recreation (theme/configuration) via a
     * ViewModel, so a finished analysis is neither lost nor re-run when the
     * activity is recreated. The current activity instance registers itself
     * as the progress/finish callback; the ViewModel owns closing the parser.
     */
    public static final class RetainedState extends ViewModel {
        interface LoadCallback {
            void onProgress(String stage, int percent);
            void onFinished();
        }

        volatile String path;
        volatile File workFile;
        volatile NativeInspectPort.ElfSession analysis;
        volatile NativeAnalysisResult result;
        volatile List<ElfStringInfo> strings;
        volatile NativeFileFacts facts;
        volatile String reportText = "";
        volatile String error;
        volatile boolean loaded;
        volatile boolean loading;
        volatile NativeInspectPort.CancelToken cancelToken;
        volatile LoadCallback callback;
        Intent editResult;

        @Override
        protected void onCleared() {
            if (cancelToken != null) cancelToken.cancel();
            loading = false;
            if (analysis != null) {
                try {
                    analysis.close();
                } catch (Exception ignored) {
                }
                analysis = null;
            }
        }
    }

    private RetainedState retained;
    private final RetainedState.LoadCallback loadCallback = new RetainedState.LoadCallback() {
        @Override
        public void onProgress(String stage, int percent) {
            if (AppExecutors.isActivityAlive(NativeReActivity.this)) {
                setStatus(stage, true, percent);
            }
        }

        @Override
        public void onFinished() {
            onRetainedFinished();
        }
    };

    private String path;
    private File workFile;
    private String originalPath;
    private String zipFilePath;
    private String zipEntryPath;
    private boolean pickerLaunched;
    private String searchQuery = "";
    /** Query captured before the framework collapses the SearchView on pause. */
    private String queryAtPause;
    /**
     * Immutable bundle-restored query for this instance. Unlike
     * {@link #searchQuery} (overwritten by the listener when framework
     * restoration clears the widget after menu creation), this only changes
     * when the user clears the query while expanded (see the listener), so
     * deferred re-applies can always recover the intended restore.
     */
    private String restoredQuery;
    private int renderGeneration;

    private Toolbar toolbar;
    private LinearLayout tabStrip;
    private SearchView searchView;
    private RecyclerView list;
    private ProgressBar progress;
    private TextView status;
    private NativeReRowAdapter adapter;

    private volatile NativeInspectPort.CancelToken cancelToken;
    private volatile boolean loading;
    /**
     * Set once the download-on-demand gate has run for this activity instance,
     * so declining the Capstone/Ghidra download never re-prompts mid-session.
     */
    private boolean reLibrariesChecked;

    private NativeInspectPort.ElfSession elf;
    private NativeAnalysisResult result;
    private List<ElfStringInfo> strings;
    private NativeFileFacts facts;
    private int selectedTab;
    private String reportText = "";
    private String pendingReport;

    /** Carries the readable copy and its save destination as separate identities. */
    public static Intent intent(Context context, File readable, File original,
                                File archive, String entry) {
        Intent intent = new Intent(context, NativeReActivity.class)
                .putExtra(EXTRA_PATH, readable.getAbsolutePath())
                .putExtra(EXTRA_ORIGINAL_PATH,
                        (original != null ? original : readable).getAbsolutePath());
        if (archive != null) intent.putExtra("zipFilePath", archive.getAbsolutePath());
        if (entry != null) intent.putExtra("zipEntryPath", entry);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        retained = new ViewModelProvider(this).get(RetainedState.class);
        retained.callback = loadCallback;
        if (savedInstanceState != null) {
            path = savedInstanceState.getString(KEY_PATH);
            selectedTab = Math.max(0, Math.min(9, savedInstanceState.getInt(KEY_TAB, 0)));
            String savedSearch = savedInstanceState.getString(KEY_SEARCH);
            searchQuery = savedSearch == null ? "" : savedSearch;
            restoredQuery = searchQuery;
            pickerLaunched = savedInstanceState.getBoolean(KEY_PICKER, false);
            originalPath = savedInstanceState.getString(EXTRA_ORIGINAL_PATH);
            zipFilePath = savedInstanceState.getString("zipFilePath");
            zipEntryPath = savedInstanceState.getString("zipEntryPath");
            retained.editResult = savedInstanceState.getParcelable(KEY_EDIT_RESULT);
        } else {
            path = getIntent().getStringExtra(EXTRA_PATH);
            originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
            zipFilePath = getIntent().getStringExtra("zipFilePath");
            zipEntryPath = getIntent().getStringExtra("zipEntryPath");
            pickerLaunched = false;
        }
        if (retained.editResult != null) setEditorResult(757, retained.editResult);
        buildUi();
        if (!TextUtils.isEmpty(path)) {
            if (retained.loaded && retained.analysis != null && path.equals(retained.path)) {
                adoptRetained();
                loading = false;
                updateFileLabel(workFile);
                setStatus(summaryText(), false, 100);
                buildTabStrip();
                renderTab();
            } else if (retained.loading && retained.workFile != null && path.equals(retained.path)) {
                workFile = retained.workFile;
                cancelToken = retained.cancelToken;
                loading = true;
                updateFileLabel(workFile);
                setStatus(getString(R.string.native_re_reading_headers), true, 0);
            } else {
                File file = new File(path);
                if (file.isFile()) {
                    openPath(file);
                } else {
                    setStatus(getString(R.string.native_re_file_not_found), false, 0);
                }
            }
        } else if (savedInstanceState == null && !pickerLaunched) {
            // Initial launch only: recreation never reopens the picker.
            pickFile();
        }
    }

    /** Copies the retained (already computed) analysis into live UI fields. */
    private void adoptRetained() {
        elf = retained.analysis;
        result = retained.result;
        strings = retained.strings;
        facts = retained.facts;
        reportText = retained.reportText == null ? "" : retained.reportText;
        workFile = retained.workFile;
        path = retained.path;
    }

    private void onRetainedFinished() {
        if (!AppExecutors.isActivityAlive(this)) return;
        if (retained.loaded && retained.analysis != null) {
            adoptRetained();
            loading = false;
            updateFileLabel(workFile);
            setStatus(summaryText(), false, 100);
            buildTabStrip();
            renderTab();
        } else {
            loading = false;
            String message = retained.error;
            setStatus(message != null ? message
                    : getString(R.string.native_re_analysis_failed), false, 0);
        }
    }

    private String summaryText() {
        if (result == null) return "";
        String text = getString(R.string.native_re_summary,
                result.functions.size(), result.instructionCount, result.xrefs.size());
        if (result.truncated) text += getString(R.string.native_re_analysis_capped_suffix);
        if (result.armModeUncertain) text += getString(R.string.native_re_arm_mode_suffix);
        return text;
    }

    private void updateFileLabel(File file) {
        if (fileLabel == null || file == null) return;
        fileLabel.setText(file.getName() + " — " + humanSize(file.length()));
    }

    @Override
    protected void onPause() {
        // The presenter collapses the SearchView during super.onPause(),
        // which clears its text and fires onQueryTextChange(""); capture
        // the live query first so onSaveInstanceState can restore it.
        queryAtPause = searchView != null ? searchView.getQuery().toString() : searchQuery;
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Deferred second re-apply of the bundle-restored query: presenter/
        // menu (re)creation can land after onResume (its init is posted),
        // and its restore cycle clears the widget again. Posting to the
        // toolbar queues after that init, and applying to the live
        // searchView field covers a replaced SearchView instance. The
        // immutable restoredQuery survives the listener "" from those
        // clears (see onQueryTextChange guard) and is only retired by an
        // intentional clear while expanded.
        if (!TextUtils.isEmpty(restoredQuery) && toolbar != null) {
            final String toRestore = restoredQuery;
            toolbar.post(() -> {
                SearchView current = searchView;
                if (current != null
                        && !toRestore.contentEquals(current.getQuery())) {
                    current.setQuery(toRestore, false);
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        String currentPath = path;
        if (TextUtils.isEmpty(currentPath) && retained != null) currentPath = retained.path;
        outState.putString(KEY_PATH, currentPath);
        outState.putInt(KEY_TAB, selectedTab);
        String query = searchView != null ? searchView.getQuery().toString() : searchQuery;
        if (TextUtils.isEmpty(query) && !TextUtils.isEmpty(queryAtPause)) query = queryAtPause;
        outState.putString(KEY_SEARCH, query);
        outState.putBoolean(KEY_PICKER, pickerLaunched);
        outState.putString(EXTRA_ORIGINAL_PATH, originalPath);
        outState.putString("zipFilePath", zipFilePath);
        outState.putString("zipEntryPath", zipEntryPath);
        outState.putParcelable(KEY_EDIT_RESULT, retained == null ? null : retained.editResult);
    }

    // ------------------------------------------------------------------- UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int bg = MaterialColors.getColor(root, android.R.attr.colorBackground, 0xFF121212);
        root.setBackgroundColor(bg);

        toolbar = new Toolbar(this);
        toolbar.setTitle(R.string.native_re_title);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> finish());
        setSupportActionBar(toolbar);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout fileBar = new LinearLayout(this);
        fileBar.setOrientation(LinearLayout.HORIZONTAL);
        fileBar.setGravity(Gravity.CENTER_VERTICAL);
        fileBar.setPadding(dp(14), dp(4), dp(8), dp(4));
        TextView fileLabel = new TextView(this);
        fileLabel.setText(R.string.native_re_no_file_selected);
        fileLabel.setTextSize(12);
        // Programmatic views aren't reached by the inflater factory.
        AppFont.applyTo(fileLabel);
        fileLabel.setSingleLine(true);
        fileLabel.setEllipsize(TextUtils.TruncateAt.START);
        int dim = MaterialColors.getColor(fileLabel, android.R.attr.textColorSecondary, 0xFF9E9E9E);
        fileLabel.setTextColor(dim);
        fileBar.addView(fileLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton pick = UiButtons.create(this, R.string.native_re_open_file,
                UiButtons.Variant.TEXT);
        pick.setOnClickListener(v -> pickFile());
        fileBar.addView(pick);
        root.addView(fileBar);
        this.fileLabel = fileLabel;

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        tabStrip.setPadding(dp(8), 0, dp(8), 0);
        tabScroll.addView(tabStrip);
        root.addView(tabScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        root.addView(progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        list.setClipToPadding(false);
        int titleColor = MaterialColors.getColor(list, android.R.attr.textColorPrimary, 0xFFFFFFFF);
        adapter = new NativeReRowAdapter(this, titleColor, dim);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        status = new TextView(this);
        status.setTextSize(11);
        // Programmatic views aren't reached by the inflater factory.
        AppFont.applyTo(status);
        status.setTextColor(dim);
        status.setPadding(dp(14), dp(6), dp(14), dp(6));
        root.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        buildTabStrip();
    }

    private TextView fileLabel;

    private void buildTabStrip() {
        if (tabStrip == null) return;
        tabStrip.removeAllViews();
        String[] tabs = getResources().getStringArray(R.array.native_re_tabs);
        if (selectedTab < 0 || selectedTab >= tabs.length) selectedTab = 0;
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            boolean active = index == selectedTab;
            MaterialButton chip = UiButtons.create(this, tabs[i],
                    active ? UiButtons.Variant.TONAL : UiButtons.Variant.TEXT);
            chip.setSelected(active);
            chip.setAllCaps(false);
            chip.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(4));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedTab = index;
                buildTabStrip();
                renderTab();
            });
            tabStrip.addView(chip);
        }
    }

    private boolean onMenu(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_open) {
            pickFile();
            return true;
        }
        if (id == R.id.action_reanalyze) {
            if (workFile != null) openPath(workFile);
            return true;
        }
        if (id == R.id.action_disassembler) {
            openInDisassembler();
            return true;
        }
        if (id == R.id.action_compare) {
            if (workFile == null) {
                toast(getString(R.string.native_re_open_elf_first));
                return true;
            }
            Intent compare = new Intent(this, ElfCompareActivity.class);
            compare.putExtra(ElfCompareActivity.EXTRA_LEFT_PATH, workFile.getAbsolutePath());
            compare.putExtra(ElfCompareActivity.EXTRA_LEFT_LABEL, workFile.getName());
            startActivity(compare);
            return true;
        }
        if (id == R.id.action_copy_report) {
            copyText(reportText);
            return true;
        }
        if (id == R.id.action_goto_address) {
            gotoAddressDialog();
            return true;
        }
        if (id == R.id.action_hex_view) {
            openHexAt(result != null && elf != null ? elf.entryAddress() : 0);
            return true;
        }
        if (id == R.id.action_export_report) {
            exportReport();
            return true;
        }
        return false;
    }

    // -------------------------------------------------------------- loading

    private void pickFile() {
        if (pickerLaunched) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            pickerLaunched = true;
            startActivityForResult(intent, REQ_OPEN_FILE);
        } catch (Exception e) {
            pickerLaunched = false;
            toast(getString(R.string.native_re_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EDIT_FILE) {
            if (resultCode == 757 && data != null && data.getData() != null) {
                // MainActivity owns the archive update prompt. Preserve the child's
                // result through this inspector, including across recreation.
                setEditorResult(resultCode, data);
                if (retained != null) retained.editResult = new Intent(data);
            }
            return;
        }
        if (requestCode == REQ_OPEN_FILE) pickerLaunched = false;
        if (resultCode != Activity.RESULT_OK || data == null) return;
        if (requestCode == REQ_OPEN_FILE) {
            Uri uri = data.getData();
            if (uri == null) return;
            setStatus(getString(R.string.native_re_copying_file), true, 0);
            AppExecutors.io().execute(() -> {
                File local = copyToCache(uri);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (local != null) {
                        if (loading) {
                            deleteQuietly(local);
                            toast(getString(R.string.native_re_analysis_running));
                            return;
                        }
                        originalPath = null;
                        zipFilePath = null;
                        zipEntryPath = null;
                        openPath(local);
                    } else {
                        setStatus(getString(R.string.native_re_could_not_read_file), false, 0);
                    }
                });
            });
        } else if (requestCode == REQ_SAVE_REPORT) {
            Uri uri = data.getData();
            if (uri == null) return;
            String text = pendingReport != null ? pendingReport : reportText;
            AppExecutors.io().execute(() -> writeReport(uri, text));
        }
    }

    /** Copies a SAF import into the cache dir. Background-thread only; the
     * copy is bounded so a huge/hostile provider cannot fill the cache. */
    private File copyToCache(Uri uri) {
        File out = null;
        try {
            File dir = new File(getCacheDir(), "re");
            if (!dir.exists() && !dir.mkdirs()) return null;
            String name = "imported_" + System.currentTimeMillis() + ".elf";
            out = new File(dir, name);
            long total = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(out)) {
                if (in == null) return null;
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_IMPORT_BYTES) {
                        deleteQuietly(out);
                        return null;
                    }
                    os.write(buf, 0, n);
                }
            }
            return out;
        } catch (Exception e) {
            if (out != null) deleteQuietly(out);
            return null;
        }
    }

    private static void deleteQuietly(File file) {
        try {
            if (file != null && file.exists()) file.delete();
        } catch (Exception ignored) {
        }
    }

    private void postProgress(String stage, int percent) {
        AppExecutors.mainHandler().post(() -> {
            RetainedState.LoadCallback cb = retained == null ? null : retained.callback;
            if (cb != null) cb.onProgress(stage, percent);
        });
    }

    private void postFinished() {
        AppExecutors.mainHandler().post(() -> {
            RetainedState.LoadCallback cb = retained == null ? null : retained.callback;
            if (cb != null) cb.onFinished();
        });
    }

    /**
     * Entry gate for the download-on-demand Capstone/Ghidra libraries: this hub
     * is the single prompt point (other RE surfaces reuse the loaded libraries
     * or their pure-Java/structural fallbacks). The gate proceeds immediately
     * once decided for this instance — download, decline, cancel and failure
     * all continue into {@link #openPathNow(File)} with whatever decoder is
     * available, so analysis never blocks on the network result.
     */
    private void openPath(File file) {
        if (loading) {
            toast(getString(R.string.native_re_analysis_running));
            return;
        }
        if (reLibrariesChecked) {
            openPathNow(file);
            return;
        }
        NativeReLibraries.ensureAtEntry(this, () -> {
            reLibrariesChecked = true;
            openPathNow(file);
        });
    }

    private void openPathNow(File file) {
        if (loading) {
            toast(getString(R.string.native_re_analysis_running));
            return;
        }
        workFile = file;
        path = file.getAbsolutePath();
        if (retained != null) {
            retained.path = path;
            retained.workFile = file;
        }
        updateFileLabel(file);
        resetState();
        setStatus(getString(R.string.native_re_reading_headers), true, 0);
        cancelToken = port().newCancelToken();
        final NativeInspectPort.CancelToken token = cancelToken;
        if (retained != null) {
            retained.cancelToken = token;
            retained.loading = true;
            retained.loaded = false;
            retained.error = null;
        }
        final RetainedState state = retained;
        final Context appContext = getApplicationContext();
        AppExecutors.io().execute(() -> {
            NativeInspectPort.ElfSession session = null;
            try {
                session = port().openElfSession(file);
                postProgress(appContext.getString(R.string.native_re_hashing_file), 0);
                NativeFileFacts fileFacts = null;
                try {
                    fileFacts = port().computeFileFacts(file);
                } catch (Exception ignored) {
                    // hashes are informative; analysis continues without them
                }
                final NativeFileFacts factsFound = fileFacts;
                List<ElfStringInfo> found = new ArrayList<>();
                try {
                    found = session.allStrings(4, 20000);
                } catch (Exception ignored) {
                    // string scan is best-effort; analysis continues
                }
                final List<ElfStringInfo> stringsFound = found;
                NativeAnalysisResult res = session.analyze(this::postProgress, token);
                if (token.isCancelled()) {
                    closeQuietly(session);
                    if (state != null) state.loading = false;
                    postFinished();
                    return;
                }
                // Report building (relocation/symbol/version parsing included)
                // runs here on the worker, never on the UI thread.
                String report = buildReportText(appContext, port(), session, res,
                        stringsFound, factsFound, file, file.getAbsolutePath());
                if (state != null) {
                    state.analysis = session;
                    state.result = res;
                    state.strings = stringsFound;
                    state.facts = factsFound;
                    state.reportText = report;
                    state.loaded = true;
                    state.loading = false;
                    state.error = null;
                    state.path = file.getAbsolutePath();
                    state.workFile = file;
                }
                session = null;
                postFinished();
            } catch (Exception e) {
                closeQuietly(session);
                if (state != null) {
                    state.loading = false;
                    state.loaded = false;
                    state.error = appContext.getString(R.string.native_re_not_elf,
                            Exceptions.briefMessage(e));
                }
                postFinished();
            }
        });
    }

    private void resetState() {
        renderGeneration++;
        if (retained != null && retained.analysis != null) {
            closeQuietly(retained.analysis);
            retained.analysis = null;
            retained.result = null;
            retained.strings = null;
            retained.facts = null;
            retained.reportText = "";
            retained.loaded = false;
        }
        if (elf != null) {
            closeQuietly(elf);
        }
        elf = null;
        result = null;
        strings = null;
        facts = null;
        reportText = "";
        loading = true;
        if (adapter != null) adapter.setRows(new ArrayList<>());
    }

    // --------------------------------------------------------------- render

    /**
     * Builds the rows for the selected tab on the CPU pool (relocation and
     * symbol parsing included) and applies them on the UI thread. Switching
     * tabs or starting a new analysis bumps {@code renderGeneration}, which
     * cancels applying any stale result.
     */
    private void renderTab() {
        final int generation = ++renderGeneration;
        final int tab = selectedTab;
        if (!hasAnyData()) {
            progress.setVisibility(View.GONE);
            if (adapter != null) {
                List<NativeReRowAdapter.Row> empty = new ArrayList<>();
                if (!loading) {
                    empty.add(row(getString(R.string.native_re_no_analysis_yet),
                            getString(R.string.native_re_open_elf_hint), null, 0));
                }
                adapter.setRows(empty);
            }
            return;
        }
        progress.setVisibility(View.GONE);
        setStatus(statusForTab(), false, 100);
        AppExecutors.cpu().execute(() -> {
            List<NativeReRowAdapter.Row> rows;
            try {
                switch (tab) {
                    case 0: rows = buildOverviewRows(); break;
                    case 1: rows = buildElfRows(); break;
                    case 2: rows = buildFunctionsRows(); break;
                    case 3: rows = buildSymbolsRows(); break;
                    case 4: rows = buildImportsRows(); break;
                    case 5: rows = buildExportsRows(); break;
                    case 6: rows = buildStringsRows(); break;
                    case 7: rows = buildXrefsRows(); break;
                    case 8: rows = buildJniRows(); break;
                    default: rows = buildReportRows(); break;
                }
            } catch (Exception e) {
                rows = new ArrayList<>();
                rows.add(row(getString(R.string.native_re_tab_failed),
                        e.getMessage(), null, 0));
            }
            final List<NativeReRowAdapter.Row> built = rows;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation != renderGeneration || !hasAnyData()) return;
                adapter.setRows(built);
                progress.setVisibility(View.GONE);
                setStatus(statusForTab(), false, 100);
            });
        });
    }

    private boolean hasAnyData() {
        return elf != null && result != null;
    }

    private String statusForTab() {
        switch (selectedTab) {
            case 2: return getString(R.string.native_re_status_functions,
                    result.functions.size());
            case 3: return getString(R.string.native_re_status_symbols_dyn_static);
            case 4: return getString(R.string.native_re_status_imported);
            case 5: return getString(R.string.native_re_status_exported);
            case 6: return getString(R.string.native_re_status_strings,
                    strings == null ? 0 : strings.size());
            case 7: return getString(R.string.native_re_status_xrefs, result.xrefs.size());
            case 8: return getString(R.string.native_re_status_jni);
            default:
                return getString(R.string.native_re_status_instructions,
                        result.instructionCount)
                        + (result.truncated
                                ? getString(R.string.native_re_analysis_capped_suffix) : "");
        }
    }

    private List<NativeReRowAdapter.Row> buildOverviewRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        String arch = elf.archName();
        rows.add(row(getString(R.string.native_re_fact_architecture),
                arch + " · " + elf.abiName(), null, 0));
        rows.add(row(getString(R.string.native_re_fact_decoder),
                port().decoderEngineName(), null, 0));
        rows.add(row(getString(R.string.native_re_fact_format),
                getString(R.string.native_re_fact_format_value, elf.is64() ? "ELF64" : "ELF32"),
                null, 0));
        rows.add(row(getString(R.string.native_re_fact_entry_point), elf.entryHex(), null, 0));
        rows.add(row(getString(R.string.native_re_fact_build_id), safeBuildId(), null, 0));
        rows.add(row(getString(R.string.native_re_fact_file_size),
                humanSize(workFile != null ? workFile.length() : 0), null, 0));
        rows.add(row(getString(R.string.native_re_fact_functions),
                String.valueOf(result.functions.size()), null, 0));
        rows.add(row(getString(R.string.native_re_fact_instructions_decoded),
                String.valueOf(result.instructionCount), null, 0));
        rows.add(row(getString(R.string.native_re_fact_cross_references),
                String.valueOf(result.xrefs.size()), null, 0));
        rows.add(row(getString(R.string.native_re_fact_executable_bytes),
                String.valueOf(result.executableBytes), null, 0));
        rows.add(row(getString(R.string.native_re_fact_jni_entry_points),
                String.valueOf(safeJniCount()), "JNI", 0xFF7C3AED));
        rows.add(row(getString(R.string.native_re_fact_analysis),
                getString(result.truncated ? R.string.native_re_fact_analysis_capped
                        : R.string.native_re_fact_analysis_complete), null, 0));
        if (facts != null) {
            rows.add(new NativeReRowAdapter.Row(facts.sha256,
                    getString(R.string.native_re_tap_to_copy_format, "SHA-256"), null, 0,
                    true, null, facts.sha256));
            rows.add(new NativeReRowAdapter.Row(facts.sha1,
                    getString(R.string.native_re_tap_to_copy_format, "SHA-1"), null, 0,
                    true, null, facts.sha1));
            rows.add(new NativeReRowAdapter.Row(facts.md5,
                    getString(R.string.native_re_tap_to_copy_format, "MD5"), null, 0,
                    true, null, facts.md5));
            rows.add(row(getString(R.string.native_re_fact_entropy), facts.entropyText(), null, 0));
        }
        if (result.truncated) {
            rows.add(row(getString(R.string.native_re_note),
                    getString(R.string.native_re_capped_note), null, 0));
        }
        if (result.limitations != null) {
            for (String note : result.limitations) {
                rows.add(row(getString(R.string.native_re_limitation), note, null, 0));
            }
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildElfRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        rows.add(sectionHeader(getString(R.string.native_re_elf_header)));
        rows.add(row(getString(R.string.native_re_elf_machine),
                elf.archName() + " (" + hex(elf.machine(), 2) + ")", null, 0));
        rows.add(new NativeReRowAdapter.Row(getString(R.string.native_re_elf_entry),
                elf.entryHex(),
                getString(R.string.native_re_elf_entry_copy_tag), 0xFF0284C7, true, null,
                elf.entryHex()));
        rows.add(row(getString(R.string.native_re_fact_build_id), safeBuildId(), null, 0));

        rows.add(sectionHeader(getString(R.string.native_re_elf_sections)));
        try {
            for (ElfSectionInfo s : elf.sections()) {
                final long start = s.addr;
                final boolean canOpen = s.size > 0 && s.addr > 0;
                rows.add(new NativeReRowAdapter.Row("[" + s.index + "] " + s.name,
                        getString(R.string.native_re_elf_section_meta, s.type,
                                s.flagsToString(), hex(s.addr, 8), s.size)
                                + (canOpen
                                        ? getString(R.string.native_re_elf_tap_to_hex_suffix)
                                        : ""),
                        null, 0, false,
                        canOpen ? () -> openHexAt(start) : null, null));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_elf_sections_unavailable),
                    e.getMessage(), null, 0));
        }

        rows.add(sectionHeader(getString(R.string.native_re_elf_segments)));
        try {
            for (ElfSegmentInfo ph : elf.segments()) {
                rows.add(row(ph.typeName(),
                        getString(R.string.native_re_elf_segment_meta, hex(ph.offset, 8),
                                hex(ph.vaddr, 8), ph.filesz, ph.memsz),
                        null, 0));
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_elf_segments_unavailable),
                    e.getMessage(), null, 0));
        }

        rows.add(sectionHeader(getString(R.string.native_re_elf_dynamic)));
        try {
            for (Map.Entry<String, String> e : elf.dynamicInfo().entrySet()) {
                rows.add(row(e.getKey(), e.getValue(), null, 0));
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_elf_dynamic_unavailable),
                    e.getMessage(), null, 0));
        }

        rows.add(sectionHeader(getString(R.string.native_re_elf_relocations)));
        try {
            List<ElfRelocationInfo> relocs = elf.relocations();
            rows.add(row(getString(R.string.native_re_elf_total),
                    String.valueOf(relocs.size()), null, 0));
            int shown = 0;
            for (ElfRelocationInfo r : relocs) {
                rows.add(row(r.typeName,
                        getString(R.string.native_re_elf_reloc_meta,
                                r.symbolName.isEmpty()
                                        ? getString(R.string.native_re_elf_reloc_no_symbol)
                                        : r.symbolName, hex(r.offset, 8))
                                + (r.hasAddend
                                        ? getString(R.string.native_re_elf_reloc_addend_suffix,
                                                r.addend)
                                        : "")
                                + (r.targetSection != null ? " · " + r.targetSection : ""),
                        null, 0));
                if (++shown >= 400) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_elf_relocations_unavailable),
                    e.getMessage(), null, 0));
        }

        rows.add(sectionHeader(getString(R.string.native_re_elf_symbol_versions)));
        try {
            for (ElfVersionNeedInfo n : elf.versionNeeds()) {
                rows.add(row(n.library, n.toString(), null, 0));
            }
            for (ElfVersionDefinitionInfo d : elf.versionDefinitions()) {
                rows.add(row(getString(R.string.native_re_elf_version_defined, d.name),
                        d.toString(), "VER", 0xFF0284C7));
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_elf_versions_unavailable),
                    e.getMessage(), null, 0));
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildFunctionsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return new ArrayList<>();
        for (NativeFunctionInfo f : result.functions) {
            rows.add(new NativeReRowAdapter.Row(
                    hex(f.address, 8) + "  " + f.displayName,
                    getString(R.string.native_re_functions_row_meta, f.size,
                            f.blockCount, f.instructionCount)
                            + (f.rawName != null && !f.rawName.equals(f.displayName)
                            ? " · " + f.rawName : ""),
                    f.jni ? "JNI" : (f.exported ? "EXP" : null),
                    f.jni ? 0xFF7C3AED : 0xFF22C55E,
                    true,
                    () -> showFunctionDetail(f.address),
                    null));
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildSymbolsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return new ArrayList<>();
        try {
            Set<String> seen = new LinkedHashSet<>();
            for (ElfSymbolInfo s : elf.symbols(".dynsym")) addSymbolRow(rows, s, seen, "DYN");
            for (ElfSymbolInfo s : elf.symbols(".symtab")) {
                addSymbolRow(rows, s, seen, "SYM");
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_symbols_unavailable),
                    e.getMessage(), null, 0));
        }
        return rows;
    }

    private void addSymbolRow(List<NativeReRowAdapter.Row> rows, ElfSymbolInfo s,
                              Set<String> seen, String source) {
        if (rows.size() >= MAX_SHOWN_ROWS) return;
        String name = s.name == null ? "" : s.name;
        if (name.isEmpty()) return;
        String key = source + ":" + name + ":" + s.value;
        if (!seen.add(key)) return;
        String display = port().demangle(name);
        rows.add(new NativeReRowAdapter.Row(display.isEmpty()
                        ? getString(R.string.native_re_symbol_unnamed) : display,
                getString(R.string.native_re_symbol_meta, hex(s.value, 8), s.size,
                        s.shndx == 0 ? getString(R.string.native_re_symbol_undefined)
                                : getString(R.string.native_re_symbol_section, s.shndx)),
                source, "SYM".equals(source) ? 0xFF6B7280 : 0xFF0284C7, true,
                null, name));
    }

    private List<NativeReRowAdapter.Row> buildImportsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return new ArrayList<>();
        try {
            for (String lib : elf.neededLibraries()) {
                rows.add(row(lib, "DT_NEEDED", "LIB", 0xFFB45309));
            }
            Set<String> seen = new LinkedHashSet<>();
            for (ElfSymbolInfo s : elf.importedSymbols()) {
                if (s.name == null || s.name.isEmpty() || !seen.add(s.name)) continue;
                rows.add(new NativeReRowAdapter.Row(port().demangle(s.name),
                        s.typeName(), null, 0, true, null, s.name));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_imports_unavailable),
                    e.getMessage(), null, 0));
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildExportsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return new ArrayList<>();
        try {
            Set<String> seen = new LinkedHashSet<>();
            for (ElfSymbolInfo s : elf.exportedSymbols()) {
                if (s.name == null || s.name.isEmpty() || !seen.add(s.name)) continue;
                boolean jni = port().isJniSymbol(s.name);
                rows.add(new NativeReRowAdapter.Row(port().demangle(s.name),
                        getString(R.string.native_re_export_meta, hex(s.value, 8), s.size,
                                s.typeName()),
                        jni ? "JNI" : "EXP", jni ? 0xFF7C3AED : 0xFF22C55E, true,
                        () -> showFunctionDetail(s.value), s.name));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_exports_unavailable),
                    e.getMessage(), null, 0));
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildStringsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (strings == null) return new ArrayList<>();
        Map<Long, Integer> refCounts = new HashMap<>();
        if (result != null) {
            for (NativeXrefInfo x : result.xrefs) {
                Integer count = refCounts.get(x.to);
                refCounts.put(x.to, count == null ? 1 : count + 1);
            }
        }
        for (ElfStringInfo s : strings) {
            String value = s.value == null ? "" : s.value.trim();
            if (value.isEmpty()) continue;
            Integer refs = refCounts.get(s.vaddr);
            String xrefNote = refs == null ? "" : getString(
                    refs == 1 ? R.string.native_re_string_xref_one
                            : R.string.native_re_string_xref_many, refs);
            rowWithDataXref(value, s, xrefNote, rows);
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        return rows;
    }

    private void rowWithDataXref(String value, ElfStringInfo s, String xrefNote,
                                 List<NativeReRowAdapter.Row> rows) {
        rows.add(new NativeReRowAdapter.Row(value,
                getString(R.string.native_re_string_meta, hex(s.vaddr, 8),
                        hex(s.fileOffset, 8), s.length) + xrefNote,
                xrefNote.isEmpty() ? null : "DATA", xrefNote.isEmpty() ? 0 : 0xFF0284C7,
                true, xrefNote.isEmpty() ? null : () -> showXrefsTo(s.vaddr), value));
    }

    /** Opens the Xrefs tab filtered to references pointing at {@code address}. */
    private void showXrefsTo(long address) {
        if (searchView != null) searchView.setQuery(hex(address, 8), false);
        selectedTab = 7;
        buildTabStrip();
        renderTab();
    }

    /**
     * Decoded JNI entry points. Names are decoded through the inspection port;
     * the raw symbol stays visible beside the Java declaration. No registration or
     * loading happens here.
     */
    private List<NativeReRowAdapter.Row> buildJniRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return rows;
        Set<String> seen = new LinkedHashSet<>();
        try {
            for (ElfSymbolInfo s : elf.exportedSymbols()) {
                if (s.name == null || s.name.isEmpty() || !seen.add(s.name)) continue;
                JniNameInfo parsed = port().parseJniName(s.name);
                if (parsed == null) continue;
                rows.add(new NativeReRowAdapter.Row(parsed.display(),
                        hex(s.value, 8) + " · " + s.name
                                + (parsed.returnType != null
                                        ? getString(R.string.native_re_jni_returns_suffix,
                                                parsed.returnType)
                                        : ""),
                        parsed.special ? "JNI" : "JNI", parsed.special ? 0xFFEF4444 : 0xFF7C3AED,
                        true, () -> showFunctionDetail(s.value), parsed.display()));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row(getString(R.string.native_re_jni_unavailable),
                    e.getMessage(), null, 0));
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildXrefsRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return new ArrayList<>();
        for (NativeXrefInfo x : result.xrefs) {
            String kind = x.kind == NativeInspectPort.XREF_CALL ? "CALL"
                    : x.kind == NativeInspectPort.XREF_BRANCH ? "BRANCH" : "DATA";
            NativeFunctionInfo target = result.byAddress.get(x.to);
            String label = target != null ? target.displayName : null;
            rows.add(new NativeReRowAdapter.Row(
                    hex(x.from, 8) + " → " + hex(x.to, 8),
                    (label != null ? label + " · " : "") + kind,
                    kind, x.kind == NativeInspectPort.XREF_CALL ? 0xFF0284C7 : 0xFF6B7280, true,
                    null, hex(x.from, 8) + " " + kind + " " + hex(x.to, 8)));
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        return rows;
    }

    private List<NativeReRowAdapter.Row> buildReportRows() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (reportText.isEmpty()) {
            rows.add(row(getString(R.string.native_re_no_analysis_yet),
                    getString(R.string.native_re_open_elf_hint), null, 0));
        } else {
            for (String line : reportText.split("\n")) {
                rows.add(new NativeReRowAdapter.Row(line, null, null, 0, true, null, line));
            }
        }
        return rows;
    }

    /**
     * Builds the text report from explicit snapshots. Runs on a worker
     * thread (symbol/relocation/version parsing included); never call it
     * from the UI thread.
     */
    private static String buildReportText(Context ctx, NativeInspectPort port, NativeInspectPort.ElfSession a,
                                          NativeAnalysisResult r,
                                          List<ElfStringInfo> strs, NativeFileFacts fcts,
                                          File wf, String pth) {
        StringBuilder sb = new StringBuilder(1024);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        sb.append("Native Reverse Engineering report\n");
        sb.append("Generated: ").append(fmt.format(new Date())).append('\n');
        sb.append("File: ").append(pth).append('\n');
        sb.append("Size: ").append(humanSize(wf != null ? wf.length() : 0)).append('\n');
        sb.append('\n');
        sb.append("Architecture: ").append(a.archName())
                .append(" (").append(a.abiName()).append(")\n");
        sb.append("Decoder: ").append(port.decoderEngineName()).append('\n');
        sb.append("Format: ").append(a.is64() ? "ELF64" : "ELF32").append(" little-endian\n");
        sb.append("Entry point: ").append(a.entryHex()).append('\n');
        sb.append("Build ID: ").append(safeBuildId(a)).append('\n');
        if (fcts != null) {
            sb.append("SHA-256: ").append(fcts.sha256).append('\n');
            sb.append("SHA-1: ").append(fcts.sha1).append('\n');
            sb.append("MD5: ").append(fcts.md5).append('\n');
            sb.append("Entropy: ").append(fcts.entropyText()).append('\n');
        }
        sb.append('\n');
        sb.append("Sections: ").append(safeSectionCount(a)).append('\n');
        sb.append("Segments: ").append(safeSegmentCount(a)).append('\n');
        sb.append("Functions: ").append(r.functions.size()).append('\n');
        sb.append("Instructions: ").append(r.instructionCount).append('\n');
        sb.append("Cross references: ").append(r.xrefs.size()).append('\n');
        sb.append("Executable bytes analysed: ").append(r.executableBytes)
                .append(r.truncated ? " (capped)" : "").append('\n');
        sb.append("JNI entry points: ").append(safeJniCount(a)).append('\n');
        sb.append("Strings: ").append(strs == null ? 0 : strs.size()).append('\n');
        sb.append('\n');
        sb.append(ctx.getString(R.string.native_re_coverage)).append(":\n");
        if (r.truncated) {
            sb.append("  Analysis capped: some executable data was omitted; "
                    + "results cover the analysed prefix only.\n");
        } else {
            sb.append("  Complete within the configured caps.\n");
        }
        if (r.limitations != null && !r.limitations.isEmpty()) {
            sb.append(ctx.getString(R.string.native_re_limitations)).append(":\n");
            for (String note : r.limitations) {
                sb.append("  - ").append(note).append('\n');
            }
        }
        sb.append('\n');
        sb.append("Dependencies:\n");
        try {
            List<String> libs = a.neededLibraries();
            if (libs.isEmpty()) sb.append("  (none)\n");
            for (String lib : libs) sb.append("  ").append(lib).append('\n');
        } catch (Exception ex) {
            sb.append("  (unavailable)\n");
        }
        sb.append('\n');
        sb.append("JNI symbols:\n");
        try {
            List<ElfJniSymbolInfo> jni = a.jniSymbols();
            if (jni.isEmpty()) sb.append("  (none)\n");
            for (ElfJniSymbolInfo s : jni) {
                sb.append("  ").append(hex(s.address, 8)).append("  ").append(s.readable).append('\n');
            }
        } catch (Exception ex) {
            sb.append("  (unavailable)\n");
        }
        sb.append('\n');
        sb.append("Largest functions:\n");
        List<NativeFunctionInfo> ranked = new ArrayList<>(r.functions);
        ranked.sort((x, y) -> Long.compare(y.size, x.size));
        int shown = 0;
        for (NativeFunctionInfo f : ranked) {
            if (f.rawName != null && f.rawName.startsWith("sub_") && shown > 10) break;
            sb.append("  ").append(hex(f.address, 8)).append("  ")
                    .append(f.size).append(" bytes  ").append(f.displayName).append('\n');
            if (++shown >= 20) break;
        }
        sb.append("\nStatic analysis only. The file was not loaded or executed.\n");
        return sb.toString();
    }

    // ------------------------------------------------------------- actions

    private void showFunctionDetail(long address) {
        if (!hasAnyData() || workFile == null) {
            toast(getString(R.string.native_re_open_elf_first));
            return;
        }
        NativeFunctionInfo found = result.byAddress.get(address);
        if (found == null) {
            for (NativeFunctionInfo candidate : result.functions) {
                long end = candidate.address + Math.max(candidate.size, 1);
                if (address >= candidate.address && address < end) {
                    found = candidate;
                    break;
                }
            }
        }
        if (found == null) {
            toast(getString(R.string.native_re_address_not_in_function,
                    "0x" + Long.toHexString(address)));
            return;
        }
        final NativeFunctionInfo function = found;
        final File targetFile = workFile;
        final NativeInspectPort.ElfSession session = elf;
        boolean armMachine = elf != null && (elf.machine() == 0xB7 || elf.machine() == 0x28);
        Runnable disassembler = armMachine ? () -> openFunction(function.address) : null;
        Runnable hex = () -> openHexAt(function.address);
        // FunctionDetailDialog still takes legacy NativeAnalyzer models; decode the
        // selected function through the inspection port off the UI thread and adapt
        // only at this dialog boundary (legacy Result is package-private to construct).
        AppExecutors.io().execute(() -> {
            NativeAnalyzer.Function dialogFunction = new NativeAnalyzer.Function(
                    function.address, function.size, function.rawName, function.displayName,
                    function.exported, function.jni);
            dialogFunction.instructionCount = function.instructionCount;
            try {
                NativeInspectPort inspectPort = port();
                ElfProbeInfo probe = inspectPort.probeElf(targetFile);
                long offset = session != null ? session.vaddrToFileOffset(function.address) : -1L;
                boolean thumb = !probe.arm64 && (function.address & 1L) != 0;
                ArmFunction target = new ArmFunction(function.rawName, function.displayName,
                        function.address, offset, function.size, null,
                        function.exported, !probe.arm64, thumb, true, false);
                FunctionCode code = inspectPort.decodeFunction(targetFile, target, probe.arm64);
                CfgSnapshot cfg = inspectPort.buildCfg(function.address, code.model);
                for (CfgBlock block : cfg.nodes) {
                    NativeAnalyzer.BasicBlock legacyBlock =
                            new NativeAnalyzer.BasicBlock(block.start);
                    legacyBlock.end = block.end;
                    for (DisasmLine line : block.instructions) {
                        legacyBlock.instructions.add(
                                new DisasmInsn(line.address, line.size, line.text));
                    }
                    dialogFunction.blocks.add(legacyBlock);
                }
            } catch (Exception ignored) {
                // Dialog still opens with function metadata if block decoding fails.
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (isFinishing() || isDestroyed()) return;
                FunctionDetailDialog.show(this, dialogFunction, null, targetFile,
                        disassembler, hex);
            });
        });
    }

    private void gotoAddressDialog() {
        if (!hasAnyData()) {
            toast(getString(R.string.native_re_open_elf_first));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        TextInputLayout field = MpFields.outlinedText(builder.getContext(),
                getString(R.string.native_re_goto_address),
                getString(R.string.native_re_address_hint), false);
        LinearLayout container = new LinearLayout(builder.getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(8), dp(16), 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.native_re_goto_address)
                .setView(container)
                .setPositiveButton(R.string.native_re_go, (d, which) -> {
                    String text = field.getEditText() == null
                            ? "" : field.getEditText().getText().toString().trim();
                    if (text.startsWith("0x") || text.startsWith("0X")) text = text.substring(2);
                    if (text.isEmpty()) return;
                    try {
                        showFunctionDetail(Long.parseLong(text, 16));
                    } catch (NumberFormatException e) {
                        toast(getString(R.string.native_re_not_hex_address));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void openHexAt(long vaddr) {
        if (workFile == null || elf == null) {
            toast(getString(R.string.native_re_open_elf_first));
            return;
        }
        long offset = elf.vaddrToFileOffset(vaddr);
        Intent intent = new Intent(this, HexEditorActivity.class)
                .putExtra("path", workFile.getAbsolutePath())
                .putExtra("offset", offset);
        putWritebackMetadata(intent);
        if (originalPath != null && !originalPath.equals(workFile.getAbsolutePath())) {
            intent.putExtra("rootOriginalPath", originalPath);
        }
        try {
            startActivityForResult(intent, REQ_EDIT_FILE);
        } catch (Exception e) {
            toast(getString(R.string.native_re_hex_unavailable,
                    Exceptions.briefMessage(e)));
        }
    }

    private void openFunction(long address) {
        if (workFile == null) return;
        Intent intent = new Intent(this, SOEditorActivity.class)
                .putExtra(SOEditorActivity.EXTRA_SO_PATH, workFile.getAbsolutePath())
                .putExtra(SOEditorActivity.EXTRA_ORIGINAL_PATH,
                        originalPath != null ? originalPath : workFile.getAbsolutePath())
                .putExtra(SOEditorActivity.EXTRA_FUNCTION_ADDRESS, address);
        putWritebackMetadata(intent);
        startActivityForResult(intent, REQ_EDIT_FILE);
    }

    private void putWritebackMetadata(Intent intent) {
        if (zipFilePath != null) {
            intent.putExtra("zipFilePath", zipFilePath);
            intent.putExtra("zf", zipFilePath);
        }
        if (zipEntryPath != null) intent.putExtra("zipEntryPath", zipEntryPath);
    }

    private void openInDisassembler() {
        if (workFile == null) {
            toast(getString(R.string.native_re_open_elf_first));
            return;
        }
        openFunction(-1);
    }

    private void exportReport() {
        if (reportText.isEmpty()) {
            toast(getString(R.string.native_re_build_report_first));
            return;
        }
        pendingReport = reportText;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "native-re-report.txt");
        try {
            startActivityForResult(intent, REQ_SAVE_REPORT);
        } catch (Exception e) {
            toast(getString(R.string.native_re_no_document_provider));
        }
    }

    /** Runs on the IO pool; toasts are posted back to the UI thread. */
    private void writeReport(Uri uri, String text) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) {
                postToast(getString(R.string.native_re_could_not_open_destination));
                return;
            }
            os.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            postToast(getString(R.string.native_re_report_saved));
        } catch (Exception e) {
            postToast(getString(R.string.native_re_could_not_save_report));
        }
    }

    private void postToast(String message) {
        AppExecutors.runOnUiIfAlive(this, () -> toast(message));
    }

    private void copyText(String text) {
        if (TextUtils.isEmpty(text)) {
            toast(getString(R.string.native_re_nothing_to_copy));
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.native_re_title), text));
            toast(getString(R.string.copied));
        }
    }

    // -------------------------------------------------------- menu building

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_native_re, menu);
        MenuItem searchItem = menu.findItem(R.id.action_search);
        if (searchItem != null) {
            SearchView sv = (SearchView) searchItem.getActionView();
            searchView = sv;
            if (sv != null) {
                sv.setQueryHint(getString(R.string.native_re_search_hint));
                sv.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override
                    public boolean onQueryTextSubmit(String query) {
                        return false;
                    }

                    @Override
                    public boolean onQueryTextChange(String newText) {
                        searchQuery = newText == null ? "" : newText;
                        // Retire the bundle-restored query only on an
                        // intentional clear while expanded. Framework
                        // restore-clears fire with isIconified already true
                        // (saved collapsed state), so they keep restoredQuery
                        // available for the deferred re-applies.
                        if (searchQuery.isEmpty() && searchView != null
                                && !searchView.isIconified()) {
                            restoredQuery = null;
                        }
                        if (adapter != null) adapter.filter(searchQuery);
                        return false;
                    }
                });
                TextView searchText = sv.findViewById(androidx.appcompat.R.id.search_src_text);
                if (searchText != null) AppFont.applyTo(searchText);
                if (!TextUtils.isEmpty(searchQuery)) {
                    sv.setQuery(searchQuery, false);
                    searchItem.expandActionView();
                    // Hierarchy-state restore of the SearchView runs after
                    // menu creation and clears the text again (its saved
                    // state is the collapsed/empty one from pause);
                    // re-apply the restored query after that restore. Source
                    // is the immutable bundle query when present (the live
                    // searchQuery field may already have been cleared by
                    // that restore's listener callback); fall back to the
                    // live field for menu recreations in fresh sessions.
                    final String toRestore = !TextUtils.isEmpty(restoredQuery)
                            ? restoredQuery : searchQuery;
                    toolbar.post(() -> {
                        // Read the live field: the presenter may have
                        // re-created the menu (new SearchView instance)
                        // after hierarchy restore cleared the first one.
                        SearchView current = searchView;
                        if (current != null
                                && !toRestore.contentEquals(current.getQuery())) {
                            current.setQuery(toRestore, false);
                        }
                    });
                }
            }
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (onMenu(item)) return true;
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        if (retained != null && retained.callback == loadCallback) {
            retained.callback = null;
        }
        if (!isChangingConfigurations()) {
            if (cancelToken != null) cancelToken.cancel();
            if (retained != null && retained.cancelToken != null) {
                retained.cancelToken.cancel();
            }
            if (elf != null) {
                closeQuietly(elf);
                elf = null;
            }
            // The retained ViewModel closes the session again in onCleared();
            // ElfSession.close() is idempotent.
        }
        super.onDestroy();
    }

    // --------------------------------------------------------------- helpers

    private static NativeInspectPort port() {
        return ServiceLocator.get().viewerReNativeInspectPort();
    }

    private void setStatus(String text, boolean busy, int percent) {
        status.setText(text);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) progress.setProgress(Math.max(0, Math.min(100, percent)));
    }

    private NativeReRowAdapter.Row row(String title, String subtitle, String tag, int tagColor) {
        return new NativeReRowAdapter.Row(title, subtitle, tag, tagColor, false, null, null);
    }

    private NativeReRowAdapter.Row sectionHeader(String title) {
        return new NativeReRowAdapter.Row(title, null, null, 0, false, null, null);
    }

    private String safeBuildId() {
        return safeBuildId(elf);
    }

    private static String safeBuildId(NativeInspectPort.ElfSession a) {
        if (a == null) return "—";
        try {
            String id = a.buildId();
            return id == null || id.isEmpty() ? "—" : id;
        } catch (Exception e) {
            return "—";
        }
    }

    private int safeJniCount() {
        return safeJniCount(elf);
    }

    private static int safeJniCount(NativeInspectPort.ElfSession a) {
        if (a == null) return 0;
        try {
            return a.jniCount();
        } catch (Exception e) {
            return 0;
        }
    }

    private int safeSectionCount() {
        return safeSectionCount(elf);
    }

    private static int safeSectionCount(NativeInspectPort.ElfSession e) {
        if (e == null) return 0;
        try {
            return e.sectionCount();
        } catch (Exception ex) {
            return 0;
        }
    }

    private int safeSegmentCount() {
        return safeSegmentCount(elf);
    }

    private static int safeSegmentCount(NativeInspectPort.ElfSession e) {
        if (e == null) return 0;
        try {
            return e.segmentCount();
        } catch (Exception ex) {
            return 0;
        }
    }

    private static void closeQuietly(NativeInspectPort.ElfSession a) {
        if (a == null) return;
        try {
            a.close();
        } catch (Exception ignored) {
        }
    }

    private static String hex(long value, int width) {
        return String.format(Locale.US, "0x%0" + width + "x", value);
    }

    private static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    // This programmatic layout has no bottom bar, so feedback is unanchored.
    private void toast(String message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
