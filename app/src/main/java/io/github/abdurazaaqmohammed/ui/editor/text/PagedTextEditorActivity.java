package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedPageCache;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedScrollTurnPolicy;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedSearch;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedDocument;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.rosemoe.sora.event.ScrollEvent;
import io.github.rosemoe.sora.event.SubscriptionReceipt;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.text.Content;

/**
 * Editor for very large UTF-8 text files. The file is split once into
 * line-aligned page files under the app cache; the screen only loads the page
 * being viewed, so memory stays bounded no matter how big the file is.
 *
 * <p>Edits are kept per page and written back to the page session when the user
 * changes pages. Saving concatenates the pages and replaces the original file;
 * when the file came from a privileged location the staged copy is streamed
 * back through {@link PrivilegeManager.Staging#writeBack}.</p>
 */
public class PagedTextEditorActivity extends BaseActivity
        implements UnifiedEditorFragment.EditorCallback {

    private static final String EXTRA_PATH = "path";
    private static final String EXTRA_ROOT_ORIGINAL = "rootOriginalPath";

    private static final String STATE_SESSION = "paged_session";
    private static final String STATE_PAGE = "paged_page";
    private static final String STATE_DIRTY = "paged_dirty";

    private static final String CACHE_DIR = "paged_editor";
    private static final String PREFS_NAME = "paged_editor";
    private static final String PREF_PAGE_BAR = "page_bar_visible";

    /**
     * Dirty-page writes scheduled from {@code onSaveInstanceState}, keyed by
     * session dir (§8.123). Static because a recreate's new instance must be
     * able to await the old instance's in-flight write before reopening the
     * session; entries are removed as their writes complete.
     */
    private static final ConcurrentHashMap<String, CountDownLatch> PENDING_PAGE_WRITES =
            new ConcurrentHashMap<>();

    private File sourceFile;
    private String rootOriginalPath;
    private File sessionDir;

    private PagedDocument paged;
    private int currentPage;
    private io.github.abdurazaaqmohammed.domain.editor.text.PagedPageSession pageSession;
    private boolean busy;
    private boolean saving;
    private boolean sessionCleanedUp;

    /** Serializes session IO and cache updates on the pooled IO executor. */
    private final Object pageIoLock = new Object();

    /** Text of recently viewed pages, so neighbour switches skip disk IO. */
    private final PagedPageCache pageCache = new PagedPageCache();

    /** Match chosen in the cross-page result list, applied after its page loads. */
    private PagedSearch.Match pendingSearchMatch;

    private MaterialToolbar toolbar;
    private TextView pageLabel;
    private ImageButton prevButton;
    private ImageButton nextButton;
    private ViewGroup pageBar;
    private MenuItem pageBarItem;
    private MenuItem saveItem;
    private MenuItem undoItem;
    private MenuItem redoItem;

    /** Edge latch for seamless scrolling; null when the editor is not ready. */
    private PagedScrollTurnPolicy scrollTurnPolicy;
    private SubscriptionReceipt<ScrollEvent> scrollSubscription;
    private Runnable scrollAttachRetry;
    private View scrollAttachRoot;
    private boolean pageBarVisible;

    private UnifiedEditorFragment editorFragment;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_paged_editor);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        sourceFile = path != null ? new File(path) : null;
        if (sourceFile == null || !sourceFile.isFile()) {
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }
        String originalPath = getIntent().getStringExtra(EXTRA_ROOT_ORIGINAL);
        if (originalPath != null && !originalPath.isEmpty()
                && !originalPath.equals(sourceFile.getAbsolutePath())) {
            rootOriginalPath = originalPath;
        }

        toolbar = findViewById(R.id.pagedToolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        pageLabel = findViewById(R.id.paged_page_label);
        prevButton = findViewById(R.id.paged_prev);
        nextButton = findViewById(R.id.paged_next);
        pageBar = findViewById(R.id.paged_page_bar);
        prevButton.setOnClickListener(v -> switchToPage(currentPage - 1));
        nextButton.setOnClickListener(v -> switchToPage(currentPage + 1));
        pageLabel.setOnClickListener(v -> showJumpDialog());

        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREFS_NAME);
        pageBarVisible = prefs.getBoolean(PREF_PAGE_BAR, false);
        pageBar.setVisibility(pageBarVisible ? ViewGroup.VISIBLE : ViewGroup.GONE);

        editorFragment = (UnifiedEditorFragment) getSupportFragmentManager()
                .findFragmentById(R.id.paged_editor_container);
        if (editorFragment == null) {
            editorFragment = UnifiedEditorFragment.newInstance(
                    null, "Paged text", null, UnifiedEditorFragment.TYPE_TEXT);
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.paged_editor_container, editorFragment)
                    .commit();
            getSupportFragmentManager().executePendingTransactions();
        }
        editorFragment.setCallback(this);
        editorFragment.setFileName(sourceFile.getName());
        attachScrollTurn();

        boolean restored = savedInstanceState != null;
        String savedSession = restored ? savedInstanceState.getString(STATE_SESSION) : null;
        if (savedSession != null) {
            sessionDir = new File(savedSession);
            currentPage = savedInstanceState.getInt(STATE_PAGE, 0);
            if (savedInstanceState.getBoolean(STATE_DIRTY, false)) {
                pageSession = new io.github.abdurazaaqmohammed.domain.editor.text.PagedPageSession(currentPage);
                pageSession.notePageEdit();
            }
            openSession(true);
        } else {
            // Per-instance dir (UUID suffix): simultaneous editors of the
            // same file must not share page files (§8.119). Restores above
            // reuse the saved instance's own directory unchanged.
            sessionDir = ServiceLocator.get().pagedDocumentFactory().newSessionDir(
                    new File(getCacheDir(), CACHE_DIR), sourceFile);
            openSession(false);
        }
        updateSubtitle();
        updateControls();
    }

    // ---------------------------------------------------------------------
    // seamless scrolling

    /**
     * Subscribes to the editor's user scroll events. Reaching an edge of the
     * current page hands off to the neighbouring page, so the reader can keep
     * scrolling instead of pressing a pager button.
     *
     * <p>The editor view is built by the fragment after this activity's
     * {@code onCreate}, so the first attempts can find no editor yet. Retry on
     * the content root instead of silently dropping the subscription.</p>
     */
    private void attachScrollTurn() {
        attachScrollTurn(0);
    }

    private void attachScrollTurn(int attempt) {
        if (isDestroyed() || isFinishing()) return;
        if (scrollSubscription != null) return;
        if (editorFragment == null) return;
        CodeEditor editor = editorFragment.getEditor();
        if (editor == null) {
            // The fragment view is not inflated yet; try again on the next
            // loop pass. Bounded so a missing editor cannot loop forever.
            if (attempt < 40) {
                scrollAttachRoot = findViewById(android.R.id.content);
                scrollAttachRetry = () -> attachScrollTurn(attempt + 1);
                scrollAttachRoot.postDelayed(scrollAttachRetry, 25);
            }
            return;
        }
        int threshold = Math.max(1, Math.round(
                12 * getResources().getDisplayMetrics().density));
        scrollTurnPolicy = new PagedScrollTurnPolicy(threshold);
        scrollSubscription = editor.subscribeEvent(ScrollEvent.class,
                (event, unsubscribe) -> {
                    int cause = event.getCause();
                    if (cause != ScrollEvent.CAUSE_USER_DRAG
                            && cause != ScrollEvent.CAUSE_USER_FLING) return;
                    onEditorScrolled(event.getEndY());
                });
    }

    private void onEditorScrolled(int scrollY) {
        if (busy || saving || paged == null || scrollTurnPolicy == null
                || editorFragment == null) return;
        CodeEditor editor = editorFragment.getEditor();
        if (editor == null) return;
        int turn = scrollTurnPolicy.evaluate(scrollY, editor.getScrollMaxY());
        if (turn == PagedScrollTurnPolicy.NONE) return;
        int target = turn == PagedScrollTurnPolicy.NEXT
                ? currentPage + 1 : currentPage - 1;
        if (target < 0 || target >= paged.pageCount()) return;
        switchToPage(target, turn == PagedScrollTurnPolicy.PREVIOUS, true);
    }

    /** Shows or hides the manual pager and remembers the choice. */
    private void setPageBarVisible(boolean visible) {
        pageBarVisible = visible;
        if (pageBar != null) {
            pageBar.setVisibility(visible ? ViewGroup.VISIBLE : ViewGroup.GONE);
        }
        if (pageBarItem != null) pageBarItem.setChecked(visible);
        ServiceLocator.get().uiStore().open(PREFS_NAME).edit()
                .putBoolean(PREF_PAGE_BAR, visible).apply();
    }

    // ---------------------------------------------------------------------
    // session handling

    private void openSession(final boolean reuseExisting) {
        setBusy(true);
        final ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.paged_editor_loading)
                .setText(getString(R.string.paged_editor_loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        final int targetPage = currentPage;
        final boolean restoreDirty = pageSession != null && pageSession.isDirty();
        Future<?> future = AppExecutors.io().submit(() -> {
            PagedDocument loaded = null;
            Exception failure = null;
            boolean rebuilding = false;
            try {
                progress.control().checkpoint();
                if (reuseExisting) {
                    // A predecessor instance may have posted its dirty-page
                    // write from onSaveInstanceState just before destruction
                    // (§8.123); let it land before reading the session.
                    CountDownLatch pending =
                            PENDING_PAGE_WRITES.remove(sessionDir.getAbsolutePath());
                    if (pending != null) awaitQuietly(pending);
                    progress.control().checkpoint();
                    loaded = ServiceLocator.get().pagedDocumentFactory()
                            .openIfFresh(sourceFile, sessionDir);
                }
                if (loaded == null) {
                    // A stale or missing session is rebuilt from the file.
                    rebuilding = true;
                    progress.control().checkpoint();
                    ServiceLocator.get().pagedDocumentFactory().deleteRecursively(sessionDir);
                    File cacheRoot = sessionDir.getParentFile();
                    if (cacheRoot != null && !cacheRoot.isDirectory()
                            && !cacheRoot.mkdirs() && !cacheRoot.isDirectory()) {
                        throw new java.io.IOException("Cannot create " + cacheRoot);
                    }
                    if (!sessionDir.mkdirs() && !sessionDir.isDirectory()) {
                        throw new java.io.IOException("Cannot create " + sessionDir);
                    }
                    progress.control().checkpoint();
                    loaded = ServiceLocator.get().pagedDocumentFactory().create(sourceFile, sessionDir,
                            PagedDocument.DEFAULT_PAGE_CHARS);
                    progress.control().checkpoint();
                }
            } catch (Exception e) {
                failure = e;
                if (rebuilding && (TransferCancelledException.isCancellation(e) || progress.isCancelling())) {
                    ServiceLocator.get().pagedDocumentFactory().deleteRecursively(sessionDir);
                }
            }
            final PagedDocument result = loaded;
            final Exception error = failure;
            progress.onFinished();
            progress.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (error != null) {
                    if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                        finish();
                        return;
                    }
                    showOpenFailure(error);
                    return;
                }
                paged = result;
                pageCache.clear();
                int page = Math.max(0, Math.min(targetPage, result.pageCount() - 1));
                loadPageText(page, restoreDirty);
            });
        });
        progress.bindFuture(future);
    }

    private void showOpenFailure(Exception error) {
        if (!AppExecutors.isActivityAlive(this)) return;
        String detail = Exceptions.briefMessage(error);
        boolean utf8 = detail.contains("UTF-8");
        String message = utf8
                ? getString(R.string.paged_editor_utf8_required)
                : getString(R.string.paged_editor_open_failed, detail);
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.paged_editor_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, (d, w) -> finish())
                .setOnDismissListener(d -> finish()));
    }

    private void loadPageText(final int page, final boolean keepDirty) {
        loadPageText(page, keepDirty, null);
    }

    private void loadPageText(final int page, final boolean keepDirty, final Runnable onLoaded) {
        if (paged == null) return;
        final PagedDocument target = paged;
        setBusy(true);
        final ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.paged_editor_loading_page)
                .setText(getString(R.string.paged_editor_loading_page))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            Content content = null;
            Exception failure = null;
            try {
                progress.control().checkpoint();
                final String text;
                synchronized (pageIoLock) {
                    progress.control().checkpoint();
                    text = target.readPage(page);
                    pageCache.put(page, text);
                }
                progress.control().checkpoint();
                // Building the document is the expensive part on big pages;
                // keep it off the UI thread like the tabbed editor does.
                content = new Content(text != null ? text : "");
            } catch (Exception e) {
                failure = e;
            }
            final Content pageContent = content;
            final Exception error = failure;
            progress.onFinished();
            progress.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (error != null) {
                    if (!TransferCancelledException.isCancellation(error) && !progress.isCancelling()) {
                        new ErrorUtil(this).showError(error);
                    }
                    return;
                }
                applyPage(page, pageContent, false);
                if (keepDirty && pageSession != null) pageSession.notePageEdit();
                updateSubtitle();
                updateControls();
                prefetchNeighbours(page);
                if (onLoaded != null) onLoaded.run();
            });
        });
        progress.bindFuture(future);
    }

    private void switchToPage(final int target) {
        switchToPage(target, false, false);
    }

    /**
     * Loads a page into the single editor.
     *
     * @param anchorBottom scroll to the end of the page once it lands (used
     *                     when scrolling up into the previous page)
     * @param quiet        skip the progress dialog (used for edge turns, where
     *                     a dialog would flash on every boundary)
     */
    private void switchToPage(final int target, final boolean anchorBottom,
                              final boolean quiet) {
        if (busy || saving || paged == null) return;
        if (target < 0 || target >= paged.pageCount() || target == currentPage) return;
        final PagedDocument session = paged;
        final String text = editorText();
        // Only an actually-edited page is written back (§8.121): round-tripping
        // an untouched page through the editor normalizes its line endings
        // (CRLF -> LF) even though the user changed nothing.
        final boolean wasDirty = pageSession != null && pageSession.isDirty();
        final int from = currentPage;
        final boolean showProgress = !quiet && !pageCache.contains(target);
        setBusy(true);
        final ProgressManager progress = showProgress
                ? new ProgressManager(this, true)
                        .setOperation(R.string.paged_editor_loading_page)
                        .setText(getString(R.string.paged_editor_loading_page))
                        .setCancellable(true)
                        .setHideable(false)
                        .show()
                : null;
        Future<?> future = AppExecutors.io().submit(() -> {
            Content content = null;
            Exception failure = null;
            try {
                if (progress != null) progress.control().checkpoint();
                final String pageText;
                synchronized (pageIoLock) {
                    if (wasDirty && text != null) {
                        session.writePage(from, text);
                        pageCache.put(from, text);
                    }
                    if (progress != null) progress.control().checkpoint();
                    String cached = pageCache.get(target);
                    if (cached == null) {
                        cached = session.readPage(target);
                        pageCache.put(target, cached);
                    }
                    pageText = cached;
                }
                if (progress != null) progress.control().checkpoint();
                content = new Content(pageText);
            } catch (Exception e) {
                failure = e;
            }
            final Content pageContent = content;
            final Exception error = failure;
            if (progress != null) {
                progress.onFinished();
                progress.dismiss();
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (error != null) {
                    pendingSearchMatch = null;
                    if (!TransferCancelledException.isCancellation(error)
                            && (progress == null || !progress.isCancelling())) {
                        new ErrorUtil(this).showError(error);
                    }
                    return;
                }
                applyPage(target, pageContent, anchorBottom);
                updateSubtitle();
                updateControls();
                prefetchNeighbours(target);
                applyPendingSearchMatch(target);
            });
        });
        if (progress != null) progress.bindFuture(future);
    }

    /**
     * Reads the pages either side of the one on screen into the cache so the
     * next page turn is a cache hit: no read, no progress dialog, no busy
     * lock beyond building the document. Runs on the IO executor; a page that
     * is already cached is left alone.
     */
    private void prefetchNeighbours(int page) {
        if (paged == null) return;
        final PagedDocument target = paged;
        final int[] missing = pageCache.missingNeighbours(page, target.pageCount());
        if (missing.length == 0) return;
        AppExecutors.io().execute(() -> {
            for (int neighbour : missing) {
                try {
                    // Keep the read and insertion together with writes. A
                    // prefetch queued before Save must never insert old text
                    // after the saved page has replaced its cached version.
                    synchronized (pageIoLock) {
                        if (pageCache.contains(neighbour)) continue;
                        pageCache.put(neighbour, target.readPage(neighbour));
                    }
                } catch (Exception ignored) {
                    // A failed prefetch is harmless: the page turn falls back
                    // to a blocking read with the progress dialog.
                }
            }
        });
    }

    private void applyPage(int page, Content content, boolean anchorBottom) {
        currentPage = page;
        pageSession = new io.github.abdurazaaqmohammed.domain.editor.text.PagedPageSession(page);
        if (editorFragment != null) {
            // A Content document avoids keeping a duplicate String copy of the page.
            editorFragment.setText(content != null ? content : new Content(""));
            editorFragment.markSaved();
            applyScrollAnchor(anchorBottom);
        }
        pageSession.markSaved();
        if (scrollTurnPolicy != null) scrollTurnPolicy.reset();
        updateSubtitle();
        updateUndoRedo();
    }

    /**
     * Places the viewport at the top of the newly loaded page, or at its end
     * when scrolling up. The editor is single-page, so without this anchor the
     * text under the user's finger would jump back to line one on every
     * boundary. Aborting any in-flight fling prevents the old gesture from
     * scrolling (and immediately turning) the page that just landed.
     */
    private void applyScrollAnchor(boolean anchorBottom) {
        if (editorFragment == null) return;
        CodeEditor editor = editorFragment.getEditor();
        if (editor == null) return;
        editor.getScroller().abortAnimation();
        Content text = editor.getText();
        if (anchorBottom && text != null && text.getLineCount() > 0) {
            int line = text.getLineCount() - 1;
            editor.setSelection(line, text.getLine(line).length());
        } else {
            editor.setSelection(0, 0);
        }
        editor.postInLifecycle(editor::ensureSelectionVisible);
    }

    private void reloadCurrentPage() {
        if (busy || saving || paged == null) return;
        Runnable reload = () -> loadPageText(currentPage, false,
                () -> MpFeedback.show(this, getString(R.string.paged_editor_reloaded), null));
        if (pageSession == null || !pageSession.isDirty()) {
            reload.run();
            return;
        }
        // Reloading replaces the in-memory page text; never discard edits silently.
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.paged_editor_unsaved_title)
                .setMessage(R.string.paged_editor_reload_discard_message)
                .setPositiveButton(R.string.paged_editor_discard, (d, w) -> reload.run())
                .setNegativeButton(android.R.string.cancel, null));
    }

    // ---------------------------------------------------------------------
    // saving

    private void save(final boolean finishAfter) {
        if (busy || saving || paged == null) return;
        final String text = editorText();
        if (text == null) return;
        final PagedDocument target = paged;
        final int page = currentPage;
        final long submittedRev = pageSession != null ? pageSession.revision() : 0L;
        saving = true;
        setBusy(true);
        final ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.paged_editor_saving)
                .setText(getString(R.string.paged_editor_saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            Exception failure = null;
            try {
                progress.control().checkpoint();
                synchronized (pageIoLock) {
                    target.writePage(page, text);
                    pageCache.put(page, text);
                    progress.control().checkpoint();
                    target.saveTo(sourceFile);
                }
                progress.control().checkpoint();
                if (rootOriginalPath != null) {
                    PrivilegeManager.Staging.writeBack(
                            PagedTextEditorActivity.this, sourceFile, rootOriginalPath);
                }
            } catch (Exception e) {
                failure = e;
            }
            final Exception error = failure;
            progress.onFinished();
            progress.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                saving = false;
                setBusy(false);
                if (error != null) {
                    if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                        MpFeedback.show(this, getString(R.string.cancelled), null);
                    } else {
                        showSaveFailure(error);
                    }
                    return;
                }
                if (pageSession != null && pageSession.revision() == submittedRev) {
                    pageSession.markSaved();
                    if (editorFragment != null) editorFragment.markSaved();
                }
                updateSubtitle();
                updateControls();
                if (finishAfter) {
                    cleanupSessionAndFinish();
                } else {
                    MpFeedback.show(this, getString(R.string.paged_editor_saved), null);
                }
            });
        });
        progress.bindFuture(future);
    }

    private void showSaveFailure(Exception error) {
        String detail = Exceptions.briefMessage(error);
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.paged_editor_title)
                .setMessage(getString(R.string.paged_editor_save_failed, detail))
                .setPositiveButton(android.R.string.ok, null));
    }

    // ---------------------------------------------------------------------
    // lifecycle / navigation

    /** Current page dirty state derived from the page session. */
    public boolean isPageDirty() {
        return pageSession != null && pageSession.isDirty();
    }

    @Override
    public void onBackPressed() {
        if (busy || saving) return;
        if (pageSession == null || !pageSession.isDirty()) {
            cleanupSessionAndFinish();
            return;
        }
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.paged_editor_unsaved_title)
                .setMessage(getString(R.string.paged_editor_unsaved_message,
                        sourceFile.getName()))
                .setPositiveButton(R.string.save, (d, w) -> save(true))
                .setNeutralButton(R.string.paged_editor_discard,
                        (d, w) -> cleanupSessionAndFinish())
                .setNegativeButton(android.R.string.cancel, null));
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (paged == null) return;
        // Commit the page being edited so a later restore (theme recreate or
        // process death) reopens the session with the in-flight text intact.
        // Untouched pages are not rewritten (§8.121): the on-disk page file
        // already holds them byte-for-byte, line endings included. The dirty
        // write itself is posted to the IO executor (§8.123) — never disk IO
        // on the main thread here; the restore path awaits its latch.
        scheduleDirtyPageWrite();
        outState.putString(STATE_SESSION, sessionDir.getAbsolutePath());
        outState.putInt(STATE_PAGE, currentPage);
        outState.putBoolean(STATE_DIRTY, pageSession != null && pageSession.isDirty());
    }

    /**
     * Posts the dirty page's write to the IO executor, chained behind any
     * earlier still-pending write for the same session (page writes are not
     * thread-safe). The latch lets a restoring instance await this write
     * before reopening the session (§8.123). Trade-off vs the old synchronous
     * write: if the process is killed before the IO thread runs, the
     * in-flight edits are lost (the session still reopens consistently with
     * the last completed page state); theme/rotation recreates in-process
     * are covered by the latch.
     */
    private void scheduleDirtyPageWrite() {
        if (paged == null || pageSession == null || !pageSession.isDirty()
                || sessionDir == null) return;
        String text = editorText();
        if (text == null) return;
        final PagedDocument target = paged;
        final int page = currentPage;
        final String key = sessionDir.getAbsolutePath();
        final CountDownLatch latch = new CountDownLatch(1);
        final CountDownLatch previous = PENDING_PAGE_WRITES.put(key, latch);
        AppExecutors.io().execute(() -> {
            try {
                if (previous != null) awaitQuietly(previous);
                synchronized (pageIoLock) {
                    target.writePage(page, text);
                    pageCache.put(page, text);
                }
            } catch (Exception ignored) {
                // The restore reopens the last completed page state.
            } finally {
                latch.countDown();
                PENDING_PAGE_WRITES.remove(key, latch);
            }
        });
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected void onDestroy() {
        if (scrollAttachRoot != null && scrollAttachRetry != null) {
            scrollAttachRoot.removeCallbacks(scrollAttachRetry);
        }
        scrollAttachRetry = null;
        scrollAttachRoot = null;
        if (scrollSubscription != null) {
            scrollSubscription.unsubscribe();
            scrollSubscription = null;
        }
        scrollTurnPolicy = null;
        super.onDestroy();
        cleanupSessionIfDiscarded();
    }

    private void cleanupSessionIfDiscarded() {
        // A finishing activity has already handled its session; anything else
        // (rotation is handled by configChanges) keeps the session for restore.
        // paged is null when opening failed before a session loaded — the
        // partial session directory must still be removed on finish.
        if (!isFinishing() || sessionCleanedUp) return;
        sessionCleanedUp = true;
        if (paged != null) {
            PagedDocument toDelete = paged;
            deleteSessionAsync(toDelete);
        } else if (sessionDir != null) {
            File dirToDelete = sessionDir;
            AppExecutors.io().execute(
                    () -> ServiceLocator.get().pagedDocumentFactory().deleteRecursively(dirToDelete));
        }
    }

    private void cleanupSessionAndFinish() {
        if (paged != null && !sessionCleanedUp) {
            sessionCleanedUp = true;
            PagedDocument toDelete = paged;
            deleteSessionAsync(toDelete);
        }
        finish();
    }

    private void deleteSessionAsync(PagedDocument target) {
        AppExecutors.io().execute(() -> {
            synchronized (pageIoLock) {
                target.deleteSession();
                pageCache.clear();
            }
        });
    }

    // ---------------------------------------------------------------------
    // editor callback

    @Override
    public void onContentModified(String className) {
        boolean wasDirty = pageSession != null && pageSession.isDirty();
        if (pageSession != null) pageSession.notePageEdit();
        if (!wasDirty) {
            updateSubtitle();
            updateControls();
        }
    }

    @Override
    public void onUndoRedoChanged(boolean canUndo, boolean canRedo) {
        updateUndoRedo();
    }

    @Override
    public void onReloadRequested() {
        reloadCurrentPage();
    }

    @Override
    public void onCloseRequested() {
        onBackPressed();
    }

    @Override
    public void onPreferencesRequested() {
        startActivity(new Intent(this, EditorSettingsActivity.class));
    }

    // ---------------------------------------------------------------------
    // menu / controls

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_paged_editor, menu);
        pageBarItem = menu.findItem(R.id.action_page_bar);
        if (pageBarItem != null) pageBarItem.setChecked(pageBarVisible);
        saveItem = menu.findItem(R.id.action_save);
        undoItem = menu.findItem(R.id.action_undo);
        redoItem = menu.findItem(R.id.action_redo);
        updateControls();
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (onMenuItemClick(item)) return true;
        return super.onOptionsItemSelected(item);
    }

    private boolean onMenuItemClick(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_save) {
            save(false);
            return true;
        }
        if (id == R.id.action_undo) {
            if (editorFragment != null && editorFragment.getEditor() != null
                    && editorFragment.getEditor().canUndo()) {
                editorFragment.getEditor().undo();
            }
            updateUndoRedo();
            return true;
        }
        if (id == R.id.action_redo) {
            if (editorFragment != null && editorFragment.getEditor() != null
                    && editorFragment.getEditor().canRedo()) {
                editorFragment.getEditor().redo();
            }
            updateUndoRedo();
            return true;
        }
        if (id == R.id.action_search) {
            if (editorFragment != null) editorFragment.showSearchPanel();
            return true;
        }
        if (id == R.id.action_search_all) {
            showCrossPageSearchDialog();
            return true;
        }
        if (id == R.id.action_jump) {
            showJumpDialog();
            return true;
        }
        if (id == R.id.action_page_bar) {
            setPageBarVisible(!pageBarVisible);
            item.setChecked(pageBarVisible);
            return true;
        }
        if (id == R.id.action_reload) {
            reloadCurrentPage();
            return true;
        }
        return false;
    }

    private void showJumpDialog() {
        if (paged == null || busy) return;
        final int pages = paged.pageCount();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.paged_editor_jump),
                getString(R.string.paged_editor_jump_hint, pages), false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(Integer.toString(currentPage + 1));
        input.setSelectAllOnFocus(true);
        AppFont.applyTo(input);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.paged_editor_jump)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int page = parsePage(input.getText() == null ? "" : input.getText().toString(),
                            pages);
                    if (page < 1) {
                        MpFeedback.show(this,
                                getString(R.string.paged_editor_jump_invalid, pages), null);
                        return;
                    }
                    switchToPage(page - 1);
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private static int parsePage(String value, int pages) {
        try {
            int page = Integer.parseInt(value.trim());
            return page >= 1 && page <= pages ? page : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    // ---------------------------------------------------------------------
    // cross-page search

    private void showCrossPageSearchDialog() {
        if (paged == null || busy || saving) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.paged_editor_search_hint), null, false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        AppFont.applyTo(input);
        final MaterialCheckBox matchCase = MpFields.checkBox(dialogContext,
                getString(R.string.paged_editor_search_case), false, null);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.addView(matchCase, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.paged_editor_search_all)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String query = input.getText() == null ? "" : input.getText().toString();
                    if (query.isEmpty()) {
                        MpFeedback.show(this,
                                getString(R.string.paged_editor_search_empty), null);
                        return;
                    }
                    runCrossPageSearch(query, matchCase.isChecked());
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private void runCrossPageSearch(String query, boolean matchCase) {
        if (paged == null || busy || saving) return;
        final PagedDocument target = paged;
        final int page = currentPage;
        // Search an immutable copy of the visible edits without committing
        // them: Reload/Discard must still restore the prior session page.
        final String editedPage = (pageSession != null && pageSession.isDirty())
                ? editorText() : null;
        setBusy(true);
        final ProgressManager progress = new ProgressManager(this, false)
                .setOperation(R.string.paged_editor_search_scanning)
                .setText(getString(R.string.paged_editor_search_scanning))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            List<PagedSearch.Match> matches = null;
            Exception failure = null;
            try {
                synchronized (pageIoLock) {
                    matches = target.search(query, matchCase,
                            PagedSearch.DEFAULT_MAX_RESULTS, page, editedPage,
                            progress.control(), (donePages, totalPages) -> {
                                progress.setProgress(donePages, totalPages);
                                progress.setItems(donePages, totalPages);
                            });
                }
            } catch (Exception e) {
                failure = e;
            }
            final List<PagedSearch.Match> found = matches;
            final Exception error = failure;
            progress.onFinished();
            progress.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                setBusy(false);
                if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                    return;
                }
                if (error != null) {
                    new ErrorUtil(this).showError(error);
                    return;
                }
                showSearchResults(found);
            });
        });
        progress.bindFuture(future);
    }

    private void showSearchResults(List<PagedSearch.Match> matches) {
        if (matches == null || matches.isEmpty()) {
            MpFeedback.show(this, getString(R.string.no_matches_found), null);
            return;
        }
        CharSequence[] labels = new CharSequence[matches.size()];
        for (int i = 0; i < matches.size(); i++) {
            PagedSearch.Match match = matches.get(i);
            labels[i] = getString(R.string.paged_editor_search_result,
                    match.page + 1, match.startLine + 1, match.snippet);
        }
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.paged_editor_search_results, matches.size()))
                .setItems(labels, (d, which) -> openSearchMatch(matches.get(which)))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void openSearchMatch(PagedSearch.Match match) {
        if (paged == null || busy || saving) return;
        if (match.page == currentPage) {
            selectSearchMatch(match);
            return;
        }
        pendingSearchMatch = match;
        switchToPage(match.page);
    }

    /** Applies a result chosen before its page finished loading, then clears it. */
    private void applyPendingSearchMatch(int page) {
        PagedSearch.Match match = pendingSearchMatch;
        if (match == null) return;
        pendingSearchMatch = null;
        if (match.page == page) selectSearchMatch(match);
    }

    private void selectSearchMatch(PagedSearch.Match match) {
        if (editorFragment == null || editorFragment.getEditor() == null) return;
        editorFragment.getEditor().setSelectionRegion(
                match.startLine, match.startColumn, match.endLine, match.endColumn);
    }

    private void setBusy(boolean value) {
        busy = value;
        updateControls();
    }

    private void updateControls() {
        if (prevButton != null) {
            prevButton.setEnabled(!busy && !saving && paged != null && currentPage > 0);
        }
        if (nextButton != null) {
            nextButton.setEnabled(!busy && !saving && paged != null
                    && currentPage < paged.pageCount() - 1);
        }
        if (pageLabel != null) pageLabel.setEnabled(!busy && !saving && paged != null);
        if (saveItem != null) saveItem.setEnabled(!busy && !saving && paged != null
                && pageSession != null && pageSession.isDirty());
        if (undoItem != null || redoItem != null) updateUndoRedo();
        updatePageLabel();
    }

    private void updateUndoRedo() {
        boolean canUndo = editorFragment != null && editorFragment.getEditor() != null
                && editorFragment.getEditor().canUndo();
        boolean canRedo = editorFragment != null && editorFragment.getEditor() != null
                && editorFragment.getEditor().canRedo();
        if (undoItem != null) undoItem.setEnabled(canUndo && !busy && !saving);
        if (redoItem != null) redoItem.setEnabled(canRedo && !busy && !saving);
    }

    private void updatePageLabel() {
        if (pageLabel == null) return;
        if (paged == null) {
            pageLabel.setText("");
        } else {
            pageLabel.setText(getString(R.string.paged_editor_page_counter,
                    currentPage + 1, paged.pageCount()));
        }
    }

    private void updateSubtitle() {
        if (toolbar == null || sourceFile == null) return;
        String name = sourceFile.getName();
        if (rootOriginalPath != null) name = name + " (root)";
        if (pageSession != null && pageSession.isDirty()) {
            name = getString(R.string.paged_editor_modified_marker) + " " + name;
        }
        if (paged != null) {
            // The pager bar is hidden by default in seamless mode, so the
            // toolbar keeps the position visible instead.
            name = getString(R.string.paged_editor_page_counter,
                    currentPage + 1, paged.pageCount()) + " · " + name;
        }
        toolbar.setSubtitle(name);
    }

    @Nullable
    private String editorText() {
        if (editorFragment == null || editorFragment.getEditor() == null
                || editorFragment.getEditor().getText() == null) {
            return null;
        }
        return editorFragment.getEditor().getText().toString();
    }
}
