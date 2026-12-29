package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;

import org.eclipse.tm4e.core.registry.IThemeSource;

import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.SearchHistoryPrefsPort;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.rosemoe.sora.event.ClickEvent;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.ScrollEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.DirectAccessProps;
import io.github.rosemoe.sora.widget.EditorSearcher;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioActivity;

/**
 * Syntax-highlighted live code editor panel powered by Sora CodeEditor + bundled TextMate grammars
 * (HTML, CSS, JS, JSON), supporting multi-file tabs, search, undo/redo, symbol bar, auto-indent,
 * native engine cursor-following with manual-scroll pause, and full viewport/selection restoration.
 */
public final class LiveCodeEditor {

    public interface EditorEventsListener {
        void onTabSelected(String relPath);
        void onTabCloseRequested(String relPath);
        void onNewFileRequested();
        void onContentEdited(String relPath, String newContent);
        void onCursorMoved(String relPath, int line1Based, int column0Based);
        void onSaveActiveRequested();
        void onSaveAllRequested();
        void onExpandToggleRequested();
        void onExplorerToggleRequested();
        void onSearchVisibilityChanged(boolean visible);
    }

    private static final String[] QUICK_SYMBOLS = {
            "⇥", "<", ">", "/", "\"", "'", "{", "}", "(", ")", ":", ";", "#", ".", "=", "-", "_"
    };

    private static final Object TM_LOCK = new Object();
    private static boolean tmProviderRegistered = false;
    private static boolean tmGrammarsLoaded = false;

    private final Context context;
    private final View rootView;
    private final WorkspaceStateManager stateManager;
    private final CodeEditor editor;
    private final TextView editorTitle;
    private final ImageButton saveBtn;
    private final View searchBar;
    private final EditText searchInput;
    private final RecyclerView tabsRecycler;
    private final TabsAdapter tabsAdapter;
    private final TextView footerLang;
    private final TextView footerEncoding;
    private final TextView footerCursor;
    private final LinearLayout symbolBar;

    private EditorEventsListener listener;
    private boolean suppressTextCallbacks = false;
    private boolean manualScrollPaused = false;
    private String currentSyntaxScope = "";
    private final Runnable ensureCursorRunnable = this::ensureActiveCaretComfortablyVisibleNow;
    private final Runnable showSoftKeyboardRunnable = this::showSoftKeyboardNow;

    public LiveCodeEditor(View root, WorkspaceStateManager stateManager) {
        this.context = root.getContext();
        this.rootView = root;
        this.stateManager = stateManager;

        this.editor = root.findViewById(R.id.lr_code_editor);
        this.editorTitle = root.findViewById(R.id.lr_editor_title);
        this.saveBtn = root.findViewById(R.id.lr_editor_save_btn);
        this.searchBar = root.findViewById(R.id.lr_editor_search_bar);
        this.searchInput = root.findViewById(R.id.lr_editor_search_input);
        // The inflater factory does not reach this TextInputEditText's typeface;
        // same explicit pattern as ProjectFileExplorer/WebPreviewStudioActivity.
        AppFont.applyTo(searchInput);
        // Material re-parents the EditText into an internal layout, so walk up
        // to the enclosing TextInputLayout instead of taking the direct parent.
        Activity hostActivity = context instanceof Activity activity ? activity : null;
        Object searchParent = searchInput == null ? null : searchInput.getParent();
        TextInputLayout searchLayout = null;
        while (searchParent instanceof View parentView) {
            if (parentView instanceof TextInputLayout layout) {
                searchLayout = layout;
                break;
            }
            searchParent = parentView.getParent();
        }
        if (searchLayout != null) {
            SearchHistoryDropdown.attach(searchLayout, searchInput,
                    SearchHistoryPrefsPort.KEY_LIVE_EDITOR_SEARCH, hostActivity, null);
        }
        this.tabsRecycler = root.findViewById(R.id.lr_editor_tabs);
        this.footerLang = root.findViewById(R.id.lr_footer_lang);
        this.footerEncoding = root.findViewById(R.id.lr_footer_encoding);
        this.footerCursor = root.findViewById(R.id.lr_footer_cursor);
        this.symbolBar = root.findViewById(R.id.lr_symbol_bar);

        configureEditor();
        buildQuickSymbolToolbar();

        this.tabsAdapter = new TabsAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false);
        tabsRecycler.setLayoutManager(lm);
        tabsRecycler.setAdapter(tabsAdapter);

