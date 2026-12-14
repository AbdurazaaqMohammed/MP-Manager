package io.github.abdurazaaqmohammed.re.compare;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.serializableItems.ResEntry;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.diff.AxmlArchiveDiff;
import io.github.abdurazaaqmohammed.re.diff.AxmlDiffEngine;
import io.github.abdurazaaqmohammed.re.diff.AxmlTextSource;
import io.github.abdurazaaqmohammed.re.diff.AxmlTextSources;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * AXML comparator. For two APK/ZIP archives it mirrors MT's workflow: a fast
 * listing of added, removed and modified XML files under {@code res/} plus
 * {@code AndroidManifest.xml}, and a tap on a row opens that file in the
 * side-by-side text comparator.
 *
 * <p>The element-level manifest diff remains available from the overflow menu
 * and is also the default view when two standalone XML documents are opened.
 */
public class CompareAxmlActivity extends BaseActivity {

    private static final String EXTRA_FILE1 = "file1";
    private static final String EXTRA_FILE2 = "file2";
    private static final String EXTRA_IS_ZIP1 = "isZip1";
    private static final String EXTRA_IS_ZIP2 = "isZip2";
    private static final String EXTRA_ZIP1 = "zip1";
    private static final String EXTRA_ZIP2 = "zip2";
    private static final String KEY_SCROLL_POS = "axmlcmp_scroll_pos";
    private static final String KEY_SCROLL_OFFSET = "axmlcmp_scroll_offset";
    private static final String EXTRA_MODE = "mode";
    private static final String EXTRA_LABEL1 = "label1";
    private static final String EXTRA_LABEL2 = "label2";
    private static final String MODE_STRUCTURE = "structure";
    /** Upper bound for the plain-text XML fallback; larger inputs are not documents. */
    private static final int MAX_TEXT_DOCUMENT_BYTES = 32 * 1024 * 1024;

    private static final int FALLBACK_DIFF_ADDED = 0xFF2E7D32;
    private static final int FALLBACK_DIFF_REMOVED = 0xFFC62828;
    private static final int FALLBACK_DIFF_MODIFIED = 0xFFB26A00;
    private static final int FALLBACK_BADGE_REMOVED_TEXT = 0xFFFFFFFF;

    private int diffAddedColor;
    private int diffRemovedColor;
    private int diffModifiedColor;
    private int badgeRemovedTextColor;

    private static final int TYPE_SECTION = 0;
    private static final int TYPE_FILE = 1;

    private boolean fileMode;
    private String filePath1 = "";
    private String filePath2 = "";
    private String name1 = "";
    private String name2 = "";

    private int restoredScrollPosition = -1;
    private int restoredScrollOffset;

    private MaterialToolbar toolbar;
    private TextView summaryView;
    private TextView summaryDetailView;
    private TextView emptyView;
    private ProgressBar progressBar;
    private RecyclerView listView;

    // File-list mode
    private AxmlArchiveDiff.Result baseArchiveResult;
    private AxmlArchiveDiff.Result archiveResult;
    private final List<Row> rows = new ArrayList<>();
    private FileAdapter fileAdapter;
    private final Object sourceLock = new Object();
    private AxmlTextSource source1;
    private AxmlTextSource source2;
    private boolean sourcesOpening;
    private boolean sourcesReady;
    private final List<SourceWaiter> sourceWaiters = new ArrayList<>();
    /** IO actions currently using source1/source2; guarded by sourceLock. */
    private int sourceUses;
    private volatile boolean destroyed;
    private boolean decoding;
    private boolean verifying;
    private final java.util.Set<String> textIdentical = new java.util.LinkedHashSet<>();

