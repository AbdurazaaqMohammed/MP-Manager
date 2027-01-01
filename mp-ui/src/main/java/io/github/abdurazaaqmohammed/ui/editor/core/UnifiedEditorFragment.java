package io.github.abdurazaaqmohammed.ui.editor.core;
import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxInfo;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewHelper;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.feature.editor.JsonEditorModePolicy;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.abdurazaaqmohammed.feature.editor.XmlEditorModePolicy;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SoraSymbolActionHost;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerActivity;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerMigration;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import android.view.inputmethod.InputMethodManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.eclipse.tm4e.core.registry.IThemeSource;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.PatternSyntaxException;
import java.util.function.Supplier;

import com.zerostudio.idea.widget.editor.symbolinput.v2.SymbolDrawerView;
import com.zerostudio.idea.widget.editor.symbolinput.v2.model.SymbolAction;
import com.zerostudio.idea.widget.drawer.action.SymbolActionCancellation;
import com.zerostudio.idea.widget.drawer.action.SymbolActionResult;
import kotlin.Unit;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.langs.java.JavaLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.text.LineSeparator;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import io.github.rosemoe.sora.widget.schemes.SchemeEclipse;
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub;
import io.github.rosemoe.sora.widget.schemes.SchemeNotepadXX;
import io.github.rosemoe.sora.widget.schemes.SchemeVS2019;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliLabelDialog;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import io.github.abdurazaaqmohammed.ui.editor.dex.activity.EditFloatingMenusActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;
import io.github.abdurazaaqmohammed.domain.editor.EditActionRules;
import io.github.abdurazaaqmohammed.domain.editor.EditorModeRules;
import io.github.abdurazaaqmohammed.domain.editor.FileMenuRules;
import io.github.abdurazaaqmohammed.domain.editor.DocumentTransformRules;
import io.github.abdurazaaqmohammed.domain.editor.EditorUiStateRules;
import io.github.abdurazaaqmohammed.domain.editor.EditorMergeDecisionRules;

public class UnifiedEditorFragment extends Fragment implements SmaliMethodFieldListFragment.DialogLineNumberListener {

    public static final int TYPE_TEXT = -1;
    public static final int TYPE_SMALI = 0;
    public static final int TYPE_JAVA = 1;

    private static final String[] LINEBREAKS = { "LF (\\n)", "CRLF (\\r\\n)", "CR (\\r)" };

    // Storage key for editor search history; string preserved across the domain store switch.
    static final String KEY_EDITOR_SEARCH = "editor_search_history";

    public static final String[] SYMBOLS = {
            "->", "{", "}", "(", ")",
            ",", ".", ";", "\"", "?",
            "+", "-", "*", "/", "<",
            ">", "[", "]", ":"
    };

    public static final String[] SYMBOL_INSERT_TEXT = {
            "\t", "{}", "}", "(", ")",
            ",", ".", ";", "\"", "?",
            "+", "-", "*", "/", "<",
            ">", "[", "]", ":"
    };