        View searchBtn = root.findViewById(R.id.lr_editor_search_btn);
        View expandBtn = root.findViewById(R.id.lr_editor_expand_btn);
        View explorerBtn = root.findViewById(R.id.lr_editor_explorer_btn);
        View moreBtn = root.findViewById(R.id.lr_editor_more_btn);

        TooltipCompat.setTooltipText(searchBtn, context.getString(R.string.wp_lc_search_code_hint));
        TooltipCompat.setTooltipText(saveBtn, context.getString(R.string.wp_lc_save_file));
        TooltipCompat.setTooltipText(expandBtn, context.getString(R.string.wp_lc_btn_expand_editor));
        TooltipCompat.setTooltipText(explorerBtn, context.getString(R.string.wp_lc_btn_explorer));
        TooltipCompat.setTooltipText(moreBtn, context.getString(R.string.more));

        root.findViewById(R.id.lr_editor_add_file_btn).setOnClickListener(v -> {
            if (listener != null) listener.onNewFileRequested();
        });
        saveBtn.setOnClickListener(v -> {
            if (listener != null) listener.onSaveActiveRequested();
        });
        expandBtn.setOnClickListener(v -> {
            if (listener != null) listener.onExpandToggleRequested();
        });
        explorerBtn.setOnClickListener(v -> {
            saveActiveViewportState();
            if (listener != null) listener.onExplorerToggleRequested();
        });
        root.findViewById(R.id.lr_editor_fs_back).setOnClickListener(v -> {
            if (listener != null) listener.onExpandToggleRequested();
        });
        searchBtn.setOnClickListener(v -> toggleSearchBar());
        root.findViewById(R.id.lr_editor_search_close).setOnClickListener(v -> hideSearchBar());
        root.findViewById(R.id.lr_editor_search_next).setOnClickListener(v -> navigateSearch(true));
        root.findViewById(R.id.lr_editor_search_prev).setOnClickListener(v -> navigateSearch(false));
        moreBtn.setOnClickListener(this::showOverflowMenu);
        root.findViewById(R.id.lr_editor_info_btn).setOnClickListener(v -> {
            String msg = stateManager.isReadOnlyProject()
                    ? context.getString(R.string.wp_lc_readonly_notice)
                    : context.getString(R.string.wp_lc_workspace_help_msg);
            feedback(msg);
        });