    // Structure mode
    private final List<AxmlDiffEngine.Change> changes = new ArrayList<>();
    private ChangeAdapter changeAdapter;
    private String decoded1 = "";
    private String decoded2 = "";
    private AxmlDiffEngine.Result result;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        diffAddedColor = MaterialColors.getColor(this, R.attr.diffAdded, FALLBACK_DIFF_ADDED);
        diffRemovedColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorError, FALLBACK_DIFF_REMOVED);
        diffModifiedColor = MaterialColors.getColor(this, R.attr.diffModified,
                FALLBACK_DIFF_MODIFIED);
        badgeRemovedTextColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnError, FALLBACK_BADGE_REMOVED_TEXT);
        if (savedInstanceState != null) {
            restoredScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
            restoredScrollOffset = savedInstanceState.getInt(KEY_SCROLL_OFFSET, 0);
        }
        Intent intent = getIntent();
        filePath1 = intent.getStringExtra(EXTRA_FILE1);
        filePath2 = intent.getStringExtra(EXTRA_FILE2);
        // Staged nested archives arrive under cache temp names; the caller
        // passes the original entry names so subtitles stay meaningful.
        name1 = labelOr(intent.getStringExtra(EXTRA_LABEL1), filePath1);
        name2 = labelOr(intent.getStringExtra(EXTRA_LABEL2), filePath2);
        fileMode = shouldUseFileList(intent);

        if (fileMode) {
            setContentView(R.layout.activity_compare_axml_files);
            setupCommonToolbar();
            summaryView = findViewById(R.id.axml_summary);
            summaryDetailView = findViewById(R.id.axml_summary_detail);
            emptyView = findViewById(R.id.axml_empty);
            progressBar = findViewById(R.id.axml_progress);
            listView = findViewById(R.id.axml_file_list);
            fileAdapter = new FileAdapter();
            listView.setLayoutManager(new LinearLayoutManager(this));
            listView.setAdapter(fileAdapter);
            loadArchive(intent);
        } else {
            setContentView(R.layout.activity_compare_axml);
            setupCommonToolbar();
            summaryView = findViewById(R.id.axml_summary);
            emptyView = findViewById(R.id.axml_empty);
            progressBar = findViewById(R.id.axml_progress);
            listView = findViewById(R.id.axml_change_list);
            changeAdapter = new ChangeAdapter();
            listView.setLayoutManager(new LinearLayoutManager(this));
            listView.setAdapter(changeAdapter);
            loadDocuments(intent);
        }
    }

    private static String labelOr(String label, String path) {
        return label != null && !label.isEmpty() ? label : displayName(path);
    }

    private void setupCommonToolbar() {
        toolbar = findViewById(R.id.compare_axml_toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setSubtitle(name1 + "  /  " + name2);
    }

    private static boolean shouldUseFileList(Intent intent) {
        if (MODE_STRUCTURE.equals(intent.getStringExtra(EXTRA_MODE))) return false;
        if (intent.getBooleanExtra(EXTRA_IS_ZIP1, false)
                || intent.getBooleanExtra(EXTRA_IS_ZIP2, false)) return false;
        return isArchive(intent.getStringExtra(EXTRA_FILE1))
                && isArchive(intent.getStringExtra(EXTRA_FILE2));
    }

    private static boolean isArchive(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar");
    }

    // ---------------------------------------------------------------- archives

    private void loadArchive(Intent intent) {
        progressBar.setVisibility(View.VISIBLE);
        summaryView.setText("");
        summaryDetailView.setText("");
        emptyView.setVisibility(View.GONE);
        final String path1 = intent.getStringExtra(EXTRA_FILE1);
        final String path2 = intent.getStringExtra(EXTRA_FILE2);
        AppExecutors.io().execute(() -> {
            try (ZipFile left = new ZipFile(path1); ZipFile right = new ZipFile(path2)) {
                AxmlArchiveDiff.Result compared = AxmlArchiveDiff.compare(left, right);
                AppExecutors.runOnUiIfAlive(this, () -> showArchiveResult(compared));
            } catch (Exception error) {
                AppExecutors.runOnUiIfAlive(this, () -> showArchiveError(error));
            }
        });
    }

    private void showArchiveResult(AxmlArchiveDiff.Result compared) {
        if (isFinishing() || isDestroyed()) return;
        baseArchiveResult = compared;
        applyResult(compared);
        if (compared.modified > 0) startVerification(compared);
    }

    private void applyResult(AxmlArchiveDiff.Result compared) {
        archiveResult = compared;
        progressBar.setVisibility(View.GONE);
        int changed = compared.files.size();
        summaryView.setText(changed == 1
                ? getString(R.string.axml_file_summary_one)
                : getString(R.string.axml_file_summary, changed));
        summaryDetailView.setText(getString(R.string.axml_file_summary_detail,
                compared.added, compared.removed, compared.modified, compared.unchanged));
        buildRows(compared);
        emptyView.setText(R.string.axml_no_xml_changes);
        emptyView.setVisibility(compared.hasChanges() ? View.GONE : View.VISIBLE);
        if (compared.hasChanges()) {
            summaryDetailView.append("\n" + getString(R.string.axml_file_hint));
        }
        int identical = textIdentical.size();
        if (verifying) {
            summaryDetailView.append("\n" + getString(R.string.axml_verifying));
        } else if (identical > 0) {
            summaryDetailView.append("\n" + getString(R.string.axml_verified, identical));
        }
        invalidateOptionsMenu();
        applyRestoredScroll();
    }

    // Consumed-once: the adapter is installed asynchronously (archive/file
    // diff recomputes off the UI thread), so hierarchy restore sees an empty
    // list; apply the saved scroll only after the result is installed. Later
    // re-applies of applyResult (e.g. verification) are then no-ops.
    private void applyRestoredScroll() {
        if (restoredScrollPosition < 0 || listView == null || listView.getAdapter() == null) return;
        int count = listView.getAdapter().getItemCount();
        if (count > 0 && listView.getLayoutManager() instanceof LinearLayoutManager lm) {
            lm.scrollToPositionWithOffset(Math.min(restoredScrollPosition, count - 1), restoredScrollOffset);
        }
        restoredScrollPosition = -1;
    }

    private void showArchiveError(Exception error) {
        progressBar.setVisibility(View.GONE);
        rows.clear();
        fileAdapter.notifyDataSetChanged();
        summaryView.setText("");
        summaryDetailView.setText("");
        emptyView.setVisibility(View.VISIBLE);
        emptyView.setText(getString(R.string.axml_open_failed, String.valueOf(error.getMessage())));
    }

    private void buildRows(AxmlArchiveDiff.Result compared) {
        rows.clear();
        addSection(compared, AxmlArchiveDiff.Kind.MODIFIED, R.string.axml_section_modified);
        addSection(compared, AxmlArchiveDiff.Kind.ADDED, R.string.axml_section_added);
        addSection(compared, AxmlArchiveDiff.Kind.REMOVED, R.string.axml_section_removed);
        fileAdapter.notifyDataSetChanged();
    }

    private void addSection(AxmlArchiveDiff.Result compared, AxmlArchiveDiff.Kind kind,
                            int titleRes) {
        int count = kind == AxmlArchiveDiff.Kind.MODIFIED ? compared.modified
                : kind == AxmlArchiveDiff.Kind.ADDED ? compared.added : compared.removed;
        if (count == 0) return;
        rows.add(Row.section(getString(titleRes, count)));
        for (AxmlArchiveDiff.FileChange change : compared.files) {
            if (change.kind == kind) rows.add(Row.file(change));
        }
    }

    /**
     * Decodes every CRC-modified document in the background and hides the ones
     * whose XML text is identical on both sides. That is what MT's comparator
     * shows: files that only differ in compiled bytes do not count as changes.
     */
    private void startVerification(AxmlArchiveDiff.Result compared) {
        if (verifying) return;
        final List<AxmlArchiveDiff.FileChange> targets = new ArrayList<>();
        for (AxmlArchiveDiff.FileChange change : compared.files) {
            if (change.kind == AxmlArchiveDiff.Kind.MODIFIED) targets.add(change);
        }
        if (targets.isEmpty()) return;
        verifying = true;
        applyResult(compared);
        runWithSources(() -> verify(targets), error -> {
            verifying = false;
            android.util.Log.d("AxmlDiffPerf", "verification unavailable: " + error);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (!isFinishing() && !isDestroyed() && archiveResult != null) applyResult(archiveResult);
            });
        });
    }

    private void verify(List<AxmlArchiveDiff.FileChange> targets) {
        long started = android.os.SystemClock.elapsedRealtime();
        java.util.Set<String> equal = new java.util.LinkedHashSet<>();
        int processed = 0;
        for (AxmlArchiveDiff.FileChange change : targets) {
            if (destroyed) return;
            try {
                String left = source1.read(change.path);
                String right = source2.read(change.path);
                if (left.equals(right)) equal.add(change.path);
            } catch (Throwable ignored) {
                // Decode failure keeps the file listed; it can still be opened.
            }
            processed++;
        }
        android.util.Log.d("AxmlDiffPerf", "verified " + processed + " files in "
                + (android.os.SystemClock.elapsedRealtime() - started) + "ms text-identical="
                + equal.size() + " source=" + (source1.isArscLib() ? "ARSCLib" : "legacy"));
        // One update at the end: rebuilding the list every 50 files made rows
        // jump under the user's finger while they were reading or scrolling.
        publish(equal);
    }

    private void publish(java.util.Set<String> equal) {
        final java.util.Set<String> snapshot = new java.util.LinkedHashSet<>(equal);
        AppExecutors.runOnUiIfAlive(this, () -> {
            if (isFinishing() || isDestroyed()) return;
            synchronized (textIdentical) {
                textIdentical.clear();
                textIdentical.addAll(snapshot);
            }
            verifying = false;
            if (baseArchiveResult != null) {
                applyResult(AxmlArchiveDiff.refine(baseArchiveResult, snapshot));
            }
        });
    }

    private void requestOpenFile(AxmlArchiveDiff.FileChange change) {
        if (change == null || decoding) return;
        decoding = true;
        setDecodeBusy(true);
        runWithSources(() -> decodeAndOpen(change), this::showDecodeFailure);
    }

    private void decodeAndOpen(AxmlArchiveDiff.FileChange change) {
        long started = android.os.SystemClock.elapsedRealtime();
        try {
            String left = change.kind == AxmlArchiveDiff.Kind.ADDED
                    ? "" : source1.read(change.path);
            String right = change.kind == AxmlArchiveDiff.Kind.REMOVED
                    ? "" : source2.read(change.path);
            android.util.Log.d("AxmlDiffPerf", "decoded " + change.path + " in "
                    + (android.os.SystemClock.elapsedRealtime() - started) + "ms");
            if (destroyed) return;
            String flat = flatten(change.path);
            // Prefix with the archive name: CompareTextActivity titles the
            // panes after the file names, and "left_AndroidManifest.xml"
            // does not tell the user which APK each side came from.
            File[] pair = writeTempPair(flat, left, right);
            File leftFile = pair[0];
            File rightFile = pair[1];
            AppExecutors.runOnUiIfAlive(this, () -> {
                decoding = false;
                setDecodeBusy(false);
                startActivity(new Intent(this, CompareTextActivity.class)
                        .putExtra("file1", leftFile.getAbsolutePath())
                        .putExtra("file2", rightFile.getAbsolutePath())
                        // Short labels keep both sides visible in the
                        // comparator's toolbar subtitle.
                        .putExtra("label1", name1)
                        .putExtra("label2", name2));
            });
        } catch (Throwable error) {
            showDecodeFailure(error);
        }
    }

    private void showDecodeFailure(Throwable error) {
        AppExecutors.runOnUiIfAlive(this, () -> {
            decoding = false;
            setDecodeBusy(false);
            if (isFinishing() || isDestroyed()) return;
            new ErrorUtil(this).showError(error instanceof Exception
                    ? (Exception) error : new Exception(error));
        });
    }

    /**
     * Runs {@code action} on the IO pool once both decoders are open. Concurrent
     * callers (verification and a row tap) share a single open pass.
     */
    private void runWithSources(Runnable action,
                                java.util.function.Consumer<Throwable> onError) {
        synchronized (sourceLock) {
            if (destroyed) return;
            if (sourcesReady) {
                // Reserve the sources while holding the lock so onDestroy
                // cannot close them between the readiness check and the
                // worker starting to use them.
                sourceUses++;
                AppExecutors.io().execute(() -> runSourceAction(action));
                return;
            }
            sourceWaiters.add(new SourceWaiter(action, onError));
            if (sourcesOpening) return;
            sourcesOpening = true;
        }
        final String path1 = filePath1;
        final String path2 = filePath2;
        AppExecutors.io().execute(() -> {
            AxmlTextSource first = null;
            AxmlTextSource second = null;
            Throwable failure = null;
            try {
                AxmlTextSources.warmUp();
                first = AxmlTextSources.open(new File(path1));
                second = AxmlTextSources.open(new File(path2));
            } catch (Throwable error) {
                failure = error;
                closeQuietly(first);
                closeQuietly(second);
                first = null;
                second = null;
            }
            final List<SourceWaiter> ready = new ArrayList<>();
            boolean installed = false;
            synchronized (sourceLock) {
                sourcesOpening = false;
                ready.addAll(sourceWaiters);
                sourceWaiters.clear();
                if (failure == null && !destroyed) {
                    source1 = first;
                    source2 = second;
                    sourcesReady = true;
                    installed = true;
                    // Reserve every waiter before releasing the lock, so a
                    // destruction racing the dispatch below defers the close
                    // until the last dispatched action has finished.
                    sourceUses += ready.size();
                }
            }
            if (failure != null) {
                final Throwable cause = failure;
                for (SourceWaiter waiter : ready) {
                    if (waiter.error != null) waiter.error.accept(cause);
                }
                return;
            }
            if (!installed) {
                // Destroyed while opening: release the modules. Waiters were
                // already dropped by onDestroy, so nobody can use them.
                closeQuietly(first);
                closeQuietly(second);
                return;
            }
            for (SourceWaiter waiter : ready) {
                AppExecutors.io().execute(() -> runSourceAction(waiter.action));
            }
        });
    }

    /** Runs an action that was already counted in {@link #sourceUses}. */
    private void runSourceAction(Runnable action) {
        try {
            action.run();
        } finally {
            releaseSources();
        }
    }

    private void releaseSources() {
        synchronized (sourceLock) {
            if (sourceUses > 0) sourceUses--;
            if (!destroyed || sourceUses > 0) return;
            closeSourcesLocked();
        }
    }

    private void closeSourcesLocked() {
        closeQuietly(source1);
        closeQuietly(source2);
        source1 = null;
        source2 = null;
        sourcesReady = false;
    }

    private static final class SourceWaiter {
        final Runnable action;
        final java.util.function.Consumer<Throwable> error;

        SourceWaiter(Runnable action, java.util.function.Consumer<Throwable> error) {
            this.action = action;
            this.error = error;
        }
    }

    private void setDecodeBusy(boolean busy) {
        if (progressBar == null) return;
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (listView != null) listView.setEnabled(!busy);
    }

    private static String flatten(String path) {
        return path.replace('/', '_').replace('\\', '_');
    }

    /** File-name-safe label for an archive, without its extension. */
    private static String safePrefix(String name) {
        String base = displayName(name);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        StringBuilder out = new StringBuilder(base.length());
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            out.append(Character.isLetterOrDigit(c) || c == '-' || c == '_' ? c : '_');
        }
        return out.length() == 0 ? "xml" : out.toString();
    }

    /**
     * Writes both decoded sides to the cache with archive names in the file
     * names, so the text comparator's title says which APK each pane is from.
     */
    private File[] writeTempPair(String suffix, String left, String right) throws Exception {
        String leftPrefix = safePrefix(name1);
        String rightPrefix = safePrefix(name2);
        if (leftPrefix.equals(rightPrefix)) {
            // Two files with the same name in different directories would
            // otherwise overwrite each other's cache file.
            leftPrefix = "1_" + leftPrefix;
            rightPrefix = "2_" + rightPrefix;
        }
        return new File[]{
                writeTempDocument(leftPrefix + suffix, left),
                writeTempDocument(rightPrefix + suffix, right)
        };
    }

    private static void closeQuietly(AxmlTextSource source) {
        if (source == null) return;
        try {
            source.close();
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- documents

    private void loadDocuments(Intent intent) {
        progressBar.setVisibility(View.VISIBLE);
        summaryView.setText("");
        emptyView.setVisibility(View.GONE);
        final String file1 = intent.getStringExtra(EXTRA_FILE1);
        final String file2 = intent.getStringExtra(EXTRA_FILE2);
        final boolean isZip1 = intent.getBooleanExtra(EXTRA_IS_ZIP1, false);
        final boolean isZip2 = intent.getBooleanExtra(EXTRA_IS_ZIP2, false);
        final String zip1 = intent.getStringExtra(EXTRA_ZIP1);
        final String zip2 = intent.getStringExtra(EXTRA_ZIP2);
        AppExecutors.io().execute(() -> {
            try {
                // The two documents are independent and dominated by ARSC
                // parsing, so read them on separate pool threads.
                java.util.concurrent.Future<String> first =
                        AppExecutors.io().submit(() -> loadDocument(file1, isZip1, zip1));
                java.util.concurrent.Future<String> second =
                        AppExecutors.io().submit(() -> loadDocument(file2, isZip2, zip2));
                String xml1;
                String xml2;
                try {
                    xml1 = first.get();
                    xml2 = second.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause();
                    throw cause instanceof Exception ? (Exception) cause : e;
                }
                AxmlDiffEngine.Result diff = AxmlDiffEngine.diff(xml1, xml2);
                AppExecutors.runOnUiIfAlive(this, () -> showDocumentResult(xml1, xml2, diff));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progressBar.setVisibility(View.GONE);
                    emptyView.setVisibility(View.VISIBLE);
                    emptyView.setText(getString(R.string.axml_load_failed, String.valueOf(e.getMessage())));
                });
            }
        });
    }

    private void showDocumentResult(String xml1, String xml2, AxmlDiffEngine.Result diff) {
        if (isFinishing() || isDestroyed()) return;
        decoded1 = xml1;
        decoded2 = xml2;
        result = diff;
        progressBar.setVisibility(View.GONE);
        changes.clear();
        changes.addAll(diff.changes);
        changeAdapter.notifyDataSetChanged();
        summaryView.setText(getString(R.string.axml_summary, diff.added, diff.removed, diff.modified));
        emptyView.setVisibility(diff.hasChanges() ? View.GONE : View.VISIBLE);
        emptyView.setText(R.string.axml_no_differences);
        invalidateOptionsMenu();
        applyRestoredScroll();
    }

    private String loadDocument(String path, boolean isZipEntry, String zipPath) throws Exception {
        if (path == null) throw new IllegalArgumentException("Missing document path");
        if (isZipEntry) {
            // A nested archive staged through the document pipeline would be
            // read into memory as if it were one XML document. The file menu
            // stages such entries to real files instead; refuse them here so
            // a direct intent cannot bypass that.
            if (isArchive(path)) {
                throw new java.io.IOException("Nested archive cannot be compared as an XML document: " + path);
            }
            return readFromZip(new File(zipPath), path);
        }
        File file = new File(path);
        String lower = file.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar")) {
            return readFromZip(file, "AndroidManifest.xml");
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            return decodeStream(in, null, file.getName());
        }
    }

    private String readFromZip(File zipFile, String entryName) throws Exception {
        try (ZipFile zf = new ZipFile(zipFile)) {
            ZipEntry entry = zf.getEntry(entryName);
            if (entry == null && "AndroidManifest.xml".equals(entryName)) {
                entry = findManifestEntry(zf);
            }
            if (entry == null) throw new java.io.IOException("AndroidManifest.xml not found in " + zipFile.getName());
            List<ResEntry> resources = emptyResources();
            ZipEntry table = zf.getEntry("resources.arsc");
            if (table != null) {
                try (InputStream ris = zf.getInputStream(table)) {
                    long r0 = android.os.SystemClock.elapsedRealtime();
                    // Lazy mode: only the @type/name spelling of referenced
                    // entries is needed, so value strings stay undecoded.
                    resources = new ResourceTableParser(ris, true).parse();
                    android.util.Log.d("AxmlDiffPerf", "arsc " + table.getSize() + "B in "
                            + (android.os.SystemClock.elapsedRealtime() - r0) + "ms entries="
                            + resources.size());
                } catch (Exception ignored) {
                    resources = emptyResources();
                }
            }
            try (InputStream is = zf.getInputStream(entry)) {
                return decodeStream(is, resources, entry.getName());
            }
        }
    }

    private static ZipEntry findManifestEntry(ZipFile zf) {
        java.util.Enumeration<? extends ZipEntry> entries = zf.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if ("AndroidManifest.xml".equals(name) || name.endsWith("/AndroidManifest.xml")) {
                return entry;
            }
        }
        return null;
    }

    private static List<ResEntry> emptyResources() {
        return new ArrayList<>();
    }

    private static String decodeStream(InputStream in, List<ResEntry> resources, String label)
            throws Exception {
        BufferedInputStream buffered = in instanceof BufferedInputStream
                ? (BufferedInputStream) in : new BufferedInputStream(in);
        buffered.mark(8);
        byte[] header = new byte[4];
        int read = buffered.read(header);
        buffered.reset();
        if (read >= 4 && isBinaryXml(header)) {
            aXMLDecoder decoder = resources == null
                    ? new aXMLDecoder(buffered)
                    : new aXMLDecoder(buffered, resources);
            return decoder.decodeAsString();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = buffered.read(buffer)) != -1) {
            if (out.size() + count > MAX_TEXT_DOCUMENT_BYTES) {
                throw new java.io.IOException(label + " exceeds the maximum comparable document size");
            }
            out.write(buffer, 0, count);
        }
        String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        String trimmed = text.trim();
        if (!trimmed.startsWith("<")) {
            throw new java.io.IOException(label + " is not binary XML and does not contain XML text");
        }
        return text;
    }

    private static boolean isBinaryXml(byte[] header) {
        return header.length >= 4
                && (header[0] & 0xFF) == 0x03
                && (header[1] & 0xFF) == 0x00
                && (header[2] & 0xFF) == 0x08
                && (header[3] & 0xFF) == 0x00;
    }

    // ------------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_compare_axml, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);
        MenuItem structureItem = menu.findItem(R.id.action_axml_structure);
        MenuItem textItem = menu.findItem(R.id.action_axml_text);
        MenuItem copyItem = menu.findItem(R.id.action_axml_copy);
        if (structureItem != null) {
            structureItem.setVisible(fileMode);
            structureItem.setEnabled(archiveResult != null);
        }
        if (textItem != null) {
            textItem.setVisible(!fileMode);
            textItem.setEnabled(result != null);
        }
        if (copyItem != null) {
            boolean enabled = fileMode
                    ? archiveResult != null && archiveResult.hasChanges()
                    : result != null && result.hasChanges();
            copyItem.setEnabled(enabled);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_axml_text) {
            openTextDiff();
            return true;
        }
        if (id == R.id.action_axml_copy) {
            copyReport();
            return true;
        }
        if (id == R.id.action_axml_structure) {
            startActivity(new Intent(this, CompareAxmlActivity.class)
                    .putExtra(EXTRA_FILE1, filePath1)
                    .putExtra(EXTRA_FILE2, filePath2)
                    .putExtra(EXTRA_LABEL1, name1)
                    .putExtra(EXTRA_LABEL2, name2)
                    .putExtra(EXTRA_IS_ZIP1, getIntent().getBooleanExtra(EXTRA_IS_ZIP1, false))
                    .putExtra(EXTRA_IS_ZIP2, getIntent().getBooleanExtra(EXTRA_IS_ZIP2, false))
                    .putExtra(EXTRA_ZIP1, getIntent().getStringExtra(EXTRA_ZIP1))
                    .putExtra(EXTRA_ZIP2, getIntent().getStringExtra(EXTRA_ZIP2))
                    .putExtra(EXTRA_MODE, MODE_STRUCTURE));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void openTextDiff() {
        if (result == null) return;
        try {
            File[] pair = writeTempPair(".xml", decoded1, decoded2);
            startActivity(new Intent(this, CompareTextActivity.class)
                    .putExtra("file1", pair[0].getAbsolutePath())
                    .putExtra("file2", pair[1].getAbsolutePath()));
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
    }

    // These layouts have no bottom bar, so feedback is unanchored.
    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private void feedback(@androidx.annotation.StringRes int messageRes) {
        feedback(getString(messageRes));
    }

    private void copyReport() {
        String report;
        if (fileMode) {
            if (archiveResult == null) return;
            report = AxmlArchiveDiff.report(archiveResult, name1, name2);
        } else {
            if (result == null) return;
            report = AxmlDiffEngine.report(result, name1, name2);
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.axml_copy_report), report));
            feedback(R.string.axml_report_copied);
        }
    }

    private File writeTempDocument(String name, String xml) throws Exception {
        File dir = new File(getCacheDir(), "axml_diff");
        if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("Cannot create cache directory");
        File out = new File(dir, name);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(xml.getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static String displayName(String path) {
        if (TextUtils.isEmpty(path)) return "";
        int slash = path.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < path.length()) return path.substring(slash + 1);
        return path;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Explicit keys because install is async (adapter empty at
        // hierarchy-restore time), so RecyclerView's own saved state cannot
        // restore this scroll position on recreation.
        if (listView != null
                && listView.getLayoutManager() instanceof LinearLayoutManager lm) {
            int pos = lm.findFirstVisibleItemPosition();
            int offset = (pos >= 0 && lm.getChildAt(0) != null)
                    ? lm.getChildAt(0).getTop() - listView.getPaddingTop()
                    : 0;
            outState.putInt(KEY_SCROLL_POS, pos);
            outState.putInt(KEY_SCROLL_OFFSET, offset);
        }
    }

    @Override
    protected void onDestroy() {
        synchronized (sourceLock) {
            destroyed = true;
            sourceWaiters.clear();
            // Sources still in use by a dispatched worker are closed by
            // releaseSources() when that worker finishes; closing them here
            // would race the worker's reads.
            if (sourceUses == 0) closeSourcesLocked();
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------ rows

    private static final class Row {
        final int type;
        final String title;
        final AxmlArchiveDiff.FileChange change;

        private Row(int type, String title, AxmlArchiveDiff.FileChange change) {
            this.type = type;
            this.title = title;
            this.change = change;
        }

        static Row section(String title) {
            return new Row(TYPE_SECTION, title, null);
        }

        static Row file(AxmlArchiveDiff.FileChange change) {
            return new Row(TYPE_FILE, null, change);
        }
    }

    private final class FileAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == TYPE_SECTION) {
                return new SectionHolder(inflater.inflate(R.layout.item_axml_section, parent, false));
            }
            return new FileHolder(inflater.inflate(R.layout.item_axml_file, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            if (holder instanceof SectionHolder) {
                ((SectionHolder) holder).title.setText(row.title);
                return;
            }
            FileHolder fileHolder = (FileHolder) holder;
            AxmlArchiveDiff.FileChange change = row.change;
            int color = change.kind == AxmlArchiveDiff.Kind.ADDED ? diffAddedColor
                    : change.kind == AxmlArchiveDiff.Kind.REMOVED ? diffRemovedColor
                    : diffModifiedColor;
            fileHolder.badge.setText(change.kind == AxmlArchiveDiff.Kind.ADDED ? "+"
                    : change.kind == AxmlArchiveDiff.Kind.REMOVED ? "−" : "~");
            fileHolder.badge.setTextColor(change.kind == AxmlArchiveDiff.Kind.REMOVED
                    ? badgeRemovedTextColor : 0xFFFFFFFF);
            GradientDrawable background = new GradientDrawable();
            background.setColor(color);
            background.setCornerRadius(6f * holder.itemView.getResources().getDisplayMetrics().density);
            fileHolder.badge.setBackground(background);
            fileHolder.path.setText(change.path);
            if (change.kind == AxmlArchiveDiff.Kind.MODIFIED) {
                fileHolder.detail.setText(getString(R.string.axml_file_modified_detail,
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.oldSize),
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.newSize)));
            } else if (change.kind == AxmlArchiveDiff.Kind.ADDED) {
                fileHolder.detail.setText(getString(R.string.axml_file_added_detail,
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.newSize)));
            } else {
                fileHolder.detail.setText(getString(R.string.axml_file_removed_detail,
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.oldSize)));
            }
            fileHolder.itemView.setOnClickListener(v -> requestOpenFile(change));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }

    private static final class SectionHolder extends RecyclerView.ViewHolder {
        final TextView title;

        SectionHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.axml_section_title);
        }
    }

    private static final class FileHolder extends RecyclerView.ViewHolder {
        final TextView badge;
        final TextView path;
        final TextView detail;

        FileHolder(@NonNull View itemView) {
            super(itemView);
            badge = itemView.findViewById(R.id.axml_file_badge);
            path = itemView.findViewById(R.id.axml_file_path);
            detail = itemView.findViewById(R.id.axml_file_detail);
            path.setTypeface(Typeface.MONOSPACE);
        }
    }

    // -------------------------------------------------------------- structure

    private final class ChangeAdapter extends RecyclerView.Adapter<ChangeAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_axml_change, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            AxmlDiffEngine.Change change = changes.get(position);
            int color = change.kind == AxmlDiffEngine.Kind.ADDED ? diffAddedColor
                    : change.kind == AxmlDiffEngine.Kind.REMOVED ? diffRemovedColor
                    : diffModifiedColor;
            holder.badge.setText(change.kind == AxmlDiffEngine.Kind.ADDED ? "+"
                    : change.kind == AxmlDiffEngine.Kind.REMOVED ? "−" : "~");
            holder.badge.setTextColor(change.kind == AxmlDiffEngine.Kind.REMOVED
                    ? badgeRemovedTextColor : 0xFFFFFFFF);
            GradientDrawable background = new GradientDrawable();
            background.setColor(color);
            background.setCornerRadius(6f * holder.itemView.getResources().getDisplayMetrics().density);
            holder.badge.setBackground(background);
            holder.path.setText(change.path);
            holder.detail.setText(change.detail);
            holder.detail.setVisibility(change.detail.isEmpty() ? View.GONE : View.VISIBLE);
        }

        @Override
        public int getItemCount() {
            return changes.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView badge;
            final TextView path;
            final TextView detail;

            Holder(@NonNull View itemView) {
                super(itemView);
                badge = itemView.findViewById(R.id.axml_change_badge);
                path = itemView.findViewById(R.id.axml_change_path);
                detail = itemView.findViewById(R.id.axml_change_detail);
                path.setTypeface(Typeface.MONOSPACE);
            }
        }
    }
}