    CodeEditor editor;
    private TextActionWindow currentActionWindow;
    private String lastMenuOrderSnapshot;
    private final ActivityResultLauncher<Intent> externalEditorLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                try {
                    if (currentActionWindow != null) {
                        currentActionWindow.applyExternalEditorResult(
                                result.getResultCode(), result.getData());
                    }
                } catch (Exception ignored) {
                }
            });
    private String pendingExportSyntaxScope;
    private String pendingExportSyntaxLabel;
    private boolean pendingExportSyntaxCustom;
    private boolean pendingExportAsMtsx;
    private final ActivityResultLauncher<Intent> syntaxExportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result == null || result.getResultCode() != Activity.RESULT_OK
                        || result.getData() == null || result.getData().getData() == null) {
                    return;
                }
                Context ctx = getContext();
                if (ctx == null || pendingExportSyntaxScope == null) return;
                final Context appContext = ctx.getApplicationContext();
                final String scope = pendingExportSyntaxScope;
                final String label = pendingExportSyntaxLabel != null ? pendingExportSyntaxLabel : scope;
                final boolean isCustom = pendingExportSyntaxCustom;
                final boolean asMtsx = pendingExportAsMtsx;
                final android.net.Uri destUri = result.getData().getData();
                AppExecutors.io().execute(() -> {
                    boolean ok = false;
                    try {
                        io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.exportSyntaxToUri(
                                appContext, scope, label, isCustom, asMtsx, destUri);
                        ok = true;
                    } catch (Exception e) {
                        Log.e("UnifiedEditor", "Syntax export failed", e);
                    }
                    final boolean success = ok;
                    Activity act = getActivity();
                    if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                        AppExecutors.runOnUiIfAlive(act, () -> MpFeedback.show(act,
                                success ? getString(R.string.syntax_exported, label)
                                        : getString(R.string.syntax_export_failed), null));
                    }
                });
            });
    @Nullable
    Runnable pendingSyntaxImportRefresh;
    final ActivityResultLauncher<Intent> syntaxImportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result == null || result.getResultCode() != Activity.RESULT_OK
                        || result.getData() == null || result.getData().getData() == null) {
                    return;
                }
                Context ctx = getContext();
                Activity act = getActivity();
                if (ctx == null) return;
                final Context appContext = ctx.getApplicationContext();
                final android.net.Uri uri = result.getData().getData();
                AppExecutors.io().execute(() -> {
                    CustomSyntaxInfo imported = null;
                    Exception error = null;
                    try {
                        imported = CustomSyntaxManager.importSyntax(appContext, uri);
                    } catch (Exception e) {
                        error = e;
                        Log.e("UnifiedEditor", "Syntax import failed", e);
                    }
                    final CustomSyntaxInfo info = imported;
                    final Exception err = error;
                    if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                        AppExecutors.runOnUiIfAlive(act, () -> {
                            if (info != null) {
                                if (pendingSyntaxImportRefresh != null) {
                                    pendingSyntaxImportRefresh.run();
                                }
                                MpFeedback.show(act, getString(R.string.syntax_imported, info.displayName), null);
                            } else {
                                String reason = Exceptions.briefMessage(err);
                                MpFeedback.show(act, getString(R.string.syntax_import_failed, reason), null);
                            }
                        });
                    }
                });
            });
    LinearLayout searchPanel, replacePanel, linearHeader;
    SymbolDrawerView symbolInputView;
    SoraSymbolActionHost symbolActionHost;
    TextInputLayout searchInputLayout;
    EditText searchInput, replaceInput;
    View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch;
    MaterialButton btnReplaceAll;
    //private SymbolInputView symbolInput;
    ProgressBar loadingProgress;
    TextView textviewLineNo, methodName, textviewLeft;
    //private View symbolInputContainer;

    String className = "";
    String title = "";
    // Real file name backing this editor, used to auto-detect the syntax.
    String fileName = null;
    // Syntax request bookkeeping: scope requested last, worker generation and the
    // language actually live on the editor. The policy must decide from the real
    // editor state instead of a recorded scope alone, otherwise a scope that
    // matches a previous request is never re-applied after the editor view is
    // recreated (config change) or after a dropped/failed async load, which left
    // XML/AndroidManifest.xml intermittently without highlighting.
    final SyntaxApplyPolicy syntaxPolicy = new SyntaxApplyPolicy();
    int type = TYPE_TEXT;
    boolean isSmali = false;
    String initialContentText;
    // shortcut: legacy dirty flag for non-DEX text editors only.
    // PagedTextEditorActivity still calls markSaved(). DEX smali tabs
    // use isBusinessDirty(); do not read this flag on the DEX path.
    boolean saved = true;
    boolean axml = false;
    /** ARSC resource editor uses a dedicated MT Manager-style highlighter, not generic XML. */
    private boolean arscResourceSyntax = false;

    boolean matchCase = false, regex = false, wholeWord = false, replaceMode = false;
    String lastSearchQuery;
    Integer lastSearchType;
    boolean lastIgnoreCase;
    int pendingReplaceGeneration = 0;
    final List<int[]> navigationHistory = new ArrayList<>();
    int historyPointer = -1;
    boolean isNavigating = false;

    boolean isClosing = false, isReload = false, isInitializing = true, contentApplied = false;
    EditorPositionManager positionManager;
    UiStorePort.Store editorPrefs, sharedPreferences;
    UiStorePort.Store.Editor preferencesEditor;
    PackageManager packageManager;
    String savedFont = "normal";
    SmaliCursorUtils.MethodInfo currentMethodInfo;

    /** Signature of the editor theme state this fragment last applied (epoch diff). */
    private String appliedThemeSignature;
    /** Registry backing the currently live TextMate language (null = global). */
    private ThemeRegistry lastTextMateRegistry;



    public interface EditorCallback {
        void onContentModified(String className);
        void onUndoRedoChanged(boolean canUndo, boolean canRedo);
        void onReloadRequested();
        default boolean supportsReload() { return true; }
        default void onReloadWithCharset(String charset) { onReloadRequested(); }
        default void onCharsetChanged(String charset) { }
        default boolean supportsCharset() { return false; }
        default boolean supportsAxmlMode() { return false; }
        void onCloseRequested();
        void onPreferencesRequested();
        default boolean isAxmlMode() { return false; }
        default void onToggleAxmlMode() { }
        default void onSaveAsPlainRequested() { }
        default void onSaveAsAxmlRequested() { }
    }
    EditorCallback callback;
    private static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS =
            new ConcurrentHashMap<>();

    public static void deliverCompletedJsonTranslation(@Nullable String path, @Nullable String jsonText) {
        if (path != null && !path.isEmpty() && jsonText != null) {
            COMPLETED_JSON_TRANSLATIONS.put(path, jsonText);
        }
    }

    java.io.File pendingJsonTranslationFile;
    final ActivityResultLauncher<Intent> jsonTranslationLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                java.io.File staged = pendingJsonTranslationFile;
                pendingJsonTranslationFile = null;
                if (result == null || result.getResultCode() != Activity.RESULT_OK) {
                    if (staged != null && MinimizedEditors.hasParkedJsonPath(staged.getAbsolutePath())) {
                        pendingJsonTranslationFile = staged;
                        return;
                    }
                    if (staged != null) staged.delete();
                    return;
                }
                if (staged == null && result.getData() != null) {
                    String path = result.getData().getStringExtra(
                            io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity.EXTRA_JSON_FILE);
                    if (path != null && !path.isEmpty()) staged = new java.io.File(path);
                }
                if (staged == null) return;
                COMPLETED_JSON_TRANSLATIONS.remove(staged.getAbsolutePath());
                final java.io.File resultFile = staged;
                AppExecutors.io().execute(() -> {
                    String updated = null;
                    Exception readError = null;
                    try {
                        updated = UnifiedEditorFileMenuOps.readUtf8File(resultFile);
                    } catch (Exception e) {
                        readError = e;
                        Log.e("UnifiedEditor", "Failed reading translated JSON", e);
                    } finally {
                        resultFile.delete();
                    }
                    final String finalText = updated;
                    final Exception finalReadError = readError;
                    Activity act = getActivity();
                    if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                        if (finalText != null) {
                            AppExecutors.runOnUiIfAlive(act, () -> {
                                if (editor != null && !finalText.equals(editor.getText().toString())) {
                                    replaceTextUndoable(finalText);
                                    if (callback != null) callback.onContentModified(className);
                                    else if (act instanceof DexEditorActivity dexActivity) {
                                        dexActivity.onContentModified(className);
                                    }
                                }
                            });
                        } else if (finalReadError != null) {
                            AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(finalReadError));
                        }
                    }
                });
            });

    public static UnifiedEditorFragment newInstance(String className, String title, String content, int type) {
        UnifiedEditorFragment fragment = new UnifiedEditorFragment();
        Bundle args = new Bundle();
        args.putString("className", className != null ? className : "");
        args.putString("title", title != null ? title : "");
        args.putString("content", content);
        args.putInt("type", type);
        fragment.setArguments(args);
        return fragment;
    }

    public void setCallback(EditorCallback callback) {
        this.callback = callback;
    }

    /** Updates cached class identity and header title when a class/package is renamed. */
    public void updateClassInfo(String newClassName, String newTitle) {
        this.className = newClassName != null ? newClassName : "";
        this.title = newTitle != null ? newTitle : "";
        if (getArguments() != null) {
            getArguments().putString("className", this.className);
            getArguments().putString("title", this.title);
        }
        if (textviewLeft != null) {
            textviewLeft.setText(!TextUtils.isEmpty(this.title) ? this.title : getString(R.string.ellipsis));
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            className = getArguments().getString("className", "");
            title = getArguments().getString("title", "");
            initialContentText = getArguments().getString("content");
            type = getArguments().getInt("type", TYPE_TEXT);
        }
        isSmali = (type == TYPE_SMALI);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        SymbolDrawerMigration.migrate(requireContext());
        isInitializing = true;
        contentApplied = false;
        View view = inflater.inflate(R.layout.fragment_unified_editor, container, false);
        UnifiedEditorViewInitOps.initViews(this, view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        UnifiedEditorViewInitOps.initializeLogic(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        loadBottomBarFunctions();
        maybeApplyThemeInPlace();
        applyPreferences();
        reloadActionWindowIfMenuOrderChanged();
        Activity activity = getActivity();
        if (pendingJsonTranslationFile != null) {
            String completed = COMPLETED_JSON_TRANSLATIONS.remove(
                    pendingJsonTranslationFile.getAbsolutePath());
            if (completed != null && editor != null) {
                if (!completed.equals(editor.getText().toString())) {
                    replaceTextUndoable(completed);
                    if (callback != null) callback.onContentModified(className);
                    else if (activity instanceof DexEditorActivity dexActivity) {
                        dexActivity.onContentModified(className);
                    }
                }
                pendingJsonTranslationFile.delete();
                pendingJsonTranslationFile = null;
            }
        }
        if ((isSmali || type == TYPE_JAVA) && activity instanceof DexEditorActivity) {
            DexEditorActivity.EditorTab tab = ((DexEditorActivity) activity)
                    .getTabForClassName(className, type == TYPE_JAVA ? 1 : 0);
            if (tab != null && editor != null) {
                if (type == TYPE_JAVA) editor.setEditable(false);
                else editor.setEditable(!tab.isReadOnly);
            }
        }
    }


    TextView statusCursorBtn;
    TextView statusEolBtn;
    TextView statusCharsetBtn;

    void setupInteractiveStatusStrip(@NonNull View root) {
        UnifiedEditorStatusOps.setupInteractiveStatusStrip(this, root);
    }

    private static String eolLabel(@NonNull LineSeparator separator) {
        return UnifiedEditorStatusOps.eolLabel(separator);
    }

    void updateInteractiveStatusStrip() {
        UnifiedEditorStatusOps.updateInteractiveStatusStrip(this);
    }

    void toggleLineEndings() {
        UnifiedEditorStatusOps.toggleLineEndings(this);
    }

    /**
     * Refresh entry point used by TextEditorActivity after tab switches and
     * encoding changes. Delegates to the interactive strip update and keeps
     * the EOL control enabled state in sync with editor editability.
     */
    public void refreshStatusStrip() {
        UnifiedEditorStatusOps.refreshStatusStrip(this);
    }

    void loadSmaliInBackground() {
        Activity activity = getActivity();
        if (!(activity instanceof DexEditorActivity dexActivity)) return;
        if (loadingProgress != null) loadingProgress.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            try {
                String smaliCode = dexActivity.classTree.getSmaliByType(
                        Objects.requireNonNull(dexActivity.classTree.getClassMap().get(className)));
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (!isAdded()) return;
                    if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
                    initialContentText = smaliCode;
                    isInitializing = true;
                    contentApplied = true;
                    editor.setText(smaliCode);
                    bindDexBusinessSession(smaliCode);
                    DexEditorActivity.EditorTab tab = dexActivity.getTabForClassName(className);
                    if (tab != null) {
                        tab.content = smaliCode;
                        if (tab.originalContent == null) tab.originalContent = smaliCode;
                    }
                    postInitialize(false);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
                });
            }
        });
    }

    void updateSmaliCursorInfo() {
        Cursor cursor = editor.getCursor();
        Content text = editor.getText();
        int line = cursor.getLeftLine() + 1;
        int column = cursor.getLeftColumn() + 1;
        if (!isReload && !isInitializing && !isClosing) {
            positionManager.savePosition(className, cursor.getLeftLine(), cursor.getLeftColumn());
        }
        currentMethodInfo = SmaliCursorUtils.getMethodInfo(text, cursor.getLeftLine());
        StringBuilder positionText = new StringBuilder();
        positionText.append(String.format("%d:%d", line, column));
        if (currentMethodInfo != null && currentMethodInfo.startLine != -1 && currentMethodInfo.endLine != -1) {
            positionText.append(" [").append(currentMethodInfo.startLine + 1).append("-").append(currentMethodInfo.endLine + 1).append("]");
        }
        if (cursor.isSelected()) {
            String selectedText = text.subSequence(cursor.getLeft(), cursor.getRight()).toString();
            positionText.append(" (").append(selectedText.length()).append(")");
        }
        if (textviewLineNo != null) textviewLineNo.setText(positionText.toString());
        String currentElement;
        if (currentMethodInfo != null && currentMethodInfo.name != null) {
            currentElement = currentMethodInfo.getDisplayName() + "()";
        } else {
            currentElement = SmaliCursorUtils.getCurrentMethodOrFieldName(text, cursor.getLeftLine());
        }
        if (methodName != null) methodName.setText(currentElement != null ? currentElement : getString(R.string.ellipsis));
    }

    void updateUndoRedoButtons() {
        Activity act = getActivity();
        if (act == null) return;
        if (act instanceof TextEditorActivity) {
            ((TextEditorActivity) act).updateUndoRedo(editor.canUndo(), editor.canRedo());
        } else if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).handleUndoRedo();
        }
    }

    void postInitialize(boolean skipRestorePosition) {
        Activity activity = getActivity();
        boolean pendingInFlight = false;
        if (isSmali && activity instanceof DexEditorActivity) {
            DexEditorActivity.EditorTab tab = null;
            for (DexEditorActivity.EditorTab t : ((DexEditorActivity) activity).tabs) {
                if (t.className.equals(className) && t.type == 0) {
                    tab = t;
                    break;
                }
            }
            if (tab != null) {
                if (type == TYPE_JAVA) editor.setEditable(false);
                else editor.setEditable(!tab.isReadOnly);
                if (tab.pendingLine >= 0) {
                    pendingInFlight = true;
                    retryPendingNavigation(0);
                }
            }
        }
        AppExecutors.mainHandler().post(() -> isInitializing = false);
        if (!skipRestorePosition && !pendingInFlight && positionManager != null) {
            AppExecutors.mainHandler().postDelayed(() -> {
                try {
                    EditorPositionManager.Position pos = positionManager.getPosition(className);
                    if (pos != null && pos.lineno >= 0 && pos.lineno < editor.getText().getLineCount()) {
                        editor.getCursor().set(pos.lineno, 0);
                        try {
                            editor.getCursor().set(pos.lineno, pos.column);
                        } catch (Exception ignored) {
                        }
                        scrollSelectionIntoView();
                    }
                } catch (Exception ignored) {}
            }, 100);
        }
    }

    /** Keeps asking {@link #consumePendingNavigation()} until the editor can scroll. */
    private void retryPendingNavigation(final int attempt) {
        if (consumePendingNavigation()) return;
        if (attempt >= 30) return; // ~3s; the pending info stays for later attempts
        AppExecutors.mainHandler().postDelayed(() -> retryPendingNavigation(attempt + 1), 100);
    }

    /**
     * Consumes the tab's pending search-result navigation when the editor is
     * actually able to scroll to it: attached, shown (the editor ViewPager can
     * still be GONE while the search list is on screen) and loaded. When it is
     * not ready yet the pending info is kept and the caller may retry, so the
     * jump lands on the right line at once instead of scrolling somewhere the
     * view only settles on later.
     *
     * @return true when there is nothing pending (or it was consumed here)
     */
    public boolean consumePendingNavigation() {
        if (editor == null || !isSmali) return true;
        Activity activity = getActivity();
        if (!(activity instanceof DexEditorActivity)) return true;
        DexEditorActivity.EditorTab tab = null;
        for (DexEditorActivity.EditorTab t : ((DexEditorActivity) activity).tabs) {
            if (t.className.equals(className) && t.type == 0) {
                tab = t;
                break;
            }
        }
        if (tab == null || tab.pendingLine < 0) return true;
        if (!editor.isAttachedToWindow() || !editor.isShown() || editor.getWidth() == 0
                || editor.getText().getLineCount() <= tab.pendingLine) {
            return false; // not ready yet: keep pending so the next attempt lands correctly
        }
        int line = tab.pendingLine;
        int col = tab.pendingColumn;
        String q = tab.pendingQuery;
        tab.pendingLine = -1;
        tab.pendingColumn = -1;
        tab.pendingQuery = null;
        navigateTo(line, col, q);
        return true;
    }

    /**
     * Rebuilds the floating text-action menu when the customize screen changed
     * its persisted order. Reads the snapshot saved by the last build; a
     * changed value means the user edited the menu, so loadEditorSettings
     * constructs a fresh TextActionWindow from the new JSON.
     */
    private void reloadActionWindowIfMenuOrderChanged() {
        if (editorPrefs == null || editor == null) return;
        String current = editorPrefs.getString("menu_order", null);
        if (java.util.Objects.equals(current, lastMenuOrderSnapshot)) return;
        lastMenuOrderSnapshot = current;
        if (currentActionWindow == null) return;
        loadEditorSettings(false);
    }

    public void loadEditorSettings(boolean loadTypeface) {
        editor.setTextSize(SettingsFragment.getFontSize(requireContext()));
        editor.setLineNumberEnabled(resolveShowLineNumbers(editorPrefs));
        editor.setLineSpacing(2.0f, 1.1f);
        editor.setLineNumberMarginLeft(2f);
        applyWordWrapPreference();
        String currentFont = SettingsFragment.getFontType(requireContext());
        if (loadTypeface || !savedFont.equals(currentFont)) {
            Typeface typeface = "normal".equals(currentFont) ? Typeface.DEFAULT : Typeface.MONOSPACE;
            editor.setTypefaceText(typeface);
            editor.setTypefaceLineNumber(typeface);
            savedFont = currentFont;
        }
        TextActionWindow actionWindow = new TextActionWindow(editor, new TextActionCallback(className));
        actionWindow.setExternalRunner(this::launchExternalEditor);
        editor.replaceComponent(EditorTextActionWindow.class, actionWindow);
        currentActionWindow = actionWindow;
        lastMenuOrderSnapshot = editorPrefs != null
                ? editorPrefs.getString("menu_order", null) : null;
        try {
            Activity act = getActivity();
            if (act instanceof ArscTextActivity arscActivity) {
                Object comp = editor.getComponent(EditorTextActionWindow.class);
                if (comp instanceof TextActionWindow arscWindow) arscActivity.bindSelectionMenu(arscWindow);
            }
        } catch (Exception ignored) {
        }
    }

    void updateEditorUI() {
        if (isSmali) {
            try {
                String targetScope = syntaxPolicy.currentGeneration() > 0
                        ? syntaxPolicy.requestedScope()
                        : (getContext() != null
                                && io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager
                                        .isBuiltInHidden(getContext(), "Smali")
                                ? null
                                : "source.smali");
                if (targetScope == null) {
                    Language plain = new EmptyLanguage();
                    editor.setEditorLanguage(plain);
                    lastTextMateRegistry = null;
                    applySchemePreference();
                    recordAppliedThemeSignature();
                    syntaxPolicy.recordExternalApplied(null, plain);
                } else if (tryApplyFastSyntax(targetScope)) {
                    lastTextMateRegistry = null;
                } else {
                    EditorTextMateOps.ensureLanguageInitialized(requireContext().getApplicationContext());
                    ThemeRegistry editorRegistry = EditorTextMateOps.createEditorThemeRegistry(requireContext(), targetScope);
                    TextMateLanguage customLang = io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.loadLanguage(
                            requireContext(), targetScope, editorRegistry);
                    Language language = customLang != null ? customLang : new EmptyLanguage();
                    String[] smaliInstr = targetScope.contains("smali") ? EditorTextMateOps.getSmaliInstructions() : null;
                    Language innerLang = smaliInstr != null
                            ? new CustomAutoComplete(editor, smaliInstr, language)
                            : language;
                    ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                            innerLang, editor, io.github.abdurazaaqmohammed.ui.editor.StructuredCodeFormatter.forScope(targetScope))
                            .setHighlightSmaliMethods(targetScope.contains("smali"));
                    editor.setEditorLanguage(wrapper);
                    lastTextMateRegistry = customLang != null ? editorRegistry : null;
                    editor.setColorScheme(EditorTextMateOps.createEditorColorScheme(requireContext(), editorRegistry));
                    applyPackEditorColors();
                    recordAppliedThemeSignature();
                    syntaxPolicy.recordExternalApplied(targetScope, wrapper);
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Error setting smali language", e);
                editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new EmptyLanguage(), editor));
            }
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.VISIBLE);
            if (linearHeader != null) linearHeader.setVisibility(View.VISIBLE);
            editor.setEditable(true);
        } else if (EditorUiStateRules.defaultInstance.isJavaEditor(type)) {
            editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new JavaLanguage(), editor));
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.GONE);
            if (linearHeader != null) linearHeader.setVisibility(View.GONE);
            editor.setEditable(false);
        } else {
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.GONE);
            if (linearHeader != null) linearHeader.setVisibility(View.GONE);
            applyAutoSyntax();
        }
        applyPreferences();
    }

    private boolean tryApplyFastSyntax(String scope) {
        return FastSyntaxRegistry.tryApply(requireContext(), editor, syntaxPolicy, scope, scope != null && scope.contains("smali") ? EditorTextMateOps.getSmaliInstructions() : null, this::applySchemePreference, this::recordAppliedThemeSignature, this::onCustomSyntaxesLoaded);
    }

    private void onCustomSyntaxesLoaded() {
        FastSyntaxRegistry.reapplyIfCustomLoaded(getActivity(), editor, isSmali, fileName != null ? fileName : title, syntaxPolicy, () -> isAdded() && editor != null && !arscResourceSyntax, this::updateEditorUI, this::applyAutoSyntax);
    }

    /** Applies the non-TextMate color scheme chosen in editor settings. */
    private void applySchemePreference() {
        if (editor == null) return;
        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("editor_prefs");
        String colorScheme = prefs.getString("pref_theme", "drac");
        EditorColorScheme ecs = switch (colorScheme) {
            case "drac" -> new SchemeDarcula();
            case "ecl" -> new SchemeEclipse();
            case "vs" -> new SchemeVS2019();
            case "gh" -> new SchemeGitHub();
            case "np" -> new SchemeNotepadXX();
            default -> null;
        };
        if (ecs != null) {
            // Hard-coded match highlight only when the pack does not supply
            // its own, so pack tokens are never overridden by the constant.
            if (!ThemePackEditorColors.hasEditorToken(requireContext(),
                    ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                ecs.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                        ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
            }
            ColorPreviewHelper.syncScheme(ecs);
            ThemePackEditorColors.applyIndentGuideColors(ecs, false);
            editor.setColorScheme(ecs); // fresh per-call instance: safe to theme
        }
        applyPackEditorColors();
        if (arscResourceSyntax) ArscResourceLanguage.applyColors(editor.getColorScheme());
        FastSyntaxRegistry.refreshColors(editor);
        recordAppliedThemeSignature();
    }

    private void applyPackEditorColors() {
        if (editor == null) return;
        // Per-editor scheme only: never mutate shared/cached schemes.
        ThemePackEditorColors.applyToScheme(requireContext(), editor.getColorScheme());
    }

    // ---------- in-place theme refresh (theme pack v2) ----------

    /**
     * Rebuilds ONLY the editor color scheme (and the TextMate theme when the
     * pack ships syntax categories) from the current theme state. Never
     * touches text content, selection, scroll, search state or editor
     * preferences - safe for editors holding unsaved edits, minimized parked
     * editors and direct calls from {@code onThemeChanged()} overrides. No-op
     * when the view is not created yet; the next onResume picks the change up
     * through the epoch-diff fallback in {@link #maybeApplyThemeInPlace()}.
     */
    public void applyThemeInPlace() {
        if (editor == null || !isAdded() || isClosing) return;
        try {
            // The update path is idempotent and only replaces the language /
            // scheme; the Content, cursor and scroll position stay intact.
            updateEditorUI();
            // Restore the read-only state that onResume would otherwise
            // re-apply, so a mid-session refresh never unlocks a tab.
            Activity activity = getActivity();
            if ((isSmali || type == TYPE_JAVA) && activity instanceof DexEditorActivity) {
                DexEditorActivity.EditorTab tab =
                        ((DexEditorActivity) activity).getTabForClassName(className, type == TYPE_JAVA ? 1 : 0);
                if (tab != null) {
                    if (type == TYPE_JAVA) editor.setEditable(false);
                    else editor.setEditable(!tab.isReadOnly);
                }
            }
            ThemePackEditorColors.refreshActivityChrome(activity);
            if (currentActionWindow != null) {
                currentActionWindow.applyTheme();
            }
        } catch (Exception e) {
            Log.e("UnifiedEditor", "In-place theme refresh failed", e);
            // Keep at least the surface colors correct on the live scheme.
            try {
                applyPackEditorColors();
            } catch (Exception ignored) {
            }
        }
        recordAppliedThemeSignature();
    }

    /**
     * True when the theme/pack state changed since this fragment last applied
     * it (epoch/theme/pack-colors signature diff).
     */
    private boolean themeChangedSinceLastApply() {
        try {
            return !ThemePackEditorColors.themeSignature(requireContext())
                    .equals(appliedThemeSignature);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * onResume fallback: applies the theme in place when the epoch/theme
     * signature changed since this fragment last applied it (covers changes
     * made while the editor was backgrounded or minimized).
     */
    public void maybeApplyThemeInPlace() {
        if (editor == null) return;
        try {
            if (themeChangedSinceLastApply()) applyThemeInPlace();
        } catch (Exception ignored) {
        }
    }

    /** Records the signature now applied, so onResume diffs start from here. */
    private void recordAppliedThemeSignature() {
        try {
            if (!isAdded()) return;
            appliedThemeSignature = ThemePackEditorColors.themeSignature(requireContext());
        } catch (Exception ignored) {
        }
    }

    /**
     * Per-editor TextMate registry when the pack ships syntax categories:
     * built from the host-owned merged theme (base editor theme + pack
     * selectors) so pack token colors are enforced without touching the
     * global registry. Null = keep the plain global registry path.
     */

    public void applyPreferences() {
        UiStorePort.Store editorPrefs = UiPortsPrefs.uiStore().open("editor_prefs");
        if (!isSmali && (syntaxPolicy.requestedScope() == null
                || FastSyntaxRegistry.isFastLanguageActive(editor))) {
            applySchemePreference();
        } else if (editor != null && editor.getColorScheme() != null) {
            // Pack supplies its own match highlight: never bury it under the
            // hard-coded constant.
            editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                    ThemePackEditorColors.hasEditorToken(requireContext(),
                            ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)
                            ? editor.getColorScheme().getColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND)
                            : ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
        }
        String fontType = editorPrefs.getString("font_type", "normal");
        Typeface typeface = fontType.equals("normal") ? Typeface.DEFAULT : Typeface.MONOSPACE;
        editor.setTypefaceText(typeface);
        editor.setTypefaceLineNumber(typeface);
        savedFont = fontType;
        String fontSizeStr = editorPrefs.getString("font_size", editorPrefs.getString("pref_font_size", "14"));
        try { editor.setTextSize(Float.parseFloat(fontSizeStr)); } catch (Exception ignored) {}
        int tabSize = 4;
        try {
            tabSize = Integer.parseInt(editorPrefs.getString("pref_tab_size", "4"));
        } catch (Exception ignored) {}
        editor.setTabWidth(tabSize);
        syncLanguageTabSize(editor.getEditorLanguage(), tabSize);
        editor.setLineNumberEnabled(resolveShowLineNumbers(editorPrefs));
        
        // Apply unified editor preferences (line spacing, indent guides, current line highlight,
        // pinned line numbers, blank symbols, invisible chars, auto-indent/brackets);
        // handle word wrap once via applyWordWrapPreference() so large buffers never churn layouts.
        boolean currentPrefWrap = resolveWordWrapEnabled(editorPrefs);
        if (lastObservedPrefWordWrap != null && lastObservedPrefWordWrap != currentPrefWrap) {
            sessionWordWrapOverride = null;
        }
        lastObservedPrefWordWrap = currentPrefWrap;
        applyCommonEditorPreferences(editor, editorPrefs);
        applyWordWrapPreference();
        // updateEditorUI() applies auto syntax and then preferences; the scheme
        // can be replaced again by theme/pack code, so re-register ARSC colors last.
        if (arscResourceSyntax) ArscResourceLanguage.applyColors(editor.getColorScheme());
    }

    private static void syncLanguageTabSize(Language lang, int tabSize) {
        if (lang instanceof ColorPreviewLanguageWrapper) {
            lang = ((ColorPreviewLanguageWrapper) lang).getDelegate();
        }
        if (lang instanceof CustomAutoComplete) {
            lang = ((CustomAutoComplete) lang).getWrappedLanguage();
        }
        if (lang instanceof TextMateLanguage) {
            ((TextMateLanguage) lang).setTabSize(tabSize);
        }
    }

    /** Use the current editor preference throughout initialization; retain the legacy fallback. */
    public static boolean resolveShowLineNumbers(UiStorePort.Store editorPrefs) {
        return editorPrefs.getBoolean("pref_show_line_numbers",
                editorPrefs.getBoolean("show_line_numbers", true));
    }

    /** Reads the unified word-wrap toggle with legacy key fallback. */
    private static boolean resolveWordWrapEnabled(UiStorePort.Store editorPrefs) {
        return editorPrefs != null
                && editorPrefs.getBoolean("wrap_text", editorPrefs.getBoolean("pref_word_wrap", false));
    }

    // NOTE: Word wrap application is owned by applyWordWrapPreference(), not here.
    private static void applyCommonEditorPreferences(CodeEditor editor, UiStorePort.Store prefs) {
        EditorHelper.applyCommonEditorPreferences(editor, prefs, false);
    }

    public CodeEditor getEditor() { return editor; }

    // Wiring scaffold. Lane U1 owns the real binding implementation.
    EditorSession businessSession;
    private SoraEditorBinding soraBinding;

    /**
     * Binds one business session to this view. Binding the same session
     * twice is a no-op. Binding a different session detaches the old one.
     */
    public void bindEditorSession(EditorSession session) {
        if (session == businessSession && soraBinding != null) return;
        if (soraBinding != null) {
            soraBinding.detach();
            soraBinding = null;
        }
        businessSession = session;
        if (session != null) {
            session.setMaxUndoStackSize(largeFileMode ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        if (session != null && editor != null) {
            soraBinding = SoraEditorBinding.attach(editor, session);
        }
    }

    /**
     * Binds a business session for any text family and projects the given text
     * through SoraEditorBinding so the projection records no history. Pass the
     * initial text used to create the session so document and view stay aligned.
     */
    public void attachSessionAndProject(EditorSession session, CharSequence text,
                                        boolean recordPosition) {
        bindEditorSession(session);
        if (businessSession == null || soraBinding == null || editor == null) return;
        Content target = text instanceof Content ? (Content) text : new Content(text);
        applyWordWrapPreferenceFor(target);
        isInitializing = true;
        try {
            soraBinding.project(target, recordPosition);
        } finally {
            isInitializing = false;
        }
        refreshBusinessState();
    }

    /**
     * Obtains the DEX business session for this tab and binds it. DEX smali
     * source tabs (type 0) only; Java, read-only, and non-DEX editors keep
     * the legacy Sora undo path.
     */
    void bindDexBusinessSession(String text) {
        if (type != TYPE_SMALI || !isSmali || editor == null
                || !(getActivity() instanceof DexEditorActivity)) return;
        bindEditorSession(((DexEditorActivity) getActivity())
                .obtainEditorSession(className, text != null ? text : ""));
        projectFromDocument();
    }

    public EditorSession editorSession() {
        return businessSession;
    }

    /**
     * Undoes through the session, projects the result into the view, and
     * refreshes activity and callback state through the projection path.
     */
    public boolean undoFromBusiness() {
        if (businessSession == null) return false;
        boolean result = businessSession.undo();
        if (result) projectFromDocument();
        return result;
    }

    /**
     * Redoes through the session, projects the result into the view, and
     * refreshes activity and callback state through the projection path.
     */
    public boolean redoFromBusiness() {
        if (businessSession == null) return false;
        boolean result = businessSession.redo();
        if (result) projectFromDocument();
        return result;
    }

    public boolean canUndoFromBusiness() {
        return businessSession != null && businessSession.canUndo();
    }

    public boolean canRedoFromBusiness() {
        return businessSession != null && businessSession.canRedo();
    }

    public boolean isBusinessDirty() {
        return businessSession != null && businessSession.document().isDirty();
    }

    /**
     * Projects the business snapshot into the view. After binding, the
     * projection goes through {@link SoraEditorBinding#project}; a raw
     * {@code editor.setText} would leave the binding on a dead Content.
     * The projection suppresses the legacy ContentChangeEvent path, then
     * this method refreshes undo, redo, and save state explicitly.
     */
    public void projectFromDocument() {
        if (businessSession == null || editor == null) return;
        DocumentSnapshot snapshot = businessSession.document().snapshot();
        CharSequence text = snapshot.region(0, snapshot.length());
        if (soraBinding == null) {
            editor.setText(text);
            return;
        }
        isInitializing = true;
        try {
            soraBinding.project(text instanceof Content ? (Content) text : new Content(text), true);
        } finally {
            isInitializing = false;
        }
        refreshBusinessState();
    }

    /** Refreshes undo, redo, and save state after a business projection. */
    private void refreshBusinessState() {
        updateInteractiveStatusStrip();
        Activity act = getActivity();
        if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).handleUndoRedo();
        }
        if (callback != null) {
            callback.onUndoRedoChanged(canUndoFromBusiness(), canRedoFromBusiness());
        }
    }

    /** Result-launcher bridge for external editor plugins (see TextActionWindow). */
    private void launchExternalEditor(Intent intent) {
        try {
            externalEditorLauncher.launch(intent);
        } catch (Exception ignored) {
        }
    }
    public String getCode() { return editor.getText().toString(); }
    public String getClassName() { return className; }
    public int getType() { return type; }
    public boolean isSmaliFile() { return isSmali; }
    public void setClosing(boolean closing) { this.isClosing = closing; }

    public void setText(CharSequence text) {
        if (editor != null) {
            // Keep initialContentText updated only for small String buffers (e.g. Dex Smali/Java tabs),
            // never materializing multi-MB Content documents from TextEditorActivity into a duplicate String.
            initialContentText = (text instanceof Content) ? null : (text != null ? text.toString() : null);
            isInitializing = true;
            contentApplied = true;
            sessionWordWrapOverride = null;
            try {
                // The vendored Sora overload's boolean means reuse Content, not copy.
                editor.setText(text, text instanceof Content, null);
                applyWordWrapPreference();
                updateInteractiveStatusStrip();
            } finally {
                isInitializing = false;
            }
            bindDexBusinessSession(text != null ? text.toString() : null);
        } else {
            contentApplied = false;
            initialContentText = text != null ? text.toString() : null;
        }
    }

    /**
     * Replaces the whole buffer as one undoable batch edit. Unlike setText this
     * preserves undo/redo stacks and marks the tab modified instead of saved.
     */
    public boolean replaceTextUndoable(CharSequence text) {
        if (editor == null || text == null) return false;
        Content content = editor.getText();
        String next = text.toString();
        if (next.contentEquals(content)) return false;
        int lastLine = content.getLineCount() - 1;
        int lastColumn = content.getColumnCount(lastLine);
        if (soraBinding != null) {
            // Bound DEX tab: fold the full-document replace into one batch.
            soraBinding.suppressWhile(() ->
                    content.replace(0, 0, lastLine, lastColumn, next));
        } else {
            content.beginBatchEdit();
            try {
                content.replace(0, 0, lastLine, lastColumn, next);
            } finally {
                content.endBatchEdit();
            }
        }
        updateInteractiveStatusStrip();
        Activity act = getActivity();
        if (act instanceof DexEditorActivity dexActivity) {
            dexActivity.onContentModified(className);
            dexActivity.handleUndoRedo();
        }
        updateUndoRedoButtons();
        return true;
    }

    boolean largeFileMode;
    private boolean hasUltraLongLine;
    @Nullable
    Boolean sessionWordWrapOverride;
    @Nullable
    Boolean lastObservedPrefWordWrap;

    private boolean resolveEffectiveWordWrap() {
        return UnifiedEditorLargeFileHelper.resolveEffectiveWordWrap(
                editor != null ? editor.getText() : null, sessionWordWrapOverride,
                largeFileMode, hasUltraLongLine, editorPrefs, () -> resolveWordWrapEnabled(editorPrefs));
    }

    private void applyWordWrapPreference() {
        applyWordWrapPreferenceFor(editor != null ? editor.getText() : null);
    }

    private void applyWordWrapPreferenceFor(@Nullable Content content) {
        UnifiedEditorLargeFileHelper.applyWordWrapFor(
                editor, content, sessionWordWrapOverride, largeFileMode, hasUltraLongLine,
                editorPrefs, () -> resolveWordWrapEnabled(editorPrefs));
    }

    /** Keep expensive grammars, whole-document wrapping and IME extraction off large buffers. */
    public void setLargeFileMode(boolean large) {
        setLargeFileMode(large, false);
    }

    /** Variant that tracks ultra-long single lines so fast chunked word-wrap can keep scrolling smooth. */
    public void setLargeFileMode(boolean large, boolean longLine) {
        if (businessSession != null) {
            businessSession.setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        if (editor == null) {
            largeFileMode = large;
            hasUltraLongLine = longLine;
            return;
        }
        boolean changed = largeFileMode != large || hasUltraLongLine != longLine;
        largeFileMode = large;
        hasUltraLongLine = longLine;
        editor.getProps().disableTextExtracting = large;
        editor.getProps().maxIPCTextLength = large ? 4096 : 32768;
        editor.getProps().maxAccessibilityTextLength = large ? 4096 : 100000;
        editor.getProps().cacheRenderNodeForLongLines = !longLine;
        editor.setHardwareAcceleratedDrawAllowed(true);
        editor.getText().setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        if (businessSession != null) {
            businessSession.setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        applyWordWrapPreference();
        if (changed) applyAutoSyntax();
    }

    public void setAxml(boolean axml) { this.axml = axml; }

    public boolean isAxml() { return axml; }

    // shortcut: kept for PagedTextEditorActivity, the last non-DEX caller.
    // Remove when that lane migrates to the business session dirty state.
    public void markSaved() { saved = true; }


    private void recordPosition(int line, int col) {
        UnifiedEditorNavigationOps.recordPosition(this, line, col);
    }

    public boolean canGoBack() { return historyPointer > 0; }
    public boolean canGoForward() { return historyPointer < navigationHistory.size() - 1; }


    public void navigateHistory(boolean forward) {
        UnifiedEditorNavigationOps.navigateHistory(this, forward);
    }

        public void showSearchPanel() { searchPanel.setVisibility(View.VISIBLE); }

    /** Moves the cursor to the start of the current line, recording the old position. */
    public void jumpToStartOfLine() {
        Cursor c = editor.getCursor();
        recordPosition(c.getLeftLine(), c.getLeftColumn());
        editor.setSelection(c.getLeftLine(), 0);
    }

    /** Moves the cursor to the end of the current line, recording the old position. */
    public void jumpToEndOfLine() {
        Cursor c = editor.getCursor();
        recordPosition(c.getLeftLine(), c.getLeftColumn());
        editor.setSelection(c.getLeftLine(), editor.getText().getColumnCount(c.getLeftLine()));
    }


    void showInvalidRegexError(PatternSyntaxException e) {
        UnifiedEditorSearchOps.showInvalidRegexError(this, e);
    }

    void goToMatch(boolean next) {
        UnifiedEditorSearchOps.goToMatch(this, next);
    }

    private void performSearch() {
        UnifiedEditorSearchOps.performSearch(this);
    }

    private void performReplace() {
        UnifiedEditorSearchOps.performReplace(this);
    }

    private void performReplaceAll() {
        UnifiedEditorSearchOps.performReplaceAll(this);
    }

    public void loadBottomBarFunctions() {
        if (symbolInputView == null) return;
        try {
            SymbolDrawerMigration.migrate(requireContext());
            symbolInputView.onHostResume();
        } catch (Exception e) {
            if (getContext() != null) new ErrorUtil(getActivity()).showError(e);
        }
    }

    void openSymbolDrawerScreen(boolean settings) {
        if (getContext() != null)
            startActivity(new Intent(requireContext(), SymbolDrawerActivity.class)
                    .putExtra(SymbolDrawerActivity.EXTRA_SETTINGS, settings));
    }

    @Override
    public void onDestroyView() {
        if (symbolInputView != null) {
            symbolInputView.setOnSymbolActionListener(null);
            symbolInputView.setOnOpenManagerListener(null);
            symbolInputView.setOnOpenSettingsListener(null);
        }
        symbolActionHost = null;
        symbolInputView = null;
        // Detach the business binding with the view. Sora history stays off;
        // detach never re-enables it.
        if (soraBinding != null) {
            soraBinding.detach();
            soraBinding = null;
        }
        businessSession = null;
        // The editor view that held the applied syntax language is going away.
        // Forget the applied record so a recreated view (FragmentStateAdapter
        // page switching keeps the fragment instance while recreating views)
        // re-applies the requested scope instead of being deduped away, and
        // clear the stale view reference so an in-flight grammar load can never
        // attach a language to a destroyed editor (the completion callback
        // re-checks editor/isAdded and drops into a retryable state instead).
        syntaxPolicy.onViewDestroyed();
        contentApplied = false;
        editor = null;
        super.onDestroyView();
    }

    boolean executeBottomBarCustomAction(int actionId, String text, String secondText, String options) {
        return UnifiedEditorBottomBarOps.executeBottomBarCustomAction(this, actionId, text, secondText, options);
    }

    public void showEditMenu(View anchor) {
        EditorLineActionOps.showEditMenu(this, anchor);
    }

    public void formatCurrentDocument() {
        EditorLineActionOps.formatCurrentDocument(this);
    }

    public void cleanControlFlow() {
        EditorLineActionOps.cleanControlFlow(this);
    }

    public void compressCurrentDocument() {
        EditorLineActionOps.compressCurrentDocument(this);
    }

    static final class SyntaxEntry {
        final String label;
        @Nullable final String scope;
        final boolean custom;

        SyntaxEntry(@NonNull String label, @Nullable String scope, boolean custom) {
            this.label = label;
            this.scope = scope;
            this.custom = custom;
        }
    }

    static final class SyntaxRowHolder {
        final RadioButton radio;
        final ImageButton btnExport;
        final ImageButton btnDelete;

        SyntaxRowHolder(RadioButton radio, ImageButton btnExport, ImageButton btnDelete) {
            this.radio = radio;
            this.btnExport = btnExport;
            this.btnDelete = btnDelete;
        }
    }

    public void showSyntaxDialog() {
        UnifiedEditorDialogHelper.showSyntaxDialog(this);
    }

    ImageButton createSyntaxActionButton(@NonNull Context context, int iconRes,
            int contentDescRes, int iconColor, int borderlessBgRes) {
        int size = dpToPx(context, 48);
        int pad = dpToPx(context, 12);
        ImageButton button = new ImageButton(context);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        button.setPadding(pad, pad, pad, pad);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setImageResource(iconRes);
        button.setColorFilter(iconColor);
        button.setContentDescription(getString(contentDescRes));
        button.setFocusable(false);
        if (borderlessBgRes != 0) button.setBackgroundResource(borderlessBgRes);
        return button;
    }

    void showExportFormatDialog(@NonNull SyntaxEntry entry) {
        if (entry.scope == null) return;
        String[] formats = {
                getString(R.string.syntax_export_format_json),
                getString(R.string.syntax_export_format_mtsx)
        };
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(requireContext())
                .setTitle(R.string.syntax_export_format_title)
                .setItems(formats, (d, which) -> launchSyntaxExport(entry, which == 1))
                .setNegativeButton(R.string.cancel, null));
        UnifiedEditorFragmentMergeHelper.applyFontToListRows(dialog);
    }

    private void launchSyntaxExport(@NonNull SyntaxEntry entry, boolean asMtsx) {
        if (entry.scope == null) return;
        pendingExportSyntaxScope = entry.scope;
        pendingExportSyntaxLabel = entry.label;
        pendingExportSyntaxCustom = entry.custom;
        pendingExportAsMtsx = asMtsx;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE,
                CustomSyntaxManager.suggestedExportFileName(entry.label, asMtsx));
        try {
            syntaxExportLauncher.launch(intent);
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Failed to launch syntax export picker", e);
            if (getActivity() != null) {
                MpFeedback.show(requireActivity(), getString(R.string.syntax_export_failed), null);
            }
        }
    }

    void confirmDeleteSyntax(@NonNull SyntaxEntry entry, @NonNull List<SyntaxEntry> entries,
            @NonNull int[] selectedIndex, @NonNull ArrayAdapter<SyntaxEntry> adapter) {
        if (entry.scope == null) return;
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(requireContext())
                .setTitle(R.string.syntax_delete)
                .setMessage(getString(R.string.syntax_delete_confirm, entry.label))
                .setPositiveButton(R.string.syntax_delete, (d, which) ->
                        performDeleteSyntax(entry, entries, selectedIndex, adapter))
                .setNegativeButton(R.string.cancel, null));
    }

    private void performDeleteSyntax(@NonNull SyntaxEntry entry, @NonNull List<SyntaxEntry> entries,
            @NonNull int[] selectedIndex, @NonNull ArrayAdapter<SyntaxEntry> adapter) {
        Context ctx = getContext();
        if (ctx == null || entry.scope == null) return;
        if (entry.custom) {
            CustomSyntaxManager.deleteCustomSyntax(ctx, entry.scope);
        } else {
            CustomSyntaxManager.hideBuiltInSyntax(ctx, entry.label);
        }
        String currentScope = currentEffectiveScope(ctx);
        boolean deletedWasActive = entry.scope.equals(currentScope);
        entries.remove(entry);
        if (deletedWasActive) {
            String nextScope = UnifiedEditorSyntaxCatalog.hasSyntaxScope(entries, entry.scope)
                    ? entry.scope
                    : resolveFallbackScopeAfterDelete(ctx, entry.scope);
            syntaxPolicy.onViewDestroyed();
            applySyntax(nextScope);
            selectedIndex[0] = indexOfSyntaxScope(entries, nextScope);
        } else {
            selectedIndex[0] = indexOfSyntaxScope(entries, currentScope);
        }
        adapter.notifyDataSetChanged();
        if (getActivity() != null) {
            MpFeedback.show(requireActivity(), getString(R.string.syntax_deleted, entry.label), null);
        }
    }

    @NonNull
    static List<SyntaxEntry> buildVisibleSyntaxEntries(@NonNull Context context) {
        return UnifiedEditorSyntaxCatalog.buildVisibleSyntaxEntries(context);
    }

    @Nullable
    String currentEffectiveScope(@NonNull Context context) {
        if (syntaxPolicy.currentGeneration() == 0 && isSmali) {
            return CustomSyntaxManager.isBuiltInHidden(context, "Smali") ? null : "source.smali";
        }
        return syntaxPolicy.requestedScope();
    }

    static int indexOfSyntaxScope(@NonNull List<SyntaxEntry> entries, @Nullable String scope) {
        return UnifiedEditorSyntaxCatalog.indexOfSyntaxScope(entries, scope);
    }





    @Nullable
    private String resolveFallbackScopeAfterDelete(@NonNull Context context, @NonNull String deletedScope) {
        if (isSmali) {
            return CustomSyntaxManager.isBuiltInHidden(context, "Smali") ? null : "source.smali";
        }
        String fallback = resolveAutoScope();
        return deletedScope.equals(fallback) ? null : fallback;
    }

    static int dpToPx(@NonNull Context context, int dp) {
        return UnifiedEditorSyntaxCatalog.dpToPx(context, dp);
    }

    static int resolveThemeResource(@NonNull Context context, int attr) {
        return UnifiedEditorSyntaxCatalog.resolveThemeResource(context, attr);
    }

    static int resolveThemeColor(@NonNull Context context, int attr, int fallback) {
        return UnifiedEditorSyntaxCatalog.resolveThemeColor(context, attr, fallback);
    }

    /** Sets the real file name used to auto-detect the syntax, then re-applies it. */
    public void setFileName(String name) {
        this.fileName = name;
        if (editor != null) applyAutoSyntax();
    }

    /**
     * Enables the dedicated highlighting for the ARSC resource editor. Only
     * ArscTextActivity calls this; ordinary XML files keep their normal syntax.
     */
    public void setArscResourceSyntax(boolean enabled) {
        this.arscResourceSyntax = enabled;
        if (editor != null) applyAutoSyntax();
    }

    /** Re-detects and applies highlighting from the current file name / axml flag. */
    public void applyAutoSyntax() {
        if (isSmali) return;
        if (arscResourceSyntax) { applyArscResourceSyntax(); return; }
        String autoScope = resolveAutoScope();
        if (largeFileMode) {
            UnifiedEditorLargeFileHelper.applyLargeFileSyntax(
                    editor, autoScope, hasUltraLongLine, this::applySyntax);
            return;
        }
        applySyntax(autoScope);
    }

    private void applyArscResourceSyntax() {
        if (editor == null) return;
        ArscResourceLanguage language = new ArscResourceLanguage(editor);
        editor.setEditorLanguage(language);
        syntaxPolicy.recordExternalApplied("arsc-resource", language);
        applySchemePreference();
    }

    @Nullable
    private String resolveAutoScope() {
        Context ctx = getContext();
        String targetName = fileName != null ? fileName : title;
        if (axml) {
            return (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, "text.xml")) ? "text.xml" : null;
        }
        String customScope = ctx != null ? FastSyntaxRegistry.findCustomScope(ctx, targetName, this::onCustomSyntaxesLoaded) : null;
        if (customScope != null) return customScope;
        String builtIn = EditorTextMateOps.detectScope(targetName);
        if (builtIn != null && (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, builtIn))) return builtIn;
        // Name-based detection misses extensionless JSON (content-provider
        // ids, files renamed without extension): sniff the document head so
        // such files still get JSON highlighting instead of plain text.
        if (editor != null && editor.getText() != null
                && JsonEditorModePolicy.looksLikeJson(editor.getText())
                && (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, "source.json"))) {
            return "source.json";
        }
        return null;
    }



    /** Applies a TextMate scope (null = plain text), loading the grammar lazily off-thread. */
    public void applySyntax(String scope) {
        if (editor == null) return;
        // Theme/pack changed: clear bookkeeping so stale pack colors never stick.
        if (scope != null && themeChangedSinceLastApply()) syntaxPolicy.onViewDestroyed();
        if (tryApplyFastSyntax(scope)) { lastTextMateRegistry = null; return; }
        SyntaxApplyPolicy.Decision decision = syntaxPolicy.onRequest(scope, syntaxPolicy.isAppliedToEditor(editor.getEditorLanguage()));
        switch (decision) {
            case SKIP_APPLIED:
                // Requested scope is live on the editor; only refresh colors so a
                // theme/night-mode change made since the last application shows up.
                if (scope == null) applySchemePreference();
                else ensureTextMateScheme();
                return;
            case AWAIT_IN_FLIGHT:
                // A worker for exactly this request is still running; its completion
                // will apply the language. Do not spawn a duplicate load.
                return;
            case APPLY_PLAIN: {
                Language plain = new EmptyLanguage();
                boolean wasEditable = editor.getEditable();
                editor.setEditorLanguage(plain);
                // Swapping the language must never change whether the user
                // can tap into the text; plain mode is still an editor.
                editor.setEditable(wasEditable);
                syntaxPolicy.onLanguageApplied(plain, syntaxPolicy.currentGeneration());
                applySchemePreference();
                return;
            }
            case LOAD_ASYNC:
            default:
                break;
        }
        final int generation = syntaxPolicy.currentGeneration();
        final Context appContext = requireContext().getApplicationContext();
        final String finalScope = scope;
        AppExecutors.io().execute(() -> {
            EditorTextMateOps.LoadedSyntax loaded = EditorTextMateOps.loadSyntaxLanguage(appContext, finalScope);
            TextMateLanguage language = loaded == null ? null : loaded.language;
            ThemeRegistry languageRegistry = loaded == null ? null : loaded.registry;
            Activity activity = getActivity();
            if (activity == null) {
                // Fragment detached mid-load: invalidate the request so the next
                // applyAutoSyntax retries instead of the dedup skipping it forever,
                // and release the loaded language since no editor will use it.
                EditorTextMateOps.destroyUnused(language);
                syntaxPolicy.onResultDropped(generation);
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isAdded() || editor == null) {
                    EditorTextMateOps.destroyUnused(language);
                    syntaxPolicy.onResultDropped(generation);
                    return;
                }
                if (syntaxPolicy.isCurrent(generation)) {
                    if (language != null) {
                        setTextMateLanguage(language, languageRegistry, generation);
                    } else {
                        // Syntax loading failed - fall back to plain text and log error.
                        // The failure is not recorded as an applied request, so the
                        // next trigger retries the (possibly transient) load.
                        Log.e("UnifiedEditor", "Failed to load syntax for scope: " + finalScope);
                        boolean wasEditable = editor.getEditable();
                        editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new EmptyLanguage(), editor));
                        editor.setEditable(wasEditable);
                        syntaxPolicy.onLoadFailed(generation);
                        applySchemePreference();
                    }
                } else {
                    // Superseded or switched to large-file mode: never attached to
                    // an editor, so release it.
                    EditorTextMateOps.destroyUnused(language);
                    syntaxPolicy.onResultSuperseded(generation);
                }
            });
        });
    }

    /** Language + the TextMate registry it was built against (null registry = global). */


    private void setTextMateLanguage(TextMateLanguage language, ThemeRegistry sourceRegistry, int generation) {
        if (editor == null || language == null) return;
        String reqScope = syntaxPolicy.requestedScope();
        String[] smaliInstr = isSmali ? EditorTextMateOps.getSmaliInstructions() : null;
        Language langToWrap = smaliInstr != null
                ? new CustomAutoComplete(editor, smaliInstr, language)
                : language;
        ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                langToWrap, editor, io.github.abdurazaaqmohammed.ui.editor.StructuredCodeFormatter.forScope(reqScope));
        if (isSmali || (reqScope != null && reqScope.contains("smali"))) {
            wrapper.setHighlightSmaliMethods(true);
        }
        syncLanguageTabSize(wrapper, editor.getTabWidth());
        boolean wasEditable = editor.getEditable();
        editor.setEditorLanguage(wrapper);
        editor.setEditable(wasEditable);
        // Record what is actually live on the editor so the next applySyntax call
        // can verify it instead of trusting a previously requested scope.
        syntaxPolicy.onLanguageApplied(wrapper, generation);
        lastTextMateRegistry = sourceRegistry;
        ensureTextMateScheme(sourceRegistry);
    }

    /** Scheme refresh against the registry backing the currently live language. */
    private void ensureTextMateScheme() {
        ensureTextMateScheme(lastTextMateRegistry);
    }

    /** (Re)applies the TextMate color scheme to the editor, rebuilding it after a theme change.
     *  The scheme instance is always fresh and per-editor; pack colors are
     *  applied after creation so they win over everything else. */
    private void ensureTextMateScheme(ThemeRegistry sourceRegistry) {
        if (editor == null) return;
        try {
            editor.setColorScheme(EditorTextMateOps.createEditorColorScheme(requireContext(), sourceRegistry));
            applyPackEditorColors();
            recordAppliedThemeSignature();
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Color scheme error", e);
        }
    }

    /** Releases a fully loaded language that will never be attached to an editor. */


    public void showJumpToLineDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.jump_to_line), null, false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        // Keep TYPE_CLASS_TEXT (not number): EditorStatusHelper.parseJumpTarget
        // also accepts "line:col" targets such as "15:8".
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        AppFont.applyTo(input);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.jump_to_line)
                .setView(container)
                .setPositiveButton(R.string.go, (dialog, which) -> {
                    int[] target = EditorStatusHelper.parseJumpTarget(
                            input.getText().toString(), editor.getLineCount());
                    if (target == null) return;
                    int col = Math.min(target[1], editor.getText().getColumnCount(target[0]));
                    recordPosition(editor.getCursor().getLeftLine(), editor.getCursor().getLeftColumn());
                    editor.setSelection(target[0], col, true);
                    editor.ensureSelectionVisible();
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showStyled(builder);
    }

    void showCharsetDialog(boolean reload) {
        UnifiedEditorFragmentMergeHelper.showCharsetDialog(requireContext(), getActivity(), reload);
    }

    void showLinebreakDialog() {
        DialogUtil.showStyled(BaseDialog.builder(requireContext())
                .setTitle(R.string.set_linebreak_type)
                .setItems(LINEBREAKS, (dialog, which) -> {
                    LineSeparator ls = which == 0 ? LineSeparator.LF : which == 1 ? LineSeparator.CRLF : LineSeparator.CR;
                    editor.setLineSeparator(ls);
                    refreshStatusStrip();
                    MpFeedback.show(requireActivity(),
                            getString(R.string.linebreak_type_set_to, LINEBREAKS[which]), null);
                }));
    }

    public void showStatistics() {
        String text = editor.getText().toString();
        int bytes = text.getBytes().length;
        int chars = text.length();
        int words = text.isEmpty() ? 0 : text.trim().split("\\s+").length;
        int lines = editor.getLineCount();
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(requireContext())
                .setTitle(R.string.stats)
                .setMessage(getString(R.string.statss, bytes, chars, words, lines))
                .setPositiveButton(android.R.string.ok, null));
    }

    void setClipboard(CharSequence text) {
        EditorClipboardOps.setClipboard(requireContext(), text);
    }

    CharSequence getClipboard() {
        return EditorClipboardOps.getClipboard(requireContext());
    }

        public void navigateTo(int lineNum, String query) { navigateTo(lineNum, -1, query); }

    public void navigateToLine(int lineNum, int column) {
        UnifiedEditorNavigationOps.navigateToLine(this, lineNum, column);
    }

    public void navigateTo(final int lineNum, final int column, final String query) {
        UnifiedEditorNavigationOps.navigateTo(this, lineNum, column, query);
    }

    private void navigateTo(final int lineNum, final int column, final String query, final int attempt) {
        UnifiedEditorNavigationOps.navigateTo(this, lineNum, column, query, attempt);
    }

    private void scrollSelectionIntoView() {
        UnifiedEditorNavigationOps.scrollSelectionIntoView(this);
    }

    private void scrollSelectionIntoView(final int attempt) {
        UnifiedEditorNavigationOps.scrollSelectionIntoView(this, attempt);
    }

    public void showMethodFieldList() {
        UnifiedEditorSmaliNavOps.showMethodFieldList(this);
    }

    public void extractMethodFieldInfo(final String target) {
        if (!isSmali) return;
        new ExtractMethodFieldInfoTask(this, target).execute();
    }

    @Override
    public void _updateEditorLineNumber(String lineNumber) {
        UnifiedEditorSmaliNavOps.updateEditorLineNumber(this, lineNumber);
    }

    public void smali2java() {
        UnifiedEditorSmaliNavOps.smali2java(this);
    }

    public void showInstructionsQuery() {
        UnifiedEditorSmaliNavOps.showInstructionsQuery(this);
    }

    private class TextActionCallback implements TextActionWindow.ItemClickCallBack {
        private final String currentClassName;
        TextActionCallback(String className) { this.currentClassName = className; }

        @Override
        public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability() {
            Activity activity = getActivity();
            if (activity instanceof DexEditorActivity) {
                return io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.FULL_DEX;
            }
            return isSmali
                    ? io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.LABELS_ONLY
                    : io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.NONE;
        }

        @Override
        public void onClickGoTo(View view, String text) {
            if (text == null || "NotAvailable".equals(text)) return;
            Activity activity = getActivity();
            if (text.startsWith(":")) {
                if (isSmali || activity instanceof DexEditorActivity) {
                    showLabelsCompletion(text.replace("}", ""));
                } else {
                    notifyGoToDexOnly(activity);
                }
            } else if (text.startsWith("\"") && text.endsWith("\"") && text.length() >= 2) {
                handleTraceStringClick(view, text, currentClassName);
            } else if (activity instanceof DexEditorActivity dexActivity) {
                dexActivity.goTo(text, currentClassName);
            } else {
                notifyGoToDexOnly(activity);
            }
        }

        private void notifyGoToDexOnly(Activity activity) {
            if (activity != null) {
                MpFeedback.show(activity, activity.getString(R.string.editor_go_to_dex_only), null);
            }
        }

        private void handleTraceStringClick(View view, String text, String currentClassName) {
            Activity act = getActivity();
            if (!(act instanceof DexEditorActivity activity)) {
                notifyGoToDexOnly(act);
                return;
            }

            String rawString = text.length() >= 2 ? SmaliSearchText.unescape(text.substring(1, text.length() - 1)) : text;
            int cursorLine = editor != null && editor.getCursor() != null ? editor.getCursor().getLeftLine() : -1;
            SmaliCursorUtils.MethodInfo methodInfo = (editor != null && cursorLine >= 0)
                    ? SmaliCursorUtils.getMethodInfo(editor.getText(), cursorLine) : null;

            // Anchor on a transient 1px view inside the Activity content frame instead of
            // TextActionWindow's button, which loses its window token immediately on dismiss().
            android.view.ViewGroup contentRoot = act.findViewById(android.R.id.content);
            View tempAnchor = null;
            View anchor = editor != null ? editor : view;
            if (contentRoot != null && view != null) {
                int[] btnLoc = new int[2];
                int[] rootLoc = new int[2];
                view.getLocationOnScreen(btnLoc);
                contentRoot.getLocationOnScreen(rootLoc);
                tempAnchor = new View(act);
                android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(1, 1);
                lp.leftMargin = Math.max(0, btnLoc[0] - rootLoc[0]);
                lp.topMargin = Math.max(0, btnLoc[1] - rootLoc[1] + view.getHeight());
                contentRoot.addView(tempAnchor, lp);
                anchor = tempAnchor;
            }

            final View removeAnchor = tempAnchor;
            // Defer showing until the temp anchor is attached (same
            // post() deferral the raw PopupMenu used); PopupMenus.show
            // shows synchronously, so wrap the whole show in post().
            final View popupAnchor = anchor;
            popupAnchor.post(() -> {
            androidx.appcompat.widget.PopupMenu popup = PopupMenus.show(popupAnchor, menu -> {
                if (methodInfo != null && methodInfo.startLine >= 0) {
                    String mName = methodInfo.name != null ? methodInfo.name : "method";
                    menu.add(0, 1, 0, getString(R.string.trace_to_method) + " (" + mName + ")");
                    menu.add(0, 2, 1, getString(R.string.trace_method_callers));
                    menu.add(0, 3, 2, getString(R.string.decompile_method_java));
                }
                menu.add(0, 4, 3, getString(R.string.trace_string_usages));
            }, item -> {
                switch (item.getItemId()) {
                    case 1:
                        if (methodInfo != null && methodInfo.startLine >= 0) {
                            editor.jumpToLine(methodInfo.startLine + 1);
                            editor.setSelection(methodInfo.startLine, 0);
                        }
                        break;
                    case 2:
                        if (methodInfo != null && methodInfo.name != null) {
                            String proto = extractProto(methodInfo.signature);
                            activity.searchMethodUsages(currentClassName, methodInfo.name, proto, false);
                        }
                        break;
                    case 3:
                        if (methodInfo != null && methodInfo.name != null) {
                            activity.decompileMethodToJava(currentClassName, methodInfo.name);
                        }
                        break;
                    case 4:
                        activity.searchStringInClasses(rawString);
                        break;
                }
                return true;
            });
            popup.setOnDismissListener(p -> {
                if (removeAnchor != null && removeAnchor.getParent() instanceof android.view.ViewGroup parent) {
                    parent.removeView(removeAnchor);
                }
            });
            });
        }

        @Override
        public void onClickTranslate(View view, String text) {
            if (!sharedPreferences.contains("selectedPackage")) {
                Activity _context = requireActivity();
                MpFeedback.show(_context, _context.getString(R.string.sel_tl), null);
                showAvailableTranslationDlg();
                return;
            }
            try {
                String packageName = sharedPreferences.getString("selectedPackage", "");
                packageManager.getPackageInfo(packageName, 0);
                Intent intent = new Intent("android.intent.action.PROCESS_TEXT");
                intent.setType("text/plain");
                intent.putExtra("android.intent.extra.PROCESS_TEXT", text);
                intent.putExtra("android.intent.extra.PROCESS_TEXT_READONLY", true);
                intent.setPackage(packageName);
                startActivity(intent);
            } catch (PackageManager.NameNotFoundException e) {
                preferencesEditor.remove("selectedPackage");
                preferencesEditor.apply();
                showAvailableTranslationDlg();
            }
        }

        @Override
        public void onLongClickTranslate(View view) { showAvailableTranslationDlg(); }
    }

    private static String extractProto(String signature) {
        return UnifiedEditorSmaliNavOps.extractProto(signature);
    }

    private void showLabelsCompletion(final String query) {
        UnifiedEditorSmaliNavOps.showLabelsCompletion(this, query);
    }

    /** Test seam: when set, supplies PROCESS_TEXT resolvers instead of querying the package manager (emulator has no resolver). */
    @VisibleForTesting
    static Supplier<List<ResolveInfo>> translationServicesOverrideForTest;

    private void showAvailableTranslationDlg() {
        UnifiedEditorTranslationOps.showAvailableTranslationDlg(this);
    }

    public static void clearCache() {
        EditorTextMateOps.clearCache();
    }

    public String getCurrentLineSmaliInstruction() {
        return UnifiedEditorSmaliNavOps.getCurrentLineSmaliInstruction(this);
    }

    public void searchFor(String query, boolean useRegex, boolean matchCase) {
        UnifiedEditorSearchOps.searchFor(this, query, useRegex, matchCase);
    }

    public void showFileMenu(View anchor) {
        UnifiedEditorFileMenuOps.showFileMenu(this, anchor);
    }

}
