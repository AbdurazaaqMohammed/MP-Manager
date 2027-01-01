package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsCompare;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlArchiveResult;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlDiffResult;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlElementChange;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlFileChange;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlSourceSession;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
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

    private TextView summaryView;
    private TextView summaryDetailView;
    private TextView emptyView;
    private ProgressBar progressBar;
    private RecyclerView listView;

    private final AxmlComparePort axmlCompare = UiPortsCompare.compareAxmlDiff();

    // File-list mode
    private AxmlArchiveResult baseArchiveResult;
    private AxmlArchiveResult archiveResult;
    private final List<Row> rows = new ArrayList<>();
    private FileAdapter fileAdapter;
    private final Object sourceLock = new Object();
    private AxmlSourceSession source1;
    private AxmlSourceSession source2;
    private boolean sourcesOpening;
    private boolean sourcesReady;
    private final List<SourceWaiter> sourceWaiters = new ArrayList<>();
    /** IO actions currently using source1/source2; guarded by sourceLock. */
    private int sourceUses;
    private volatile boolean destroyed;
    private volatile boolean verifyAborted;
    private boolean decoding;
    private volatile boolean verifying;
    private final Set<String> textIdentical = new LinkedHashSet<>();

    // Structure mode
    private final List<AxmlElementChange> changes = new ArrayList<>();
    private ChangeAdapter changeAdapter;
    private String decoded1 = "";
    private String decoded2 = "";
    private AxmlDiffResult result;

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

        ListPageScaffold scaffold = ListPageScaffold.bind(this, getString(R.string.compare_axml));
        setSupportActionBar(scaffold.toolbar());
        scaffold.toolbar().setSubtitle(name1 + "  /  " + name2);
        emptyView = scaffold.emptyView();
        emptyView.setId(R.id.axml_empty);
        listView = scaffold.list();
        // bind() hides the list for a fresh zero-item scaffold; pin it visible.
        listView.setVisibility(View.VISIBLE);
        LinearLayout header = scaffold.header();
        header.setVisibility(View.VISIBLE);
        summaryView = buildSummary(header, fileMode ? 14f : 12f, fileMode,
                scaffold.onSurfaceColor());
        summaryView.setId(R.id.axml_summary);
        if (fileMode) {
            summaryDetailView = buildSummary(header, 12f, false, scaffold.onSurfaceColor());
            fileAdapter = new FileAdapter();
            listView.setAdapter(fileAdapter);
            loadArchive(intent);
        } else {
            changeAdapter = new ChangeAdapter();
            listView.setAdapter(changeAdapter);
            loadDocuments(intent);
        }
        progressBar = new ProgressBar(this);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(progressBar, progressParams);
    }

    private static String labelOr(String label, String path) {
        return label != null && !label.isEmpty() ? label : displayName(path);
    }

    /** Builds a summary TextView in the legacy page style; anchors it in the page header. */
    private TextView buildSummary(LinearLayout header, float sizeSp, boolean bold, int fallback) {
        TextView view = new TextView(this);
        view.setTextColor(MaterialColors.getColor(this, bold
                ? com.google.android.material.R.attr.colorOnSurface
                : com.google.android.material.R.attr.colorOnSurfaceVariant, fallback));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        if (bold) AppFont.bold(view);
        header.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private boolean shouldUseFileList(Intent intent) {
        return axmlCompare.shouldUseFileList(
                intent.getStringExtra(EXTRA_MODE),
                intent.getBooleanExtra(EXTRA_IS_ZIP1, false),
                intent.getBooleanExtra(EXTRA_IS_ZIP2, false),
                intent.getStringExtra(EXTRA_FILE1),
                intent.getStringExtra(EXTRA_FILE2));
    }

    private void loadArchive(Intent intent) {
        progressBar.setVisibility(View.VISIBLE);
        summaryView.setText("");
        summaryDetailView.setText("");
        emptyView.setVisibility(View.GONE);
        final String path1 = intent.getStringExtra(EXTRA_FILE1);
        final String path2 = intent.getStringExtra(EXTRA_FILE2);
        AppExecutors.io().execute(() -> {
            try {
                AxmlArchiveResult compared = axmlCompare.compareArchives(new File(path1), new File(path2));
                AppExecutors.runOnUiIfAlive(this, () -> showArchiveResult(compared));
            } catch (Exception error) {
                AppExecutors.runOnUiIfAlive(this, () -> showArchiveError(error));
            }
        });
    }

    private void showArchiveResult(AxmlArchiveResult compared) {
        if (isFinishing() || isDestroyed()) return;
        baseArchiveResult = compared;
        applyResult(compared);
        if (compared.modified > 0) startVerification(compared);
    }

    private void applyResult(AxmlArchiveResult compared) {
        archiveResult = compared;
        if (!decoding) progressBar.setVisibility(View.GONE);
        int changed = compared.files.size();
        summaryView.setText(changed == 1
                ? getString(R.string.axml_file_summary_one)
                : getString(R.string.axml_file_summary, changed));
        buildRows(compared);
        emptyView.setText(R.string.axml_no_xml_changes);
        emptyView.setVisibility(compared.hasChanges() ? View.GONE : View.VISIBLE);
        updateSummaryDetail(compared);
        invalidateOptionsMenu();
        applyRestoredScroll();
    }

    private void updateSummaryDetail(AxmlArchiveResult compared) {
        updateSummaryDetail(
                this, summaryDetailView, compared, verifying, textIdentical.size());
    }

    /**
     * Helper for background AXML verification, decoding, and summary updates.
     */
    private static void updateSummaryDetail(Context context, TextView summaryDetailView,
                                            AxmlArchiveResult compared, boolean verifying,
                                            int identicalCount) {
        if (compared == null || summaryDetailView == null) return;
        summaryDetailView.setText(context.getString(R.string.axml_file_summary_detail,
                compared.added, compared.removed, compared.modified, compared.unchanged));
        if (compared.hasChanges()) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_file_hint));
        }
        if (verifying) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_verifying));
        } else if (identicalCount > 0) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_verified, identicalCount));
        }
    }

    private static void verify(AxmlComparePort axmlCompare,
                               AxmlSourceSession left,
                               AxmlSourceSession right,
                               List<AxmlFileChange> targets,
                               BooleanSupplier isDestroyed,
                               BooleanSupplier isAborted,
                               Runnable onAborted,
                               Consumer<Set<String>> onComplete,
                               IntConsumer progress) {
        if (left == null || right == null || isDestroyed.getAsBoolean() || isAborted.getAsBoolean()) {
            if (!isDestroyed.getAsBoolean()) onAborted.run();
            return;
        }
        Set<String> equal = axmlCompare.verifyModifiedEntries(
                left, right, targets, () -> isDestroyed.getAsBoolean() || isAborted.getAsBoolean(), progress);
        if (isDestroyed.getAsBoolean()) return;
        if (isAborted.getAsBoolean()) {
            // Stop without publishing a partial set so rows do not shift while opening a file.
            onAborted.run();
            return;
        }
        onComplete.accept(equal);
    }

    private static FilePair decodePair(AxmlComparePort axmlCompare,
                                       File cacheDir,
                                       AxmlSourceSession left,
                                       AxmlSourceSession right,
                                       AxmlFileChange change,
                                       String name1,
                                       String name2) throws Exception {
        if (left == null || right == null) {
            throw new IOException("AXML source unavailable");
        }
        return axmlCompare.decodeEntryToTempFiles(cacheDir, left, right, change, name1, name2);
    }

    private void clearVerifyingUi() {
        AppExecutors.runOnUiIfAlive(this, () -> {
            verifying = false;
            if (!isFinishing() && !isDestroyed() && archiveResult != null) updateSummaryDetail(archiveResult);
        });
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

    private void buildRows(AxmlArchiveResult compared) {
        rows.clear();
        addSection(compared, AxmlFileChange.Kind.MODIFIED, R.string.axml_section_modified);
        addSection(compared, AxmlFileChange.Kind.ADDED, R.string.axml_section_added);
        addSection(compared, AxmlFileChange.Kind.REMOVED, R.string.axml_section_removed);
        fileAdapter.notifyDataSetChanged();
    }

    private void addSection(AxmlArchiveResult compared, AxmlFileChange.Kind kind,
                            int titleRes) {
        int count = kind == AxmlFileChange.Kind.MODIFIED ? compared.modified
                : kind == AxmlFileChange.Kind.ADDED ? compared.added : compared.removed;
        if (count == 0) return;
        rows.add(Row.section(getString(titleRes, count)));
        for (AxmlFileChange change : compared.files) {
            if (change.kind == kind) rows.add(Row.file(change));
        }
    }

    /**
     * Decodes every CRC-modified document in the background and hides the ones
     * whose XML text is identical on both sides. That is what MT's comparator
     * shows: files that only differ in compiled bytes do not count as changes.
     */
    private void startVerification(AxmlArchiveResult compared) {
        if (verifying) return;
        final List<AxmlFileChange> targets = new ArrayList<>();
        for (AxmlFileChange change : compared.files) {
            if (change.kind == AxmlFileChange.Kind.MODIFIED) targets.add(change);
        }
        if (targets.isEmpty()) return;
        verifyAborted = false;
        verifying = true;
        applyResult(compared);
        runWithSources(() -> verify(
                axmlCompare, source1, source2, targets,
                () -> destroyed, () -> verifyAborted,
                this::clearVerifyingUi, this::publish, AxmlVerifyProgress.callback(this, summaryDetailView, targets.size())), error -> {
            android.util.Log.d("AxmlDiffPerf", "verification unavailable: " + error);
            clearVerifyingUi();
        });
    }

    private void publish(Set<String> equal) {
        final Set<String> snapshot = new LinkedHashSet<>(equal);
        AppExecutors.runOnUiIfAlive(this, () -> {
            if (isFinishing() || isDestroyed() || verifyAborted) {
                verifying = false;
                if (!isFinishing() && !isDestroyed() && archiveResult != null) updateSummaryDetail(archiveResult);
                return;
            }
            synchronized (textIdentical) {
                textIdentical.clear();
                textIdentical.addAll(snapshot);
            }
            verifying = false;
            if (baseArchiveResult != null) {
                applyResult(axmlCompare.refineArchive(baseArchiveResult, snapshot));
            }
        });
    }

    private void requestOpenFile(AxmlFileChange change) {
        if (change == null || decoding) return;
        // Abort verification so the tapped entry decodes without contention.
        verifyAborted = true;
        decoding = true;
        setDecodeBusy(true);
        runWithSources(() -> decodeAndOpen(change), this::showDecodeFailure);
    }

    private void decodeAndOpen(AxmlFileChange change) {
        try {
            FilePair pair = decodePair(
                    axmlCompare, getCacheDir(), source1, source2, change, name1, name2);
            if (destroyed) return;
            AppExecutors.runOnUiIfAlive(this, () -> {
                decoding = false;
                setDecodeBusy(false);
                startActivity(new Intent(this, CompareTextActivity.class)
                        .putExtra("file1", pair.leftFile.getAbsolutePath())
                        .putExtra("file2", pair.rightFile.getAbsolutePath())
                        .putExtra("label1", name1)
                        .putExtra("label2", name2));
            });
        } catch (OutOfMemoryError oom) {
            showDecodeFailure(new java.io.IOException("Out of memory decoding " + change.path, oom));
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
            AxmlSourceSession first = null;
            AxmlSourceSession second = null;
            Throwable failure = null;
            try {
                axmlCompare.warmUpSources();
                first = axmlCompare.openSource(new File(path1));
                second = axmlCompare.openSource(new File(path2));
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

    private static void closeQuietly(AxmlSourceSession source) {
        if (source == null) return;
        try {
            source.close();
        } catch (Exception ignored) {
        }
    }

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
                        AppExecutors.io().submit(() -> axmlCompare.loadDocument(file1, isZip1, zip1));
                java.util.concurrent.Future<String> second =
                        AppExecutors.io().submit(() -> axmlCompare.loadDocument(file2, isZip2, zip2));
                String xml1;
                String xml2;
                try {
                    xml1 = first.get();
                    xml2 = second.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause();
                    throw cause instanceof Exception ? (Exception) cause : e;
                }
                AxmlDiffResult diff = axmlCompare.diffXml(xml1, xml2);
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

    private void showDocumentResult(String xml1, String xml2, AxmlDiffResult diff) {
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
            FilePair pair = axmlCompare.writeTempPair(
                    getCacheDir(), name1, name2, ".xml", decoded1, decoded2);
            startActivity(new Intent(this, CompareTextActivity.class)
                    .putExtra("file1", pair.leftFile.getAbsolutePath())
                    .putExtra("file2", pair.rightFile.getAbsolutePath()));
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
            report = axmlCompare.archiveReport(archiveResult, name1, name2);
        } else {
            if (result == null) return;
            report = axmlCompare.diffReport(result, name1, name2);
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.axml_copy_report), report));
            feedback(R.string.axml_report_copied);
        }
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
            verifyAborted = true;
            sourceWaiters.clear();
            // Sources still in use by a dispatched worker are closed by
            // releaseSources() when that worker finishes; closing them here
            // would race the worker's reads.
            if (sourceUses == 0) closeSourcesLocked();
        }
        super.onDestroy();
    }

    private static final class Row {
        final int type;
        final String title;
        final AxmlFileChange change;

        private Row(int type, String title, AxmlFileChange change) {
            this.type = type;
            this.title = title;
            this.change = change;
        }

        static Row section(String title) {
            return new Row(TYPE_SECTION, title, null);
        }

        static Row file(AxmlFileChange change) {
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
            AxmlFileChange change = row.change;
            int color = change.kind == AxmlFileChange.Kind.ADDED ? diffAddedColor
                    : change.kind == AxmlFileChange.Kind.REMOVED ? diffRemovedColor
                    : diffModifiedColor;
            fileHolder.badge.setText(change.kind == AxmlFileChange.Kind.ADDED ? "+"
                    : change.kind == AxmlFileChange.Kind.REMOVED ? "−" : "~");
            fileHolder.badge.setTextColor(change.kind == AxmlFileChange.Kind.REMOVED
                    ? badgeRemovedTextColor : 0xFFFFFFFF);
            GradientDrawable background = new GradientDrawable();
            background.setColor(color);
            background.setCornerRadius(6f * holder.itemView.getResources().getDisplayMetrics().density);
            fileHolder.badge.setBackground(background);
            fileHolder.path.setText(change.path);
            if (change.kind == AxmlFileChange.Kind.MODIFIED) {
                fileHolder.detail.setText(getString(R.string.axml_file_modified_detail,
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.oldSize),
                        Formatter.formatShortFileSize(CompareAxmlActivity.this, change.newSize)));
            } else if (change.kind == AxmlFileChange.Kind.ADDED) {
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
            AxmlElementChange change = changes.get(position);
            int color = change.kind == AxmlElementChange.Kind.ADDED ? diffAddedColor
                    : change.kind == AxmlElementChange.Kind.REMOVED ? diffRemovedColor
                    : diffModifiedColor;
            holder.badge.setText(change.kind == AxmlElementChange.Kind.ADDED ? "+"
                    : change.kind == AxmlElementChange.Kind.REMOVED ? "−" : "~");
            holder.badge.setTextColor(change.kind == AxmlElementChange.Kind.REMOVED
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