        setupSearchInput();
    }

    // The LiveReload layout has no bottom bar, so feedback is unanchored.
    // The root context is the hosting activity; unwrap defensively and
    // stay silent when no live activity can be resolved.
    private void feedback(CharSequence message) {
        Activity activity = asActivity(context);
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, null);
    }

    private static Activity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    public void setListener(EditorEventsListener listener) {
        this.listener = listener;
    }

    public CodeEditor getCodeEditor() {
        return editor;
    }

    public void displayBuffer(WorkspaceStateManager.FileBufferState buffer) {
        if (buffer == null) {
            suppressTextCallbacks = true;
            try {
                editor.setText("");
                editorTitle.setText(R.string.wp_lc_code_editor_title);
                footerLang.setText("TEXT");
                footerCursor.setText(context.getString(R.string.wp_lc_cursor_pos, 1, 0));
            } finally {
                suppressTextCallbacks = false;
            }
            refreshTabs();
            refreshSaveIconTint();
            return;
        }

        // Persist outgoing tab's exact selection & scroll offset before switching
        saveActiveViewportState();

        final int savedLeftLine;
        final int savedLeftCol;
        final int savedRightLine;
        final int savedRightCol;
        final int savedScrollX = buffer.scrollX;
        final int savedScrollY = buffer.scrollY;
        final boolean hasSavedScroll = buffer.hasSavedViewportState;

        suppressTextCallbacks = true;
        try {
            applyLanguageForPath(buffer.relativePath);
            editor.setText(buffer.content);
            int lineCount = editor.getLineCount();
            int maxLineIdx = Math.max(0, lineCount - 1);

            savedLeftLine = Math.max(0, Math.min(buffer.cursorLine, maxLineIdx));
            int maxLeftCol = editor.getText().getColumnCount(savedLeftLine);
            savedLeftCol = Math.max(0, Math.min(buffer.cursorColumn, maxLeftCol));

            savedRightLine = Math.max(0, Math.min(buffer.cursorRightLine, maxLineIdx));
            int maxRightCol = editor.getText().getColumnCount(savedRightLine);
            savedRightCol = Math.max(0, Math.min(buffer.cursorRightColumn, maxRightCol));

            manualScrollPaused = false;
            editor.getProps().adjustToSelectionOnResize = true;
            editor.setSelectionRegion(
                    savedLeftLine, savedLeftCol,
                    savedRightLine, savedRightCol,
                    false,
                    SelectionChangeEvent.CAUSE_UNKNOWN);
            updateTitleAndFooter(buffer, savedLeftLine + 1, savedLeftCol);
        } finally {
            suppressTextCallbacks = false;
        }

        editor.post(() -> {
            if (hasSavedScroll) {
                restoreScrollOffsets(savedScrollX, savedScrollY);
            } else {
                ensurePositionComfortablyVisible(savedRightLine, savedRightCol);
            }
        });

        refreshTabs();
        refreshSaveIconTint();
        scrollTabIntoView(buffer.relativePath);
    }

    public void jumpToLocation(int line1Based, int column0Based) {
        int lineCount = editor.getLineCount();
        if (lineCount <= 0) return;
        int line0 = Math.max(0, Math.min(line1Based - 1, lineCount - 1));
        int maxCol = editor.getText().getColumnCount(line0);
        int col = Math.max(0, Math.min(column0Based, maxCol));

        manualScrollPaused = false;
        editor.getProps().adjustToSelectionOnResize = true;
        editor.setSelection(line0, col, true);
        editor.requestFocus();
        updateCursorFooter(line0 + 1, col);
        scheduleComfortableCursorCheck();
    }

    public void onViewportResized(boolean keyboardOpen) {
        if (keyboardOpen && !manualScrollPaused) {
            scheduleComfortableCursorCheck();
        }
    }

    public void saveActiveViewportState() {
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active == null) return;
        Cursor c = editor.getCursor();
        stateManager.updateViewportState(
                active.relativePath,
                c.getLeftLine(), c.getLeftColumn(),
                c.getRightLine(), c.getRightColumn(),
                editor.getOffsetX(), editor.getOffsetY());
    }

    /**
     * Re-applies the active buffer's exact selection and scroll position after the editor card
     * transitions from GONE back to VISIBLE without altering text, undo history, or tabs.
     */
    public void restoreActiveViewportAfterShow() {
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active == null) return;
        final int targetScrollX = active.scrollX;
        final int targetScrollY = active.scrollY;
        final boolean hasSaved = active.hasSavedViewportState;
        editor.post(() -> {
            if (!editor.isShown()) return;
            if (hasSaved) {
                restoreScrollOffsets(targetScrollX, targetScrollY);
            }
            refreshTabs();
            refreshSaveIconTint();
        });
    }

    public void refreshTabs() {
        tabsAdapter.notifyDataSetChanged();
    }

    public void updateHeaderMode(WorkspaceStateManager.PanelMode mode) {
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (mode == WorkspaceStateManager.PanelMode.EDITOR_EXPANDED && active != null) {
            editorTitle.setText(active.displayName);
        } else {
            editorTitle.setText(active != null
                    ? active.displayName
                    : context.getString(R.string.wp_lc_code_editor_title));
        }
    }

    public void refreshSaveIconTint() {
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        boolean dirty = active != null && active.dirty;
        int attr = dirty
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant;
        ImageViewCompat.setImageTintList(saveBtn, ColorStateList.valueOf(resolveThemeColor(attr)));
    }

    public void release() {
        editor.removeCallbacks(ensureCursorRunnable);
        editor.removeCallbacks(showSoftKeyboardRunnable);
        try {
            editor.release();
        } catch (Exception ignored) {
        }
    }

    private void configureEditor() {
        editor.setFocusable(true);
        editor.setFocusableInTouchMode(true);
        editor.setEditable(true);
        editor.setSoftKeyboardEnabled(true);
        // Always allow the on-screen keyboard on tap even on emulators/devices where
        // Configuration.keyboard != KEYBOARD_NOKEYS causes Sora to suppress soft input.
        editor.setDisableSoftKbdIfHardKbdAvailable(false);

        editor.setLineNumberEnabled(true);
        editor.setTabWidth(2);
        editor.setTextSize(13f);
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setTypefaceLineNumber(Typeface.MONOSPACE);
        editor.setWordwrap(stateManager.isWordWrapEnabled());
        editor.setPinLineNumber(true);
        editor.setHighlightCurrentLine(true);

        DirectAccessProps props = editor.getProps();
        props.adjustToSelectionOnResize = true;
        props.awareScrollbarWhenAdjust = true;
        props.scrollFling = true;
        props.enhancedHomeAndEnd = true;
        props.moveSelectionToFirstForKeyboard = false;

        applyColorScheme();

        editor.subscribeEvent(ClickEvent.class, (event, unsubscribe) -> ensureSoftKeyboardOpen());

        // Listen to Sora's native ScrollEvent to respect manual inspection scrolling
        editor.subscribeEvent(ScrollEvent.class, (event, unsubscribe) -> {
            if (suppressTextCallbacks) return;
            int cause = event.getCause();
            if (cause == ScrollEvent.CAUSE_USER_DRAG || cause == ScrollEvent.CAUSE_USER_FLING) {
                manualScrollPaused = true;
                editor.getProps().adjustToSelectionOnResize = false;
            }
            WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
            if (active != null) {
                stateManager.updateScroll(active.relativePath, event.getEndX(), event.getEndY());
            }
        });

        editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
            if (suppressTextCallbacks) return;
            manualScrollPaused = false;
            editor.getProps().adjustToSelectionOnResize = true;

            WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
            if (active == null) return;
            String updated = editor.getText().toString();
            stateManager.updateBufferContent(active.relativePath, updated);
            Cursor c = editor.getCursor();
            stateManager.updateViewportState(
                    active.relativePath,
                    c.getLeftLine(), c.getLeftColumn(),
                    c.getRightLine(), c.getRightColumn(),
                    editor.getOffsetX(), editor.getOffsetY());
            refreshSaveIconTint();
            refreshTabs();
            scheduleComfortableCursorCheck();
            if (listener != null) {
                listener.onContentEdited(active.relativePath, updated);
            }
        });

        editor.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> {
            Cursor c = editor.getCursor();
            int line1 = c.getLeftLine() + 1;
            int col0 = c.getLeftColumn();
            updateCursorFooter(line1, col0);
            if (suppressTextCallbacks) return;

            WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
            if (active != null) {
                stateManager.updateViewportState(
                        active.relativePath,
                        c.getLeftLine(), col0,
                        c.getRightLine(), c.getRightColumn(),
                        editor.getOffsetX(), editor.getOffsetY());
            }

            if (event.getCause() != SelectionChangeEvent.CAUSE_UNKNOWN) {
                manualScrollPaused = false;
                editor.getProps().adjustToSelectionOnResize = true;

                CharPosition activePos = resolveMovingCaretEndpoint(event, c);
                scheduleComfortableCursorCheckFor(activePos.line, activePos.column);
            }

            if (active != null && listener != null) {
                listener.onCursorMoved(active.relativePath, line1, col0);
            }
        });
    }

    private static CharPosition resolveMovingCaretEndpoint(SelectionChangeEvent event, Cursor fallbackCursor) {
        CharPosition right = event.getRight();
        CharPosition left = event.getLeft();
        if (!event.isSelected()) {
            return left != null ? left : fallbackCursor.left();
        }
        CharPosition oldLeft = event.getOldLeft();
        if (oldLeft != null && left != null
                && (left.line != oldLeft.line || left.column != oldLeft.column)) {
            return left;
        }
        return right != null ? right : fallbackCursor.right();
    }

    private void ensureSoftKeyboardOpen() {
        if (!editor.isEditable() || !editor.isEnabled()) return;
        editor.setDisableSoftKbdIfHardKbdAvailable(false);
        editor.setSoftKeyboardEnabled(true);
        if (!editor.isFocused()) {
            if (editor.isInTouchMode()) {
                editor.requestFocusFromTouch();
            } else {
                editor.requestFocus();
            }
        }
        editor.removeCallbacks(showSoftKeyboardRunnable);
        editor.post(showSoftKeyboardRunnable);
    }

    private void showSoftKeyboardNow() {
        if (!editor.isAttachedToWindow() || !editor.isShown()
                || !editor.isEditable() || !editor.isEnabled()) {
            return;
        }
        if (!editor.isFocused()) {
            if (editor.isInTouchMode()) {
                editor.requestFocusFromTouch();
            } else {
                editor.requestFocus();
            }
        }
        editor.showSoftInput();
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void scheduleComfortableCursorCheck() {
        editor.removeCallbacks(ensureCursorRunnable);
        editor.post(ensureCursorRunnable);
    }

    private void scheduleComfortableCursorCheckFor(int line0Based, int col0Based) {
        editor.removeCallbacks(ensureCursorRunnable);
        editor.post(() -> {
            if (!manualScrollPaused) {
                ensurePositionComfortablyVisible(line0Based, col0Based);
            }
        });
    }

    private void ensureActiveCaretComfortablyVisibleNow() {
        if (manualScrollPaused) return;
        Cursor c = editor.getCursor();
        ensurePositionComfortablyVisible(c.getRightLine(), c.getRightColumn());
    }

    /**
     * Checks against Sora's native layout coordinates whether the target caret position is already
     * inside comfortable viewport bounds. Only scrolls minimally via Sora's native scrolling APIs
     * when the caret actually steps outside those bounds, preserving horizontal scroll when valid.
     */
    private void ensurePositionComfortablyVisible(int line0Based, int col0Based) {
        int lineCount = editor.getLineCount();
        if (lineCount <= 0 || editor.getHeight() <= 0 || editor.getWidth() <= 0) return;

        int safeLine = Math.max(0, Math.min(line0Based, lineCount - 1));
        int maxCol = editor.getText().getColumnCount(safeLine);
        int safeCol = Math.max(0, Math.min(col0Based, maxCol));

        float[] layoutOffset;
        try {
            layoutOffset = editor.getLayout().getCharLayoutOffset(safeLine, safeCol);
        } catch (Exception ignored) {
            return;
        }
        if (layoutOffset == null || layoutOffset.length < 2) return;

        int rowH = Math.max(1, editor.getRowHeight());
        int viewH = editor.getHeight();
        int viewW = editor.getWidth();
        int curY = editor.getOffsetY();
        int curX = editor.getOffsetX();

        float rowBottom = layoutOffset[0];
        float rowTop = rowBottom - rowH;
        float charX = layoutOffset[1] + editor.measureTextRegionOffset();

        float density = context.getResources().getDisplayMetrics().density;
        float verticalMargin = (viewH >= 5 * rowH) ? rowH : Math.max(4f * density, rowH * 0.35f);

        float gutterOffset = editor.isLineNumberEnabled() ? editor.measureTextRegionOffset() : 0f;
        float visibleLeftX = curX + gutterOffset + (4f * density);
        float visibleRightX = curX + viewW - Math.min(viewW * 0.10f, 20f * density);

        boolean verticallyComfortable = (rowTop >= curY + verticalMargin)
                && (rowBottom <= curY + viewH - verticalMargin);
        boolean horizontallyComfortable = (charX >= visibleLeftX) && (charX <= visibleRightX);

        if (verticallyComfortable && horizontallyComfortable) {
            return;
        }

        if (!horizontallyComfortable) {
            // Let Sora's native scroller handle horizontal + vertical framing accurately
            editor.ensurePositionVisible(safeLine, safeCol);
            // If bottom still ended up tight against bottom edge, nudge gently upward with margin
            editor.post(() -> applyGentleVerticalMarginIfNeeded(safeLine, safeCol));
        } else {
            // Preserve current horizontal offset completely; scroll vertically by minimal delta only
            float deltaY = 0f;
            if (rowTop < curY + verticalMargin) {
                deltaY = rowTop - (curY + verticalMargin);
            } else if (rowBottom > curY + viewH - verticalMargin) {
                deltaY = rowBottom - (curY + viewH - verticalMargin);
            }
            if (Math.abs(deltaY) >= 1f) {
                editor.getEventHandler().scrollBy(0f, deltaY, true);
            }
        }
    }

    private void applyGentleVerticalMarginIfNeeded(int line0Based, int col0Based) {
        if (manualScrollPaused || editor.getHeight() <= 0) return;
        try {
            float[] layoutOffset = editor.getLayout().getCharLayoutOffset(line0Based, col0Based);
            if (layoutOffset == null || layoutOffset.length < 2) return;
            int rowH = Math.max(1, editor.getRowHeight());
            int viewH = editor.getHeight();
            int curY = editor.getOffsetY();
            float density = context.getResources().getDisplayMetrics().density;
            float verticalMargin = (viewH >= 5 * rowH) ? (rowH * 0.65f) : Math.max(3f * density, rowH * 0.25f);
            float rowBottom = layoutOffset[0];
            float deltaY = rowBottom - (curY + viewH - verticalMargin);
            if (deltaY > 1f) {
                editor.getEventHandler().scrollBy(0f, deltaY, true);
            }
        } catch (Exception ignored) {
        }
    }

    private void restoreScrollOffsets(int targetX, int targetY) {
        int clampedX = Math.max(0, Math.min(targetX, editor.getScrollMaxX()));
        int clampedY = Math.max(0, Math.min(targetY, editor.getScrollMaxY()));
        int dx = clampedX - editor.getOffsetX();
        int dy = clampedY - editor.getOffsetY();
        if (dx != 0 || dy != 0) {
            editor.getEventHandler().scrollBy(dx, dy, false);
        }
    }

    private void applyLanguageForPath(String relPath) {
        WorkspaceStateManager.LangType langType = WorkspaceStateManager.detectLanguage(relPath);
        String scope = langType.textMateScope == null ? "" : langType.textMateScope;
        if (scope.equals(currentSyntaxScope)) return;
        currentSyntaxScope = scope;

        if (scope.isEmpty()) {
            editor.setEditorLanguage(new EmptyLanguage());
            applyColorScheme();
            return;
        }
        try {
            ensureTextMateReady(context.getApplicationContext());
            TextMateLanguage lang = TextMateLanguage.create(scope, GrammarRegistry.getInstance(), true);
            editor.setEditorLanguage(lang);
            applyColorScheme();
        } catch (Exception ignored) {
            editor.setEditorLanguage(new EmptyLanguage());
        }
    }

    private void applyColorScheme() {
        try {
            ensureTextMateReady(context.getApplicationContext());
            TextMateColorScheme scheme = TextMateColorScheme.create(
                    io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry.getInstance());
            scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, 0x458B5CF6);
            int bg = resolveThemeColor(com.google.android.material.R.attr.colorSurfaceContainerLowest);
            if (bg != 0) {
                scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, bg);
                scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, bg);
            }
            editor.setColorScheme(scheme);
        } catch (Exception ignored) {
        }
    }

    private static void ensureTextMateReady(Context appContext) {
        synchronized (TM_LOCK) {
            if (!tmProviderRegistered) {
                FileProviderRegistry.getInstance().addFileProvider(new AssetsFileResolver(appContext.getAssets()));
                tmProviderRegistered = true;
            }
            String themeName = resolveEditorThemeAssetName(appContext);
            try {
                IThemeSource themeSource = IThemeSource.fromInputStream(
                        appContext.getAssets().open("themes/" + themeName), themeName, null);
                io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry tmThemeReg =
                        io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry.getInstance();
                tmThemeReg.loadTheme(themeSource);
                tmThemeReg.setTheme(themeName);
            } catch (Exception ignored) {
            }
            if (!tmGrammarsLoaded) {
                GrammarRegistry.getInstance().loadGrammars("languages.json");
                tmGrammarsLoaded = true;
            }
        }
    }

    private static String resolveEditorThemeAssetName(Context ctx) {
        try {
            String pluginId = ThemeRegistry.appliedBaseId(ctx);
            if (pluginId != null) {
                int nightMode = ThemeRegistry.modeFor(ctx, pluginId);
                if (nightMode == AppCompatDelegate.MODE_NIGHT_YES) return "dark.json";
                if (nightMode == AppCompatDelegate.MODE_NIGHT_NO) return "light.json";
            }
        } catch (Exception ignored) {
        }
        boolean dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        return dark ? "dark.json" : "light.json";
    }

    private void buildQuickSymbolToolbar() {
        symbolBar.removeAllViews();
        float density = context.getResources().getDisplayMetrics().density;
        int btnPadH = (int) (9 * density);
        int textColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface);

        TextView undoBtn = makeSymbolChip("↶", textColor, btnPadH);
        undoBtn.setContentDescription(context.getString(R.string.undo));
        undoBtn.setOnClickListener(v -> {
            if (editor.canUndo()) {
                manualScrollPaused = false;
                editor.undo();
            }
        });
        symbolBar.addView(undoBtn);

        TextView redoBtn = makeSymbolChip("↷", textColor, btnPadH);
        redoBtn.setContentDescription(context.getString(R.string.redo));
        redoBtn.setOnClickListener(v -> {
            if (editor.canRedo()) {
                manualScrollPaused = false;
                editor.redo();
            }
        });
        symbolBar.addView(redoBtn);

        for (String sym : QUICK_SYMBOLS) {
            TextView chip = makeSymbolChip(sym, textColor, btnPadH);
            chip.setOnClickListener(v -> {
                manualScrollPaused = false;
                String textToInsert = "⇥".equals(sym) ? "  " : sym;
                editor.commitText(textToInsert, false, false);
                editor.requestFocus();
            });
            symbolBar.addView(chip);
        }
    }

    private TextView makeSymbolChip(String label, int textColor, int padH) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(padH, 0, padH, 0);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setMinHeight((int) (48 * context.getResources().getDisplayMetrics().density));
        tv.setBackgroundResource(R.drawable.rounded_corner_ripple);
        return tv;
    }

    private void setupSearchInput() {
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                runSearch(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                navigateSearch(true);
                return true;
            }
            return false;
        });
    }

    private void toggleSearchBar() {
        if (searchBar.getVisibility() == View.VISIBLE) {
            hideSearchBar();
        } else {
            searchBar.setVisibility(View.VISIBLE);
            View searchBtn = rootView.findViewById(R.id.lr_editor_search_btn);
            if (searchBtn != null) {
                String closeLabel = context.getString(R.string.wp_lc_close_search);
                searchBtn.setContentDescription(closeLabel);
                TooltipCompat.setTooltipText(searchBtn, closeLabel);
            }
            searchInput.requestFocus();
            String q = searchInput.getText().toString();
            if (!q.isEmpty()) runSearch(q);
            if (listener != null) listener.onSearchVisibilityChanged(true);
        }
    }

    private void hideSearchBar() {
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (!query.isEmpty()) {
            ServiceLocator.get().searchHistoryPrefs()
                    .push(SearchHistoryPrefsPort.KEY_LIVE_EDITOR_SEARCH, query);
        }
        searchInput.clearFocus();
        searchBar.setVisibility(View.GONE);
        View searchBtn = rootView.findViewById(R.id.lr_editor_search_btn);
        if (searchBtn != null) {
            String hintLabel = context.getString(R.string.wp_lc_search_code_hint);
            searchBtn.setContentDescription(hintLabel);
            TooltipCompat.setTooltipText(searchBtn, hintLabel);
        }
        try {
            editor.getSearcher().stopSearch();
        } catch (Exception ignored) {
        }
        editor.requestFocus();
        if (listener != null) listener.onSearchVisibilityChanged(false);
    }

    private void runSearch(String query) {
        try {
            EditorSearcher searcher = editor.getSearcher();
            if (query == null || query.isEmpty()) {
                searcher.stopSearch();
            } else {
                manualScrollPaused = false;
                searcher.setCyclicJumping(true);
                searcher.search(query, new EditorSearcher.SearchOptions(EditorSearcher.SearchOptions.TYPE_NORMAL, true));
            }
        } catch (Exception ignored) {
        }
    }

    private void navigateSearch(boolean next) {
        try {
            EditorSearcher searcher = editor.getSearcher();
            if (!searcher.hasQuery()) return;
            manualScrollPaused = false;
            if (next) searcher.gotoNext();
            else searcher.gotoPrevious();
            scheduleComfortableCursorCheck();
        } catch (Exception ignored) {
        }
    }

    private void showOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.wp_lc_save_file);
            menu.add(0, 2, 1, R.string.wp_lc_save_all);
            menu.add(0, 3, 2, R.string.wp_lc_format_code);
            menu.add(0, 4, 3, R.string.wp_lc_toggle_wrap)
                    .setCheckable(true)
                    .setChecked(stateManager.isWordWrapEnabled());
            menu.add(0, 5, 4, R.string.undo);
            menu.add(0, 6, 5, R.string.redo);
        }, item -> {
            switch (item.getItemId()) {
                case 1 -> { if (listener != null) listener.onSaveActiveRequested(); return true; }
                case 2 -> { if (listener != null) listener.onSaveAllRequested(); return true; }
                case 3 -> { autoIndentActiveCode(); return true; }
                case 4 -> {
                    boolean next = !stateManager.isWordWrapEnabled();
                    stateManager.setWordWrapEnabled(next);
                    editor.setWordwrap(next);
                    return true;
                }
                case 5 -> {
                    if (editor.canUndo()) {
                        manualScrollPaused = false;
                        editor.undo();
                    }
                    return true;
                }
                case 6 -> {
                    if (editor.canRedo()) {
                        manualScrollPaused = false;
                        editor.redo();
                    }
                    return true;
                }
                default -> { return false; }
            }
        });
    }

    private void autoIndentActiveCode() {
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active == null) return;
        String src = editor.getText().toString();
        String[] lines = src.split("\n", -1);
        StringBuilder out = new StringBuilder(src.length() + 64);
        int indent = 0;
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(active.relativePath);
        boolean braceLang = (lang == WorkspaceStateManager.LangType.CSS
                || lang == WorkspaceStateManager.LangType.JS
                || lang == WorkspaceStateManager.LangType.JSON);

        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (braceLang) {
                if (trimmed.startsWith("}") || trimmed.startsWith("]")) {
                    indent = Math.max(0, indent - 1);
                }
                if (!trimmed.isEmpty()) {
                    for (int k = 0; k < indent; k++) out.append("  ");
                    out.append(trimmed);
                }
                if (trimmed.endsWith("{") || trimmed.endsWith("[")) {
                    indent++;
                }
            } else {
                if (trimmed.startsWith("</") || trimmed.startsWith("}")) {
                    indent = Math.max(0, indent - 1);
                }
                if (!trimmed.isEmpty()) {
                    for (int k = 0; k < indent; k++) out.append("  ");
                    out.append(trimmed);
                }
                String lower = trimmed.toLowerCase(Locale.ROOT);
                boolean isOpeningTag = lower.startsWith("<")
                        && !lower.startsWith("</")
                        && !lower.startsWith("<!")
                        && !lower.startsWith("<?")
                        && !lower.endsWith("/>")
                        && !lower.contains("</")
                        && !lower.matches("^<(meta|link|img|br|hr|input|source|wbr|col|embed|param|track|area|base)\\b.*");
                if (isOpeningTag || trimmed.endsWith("{")) {
                    indent++;
                }
            }
            if (i + 1 < lines.length) out.append('\n');
        }

        String formatted = out.toString();
        if (!formatted.equals(src)) {
            manualScrollPaused = false;
            editor.setText(formatted);
        }
    }

    private void updateTitleAndFooter(WorkspaceStateManager.FileBufferState buffer, int line1Based, int col0Based) {
        updateHeaderMode(stateManager.getPanelMode());
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(buffer.relativePath);
        footerLang.setText(lang.badge);
        footerEncoding.setText(stateManager.isReadOnlyProject() ? "UTF-8 · R/O" : "UTF-8");
        updateCursorFooter(line1Based, col0Based);
    }

    private void updateCursorFooter(int line1Based, int col0Based) {
        footerCursor.setText(context.getString(R.string.wp_lc_cursor_pos, line1Based, col0Based));
    }

    private void scrollTabIntoView(String relPath) {
        List<String> tabs = stateManager.getOpenTabs();
        int idx = tabs.indexOf(relPath);
        if (idx >= 0) {
            tabsRecycler.post(() -> tabsRecycler.smoothScrollToPosition(idx));
        }
    }

    private int resolveThemeColor(int attr) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            return tv.data;
        }
        return Color.LTGRAY;
    }

    private final class TabsAdapter extends RecyclerView.Adapter<TabVH> {
        @NonNull
        @Override
        public TabVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_live_editor_tab, parent, false);
            return new TabVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull TabVH holder, int position) {
            List<String> tabs = stateManager.getOpenTabs();
            String relPath = tabs.get(position);
            WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(relPath);
            boolean active = relPath.equals(stateManager.getActiveFilePath());
            boolean dirty = buf != null && buf.dirty;

            holder.title.setText(buf != null ? buf.displayName : relPath);
            holder.dirtyDot.setVisibility(dirty ? View.VISIBLE : View.GONE);

            if (active) {
                holder.root.setBackgroundColor(resolveThemeColor(com.google.android.material.R.attr.colorPrimaryContainer));
                holder.title.setTextColor(resolveThemeColor(com.google.android.material.R.attr.colorOnPrimaryContainer));
                holder.title.setTypeface(null, Typeface.BOLD);
            } else {
                holder.root.setBackgroundColor(Color.TRANSPARENT);
                holder.title.setTextColor(resolveThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
                holder.title.setTypeface(null, Typeface.NORMAL);
            }

            holder.root.setOnClickListener(v -> {
                if (listener != null) listener.onTabSelected(relPath);
            });
            holder.closeBtn.setVisibility(tabs.size() > 1 ? View.VISIBLE : View.GONE);
            holder.closeBtn.setOnClickListener(v -> {
                if (listener != null) listener.onTabCloseRequested(relPath);
            });
        }

        @Override
        public int getItemCount() {
            return stateManager.getOpenTabs().size();
        }
    }

    private static final class TabVH extends RecyclerView.ViewHolder {
        final View root;
        final View dirtyDot;
        final TextView title;
        final ImageButton closeBtn;

        TabVH(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.tab_root);
            dirtyDot = itemView.findViewById(R.id.tab_dirty_dot);
            title = itemView.findViewById(R.id.tab_title);
            closeBtn = itemView.findViewById(R.id.tab_close);
        }
    }
}
