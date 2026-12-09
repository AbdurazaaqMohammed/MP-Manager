package io.github.abdurazaaqmohammed.feature.re.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.feature.arm64.Arm64DisassemblerActivity;
import io.github.abdurazaaqmohammed.feature.arm64.util.CppDemangler;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeDisassembler;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfRelocation;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfVersionInfo;
import io.github.abdurazaaqmohammed.feature.re.elf.FileFacts;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.editor.HexEditorActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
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
    private static final int REQ_OPEN_FILE = 4101;
    private static final int REQ_SAVE_REPORT = 4102;
    private static final int MAX_SHOWN_ROWS = 5000;

    private static final String[] TABS = {
            "Overview", "ELF", "Functions", "Symbols", "Imports", "Exports",
            "Strings", "Xrefs", "Report"
    };

    private String path;
    private File workFile;
    private File originalFile;

    private Toolbar toolbar;
    private LinearLayout tabStrip;
    private EditText search;
    private RecyclerView list;
    private ProgressBar progress;
    private TextView status;
    private NativeReRowAdapter adapter;

    private volatile NativeAnalyzer.CancelToken cancelToken;
    private volatile boolean loading;

    private ElfAnalysis analysis;
    private ElfParser elf;
    private NativeAnalyzer.Result result;
    private List<ElfParser.ElfString> strings;
    private FileFacts facts;
    private int selectedTab;
    private String reportText = "";
    private String pendingReport;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        path = getIntent().getStringExtra(EXTRA_PATH);
        buildUi();
        if (TextUtils.isEmpty(path)) {
            pickFile();
        } else {
            openPath(new File(path));
        }
    }

    // ------------------------------------------------------------------- UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int bg = MaterialColors.getColor(root, android.R.attr.colorBackground, 0xFF121212);
        root.setBackgroundColor(bg);

        toolbar = new Toolbar(this);
        toolbar.setTitle("Native RE");
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_native_re);
        toolbar.setOnMenuItemClickListener(this::onMenu);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout fileBar = new LinearLayout(this);
        fileBar.setOrientation(LinearLayout.HORIZONTAL);
        fileBar.setGravity(Gravity.CENTER_VERTICAL);
        fileBar.setPadding(dp(14), dp(4), dp(8), dp(4));
        TextView fileLabel = new TextView(this);
        fileLabel.setText("No file selected");
        fileLabel.setTextSize(12);
        fileLabel.setSingleLine(true);
        fileLabel.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        int dim = MaterialColors.getColor(fileLabel, android.R.attr.textColorSecondary, 0xFF9E9E9E);
        fileLabel.setTextColor(dim);
        fileBar.addView(fileLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pick = new TextView(this);
        pick.setText("Open");
        pick.setTextSize(12);
        pick.setTypeface(Typeface.DEFAULT_BOLD);
        pick.setTextColor(MaterialColors.getColor(pick, com.google.android.material.R.attr.colorPrimary, 0xFF22C55E));
        pick.setPadding(dp(10), dp(6), dp(10), dp(6));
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

        search = new EditText(this);
        search.setHint("Search");
        search.setSingleLine(true);
        search.setTextSize(13);
        search.setPadding(dp(12), dp(8), dp(12), dp(8));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (adapter != null) adapter.filter(s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        root.addView(search, new LinearLayout.LayoutParams(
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
        status.setTextColor(dim);
        status.setPadding(dp(14), dp(6), dp(14), dp(6));
        root.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        buildTabStrip();
    }

    private TextView fileLabel;

    private void buildTabStrip() {
        tabStrip.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            TextView chip = new TextView(this);
            chip.setText(TABS[i]);
            chip.setTextSize(12);
            chip.setSingleLine(true);
            chip.setPadding(dp(12), dp(8), dp(12), dp(8));
            boolean active = index == selectedTab;
            chip.setTextColor(active
                    ? MaterialColors.getColor(chip, com.google.android.material.R.attr.colorPrimary, 0xFF22C55E)
                    : MaterialColors.getColor(chip, android.R.attr.textColorSecondary, 0xFF9E9E9E));
            chip.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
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
        if (id == R.id.action_copy_report) {
            copyText(reportText);
            return true;
        }
        if (id == R.id.action_goto_address) {
            gotoAddressDialog();
            return true;
        }
        if (id == R.id.action_hex_view) {
            openHexAt(result != null ? elf.entry : 0);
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
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_OPEN_FILE);
        } catch (Exception e) {
            toast("No document picker available");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;
        if (requestCode == REQ_OPEN_FILE) {
            Uri uri = data.getData();
            if (uri == null) return;
            File local = copyToCache(uri);
            if (local != null) openPath(local);
        } else if (requestCode == REQ_SAVE_REPORT) {
            Uri uri = data.getData();
            if (uri == null) return;
            writeReport(uri, pendingReport != null ? pendingReport : reportText);
        }
    }

    private File copyToCache(Uri uri) {
        try {
            File dir = new File(getCacheDir(), "re");
            if (!dir.exists() && !dir.mkdirs()) return null;
            String name = "imported_" + System.currentTimeMillis() + ".elf";
            File out = new File(dir, name);
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(out)) {
                if (in == null) return null;
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            return out;
        } catch (Exception e) {
            toast("Could not read the selected file");
            return null;
        }
    }

    private void openPath(File file) {
        if (loading) {
            toast("Analysis already running");
            return;
        }
        workFile = file;
        originalFile = file;
        path = file.getAbsolutePath();
        fileLabel.setText(file.getName() + " — " + humanSize(file.length()));
        resetState();
        setStatus("Reading headers…", true, 0);
        cancelToken = new NativeAnalyzer.CancelToken();
        final NativeAnalyzer.CancelToken token = cancelToken;
        AppExecutors.io().execute(() -> {
            ElfAnalysis a = null;
            try {
                a = new ElfAnalysis(file);
                ElfAnalysis loaded = a;
                AppExecutors.runOnUiIfAlive(this, () -> setStatus("Hashing file…", true, 0));
                FileFacts fileFacts = null;
                try {
                    fileFacts = FileFacts.compute(file);
                } catch (Exception ignored) {
                    // hashes are informative; analysis continues without them
                }
                final FileFacts factsFound = fileFacts;
                List<ElfParser.ElfString> found = new ArrayList<>();
                try {
                    found = loaded.parser().allStrings(4, 20000);
                } catch (Exception ignored) {
                    // string scan is best-effort; analysis continues
                }
                final List<ElfParser.ElfString> stringsFound = found;
                NativeAnalyzer.Result res = NativeAnalyzer.analyze(loaded,
                        (stage, percent) -> AppExecutors.runOnUiIfAlive(this,
                                () -> setStatus(stage, true, percent)), token);
                if (token.isCancelled()) {
                    closeQuietly(a);
                    return;
                }
                final ElfAnalysis done = a;
                a = null;
                AppExecutors.runOnUiIfAlive(this, () -> onLoaded(done, res, stringsFound, factsFound));
            } catch (Exception e) {
                ElfAnalysis failed = a;
                closeQuietly(failed);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    loading = false;
                    setStatus("Not an analysable ELF: " + e.getMessage(), false, 0);
                });
            }
        });
    }

    private void onLoaded(ElfAnalysis a, NativeAnalyzer.Result res,
                          List<ElfParser.ElfString> found, FileFacts fileFacts) {
        if (isFinishing()) {
            closeQuietly(a);
            return;
        }
        analysis = a;
        elf = a.parser();
        result = res;
        strings = found;
        facts = fileFacts;
        loading = false;
        reportText = buildReport();
        setStatus(res.functions.size() + " functions · " + res.instructionCount
                + " instructions · " + res.xrefs.size() + " xrefs"
                + (res.truncated ? " · analysis capped" : ""), false, 100);
        buildTabStrip();
        renderTab();
    }

    private void resetState() {
        if (analysis != null) {
            closeQuietly(analysis);
            analysis = null;
        }
        elf = null;
        result = null;
        strings = null;
        facts = null;
        reportText = "";
        loading = true;
        adapter.setRows(new ArrayList<>());
    }

    // --------------------------------------------------------------- render

    private void renderTab() {
        if (hasAnyData()) {
            setStatus(statusForTab(), false, 100);
        }
        progress.setVisibility(View.GONE);
        switch (selectedTab) {
            case 0: renderOverview(); break;
            case 1: renderElf(); break;
            case 2: renderFunctions(); break;
            case 3: renderSymbols(); break;
            case 4: renderImports(); break;
            case 5: renderExports(); break;
            case 6: renderStrings(); break;
            case 7: renderXrefs(); break;
            default: renderReport(); break;
        }
    }

    private boolean hasAnyData() {
        return elf != null && result != null;
    }

    private String statusForTab() {
        switch (selectedTab) {
            case 2: return result.functions.size() + " functions";
            case 3: return "dynamic + static symbols";
            case 4: return "imported symbols";
            case 5: return "exported symbols";
            case 6: return (strings == null ? 0 : strings.size()) + " strings";
            case 7: return result.xrefs.size() + " cross references";
            default:
                return result.instructionCount + " instructions analysed"
                        + (result.truncated ? " · analysis capped" : "");
        }
    }

    private void renderOverview() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        String arch = analysis.archName();
        rows.add(row("Architecture", arch + " · " + analysis.abiName(), null, 0));
        rows.add(row("Decoder", NativeDisassembler.engineName(), null, 0));
        rows.add(row("Format", (elf.is64 ? "ELF64" : "ELF32") + " little-endian", null, 0));
        rows.add(row("Entry point", analysis.entryHex(), null, 0));
        rows.add(row("Build ID", safeBuildId(), null, 0));
        rows.add(row("File size", humanSize(workFile != null ? workFile.length() : 0), null, 0));
        rows.add(row("Functions", String.valueOf(result.functions.size()), null, 0));
        rows.add(row("Instructions decoded", String.valueOf(result.instructionCount), null, 0));
        rows.add(row("Cross references", String.valueOf(result.xrefs.size()), null, 0));
        rows.add(row("Executable bytes", String.valueOf(result.executableBytes), null, 0));
        rows.add(row("JNI entry points", String.valueOf(safeJniCount()), "JNI", 0xFF7C3AED));
        rows.add(row("Analysis", result.truncated ? "capped for large file" : "complete", null, 0));
        if (facts != null) {
            rows.add(new NativeReRowAdapter.Row(facts.sha256, "SHA-256 · tap to copy", null, 0,
                    true, null, facts.sha256));
            rows.add(new NativeReRowAdapter.Row(facts.sha1, "SHA-1 · tap to copy", null, 0,
                    true, null, facts.sha1));
            rows.add(new NativeReRowAdapter.Row(facts.md5, "MD5 · tap to copy", null, 0,
                    true, null, facts.md5));
            rows.add(row("Entropy", facts.entropyText(), null, 0));
        }
        if (result.truncated) {
            rows.add(row("Note", "Executable data or instruction count exceeded the cap; results cover the analysed prefix.", null, 0));
        }
        adapter.setRows(rows);
    }

    private void renderElf() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        rows.add(sectionHeader("Header"));
        rows.add(row("Machine", analysis.archName() + " (" + hex(elf.machine, 2) + ")", null, 0));
        rows.add(new NativeReRowAdapter.Row("Entry", analysis.entryHex(),
                "copy", 0xFF0284C7, true, null, analysis.entryHex()));
        rows.add(row("Build ID", safeBuildId(), null, 0));

        rows.add(sectionHeader("Sections"));
        try {
            for (ElfParser.Section s : elf.sections()) {
                rows.add(row("[" + s.index + "] " + s.name,
                        "type " + s.type + " · flags " + s.flagsToString()
                                + " · addr " + hex(s.addr, 8) + " · size " + s.size,
                        null, 0));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row("Sections unavailable", e.getMessage(), null, 0));
        }

        rows.add(sectionHeader("Segments"));
        try {
            for (ElfParser.ProgramHeader ph : elf.segments()) {
                rows.add(row(ph.typeName(),
                        "offset " + hex(ph.offset, 8) + " · vaddr " + hex(ph.vaddr, 8)
                                + " · filesz " + ph.filesz + " · memsz " + ph.memsz,
                        null, 0));
            }
        } catch (Exception e) {
            rows.add(row("Segments unavailable", e.getMessage(), null, 0));
        }

        rows.add(sectionHeader("Dynamic"));
        try {
            for (Map.Entry<String, String> e : elf.dynamicInfo().entrySet()) {
                rows.add(row(e.getKey(), e.getValue(), null, 0));
            }
        } catch (Exception e) {
            rows.add(row("Dynamic info unavailable", e.getMessage(), null, 0));
        }

        rows.add(sectionHeader("Relocations"));
        try {
            List<ElfRelocation> relocs = analysis.relocations();
            rows.add(row("Total", String.valueOf(relocs.size()), null, 0));
            int shown = 0;
            for (ElfRelocation r : relocs) {
                rows.add(row(r.typeName,
                        (r.symbolName.isEmpty() ? "(no symbol)" : r.symbolName)
                                + " · offset " + hex(r.offset, 8)
                                + (r.hasAddend ? " · addend " + r.addend : "")
                                + (r.targetSection != null ? " · " + r.targetSection : ""),
                        null, 0));
                if (++shown >= 400) break;
            }
        } catch (Exception e) {
            rows.add(row("Relocations unavailable", e.getMessage(), null, 0));
        }

        rows.add(sectionHeader("Symbol versions"));
        try {
            for (ElfVersionInfo.Need n : analysis.versionNeeds()) {
                rows.add(row(n.library, n.toString(), null, 0));
            }
            for (ElfVersionInfo.Definition d : analysis.versionDefinitions()) {
                rows.add(row("Defined " + d.name, d.toString(), "VER", 0xFF0284C7));
            }
        } catch (Exception e) {
            rows.add(row("Version data unavailable", e.getMessage(), null, 0));
        }
        adapter.setRows(rows);
    }

    private void renderFunctions() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return;
        for (NativeAnalyzer.Function f : result.functions) {
            rows.add(new NativeReRowAdapter.Row(
                    hex(f.address, 8) + "  " + f.displayName,
                    "size " + f.size + " · " + f.blocks.size() + " blocks · "
                            + f.instructionCount + " insns"
                            + (f.rawName != null && !f.rawName.equals(f.displayName)
                            ? " · " + f.rawName : ""),
                    f.jni ? "JNI" : (f.exported ? "EXP" : null),
                    f.jni ? 0xFF7C3AED : 0xFF22C55E,
                    true,
                    () -> showFunctionDetail(f.address),
                    null));
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        adapter.setRows(rows);
    }

    private void renderSymbols() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return;
        try {
            Set<String> seen = new LinkedHashSet<>();
            for (ElfParser.Symbol s : elf.symbols(".dynsym")) addSymbolRow(rows, s, seen, "DYN");
            for (ElfParser.Symbol s : elf.symbols(".symtab")) {
                addSymbolRow(rows, s, seen, "SYM");
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row("Symbols unavailable", e.getMessage(), null, 0));
        }
        adapter.setRows(rows);
    }

    private void addSymbolRow(List<NativeReRowAdapter.Row> rows, ElfParser.Symbol s,
                              Set<String> seen, String source) {
        if (rows.size() >= MAX_SHOWN_ROWS) return;
        String name = s.name == null ? "" : s.name;
        if (name.isEmpty()) return;
        String key = source + ":" + name + ":" + s.value;
        if (!seen.add(key)) return;
        String display = CppDemangler.demangle(name);
        rows.add(new NativeReRowAdapter.Row(display.isEmpty() ? "(unnamed)" : display,
                "value " + hex(s.value, 8) + " · size " + s.size + " · "
                        + (s.shndx == 0 ? "undefined" : "section " + s.shndx),
                source, "SYM".equals(source) ? 0xFF6B7280 : 0xFF0284C7, true,
                null, name));
    }

    private void renderImports() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return;
        try {
            for (String lib : analysis.neededLibraries()) {
                rows.add(row(lib, "DT_NEEDED", "LIB", 0xFFB45309));
            }
            Set<String> seen = new LinkedHashSet<>();
            for (ElfParser.Symbol s : analysis.importedSymbols()) {
                if (s.name == null || s.name.isEmpty() || !seen.add(s.name)) continue;
                rows.add(new NativeReRowAdapter.Row(CppDemangler.demangle(s.name),
                        s.typeName(), null, 0, true, null, s.name));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row("Imports unavailable", e.getMessage(), null, 0));
        }
        adapter.setRows(rows);
    }

    private void renderExports() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return;
        try {
            Set<String> seen = new LinkedHashSet<>();
            for (ElfParser.Symbol s : analysis.exportedSymbols()) {
                if (s.name == null || s.name.isEmpty() || !seen.add(s.name)) continue;
                boolean jni = ElfAnalysis.isJniSymbol(s.name);
                rows.add(new NativeReRowAdapter.Row(CppDemangler.demangle(s.name),
                        hex(s.value, 8) + " · size " + s.size + " · " + s.typeName(),
                        jni ? "JNI" : "EXP", jni ? 0xFF7C3AED : 0xFF22C55E, true,
                        () -> showFunctionDetail(s.value), s.name));
                if (rows.size() >= MAX_SHOWN_ROWS) break;
            }
        } catch (Exception e) {
            rows.add(row("Exports unavailable", e.getMessage(), null, 0));
        }
        adapter.setRows(rows);
    }

    private void renderStrings() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (strings == null) return;
        for (ElfParser.ElfString s : strings) {
            String value = s.value == null ? "" : s.value.trim();
            if (value.isEmpty()) continue;
            rows.add(new NativeReRowAdapter.Row(value,
                    hex(s.vaddr, 8) + " · offset " + hex(s.fileOffset, 8) + " · " + s.length + " chars",
                    null, 0, true, null, value));
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        adapter.setRows(rows);
    }

    private void renderXrefs() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (!hasAnyData()) return;
        for (NativeAnalyzer.Xref x : result.xrefs) {
            String kind = x.kind == NativeAnalyzer.Xref.CALL ? "CALL"
                    : x.kind == NativeAnalyzer.Xref.BRANCH ? "BRANCH" : "DATA";
            NativeAnalyzer.Function target = result.byAddress.get(x.to);
            String label = target != null ? target.displayName : null;
            rows.add(new NativeReRowAdapter.Row(
                    hex(x.from, 8) + " → " + hex(x.to, 8),
                    (label != null ? label + " · " : "") + kind,
                    kind, x.kind == NativeAnalyzer.Xref.CALL ? 0xFF0284C7 : 0xFF6B7280, true,
                    null, hex(x.from, 8) + " " + kind + " " + hex(x.to, 8)));
            if (rows.size() >= MAX_SHOWN_ROWS) break;
        }
        adapter.setRows(rows);
    }

    private void renderReport() {
        List<NativeReRowAdapter.Row> rows = new ArrayList<>();
        if (reportText.isEmpty()) {
            rows.add(row("No analysis yet", "Open an ELF file to build a report.", null, 0));
        } else {
            for (String line : reportText.split("\n")) {
                rows.add(new NativeReRowAdapter.Row(line, null, null, 0, true, null, line));
            }
        }
        adapter.setRows(rows);
    }

    private String buildReport() {
        StringBuilder sb = new StringBuilder(1024);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        sb.append("Native Reverse Engineering report\n");
        sb.append("Generated: ").append(fmt.format(new Date())).append('\n');
        sb.append("File: ").append(path).append('\n');
        sb.append("Size: ").append(humanSize(workFile != null ? workFile.length() : 0)).append('\n');
        sb.append('\n');
        sb.append("Architecture: ").append(analysis.archName())
                .append(" (").append(analysis.abiName()).append(")\n");
        sb.append("Decoder: ").append(NativeDisassembler.engineName()).append('\n');
        sb.append("Format: ").append(elf.is64 ? "ELF64" : "ELF32").append(" little-endian\n");
        sb.append("Entry point: ").append(analysis.entryHex()).append('\n');
        sb.append("Build ID: ").append(safeBuildId()).append('\n');
        if (facts != null) {
            sb.append("SHA-256: ").append(facts.sha256).append('\n');
            sb.append("SHA-1: ").append(facts.sha1).append('\n');
            sb.append("MD5: ").append(facts.md5).append('\n');
            sb.append("Entropy: ").append(facts.entropyText()).append('\n');
        }
        sb.append('\n');
        sb.append("Sections: ").append(safeSectionCount()).append('\n');
        sb.append("Segments: ").append(safeSegmentCount()).append('\n');
        sb.append("Functions: ").append(result.functions.size()).append('\n');
        sb.append("Instructions: ").append(result.instructionCount).append('\n');
        sb.append("Cross references: ").append(result.xrefs.size()).append('\n');
        sb.append("Executable bytes analysed: ").append(result.executableBytes)
                .append(result.truncated ? " (capped)" : "").append('\n');
        sb.append("JNI entry points: ").append(safeJniCount()).append('\n');
        sb.append("Strings: ").append(strings == null ? 0 : strings.size()).append('\n');
        sb.append('\n');
        sb.append("Dependencies:\n");
        try {
            List<String> libs = analysis.neededLibraries();
            if (libs.isEmpty()) sb.append("  (none)\n");
            for (String lib : libs) sb.append("  ").append(lib).append('\n');
        } catch (Exception e) {
            sb.append("  (unavailable)\n");
        }
        sb.append('\n');
        sb.append("JNI symbols:\n");
        try {
            List<ElfAnalysis.JniSymbol> jni = analysis.jniSymbols();
            if (jni.isEmpty()) sb.append("  (none)\n");
            for (ElfAnalysis.JniSymbol s : jni) {
                sb.append("  ").append(hex(s.address, 8)).append("  ").append(s.readable).append('\n');
            }
        } catch (Exception e) {
            sb.append("  (unavailable)\n");
        }
        sb.append('\n');
        sb.append("Largest functions:\n");
        List<NativeAnalyzer.Function> ranked = new ArrayList<>(result.functions);
        ranked.sort((a, b) -> Long.compare(b.size, a.size));
        int shown = 0;
        for (NativeAnalyzer.Function f : ranked) {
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
            toast("Open an ELF file first");
            return;
        }
        NativeAnalyzer.Function found = result.byAddress.get(address);
        if (found == null) {
            for (NativeAnalyzer.Function candidate : result.functions) {
                long end = candidate.address + Math.max(candidate.size, 1);
                if (address >= candidate.address && address < end) {
                    found = candidate;
                    break;
                }
            }
        }
        if (found == null) {
            toast("Address 0x" + Long.toHexString(address) + " is not inside a known function");
            return;
        }
        final NativeAnalyzer.Function function = found;
        boolean armMachine = elf.machine == 0xB7 || elf.machine == 0x28;
        Runnable disassembler = armMachine ? () -> openFunction(function.address) : null;
        Runnable hex = () -> openHexAt(function.address);
        FunctionDetailDialog.show(this, function, result, disassembler, hex);
    }

    private void gotoAddressDialog() {
        if (!hasAnyData()) {
            toast("Open an ELF file first");
            return;
        }
        EditText input = new EditText(this);
        input.setHint(R.string.native_re_address_hint);
        input.setTextSize(14);
        input.setSingleLine(true);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.native_re_goto_address)
                .setView(input)
                .setPositiveButton("Go", (dialog, which) -> {
                    String text = input.getText().toString().trim();
                    if (text.startsWith("0x") || text.startsWith("0X")) text = text.substring(2);
                    if (text.isEmpty()) return;
                    try {
                        showFunctionDetail(Long.parseLong(text, 16));
                    } catch (NumberFormatException e) {
                        toast("Not a hexadecimal address");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openHexAt(long vaddr) {
        if (workFile == null) {
            toast("Open an ELF file first");
            return;
        }
        long offset = -1;
        try {
            for (ElfParser.Section s : elf.sections()) {
                if (vaddr >= s.addr && vaddr < s.addr + s.size && s.size > 0) {
                    offset = s.offset + (vaddr - s.addr);
                    break;
                }
            }
        } catch (Exception ignored) {
            // header-less section table: open at the start
        }
        Intent intent = new Intent(this, HexEditorActivity.class)
                .putExtra("path", workFile.getAbsolutePath())
                .putExtra("rootOriginalPath", workFile.getAbsolutePath())
                .putExtra("offset", offset);
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Hex editor unavailable: " + e.getMessage());
        }
    }

    private void openFunction(long address) {
        if (workFile == null) return;
        Intent intent = new Intent(this, Arm64DisassemblerActivity.class)
                .putExtra(Arm64DisassemblerActivity.EXTRA_SO_PATH, workFile.getAbsolutePath())
                .putExtra(Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH,
                        (originalFile != null ? originalFile : workFile).getAbsolutePath())
                .putExtra("re_function_address", address);
        startActivity(intent);
    }

    private void openInDisassembler() {
        if (workFile == null) {
            toast("Open an ELF file first");
            return;
        }
        openFunction(-1);
    }

    private void exportReport() {
        if (reportText.isEmpty()) {
            toast("Build the report first");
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
            toast("No document provider available");
        }
    }

    private void writeReport(Uri uri, String text) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) {
                toast("Could not open the destination");
                return;
            }
            os.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            toast("Report saved");
        } catch (Exception e) {
            toast("Could not save the report");
        }
    }

    private void copyText(String text) {
        if (TextUtils.isEmpty(text)) {
            toast("Nothing to copy yet");
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Native RE report", text));
            toast("Copied");
        }
    }

    // -------------------------------------------------------- menu building

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_native_re, menu);
        return true;
    }

    @Override
    protected void onDestroy() {
        if (cancelToken != null) cancelToken.cancel();
        if (analysis != null) {
            closeQuietly(analysis);
            analysis = null;
        }
        super.onDestroy();
    }

    // --------------------------------------------------------------- helpers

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
        try {
            String id = analysis.buildId();
            return id == null || id.isEmpty() ? "—" : id;
        } catch (Exception e) {
            return "—";
        }
    }

    private int safeJniCount() {
        try {
            return analysis.jniSymbols().size();
        } catch (Exception e) {
            return 0;
        }
    }

    private int safeSectionCount() {
        try {
            return elf.sections().length;
        } catch (Exception e) {
            return 0;
        }
    }

    private int safeSegmentCount() {
        try {
            return elf.segments().length;
        } catch (Exception e) {
            return 0;
        }
    }

    private static void closeQuietly(ElfAnalysis a) {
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

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
