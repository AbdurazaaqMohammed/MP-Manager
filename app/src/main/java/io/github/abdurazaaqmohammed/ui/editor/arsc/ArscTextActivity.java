package io.github.abdurazaaqmohammed.ui.editor.arsc;

import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.ui.common.util.ToolbarTitlePopup;
import io.github.abdurazaaqmohammed.ui.common.views.MyDrawerLayout;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.EditorKeyEvent;
import io.github.rosemoe.sora.event.ScrollEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class ArscTextActivity extends BaseActivity {

    private static final class Session {
        final ArscDataPort data;
        TypeBlock block;
        final SpecTypePair typeInfo;
        String title;
        final String highlight;
        EditorSession editorSession;

        Session(ArscDataPort data, TypeBlock block, SpecTypePair typeInfo, String title, String highlight) {
            this.data = data;
            this.block = block;
            this.typeInfo = typeInfo;
            this.title = title;
            this.highlight = highlight;
        }
    }
    private static final Map<String, Session> sessions = new HashMap<>();

    public static Intent createIntent(Context context, ArscDataPort data,
                               TypeBlock block, String title, String highlight) {
        String key = UUID.randomUUID().toString();
        sessions.put(key, new Session(data, block, null, title, highlight));
        return new Intent(context, ArscTextActivity.class).putExtra("arscTextSession", key);
    }

    public static Intent createTypeInfoIntent(Context context, ArscDataPort data, SpecTypePair spec, String title) {
        String key = UUID.randomUUID().toString();
        sessions.put(key, new Session(data, null, spec, title, null));
        return new Intent(context, ArscTextActivity.class).putExtra("arscTextSession", key);
    }

    public static void discardSession(Intent intent) {
        if (intent == null) return;
        String key = intent.getStringExtra("arscTextSession");
        if (key != null) {
            Session removed = sessions.remove(key);
            if (removed != null && removed.editorSession != null) {
                removed.editorSession.close();
                removed.editorSession = null;
            }
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private Session session;
    private ArscDataPort data;
    private TypeBlock block;
    private SpecTypePair typeInfo;
    private MaterialToolbar toolbar;
    private MyDrawerLayout drawerLayout;
    private LinearLayout drawerPanel;
    private MaterialToolbar drawerToolbar;
    private ApkEditorSwitcher.DrawerSwitchRow drawerDexRowHolder;
    private ApkEditorSwitcher.DrawerSwitchRow drawerArscRowHolder;
    private View drawerDexRow;
    private ApkEditorSwitcher.Target dexSwitchTarget;
    private ToolbarTitlePopup titlePopup;
    private UnifiedEditorFragment fragment;
    private ImageButton btnUndo;
    private ImageButton btnRedo;
    private ImageButton btnEdit;
    private ImageButton btnFile;
    private boolean applied;
    private boolean bufferDirty;
    private boolean loadingText;
    private boolean applyingText;
    private boolean textReady;
    private int editVersion;
    private int loadToken;
    private String currentHighlight;
    private PopupWindow idPopup;
    private final Handler selHandler = AppExecutors.mainHandler();
    private final Runnable undoRedoSync = this::updateUndoRedo;
    private boolean menuSubscribed;

    private ImageButton barButton(int icon, String desc) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setContentDescription(desc);
        int size = (int) (48 * getResources().getDisplayMetrics().density + 0.5f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, ViewGroup.LayoutParams.MATCH_PARENT);
        b.setLayoutParams(params);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        return b;
    }

    private void updateUndoRedo() {
        try {
            if (btnUndo == null || btnRedo == null || fragment == null) return;
            if (fragment.editorSession() != null) {
                btnUndo.setEnabled(fragment.canUndoFromBusiness());
                btnRedo.setEnabled(fragment.canRedoFromBusiness());
            } else if (fragment.getEditor() != null) {
                btnUndo.setEnabled(fragment.getEditor().canUndo());
                btnRedo.setEnabled(fragment.getEditor().canRedo());
            }
        } catch (Exception ignored) {
        }
    }

    private EditorSession sessionFor(Session s, String initialText) {
        return sessionFor(s, initialText, false);
    }

    private EditorSession sessionFor(Session s, String initialText, boolean dirtyBaseline) {
        EditorSession created = ServiceLocator.get().editorSessionFactory().create(
                new DocumentId("arsc:" + getIntent().getStringExtra("arscTextSession")),
                initialText != null ? initialText : "");
        if (dirtyBaseline) created.document().noteOutOfHistoryChange();
        EditorSession previous = s.editorSession;
        s.editorSession = created;
        if (previous != null) previous.close();
        return created;
    }

    private void undoFromSession() {
        try {
            if (fragment == null) return;
            if (fragment.editorSession() != null) {
                if (fragment.undoFromBusiness()) {
                    editVersion++;
                    syncSessionDirty();
                }
            } else if (fragment.getEditor() != null && fragment.getEditor().canUndo()) {
                fragment.getEditor().undo();
            }
        } catch (Exception ignored) {
        }
        updateUndoRedo();
    }

    private void redoFromSession() {
        try {
            if (fragment == null) return;
            if (fragment.editorSession() != null) {
                if (fragment.redoFromBusiness()) {
                    editVersion++;
                    syncSessionDirty();
                }
            } else if (fragment.getEditor() != null && fragment.getEditor().canRedo()) {
                fragment.getEditor().redo();
            }
        } catch (Exception ignored) {
        }
        updateUndoRedo();
    }

    private void syncSessionDirty() {
        EditorSession es = fragment != null ? fragment.editorSession() : null;
        if (es == null && session != null) es = session.editorSession;
        if (es != null) bufferDirty = es.document().isDirty();
    }

    @Override
    protected void onThemeChanged() {
        // ARSC edits remain in the live fragment until Apply, so never recreate it for a theme.
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyInPlace(this);
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyEditorChrome(this);
        applyDrawerThemeColors();
        if (titlePopup != null) titlePopup.dismiss();
        if (fragment != null) fragment.applyThemeInPlace();
    }

    private void applyDrawerThemeColors() {
        int onSurface = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK);
        int surfaceColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSurface, android.graphics.Color.WHITE);
        int selectedBg = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSecondaryContainer, surfaceColor);
        int selectedColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorPrimary, onSurface);
        if (toolbar != null && toolbar.getNavigationIcon() != null) {
            Drawable wrapped = DrawableCompat.wrap(toolbar.getNavigationIcon().mutate());
            DrawableCompat.setTint(wrapped, onSurface);
            toolbar.setNavigationIcon(wrapped);
        }
        if (drawerPanel != null) drawerPanel.setBackgroundColor(surfaceColor);
        if (drawerToolbar != null) {
            drawerToolbar.setBackgroundColor(surfaceColor);
            drawerToolbar.setTitleTextColor(onSurface);
        }
        if (drawerDexRowHolder != null) {
            drawerDexRowHolder.root.setBackgroundColor(surfaceColor);
            drawerDexRowHolder.title.setTextColor(onSurface);
            drawerDexRowHolder.icon.setImageTintList(android.content.res.ColorStateList.valueOf(onSurface));
        }
        if (drawerArscRowHolder != null) {
            drawerArscRowHolder.root.setBackgroundColor(selectedBg);
            drawerArscRowHolder.title.setTextColor(selectedColor);
            drawerArscRowHolder.icon.setImageTintList(android.content.res.ColorStateList.valueOf(selectedColor));
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = sessions.get(getIntent().getStringExtra("arscTextSession"));
        if (session == null) { finish(); return; }
        data = session.data;
        block = session.block;
        typeInfo = session.typeInfo;
        final String title = session.title;
        final String highlight = session.highlight;
        if (data == null || (block == null && typeInfo == null)) {
            finish();
            return;
        }
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(title == null ? "Text" : title);
        toolbar.setSubtitle(data.arscFile() == null ? "" : data.arscFile().getName());
        int onSurface = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK);
        int surfaceColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSurface, android.graphics.Color.WHITE);
        int selectedBg = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSecondaryContainer, surfaceColor);
        int selectedColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorPrimary, onSurface);
        Drawable nav = ContextCompat.getDrawable(this, R.drawable.baseline_menu_24);
        if (nav != null) {
            Drawable wrapped = DrawableCompat.wrap(nav.mutate());
            DrawableCompat.setTint(wrapped, onSurface);
            toolbar.setNavigationIcon(wrapped);
        }
        toolbar.setNavigationOnClickListener(v -> {
            if (drawerLayout != null) drawerLayout.openDrawer(GravityCompat.START);
        });
        titlePopup = ToolbarTitlePopup.attach(this, toolbar, () -> toolbar.getTitle());
        LinearLayout barButtons = new LinearLayout(this);
        barButtons.setOrientation(LinearLayout.HORIZONTAL);
        barButtons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btnUndo = barButton(R.drawable.undo_24px, "Undo");
        btnUndo.setEnabled(false);
        btnUndo.setOnClickListener(v -> undoFromSession());
        btnRedo = barButton(R.drawable.undo_24px, "Redo");
        btnRedo.setScaleX(-1f);
        btnRedo.setEnabled(false);
        btnRedo.setOnClickListener(v -> redoFromSession());
        ImageButton btnSave = barButton(R.drawable.save_24px, "Save");
        btnSave.setOnClickListener(v -> applyText(null));
        btnEdit = barButton(R.drawable.edit_24px, "Edit");
        btnEdit.setOnClickListener(v -> {
            try {
                if (fragment != null) fragment.showEditMenu(btnEdit);
            } catch (Exception ignored) {
            }
        });
        btnFile = barButton(R.drawable.baseline_more_vert_24, "File options");
        btnFile.setOnClickListener(v -> {
            try {
                if (fragment != null) fragment.showFileMenu(btnFile);
            } catch (Exception ignored) {
            }
        });
        btnFile.setOnLongClickListener(v -> {
            MinimizedEditors.minimize(this, getMinimizeTitle());
            return true;
        });
        barButtons.addView(btnUndo);
        barButtons.addView(btnRedo);
        barButtons.addView(btnSave);
        barButtons.addView(btnEdit);
        barButtons.addView(btnFile);
        toolbar.addView(barButtons, new MaterialToolbar.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
        main.addView(toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout holder = new FrameLayout(this);
        holder.setId(R.id.arsc_text_editor_container);
        main.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        drawerLayout = new MyDrawerLayout(this);
        drawerLayout.addView(main, new DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(surfaceColor);
        drawerPanel.setClickable(true);
        DrawerLayout.LayoutParams drawerLp = new DrawerLayout.LayoutParams(
                dp(280), ViewGroup.LayoutParams.MATCH_PARENT);
        drawerLp.gravity = GravityCompat.START;

        drawerToolbar = new MaterialToolbar(this);
        drawerToolbar.setBackgroundColor(surfaceColor);
        drawerToolbar.setTitle(R.string.arsc_editor_plus);
        TypedValue actionBarTv = new TypedValue();
        int actionBarHeight = getTheme().resolveAttribute(android.R.attr.actionBarSize, actionBarTv, true)
                ? TypedValue.complexToDimensionPixelSize(actionBarTv.data, getResources().getDisplayMetrics())
                : dp(56);
        drawerPanel.addView(drawerToolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actionBarHeight));

        drawerDexRowHolder = ApkEditorSwitcher.buildDrawerSwitchRow(
                this, R.string.dex_editor_plus, onSurface, surfaceColor);
        drawerDexRow = drawerDexRowHolder.root;
        drawerDexRow.setVisibility(View.GONE);
        drawerDexRow.setOnClickListener(v -> {
            if (dexSwitchTarget == null) return;
            if (!textReady) {
                feedback(R.string.loading);
                return;
            }
            drawerLayout.closeDrawer(GravityCompat.START);
            ApkEditorSwitcher.switchArscToDex(this, dexSwitchTarget);
        });
        drawerPanel.addView(drawerDexRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        drawerArscRowHolder = ApkEditorSwitcher.buildDrawerSwitchRow(
                this, R.string.arsc_editor_plus, selectedColor, selectedBg);
        drawerArscRowHolder.root.setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            confirmExit();
        });
        drawerPanel.addView(drawerArscRowHolder.root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        drawerLayout.addView(drawerPanel, drawerLp);
        setContentView(drawerLayout);

        final File arscFileForSwitch = data.arscFile();
        final File apkFileForSwitch = data.apkFile();
        AppExecutors.io().execute(() -> {
            ApkEditorSwitcher.Target target = ApkEditorSwitcher.resolveDexFromArsc(
                    getIntent(), arscFileForSwitch, apkFileForSwitch);
            if (target != null) {
                AppExecutors.runOnUiIfAlive(ArscTextActivity.this, () -> {
                    dexSwitchTarget = target;
                    if (drawerToolbar != null) drawerToolbar.setTitle(target.displayName);
                    if (drawerDexRow != null) drawerDexRow.setVisibility(View.VISIBLE);
                });
            }
        });
        fragment = UnifiedEditorFragment.newInstance(null, "ArscText", null, UnifiedEditorFragment.TYPE_TEXT);
        getSupportFragmentManager().beginTransaction().replace(R.id.arsc_text_editor_container, fragment).commit();
        getSupportFragmentManager().executePendingTransactions();
        fragment.setArscResourceSyntax(typeInfo == null);
        fragment.setFileName(typeInfo != null ? "type_info.xml" : "resources.xml");
        fragment.setCallback(new UnifiedEditorFragment.EditorCallback() {
            public void onContentModified(String className) {
                if (!loadingText && textReady) {
                    bufferDirty = true;
                    editVersion++;
                }
                updateUndoRedo();
            }

            public void onUndoRedoChanged(boolean canUndo, boolean canRedo) {
                if (!loadingText && textReady && fragment != null
                        && fragment.editorSession() != null) {
                    // Sora can fire before the session commit; never clear dirty here.
                    bufferDirty = bufferDirty || fragment.editorSession().document().isDirty();
                }
                updateUndoRedo();
                selHandler.removeCallbacks(undoRedoSync);
                selHandler.post(undoRedoSync);
            }

            public void onReloadRequested() {
                if (applyingText) return;
                if (bufferDirty) {
                    DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(ArscTextActivity.this)
                            .setTitle(R.string.unsaved_changes)
                            .setMessage(R.string.hex_discard_unsaved)
                            .setPositiveButton(R.string.reload_file, (d, w) -> loadBlockText())
                            .setNegativeButton(android.R.string.cancel, null)));
                    return;
                }
                loadBlockText();
            }

            public void onCloseRequested() {
                confirmExit();
            }

            public void onPreferencesRequested() {
                try {
                    startActivity(new Intent(ArscTextActivity.this,
                            EditorSettingsActivity.class));
                } catch (Exception ignored) {
                }
            }
        });
        final TypeBlock tb = block;
        currentHighlight = highlight;
        ParkedArscTextState parked = takeParkedState(ParkedArscTextState.class);
        if (parked != null && (parked.editorSession != null || parked.draftText != null)) {
            if (parked.title != null && toolbar != null) {
                toolbar.setTitle(parked.title);
                if (session != null) session.title = parked.title;
            }
            selHandler.post(() -> {
                if (isFinishing() || isDestroyed() || fragment == null) return;
                loadingText = true;
                EditorSession es = parked.editorSession;
                try {
                    CharSequence textToShow = parked.draftText;
                    if (es != null) {
                        if (session != null) session.editorSession = es;
                        DocumentSnapshot snap = es.document().snapshot();
                        textToShow = snap.region(0, snap.length());
                    } else {
                        es = sessionFor(session, parked.draftText, parked.dirty);
                    }
                    fragment.attachSessionAndProject(es, textToShow, true);
                    CodeEditor ed = fragment.getEditor();
                    if (ed != null && parked.cursorLine >= 0 && parked.cursorCol >= 0
                            && parked.cursorLine < ed.getLineCount()) {
                        int col = Math.min(parked.cursorCol, ed.getText().getColumnCount(parked.cursorLine));
                        ed.setSelection(parked.cursorLine, col);
                    }
                } catch (Exception ignored) {
                }
                loadingText = false;
                textReady = true;
                bufferDirty = es != null ? es.document().isDirty() : parked.dirty;
                applied = parked.applied;
                editVersion = parked.editVersion;
                updateUndoRedo();
                ensureMenuSubscribed();
            });
        } else {
            loadBlockText();
        }
    }

    @Override
    protected String getMinimizeTitle() {
        String baseTitle = toolbar != null && toolbar.getTitle() != null
                ? toolbar.getTitle().toString() : getString(R.string.arsc_editor);
        String parentName = null;
        if (data != null) {
            if (data.apkFile() != null) parentName = data.apkFile().getName();
            else if (data.arscFile() != null) parentName = data.arscFile().getName();
        }
        return MinimizedEditors.formatTitle(baseTitle, parentName);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        String sessionKey = getIntent().getStringExtra("arscTextSession");
        String draft = null;
        int cursorLine = -1;
        int cursorCol = -1;
        try {
            if (fragment != null) {
                draft = fragment.getCode();
                CodeEditor ed = fragment.getEditor();
                if (ed != null) {
                    cursorLine = ed.getCursor().getLeftLine();
                    cursorCol = ed.getCursor().getLeftColumn();
                }
            }
        } catch (Exception ignored) {
        }
        String curTitle = toolbar != null && toolbar.getTitle() != null
                ? toolbar.getTitle().toString() : null;
        EditorSession liveSession = fragment != null && fragment.editorSession() != null
                ? fragment.editorSession()
                : (session != null ? session.editorSession : null);
        return new ParkedArscTextState(sessionKey, liveSession, draft, curTitle, cursorLine, cursorCol,
                bufferDirty, applied, editVersion);
    }

    private static final class ParkedArscTextState implements MinimizedEditors.ParkedState {
        final String sessionKey;
        final EditorSession editorSession;
        final String draftText;
        final String title;
        final int cursorLine;
        final int cursorCol;
        final boolean dirty;
        final boolean applied;
        final int editVersion;

        ParkedArscTextState(String sessionKey, EditorSession editorSession, String draftText,
                            String title, int cursorLine, int cursorCol,
                            boolean dirty, boolean applied, int editVersion) {
            this.sessionKey = sessionKey;
            this.editorSession = editorSession;
            this.draftText = draftText;
            this.title = title;
            this.cursorLine = cursorLine;
            this.cursorCol = cursorCol;
            this.dirty = dirty;
            this.applied = applied;
            this.editVersion = editVersion;
        }

        @Override
        public void discard() {
            Session removed = sessionKey != null ? sessions.remove(sessionKey) : null;
            EditorSession toClose = editorSession != null
                    ? editorSession : (removed != null ? removed.editorSession : null);
            if (toClose != null) toClose.close();
            if (removed != null) removed.editorSession = null;
        }
    }

    private void loadBlockText() {
        textReady = false;
        final TypeBlock tb = block;
        final SpecTypePair spec = typeInfo;
        final String highlight = currentHighlight;
        final int token = ++loadToken;
        feedback( R.string.loading);
        AppExecutors.io().execute(() -> {
            String text = spec != null ? ServiceLocator.get().arscDataLoader().typeInfoText(spec)
                    : ServiceLocator.get().arscDataLoader().typeBlockText(tb, ArscDataLoader.TEXT_ENTRY_CAP);
            int count = 0;
            try {
                count = spec != null ? ServiceLocator.get().arscDataLoader().resourcesOf(spec).size() : tb.listEntries(true).size();
            } catch (Exception ignored) {
            }
            final String loaded = text;
            final int entryCount = count;
            AppExecutors.runOnUiIfAlive(ArscTextActivity.this, () -> {
                if (token != loadToken || block != tb || fragment == null) return;
                loadingText = true;
                EditorSession es = null;
                try {
                    es = sessionFor(session, loaded);
                    fragment.attachSessionAndProject(es, loaded, true);
                } catch (Exception ignored) {
                }
                loadingText = false;
                textReady = true;
                bufferDirty = es != null && es.document().isDirty();
                updateUndoRedo();
                ensureMenuSubscribed();
                if (highlight != null) {
                    String key = "\"" + highlight + "\"";
                    int idx = loaded.indexOf(key);
                    if (idx >= 0) {
                        int line = 0;
                        for (int i = 0; i < idx; i++) {
                            if (loaded.charAt(i) == '\n') line++;
                        }
                        int lineStart = loaded.lastIndexOf('\n', idx) + 1;
                        final int fLine = line;
                        final int fCol = idx - lineStart;
                        try {
                            fragment.navigateTo(fLine, fCol, key);
                        } catch (Exception ignored) {
                        }
                    }
                }
                feedback(getString(R.string.arsc_text_entries, entryCount));
                EditorLongPressHints.showIfNeeded(ArscTextActivity.this, "arsc_text", R.string.arsc_editor,
                        EditorLongPressHints.minimizeHint(),
                        EditorLongPressHints.translateHint());
            });
        });
    }

    private void applyText(Runnable onDone) {
        if (applyingText || !textReady) return;
        if (data == null || (block == null && typeInfo == null)) {
            if (onDone != null) onDone.run();
            return;
        }
        String text = "";
        try {
            if (fragment != null) text = fragment.getCode();
        } catch (Exception ignored) {
        }
        final TypeBlock tb = block;
        final SpecTypePair spec = typeInfo;
        final String content = text;
        final int version = editVersion;
        final EditorSession es = session != null ? session.editorSession : null;
        final long revision = es != null ? es.document().revision() : -1L;
        applyingText = true;
        feedback(R.string.arsc_applying);
        AppExecutors.io().execute(() -> {
            try {
                ArscDataPort.TextApplyResult r = spec != null ? data.applyTypeInfoText(spec, content)
                        : data.applyTypeBlockText(tb, content);
                AppExecutors.runOnUiIfAlive(ArscTextActivity.this, () -> {
                    applyingText = false;
                    if (r.updated + r.created > 0) {
                        applied = true;
                    }
                    boolean unchanged = es == null || (session != null && session.editorSession == es
                            && es.document().revision() == revision);
                    if (r.invalid == 0 && editVersion == version && unchanged) {
                        if (es != null) es.markSaved(revision);
                        bufferDirty = false;
                    }
                    StringBuilder msg = new StringBuilder();
                    msg.append("Updated ").append(r.updated)
                            .append(", new ").append(r.created)
                            .append(", skipped complex ").append(r.skippedComplex)
                            .append(", invalid ").append(r.invalid);
                    if (!r.badNames.isEmpty()) {
                        msg.append(" (");
                        for (int i = 0; i < r.badNames.size(); i++) {
                            if (i > 0) msg.append(", ");
                            msg.append(r.badNames.get(i));
                        }
                        msg.append(")");
                    }
                    feedback( msg.toString());
                    if (r.invalid == 0 && editVersion == version && unchanged && onDone != null) {
                        onDone.run();
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ArscTextActivity.this, () -> {
                    applyingText = false;
                    new ErrorUtil(this).showError(e);
                });
            }
        });
    }

    private void finishWithResult() {
        setEditorResult(applied ? RESULT_OK : RESULT_CANCELED);
        discardSession(getIntent());
        finish();
    }


    private void confirmExit() {
        if (applyingText) return;
        if (!bufferDirty) {
            finishWithResult();
            return;
        }
        DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.unsaved_changes)
                .setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save, (d, w) -> applyText(this::finishWithResult))
                .setNegativeButton(R.string.discard, (d, w) -> finishWithResult())
                .setNeutralButton(R.string.minimize, (d, w) -> MinimizedEditors.minimize(this, getMinimizeTitle()))));
    }

    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        confirmExit();
    }

    public void openBlock(TypeBlock tb, String highlightName) {
        if (tb == null || data == null) return;
        if (bufferDirty) {
            final TypeBlock target = tb;
            final String hl = highlightName;
            DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.unsaved_changes)
                    .setMessage(R.string.save_before_exit)
                    .setPositiveButton(R.string.save, (d, w) -> applyText(() -> openBlockNow(target, hl)))
                    .setNegativeButton(R.string.discard, (d, w) -> openBlockNow(target, hl))
                    .setNeutralButton(android.R.string.cancel, null)));
            return;
        }
        openBlockNow(tb, highlightName);
    }

    private void openBlockNow(TypeBlock tb, String highlightName) {
        dismissIdPopup();
        if (titlePopup != null) titlePopup.dismiss();
        block = tb;
        if (session != null) session.block = tb;
        currentHighlight = highlightName;
        bufferDirty = false;
        try {
            String label = ServiceLocator.get().arscDataLoader().configLabel(tb);
            String pkg = "";
            try {
                if (tb.getPackageBlock() != null) pkg = tb.getPackageBlock().getName();
            } catch (Exception ignored) {
            }
            String fullTitle = pkg.isEmpty() ? label : pkg + "/" + label;
            toolbar.setTitle(fullTitle);
            if (session != null) session.title = fullTitle;
        } catch (Exception ignored) {
        }
        loadBlockText();
    }

    public void bindSelectionMenu(TextActionWindow window) {
        if (window == null) return;
        window.setArscIdHandler(new TextActionWindow.ArscIdHandler() {
            @Override
            public boolean isArscIdAvailable(String selectedText) {
                return resolveArscEntry(selectedText) != null;
            }

            @Override
            public void onArscIdClick(String selectedText) {
                ResourceEntry re = resolveArscEntry(selectedText);
                if (re == null) return;
                try {
                    String hex = re.getHexId();
                    CopyUtil.copyToClipboard(ArscTextActivity.this, hex);
                    feedback(getString(R.string.copied_to_clipboard, hex));
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onArscGotoIdClick(String selectedText) {
                ResourceEntry re = resolveArscEntry(selectedText);
                if (re == null) return;
                String name = normalizeArscName(selectedText);
                if (name == null) return;
                String hex;
                try {
                    hex = re.getHexId();
                } catch (Exception e) {
                    return;
                }
                List<ArscDataPort.ConfigValue> configs = data.configValues(re);
                CodeEditor ed;
                try {
                    ed = fragment == null ? null : fragment.getEditor();
                } catch (Exception e) {
                    ed = null;
                }
                if (ed == null) return;
                int anchorLine;
                int anchorCol;
                try {
                    Cursor cursor = ed.getCursor();
                    if (cursor == null || !cursor.isSelected()) return;
                    anchorLine = cursor.getRightLine();
                    anchorCol = cursor.getRightColumn();
                } catch (Exception e) {
                    return;
                }
                showIdPopup(ed, re, name, hex, configs, anchorLine, anchorCol);
            }
        });
    }

    private String normalizeArscName(String sel) {
        if (sel == null) return null;
        String name = sel.trim();
        if (name.length() > 1 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length() - 1).trim();
        }
        if (name.isEmpty() || name.length() > 64 || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) return null;
        return name;
    }

    private ResourceEntry resolveArscEntry(String sel) {
        String name = normalizeArscName(sel);
        if (name == null || data == null || block == null) return null;
        final String resName = name;
        ResourceEntry found = null;
        String blockType = null;
        try {
            blockType = block.getTypeName();
        } catch (Exception ignored) {
        }
        try {
            Iterator<ResourceEntry> it = data.table().getResources();
            while (it.hasNext()) {
                ResourceEntry re;
                try {
                    re = it.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null) continue;
                String rn;
                try {
                    rn = re.getName();
                } catch (Exception e) {
                    continue;
                }
                if (!resName.equals(rn)) continue;
                if (found == null) found = re;
                try {
                    if (blockType != null && blockType.equals(re.getType())) {
                        found = re;
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return found;
    }

    private void ensureMenuSubscribed() {
        if (menuSubscribed || fragment == null) return;
        CodeEditor ed;
        try {
            ed = fragment.getEditor();
        } catch (Exception e) {
            ed = null;
        }
        if (ed == null) {
            selHandler.postDelayed(this::ensureMenuSubscribed, 200);
            return;
        }
        menuSubscribed = true;
        try {
            ed.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> dismissIdPopup());
            ed.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> dismissIdPopup());
            ed.subscribeEvent(ScrollEvent.class, (event, unsubscribe) -> dismissIdPopup());
        } catch (Exception ignored) {
        }
        try {
            ed.subscribeEvent(EditorKeyEvent.class, (event, unsubscribe) -> {
                if (event.getEventType() != EditorKeyEvent.Type.DOWN
                        || event.getRepeatCount() != 0 || !event.isCtrlPressed()) return;
                if (fragment == null || fragment.getEditor() != event.getEditor()
                        || fragment.editorSession() == null) return;
                int keyCode = event.getKeyCode();
                if (keyCode == KeyEvent.KEYCODE_Z) {
                    if (event.isShiftPressed()) redoFromSession();
                    else undoFromSession();
                    event.markAsConsumed();
                } else if (keyCode == KeyEvent.KEYCODE_Y) {
                    redoFromSession();
                    event.markAsConsumed();
                }
            });
        } catch (Exception ignored) {
        }
    }

    private void dismissIdPopup() {
        if (idPopup != null) {
            try {
                idPopup.dismiss();
            } catch (Exception ignored) {
            }
            idPopup = null;
        }
    }

    private void showIdPopup(CodeEditor ed, ResourceEntry entry, String resName, String hexId,
                             List<ArscDataPort.ConfigValue> configs, int anchorLine, int anchorCol) {
        dismissIdPopup();
        try {
            if (ed == null || !ed.getCursor().isSelected()) return;
        } catch (Exception e) {
            return;
        }
        Context popupContext = new ContextThemeWrapper(this, R.style.AppTheme_PopupOverlay);
        LinearLayout list = new LinearLayout(popupContext);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(4);
        list.setPadding(pad, pad, pad, pad);
        TextView idRow = menuRow(popupContext, "ID  " + hexId);
        list.addView(idRow);
        idRow.setOnClickListener(v -> {
            try {
                CopyUtil.copyToClipboard(this, hexId);
                feedback(getString(R.string.copied_to_clipboard, hexId));
            } catch (Exception ignored) {
            }
            dismissIdPopup();
        });
        if (configs != null) {
            for (ArscDataPort.ConfigValue cv : configs) {
                if (cv == null) continue;
                String label = (cv.qualifiers == null || cv.qualifiers.isEmpty()) ? "default" : cv.qualifiers;
                String value = cv.value == null ? "" : cv.value;
                if (value.length() > 60) value = value.substring(0, 60) + "…";
                TextView row = menuRow(popupContext, label + "  —  " + value);
                row.setBackgroundResource(R.drawable.bg_ripple);
                final ArscDataPort.ConfigValue item = cv;
                row.setOnClickListener(v -> {
                    dismissIdPopup();
                    gotoConfig(entry, resName, item);
                });
                list.addView(row);
            }
        }
        ScrollView scroll = new ScrollView(popupContext);
        scroll.addView(list);
        int width = ed.getWidth() - dp(64);
        if (width <= 0) width = dp(280);
        width = Math.min(width, dp(340));
        int rows = (configs == null ? 0 : configs.size()) + 1;
        int height = rows > 6 ? dp(340) : ViewGroup.LayoutParams.WRAP_CONTENT;
        PopupWindow popup = new PopupWindow(scroll, width, height, true);
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setBackgroundDrawable(new ColorDrawable(ThemeRegistry.elevatedSurfaceColor(this)));
        try {
            if (LegacyUtils.aboveSdk20) popup.setElevation(dp(8));
        } catch (Exception ignored) {
        }
        popup.setOutsideTouchable(true);
        float[] off;
        try {
            if (ed.getLayout() == null) return;
            off = ed.getLayout().getCharLayoutOffset(anchorLine, anchorCol);
        } catch (Exception e) {
            return;
        }
        if (off == null) return;
        int[] loc = new int[2];
        try {
            ed.getLocationOnScreen(loc);
        } catch (Exception e) {
            return;
        }
        int rowH;
        try {
            rowH = ed.getRowHeight();
        } catch (Exception e) {
            rowH = dp(24);
        }
        int x = loc[0] + (int) (off[0] - ed.getOffsetX());
        int y = loc[1] + (int) (off[1] - ed.getOffsetY()) + rowH + dp(4);
        int maxX = loc[0] + ed.getWidth() - width - dp(8);
        if (x > maxX) x = Math.max(loc[0] + dp(8), maxX);
        if (x < loc[0] + dp(8)) x = loc[0] + dp(8);
        int estH = rows > 6 ? dp(340) : rows * dp(52);
        if (y + estH > loc[1] + ed.getHeight() - dp(8)) {
            y = loc[1] + (int) (off[1] - ed.getOffsetY()) - estH - dp(4);
        }
        idPopup = popup;
        try {
            popup.showAtLocation(ed, Gravity.NO_GRAVITY, x, y);
        } catch (Exception e) {
            idPopup = null;
        }
    }

    private TextView menuRow(Context context, String text) {
        TextView row = new TextView(context);
        row.setText(text == null ? "" : text);
        row.setTextSize(15);
        row.setTextColor(MaterialColors.getColor(row,
                com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(row);
        row.setSingleLine(true);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setMinimumHeight(dp(48));
        int h = dp(12);
        int w = dp(16);
        row.setPadding(w, h, w, h);
        try {
            TypedValue tv = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
        } catch (Exception ignored) {
        }
        return row;
    }

    private void gotoConfig(ResourceEntry entry, String resName, ArscDataPort.ConfigValue cv) {
        if (entry == null || cv == null || resName == null) return;
        TypeBlock target = null;
        try {
            if (cv.entry != null) target = cv.entry.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (target != null && sameBlock(target, block)) {
            jumpToNameInText(resName);
            return;
        }
        if (target != null) {
            openBlock(target, resName);
            return;
        }
        jumpToNameInText(resName);
    }

    private boolean sameBlock(TypeBlock a, TypeBlock b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        try {
            if (!ServiceLocator.get().arscDataLoader().configLabel(a).equals(ServiceLocator.get().arscDataLoader().configLabel(b))) return false;
            String pa = "";
            String pb = "";
            try {
                if (a.getPackageBlock() != null) pa = a.getPackageBlock().getName();
            } catch (Exception ignored) {
            }
            try {
                if (b.getPackageBlock() != null) pb = b.getPackageBlock().getName();
            } catch (Exception ignored) {
            }
            return pa.equals(pb);
        } catch (Exception e) {
            return false;
        }
    }

    private void jumpToNameInText(String resName) {
        if (fragment == null || resName == null) return;
        CodeEditor ed;
        try {
            ed = fragment.getEditor();
        } catch (Exception e) {
            return;
        }
        if (ed == null) return;
        String text;
        try {
            text = ed.getText().toString();
        } catch (Exception e) {
            return;
        }
        if (text == null) return;
        String key = "\"" + resName + "\"";
        int idx = text.indexOf(key);
        if (idx < 0) return;
        int line = 0;
        for (int i = 0; i < idx; i++) {
            if (text.charAt(i) == '\n') line++;
        }
        int lineStart = text.lastIndexOf('\n', idx) + 1;
        try {
            fragment.navigateTo(line, idx - lineStart, key);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        if (titlePopup != null) titlePopup.dismiss();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dismissIdPopup();
        if (titlePopup != null) titlePopup.dismiss();
        if (shouldDiscardStateOnDestroy()) discardSession(getIntent());
        try {
            if (fragment != null && fragment.getEditor() != null) fragment.getEditor().release();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
