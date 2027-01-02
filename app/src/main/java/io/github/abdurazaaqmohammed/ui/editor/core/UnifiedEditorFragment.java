package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSafetyRules;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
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
import io.github.abdurazaaqmohammed.ui.common.util.ToolbarTitlePopup;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SoraSymbolActionHost;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerActivity;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerMigration;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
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
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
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

import org.eclipse.tm4e.core.registry.IGrammarSource;
import org.eclipse.tm4e.core.registry.IThemeSource;

import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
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
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.text.LineSeparator;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.DirectAccessProps;
import io.github.rosemoe.sora.widget.EditorSearcher;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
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
    private static final String KEY_EDITOR_SEARCH = "editor_search_history";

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

    private CodeEditor editor;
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
                    CustomSyntaxManager.CustomSyntaxInfo imported = null;
                    Exception error = null;
                    try {
                        imported = CustomSyntaxManager.importSyntax(appContext, uri);
                    } catch (Exception e) {
                        error = e;
                        Log.e("UnifiedEditor", "Syntax import failed", e);
                    }
                    final CustomSyntaxManager.CustomSyntaxInfo info = imported;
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
    private LinearLayout searchPanel, replacePanel, linearHeader, linearRight;
    private ToolbarTitlePopup headerTitlePopup;
    private SymbolDrawerView symbolInputView;
    private View symbolToggleBar;
    private ImageView symbolToggleArrow;
    private boolean symbolBarExpanded;
    private SoraSymbolActionHost symbolActionHost;
    private TextInputLayout searchInputLayout;
    private EditText searchInput, replaceInput;
    private View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch;
    private MaterialButton btnReplaceAll;
    //private SymbolInputView symbolInput;
    private ProgressBar loadingProgress;
    private TextView textviewLineNo, textviewLineNoDivider, methodName, textviewLeft;
    private String headerTitleOverride = null;
    //private View symbolInputContainer;

    private String className = "";
    private String title = "";
    // Real file name backing this editor, used to auto-detect the syntax.
    private String fileName = null;
    // Syntax request bookkeeping: scope requested last, worker generation and the
    // language actually live on the editor. The policy must decide from the real
    // editor state instead of a recorded scope alone, otherwise a scope that
    // matches a previous request is never re-applied after the editor view is
    // recreated (config change) or after a dropped/failed async load, which left
    // XML/AndroidManifest.xml intermittently without highlighting.
    private final SyntaxApplyPolicy syntaxPolicy = new SyntaxApplyPolicy();
    private int type = TYPE_TEXT;
    private boolean isSmali = false;
    private String initialContentText;
    // shortcut: legacy dirty flag for non-DEX text editors only.
    // PagedTextEditorActivity still calls markSaved(). DEX smali tabs
    // use isBusinessDirty(); do not read this flag on the DEX path.
    private boolean saved = true;
    private boolean axml = false;
    /** ARSC resource editor uses a dedicated MT Manager-style highlighter, not generic XML. */
    private boolean arscResourceSyntax = false;

    private boolean matchCase = false, regex = false, wholeWord = false, replaceMode = false;
    private String lastSearchQuery;
    private Integer lastSearchType;
    private boolean lastIgnoreCase;
    private int pendingReplaceGeneration = 0;
    private final List<int[]> navigationHistory = new ArrayList<>();
    private int historyPointer = -1;
    private boolean isNavigating = false;

    private boolean isClosing = false, isReload = false, isInitializing = true, contentApplied = false;
    private EditorPositionManager positionManager;
    private UiStorePort.Store editorPrefs, sharedPreferences;
    private UiStorePort.Store.Editor preferencesEditor;
    private PackageManager packageManager;
    private String savedFont = "normal";
    private SmaliCursorUtils.MethodInfo currentMethodInfo;

    private static boolean tmRegistered = false;
    private static volatile String[] cachedInstructions;
    private static String cachedThemeName;

    /** Signature of the editor theme state this fragment last applied (epoch diff). */
    private String appliedThemeSignature;
    /** Registry backing the currently live TextMate language (null = global). */
    private ThemeRegistry lastTextMateRegistry;

    // Built-in scopes use assets/fast_syntaxes; TextMate initializes lazily only for user custom syntaxes.
    private static final String[] SYNTAX_LABELS = {
            "Plain Text", "Smali", "XML", "AXML", "Java", "C", "C++", "Python", "Lua", "JavaScript",
            "HTML", "CSS", "Markdown", "JSON", "Rust", "Shell", "Prop"
    };
    private static final String[] SYNTAX_SCOPES = {
            null, "source.smali", "text.xml", "text.xml", "source.java", "source.c", "source.cpp", "source.python",
            "source.lua", "source.js", "text.html.basic", "source.css", "text.html.markdown", "source.json",
            "source.rust", "source.shell", "source.prop"
    };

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
    private EditorCallback callback;
    private static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS =
            new ConcurrentHashMap<>();

    public static void deliverCompletedJsonTranslation(@Nullable String path, @Nullable String jsonText) {
        if (path != null && !path.isEmpty() && jsonText != null) {
            COMPLETED_JSON_TRANSLATIONS.put(path, jsonText);
        }
    }

    private java.io.File pendingJsonTranslationFile;
    private final ActivityResultLauncher<Intent> jsonTranslationLauncher =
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
                        updated = readUtf8File(resultFile);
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
        updateHeaderTitle();
    }

    /** Sets the full display name shown in the slim header bar below the toolbar. */
    public void setHeaderTitle(@Nullable String headerTitle) {
        this.headerTitleOverride = headerTitle;
        updateHeaderTitle();
    }

    private boolean isDocumentDirty() {
        Activity activity = getActivity();
        if (activity instanceof TextEditorActivity textActivity) return textActivity.isCurrentTabModified();
        if (activity instanceof ArscTextActivity arscActivity) return arscActivity.isBufferDirty();
        if (activity instanceof DexEditorActivity dexActivity) {
            if (isSmali && isBusinessDirty()) return true;
            DexEditorActivity.EditorTab tab = dexActivity.getTabForClassName(className, type == TYPE_JAVA ? 1 : 0);
            return tab != null && tab.isModified;
        }
        return isBusinessDirty();
    }

    /** Refreshes the slim header bar text and its unsaved marker. */
    public void updateHeaderTitle() {
        if (textviewLeft == null) return;
        String display;
        if (!TextUtils.isEmpty(headerTitleOverride)) {
            display = headerTitleOverride;
        } else if ((isSmali || type == TYPE_JAVA) && !TextUtils.isEmpty(className)) {
            display = className.replace('/', '.');
        } else if (!TextUtils.isEmpty(fileName)) {
            display = fileName;
        } else if (!TextUtils.isEmpty(title)) {
            display = title;
        } else {
            display = getString(R.string.ellipsis);
        }
        if (isDocumentDirty() && !display.startsWith("*")) {
            display = "*" + display;
        }
        if (!TextUtils.equals(textviewLeft.getText(), display)) {
            textviewLeft.setText(display);
        }
    }

    private static final String STATE_SYMBOL_BAR_EXPANDED = "symbol_bar_expanded";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            symbolBarExpanded = savedInstanceState.getBoolean(STATE_SYMBOL_BAR_EXPANDED, false);
        }
        if (getArguments() != null) {
            className = getArguments().getString("className", "");
            title = getArguments().getString("title", "");
            initialContentText = getArguments().getString("content");
            type = getArguments().getInt("type", TYPE_TEXT);
        }
        isSmali = (type == TYPE_SMALI);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_SYMBOL_BAR_EXPANDED, symbolBarExpanded);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        SymbolDrawerMigration.migrate(requireContext());
        isInitializing = true;
        contentApplied = false;
        View view = inflater.inflate(R.layout.fragment_unified_editor, container, false);
        initViews(view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        initializeLogic();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadBottomBarFunctions();
        maybeApplyThemeInPlace();
        applyPreferences();
        reloadActionWindowIfMenuOrderChanged();
        refreshStatusStrip();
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

    private void initViews(View view) {
        editor = view.findViewById(R.id.editor);
        symbolInputView = view.findViewById(R.id.symbol_input_view);
        symbolToggleBar = view.findViewById(R.id.symbol_toggle_bar);
        symbolToggleArrow = view.findViewById(R.id.symbol_toggle_arrow);
        if (symbolToggleBar != null) {
            symbolToggleBar.setOnClickListener(v -> {
                symbolBarExpanded = !symbolBarExpanded;
                applySymbolBarVisibility();
            });
        }
        applySymbolBarVisibility();
        searchPanel = view.findViewById(R.id.search_panel);
        replacePanel = view.findViewById(R.id.replace_panel);
        searchInputLayout = view.findViewById(R.id.search_input_layout);
        searchInput = view.findViewById(R.id.search_input);
        replaceInput = view.findViewById(R.id.replace_input);
        btnSearchPrev = view.findViewById(R.id.btn_search_prev);
        btnSearchNext = view.findViewById(R.id.btn_search_next);
        btnReplaceToggle = view.findViewById(R.id.btn_replace_toggle);
        btnReplaceAll = view.findViewById(R.id.btn_replace_all);
        btnSearchMenu = view.findViewById(R.id.btn_search_menu);
        btnStopSearch = view.findViewById(R.id.btn_stop_search);
//        symbolInput = view.findViewById(R.id.symbol_input);
//        symbolInputContainer = view.findViewById(R.id.symbol_input_container);
        loadingProgress = view.findViewById(R.id.loading_progress);
        linearHeader = view.findViewById(R.id.linear_header);
        linearRight = view.findViewById(R.id.linear_right);
        textviewLineNo = view.findViewById(R.id.textview_lineNo);
        textviewLineNoDivider = view.findViewById(R.id.textview_lineNo_divider);
        methodName = view.findViewById(R.id.methodName);
        if (methodName != null) {
            methodName.setOnClickListener(v -> {
                if (editor == null || editor.getText() == null) return;
                int cursorLine = editor.getCursor().getLeftLine();
                SmaliCursorUtils.MethodInfo info = SmaliCursorUtils.getMethodInfo(editor.getText(), cursorLine);
                if (info == null || info.startLine < 0) return;
                String mName = info.name != null ? info.name : "method";
                PopupMenus.show(v, menu -> {
                    menu.add(0, 1, 0, getString(R.string.trace_to_method) + " (" + mName + ")");
                    menu.add(0, 2, 1, getString(R.string.trace_method_callers));
                    menu.add(0, 3, 2, getString(R.string.decompile_method_java));
                }, item -> {
                    Activity act = getActivity();
                    if (!(act instanceof DexEditorActivity activity)) return false;
                    switch (item.getItemId()) {
                        case 1:
                            editor.jumpToLine(info.startLine + 1);
                            editor.setSelection(info.startLine, 0);
                            break;
                        case 2:
                            if (info.name != null) {
                                String proto = extractProto(info.signature);
                                activity.searchMethodUsages(className, info.name, proto, false);
                            }
                            break;
                        case 3:
                            if (info.name != null) {
                                activity.decompileMethodToJava(className, info.name);
                            }
                            break;
                    }
                    return true;
                });
            });
        }
        textviewLeft = view.findViewById(R.id.textview_left);
        setupInteractiveStatusStrip(view);

        positionManager = EditorPositionManager.getInstance(requireContext());
        editorPrefs = ServiceLocator.get().uiStore().open("editor_prefs");
        sharedPreferences = ServiceLocator.get().uiStore().open("SelectedTranslationPackageName");
        preferencesEditor = sharedPreferences.edit();
        packageManager = requireContext().getPackageManager();

        if (symbolInputView != null) {
            symbolActionHost = new SoraSymbolActionHost(editor, isSmali ? "#" : "//",
                    () -> openSymbolDrawerScreen(false), this::executeBottomBarCustomAction,
                    this::routeHistoryCommand);
            symbolInputView.setOnOpenManagerListener(() -> {
                openSymbolDrawerScreen(false);
                return Unit.INSTANCE;
            });
            symbolInputView.setOnOpenSettingsListener(() -> {
                openSymbolDrawerScreen(true);
                return Unit.INSTANCE;
            });
            symbolInputView.setOnSymbolActionListener((symbol, longPress) -> {
                SymbolAction action = longPress ? symbol.getLongAction() : symbol.getShortAction();
                if (action == null || symbolActionHost == null) return;
                SymbolActionResult result = symbolInputView.executeAction(action, symbolActionHost,
                        SymbolActionCancellation.Companion.getNEVER());
                if (result instanceof SymbolActionResult.Failed && getActivity() != null)
                    new ErrorUtil(getActivity()).showError(((SymbolActionResult.Failed) result).getCause());
            });

            // BaseActivity resizes the whole editor above the IME. Moving only
            // the symbol bar left completion geometry behind the keyboard and
            // double-offset the bar on devices that already applied adjustResize.
            symbolInputView.setTranslationY(0);
        }

        updateHeaderTitle();

        setupHeaderListeners();
        setupSearchListeners();
    }

    /**
     * Routes symbol-bar history commands. A bound business session owns
     * history; without one the legacy Sora stack handles the command.
     */
    private boolean routeHistoryCommand(String commandId) {
        boolean undo = "undo".equals(commandId) || "history.undo".equals(commandId);
        boolean redo = "redo".equals(commandId) || "history.redo".equals(commandId);
        if (!undo && !redo) return false;
        if (businessSession != null) return undo ? undoFromBusiness() : redoFromBusiness();
        if (editor == null) return false;
        if (undo) {
            if (!editor.canUndo()) return false;
            editor.undo();
        } else {
            if (!editor.canRedo()) return false;
            editor.redo();
        }
        return true;
    }

    private void setupHeaderListeners() {
        if (linearHeader == null) return;
        View linearLeft = linearHeader.findViewById(R.id.linear_left);
        View linearRight = linearHeader.findViewById(R.id.linear_right);

        View.OnLongClickListener selectMethodListener = v -> {
            if (isSmali && currentMethodInfo != null && currentMethodInfo.startLine != -1 && currentMethodInfo.endLine != -1) {
                editor.setSelectionRegion(currentMethodInfo.startLine, 0, currentMethodInfo.endLine,
                        editor.getText().getColumnCount(currentMethodInfo.endLine));
                return true;
            }
            return false;
        };

        if (linearLeft != null) {
            linearLeft.setOnClickListener(v -> showHeaderTitlePopup());
            linearLeft.setOnLongClickListener(v -> {
                if (getContext() == null || !isSmali || TextUtils.isEmpty(className)) return false;
                PopupMenus.show(v, menu -> {
                    menu.add(1, 1, 1, title);
                    menu.add(2, 2, 2, className.replace('/', '.'));
                    menu.add(3, 3, 3, className);
                    menu.add(4, 4, 4, "L" + className + ";");
                    menu.add(5, 5, 5, R.string.locate);
                }, menuItem -> {
                    int id = menuItem.getItemId();
                    if (id == 5) {
                        Activity act = getActivity();
                        if (act instanceof DexEditorActivity activity) activity.locateClass(className);
                    } else {
                        CopyUtil.copyToClipboard(requireActivity(), Objects.requireNonNull(menuItem.getTitle()).toString());
                    }
                    return true;
                });
                return true;
            });
        }

        if (linearRight != null) {
            linearRight.setOnClickListener(v -> showMethodFieldList());
            linearRight.setOnLongClickListener(selectMethodListener);
        }
        if (textviewLineNo != null) textviewLineNo.setOnLongClickListener(selectMethodListener);
    }

    private void showHeaderTitlePopup() {
        if (headerTitlePopup == null) {
            Activity activity = getActivity();
            if (activity == null) return;
            View anchor = activity.findViewById(R.id.toolbar);
            if (anchor == null) anchor = activity.findViewById(R.id._toolbar);
            if (anchor == null) anchor = linearHeader;
            if (anchor == null) return;
            headerTitlePopup = ToolbarTitlePopup.forAnchor(activity, anchor, this::resolveFullPopupTitle);
        }
        headerTitlePopup.show();
    }

    private CharSequence resolveFullPopupTitle() {
        Activity activity = getActivity();
        if (activity instanceof DexEditorActivity dexActivity) {
            return dexActivity.getFullTitlePopupText();
        }
        if (activity instanceof TextEditorActivity textActivity) {
            return textActivity.getFullTitlePopupText();
        }
        if (activity instanceof ArscTextActivity arscActivity) {
            return arscActivity.getFullTitlePopupText();
        }
        if (!TextUtils.isEmpty(headerTitleOverride)) return headerTitleOverride;
        return !TextUtils.isEmpty(fileName) ? fileName : title;
    }

    private void setupSearchListeners() {
        SearchHistoryDropdown.attach(searchInputLayout, searchInput, KEY_EDITOR_SEARCH, getActivity(), null);
        btnSearchPrev.setOnClickListener(v -> goToMatch(false));
        btnSearchNext.setOnClickListener(v -> goToMatch(true));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            performSearch();
            return true;
        });
        btnReplaceToggle.setOnClickListener(v -> {
            if (!replaceMode) {
                replaceMode = true;
                replacePanel.setVisibility(View.VISIBLE);
            } else {
                performReplace();
            }
        });
        btnReplaceAll.setOnClickListener(v -> performReplaceAll());
        btnSearchMenu.setOnClickListener(v -> {
            PopupMenus.show(btnSearchMenu, menu -> {
                menu.add(0, 1, 0, R.string.regex).setCheckable(true).setChecked(regex);
                menu.add(0, 2, 0, R.string.whole_words).setCheckable(true).setChecked(wholeWord);
                menu.add(0, 3, 0, R.string.match_case).setCheckable(true).setChecked(matchCase);
            }, item -> {
                item.setChecked(!item.isChecked());
                switch (item.getItemId()) {
                    case 1: regex = item.isChecked(); break;
                    case 2: wholeWord = item.isChecked(); break;
                    case 3: matchCase = item.isChecked(); break;
                }
                return true;
            });
        });
        btnStopSearch.setOnClickListener(v -> {
            if (editor != null) editor.getSearcher().stopSearch();
            pendingReplaceGeneration++;
            lastSearchQuery = null;
            lastSearchType = null;
            lastIgnoreCase = false;
            searchPanel.setVisibility(View.GONE);
            replaceMode = false;
            replacePanel.setVisibility(View.GONE);
        });
    }

    private void initializeLogic() {
        savedFont = SettingsFragment.getFontType(requireContext());
        editor.setLineNumberEnabled(resolveShowLineNumbers(editorPrefs));
        editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
            if (isInitializing) return;
            // shortcut: DEX smali tabs derive dirty state from the business
            // document; keep this flag for non-DEX editors until they migrate.
            if (businessSession == null) saved = false;
            Activity act = getActivity();
            if (act instanceof DexEditorActivity) {
                ((DexEditorActivity) act).onContentModified(className);
                ((DexEditorActivity) act).handleUndoRedo();
            }
            if (!isReload && !isClosing) {
                int position = editor.getCursor().getLeftLine();
                positionManager.savePosition(className, position, editor.getCursor().getLeftColumn());
            }
            isReload = false;
            updateInteractiveStatusStrip();
            if (callback != null) {
                callback.onContentModified(className);
                if (businessSession != null) {
                    callback.onUndoRedoChanged(canUndoFromBusiness(), canRedoFromBusiness());
                } else {
                    callback.onUndoRedoChanged(editor.canUndo(), editor.canRedo());
                }
            }
            updateHeaderTitle();
            if (editorPrefs != null && editorPrefs.getBoolean("pref_show_invisible_characters", false)) {
                EditorHelper.updateInvisibleCharacters(editor, true);
            }
        });
        editor.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> {
            updateUndoRedoButtons();
            updateInteractiveStatusStrip();
            if (callback != null) {
                if (businessSession != null) {
                    callback.onUndoRedoChanged(canUndoFromBusiness(), canRedoFromBusiness());
                } else {
                    callback.onUndoRedoChanged(editor.canUndo(), editor.canRedo());
                }
            }
            if (!isNavigating) {
                recordPosition(editor.getCursor().getLeftLine(), editor.getCursor().getLeftColumn());
            }
            if (isSmali) updateSmaliCursorInfo();
        });

        AppExecutors.mainHandler().post(() -> {
            if (!isAdded()) return;
            updateEditorUI();
            loadEditorSettings(true);
//            if (isSmali && symbolInput != null) {
//                symbolInput.bindEditor(editor);
//                symbolInput.addSymbols(SYMBOLS, SYMBOL_INSERT_TEXT);
//            }
            if (!contentApplied && initialContentText != null) {
                isInitializing = true;
                contentApplied = true;
                editor.setText(initialContentText);
                bindDexBusinessSession(initialContentText);
                postInitialize(false);
            } else if (!contentApplied && isSmali) {
                loadSmaliInBackground();
            }
        });
    }

    private TextView statusCursorBtn;
    private TextView statusEolBtn;
    private TextView statusCharsetBtn;

    private void applySymbolBarVisibility() {
        if (symbolInputView != null) {
            symbolInputView.setVisibility(symbolBarExpanded ? View.VISIBLE : View.GONE);
        }
        if (symbolToggleArrow != null) {
            symbolToggleArrow.setImageResource(
                    symbolBarExpanded ? R.drawable.ic_arrow_down_mt : R.drawable.ic_arrow_up_mt);
        }
    }

    private void setupInteractiveStatusStrip(@NonNull View root) {
        statusCursorBtn = root.findViewById(R.id.status_cursor_btn);
        statusEolBtn = root.findViewById(R.id.status_eol_btn);
        statusCharsetBtn = root.findViewById(R.id.status_charset_btn);
        if (statusCursorBtn != null) {
            statusCursorBtn.setContentDescription(getString(R.string.editor_status_cursor_description));
            statusCursorBtn.setOnClickListener(v -> showJumpToLineDialog());
        }
        if (statusEolBtn != null) {
            statusEolBtn.setContentDescription(getString(R.string.editor_status_eol_description));
            statusEolBtn.setOnClickListener(v -> toggleLineEndings());
        }
        if (statusCharsetBtn != null) {
            statusCharsetBtn.setContentDescription(getString(R.string.editor_status_charset_description));
            // Reuse the encoding-aware dialog instead of a second charset list.
            // Smali/Java tabs have no TextFileEncoding and hide the control.
            statusCharsetBtn.setOnClickListener(v -> showCharsetDialog(false));
            statusCharsetBtn.setOnLongClickListener(v -> {
                showCharsetDialog(true);
                return true;
            });
        }
        updateInteractiveStatusStrip();
    }

    private static String eolLabel(@NonNull LineSeparator separator) {
        return separator == LineSeparator.CRLF ? "CRLF"
                : separator == LineSeparator.CR ? "CR" : "LF";
    }

    private void updateInteractiveStatusStrip() {
        if (editor == null) return;
        if (statusCursorBtn != null) {
            int line = Math.max(0, editor.getCursor().getLeftLine()) + 1;
            int col = Math.max(0, editor.getCursor().getLeftColumn()) + 1;
            statusCursorBtn.setText(line + ":" + col);
        }
        if (statusEolBtn != null) {
            // O(1): Sora tracks the separator used when the file was loaded
            // (and updated by setLineSeparator), so cursor movement on this
            // path never scans the document.
            LineSeparator separator = editor.getLineSeparator();
            statusEolBtn.setText(eolLabel(separator != null ? separator : LineSeparator.LF));
        }
        if (statusCharsetBtn != null) {
            Activity activity = getActivity();
            TextFileEncoding encoding = !isSmali && type == TYPE_TEXT
                    && activity instanceof TextEditorActivity
                    ? ((TextEditorActivity) activity).getTextFileEncoding() : null;
            if (encoding == null) {
                statusCharsetBtn.setVisibility(View.GONE);
            } else {
                statusCharsetBtn.setVisibility(View.VISIBLE);
                statusCharsetBtn.setText(encoding.displayName());
            }
        }
    }

    private void toggleLineEndings() {
        if (editor == null || !isAdded()) return;
        // Same mechanism as the existing linebreak menu (showLinebreakDialog):
        // Sora joins lines with its configured separator when the text is
        // saved, so switching it changes saved line endings without touching
        // the buffer — undo history and cursor position are preserved, and
        // no rescan or whole-document rewrite is needed.
        LineSeparator target = editor.getLineSeparator() == LineSeparator.CRLF
                ? LineSeparator.LF : LineSeparator.CRLF;
        editor.setLineSeparator(target);
        updateInteractiveStatusStrip();
        MpFeedback.show(requireActivity(),
                getString(R.string.linebreak_type_set_to, eolLabel(target)), null);
    }

    /**
     * Refresh entry point used by host activities after tab switches, saves,
     * and encoding changes. Keeps EOL editability and the unsaved marker in sync.
     */
    public void refreshStatusStrip() {
        if (statusEolBtn != null && editor != null) {
            boolean editable = editor.isEditable();
            statusEolBtn.setEnabled(editable);
            statusEolBtn.setAlpha(editable ? 1.0f : 0.5f);
        }
        updateInteractiveStatusStrip();
        updateHeaderTitle();
    }

    private void loadSmaliInBackground() {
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

    private void updateSmaliCursorInfo() {
        Cursor cursor = editor.getCursor();
        Content text = editor.getText();
        if (!isReload && !isInitializing && !isClosing) {
            positionManager.savePosition(className, cursor.getLeftLine(), cursor.getLeftColumn());
        }
        currentMethodInfo = SmaliCursorUtils.getMethodInfo(text, cursor.getLeftLine());
        StringBuilder positionText = new StringBuilder();
        if (currentMethodInfo != null && currentMethodInfo.startLine != -1 && currentMethodInfo.endLine != -1) {
            positionText.append("[").append(currentMethodInfo.startLine + 1).append("-").append(currentMethodInfo.endLine + 1).append("]");
        }
        if (cursor.isSelected()) {
            if (positionText.length() > 0) positionText.append(" ");
            String selectedText = text.subSequence(cursor.getLeft(), cursor.getRight()).toString();
            positionText.append("(").append(selectedText.length()).append(")");
        }
        if (textviewLineNo != null) {
            boolean hasRange = positionText.length() > 0;
            textviewLineNo.setText(positionText.toString());
            textviewLineNo.setVisibility(hasRange ? View.VISIBLE : View.GONE);
            if (textviewLineNoDivider != null) {
                textviewLineNoDivider.setVisibility(hasRange ? View.VISIBLE : View.GONE);
            }
        }
        String currentElement;
        if (currentMethodInfo != null && currentMethodInfo.name != null) {
            currentElement = currentMethodInfo.getDisplayName() + "()";
        } else {
            currentElement = SmaliCursorUtils.getCurrentMethodOrFieldName(text, cursor.getLeftLine());
        }
        if (methodName != null) methodName.setText(currentElement != null ? currentElement : getString(R.string.ellipsis));
    }

    private void updateUndoRedoButtons() {
        Activity act = getActivity();
        if (act == null) return;
        if (act instanceof TextEditorActivity) {
            ((TextEditorActivity) act).updateUndoRedo(editor.canUndo(), editor.canRedo());
        } else if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).handleUndoRedo();
        }
    }

    private void postInitialize(boolean skipRestorePosition) {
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
        if (!editor.isAttachedToWindow() || !editor.isShown()
                || editor.getWidth() == 0 || editor.getHeight() == 0
                || editor.getText().getLineCount() <= tab.pendingLine) {
            return false; // not ready yet: keep pending so the next attempt lands correctly
        }
        int line = tab.pendingLine;
        int col = tab.pendingColumn;
        int scrollX = tab.pendingScrollX;
        int scrollY = tab.pendingScrollY;
        boolean restoreExact = tab.pendingRestoreExact;
        String q = tab.pendingQuery;
        tab.pendingLine = -1;
        tab.pendingColumn = -1;
        tab.pendingScrollX = -1;
        tab.pendingScrollY = -1;
        tab.pendingRestoreExact = false;
        tab.pendingQuery = null;
        if (restoreExact) {
            restoreExactPosition(line, col, scrollX, scrollY);
        } else {
            navigateTo(line, col, q);
        }
        return true;
    }

    private void restoreExactPosition(int lineNum, int column, int scrollX, int scrollY) {
        if (editor == null) return;
        try {
            int lineCount = editor.getText().getLineCount();
            if (lineNum >= 0 && lineNum < lineCount) {
                int colCount = editor.getText().getColumnCount(lineNum);
                int clampedCol = (column >= 0 && column <= colCount) ? column : 0;
                editor.getCursor().set(lineNum, clampedCol);
                if (scrollY >= 0 && editor.getEventHandler() != null) {
                    if (editor.getScroller() != null) editor.getScroller().forceFinished(true);
                    int dx = scrollX >= 0 ? (scrollX - editor.getOffsetX()) : 0;
                    int dy = scrollY - editor.getOffsetY();
                    editor.getEventHandler().scrollBy(dx, dy);
                } else {
                    scrollSelectionIntoView();
                }
            }
        } catch (Exception ignored) {}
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

    private void updateEditorUI() {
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
                    ensureLanguageInitialized(requireContext().getApplicationContext());
                    ThemeRegistry editorRegistry = createEditorThemeRegistry(requireContext(), targetScope);
                    TextMateLanguage customLang = io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.loadLanguage(
                            requireContext(), targetScope, editorRegistry);
                    Language language = customLang != null ? customLang : new EmptyLanguage();
                    String[] smaliInstr = targetScope.contains("smali") ? getSmaliInstructions() : null;
                    Language innerLang = smaliInstr != null
                            ? new CustomAutoComplete(editor, smaliInstr, language)
                            : language;
                    ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                            innerLang, editor, io.github.abdurazaaqmohammed.feature.editor.StructuredCodeFormatter.forScope(targetScope))
                            .setHighlightSmaliMethods(targetScope.contains("smali"));
                    editor.setEditorLanguage(wrapper);
                    lastTextMateRegistry = customLang != null ? editorRegistry : null;
                    editor.setColorScheme(createEditorColorScheme(requireContext(), editorRegistry));
                    applyPackEditorColors();
                    recordAppliedThemeSignature();
                    syntaxPolicy.recordExternalApplied(targetScope, wrapper);
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Error setting smali language", e);
                editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new EmptyLanguage(), editor));
            }
            editor.setEditable(true);
        } else if (EditorUiStateRules.defaultInstance.isJavaEditor(type)) {
            editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new JavaLanguage(), editor));
            editor.setEditable(false);
        } else {
            applyAutoSyntax();
        }
        if (linearHeader != null) linearHeader.setVisibility(View.VISIBLE);
        if (linearRight != null) linearRight.setVisibility(isSmali ? View.VISIBLE : View.GONE);
        updateHeaderTitle();
        applyPreferences();
    }

    private boolean tryApplyFastSyntax(String scope) {
        return FastSyntaxRegistry.tryApply(requireContext(), editor, syntaxPolicy, scope, scope != null && scope.contains("smali") ? getSmaliInstructions() : null, this::applySchemePreference, this::recordAppliedThemeSignature, this::onCustomSyntaxesLoaded);
    }

    private void onCustomSyntaxesLoaded() {
        FastSyntaxRegistry.reapplyIfCustomLoaded(getActivity(), editor, isSmali, fileName != null ? fileName : title, syntaxPolicy, () -> isAdded() && editor != null && !arscResourceSyntax, this::updateEditorUI, this::applyAutoSyntax);
    }

    /** Applies the non-TextMate color scheme chosen in editor settings. */
    private void applySchemePreference() {
        if (editor == null) return;
        String colorScheme = EditorColorSchemes.effectiveKey(requireContext());
        EditorColorScheme ecs = EditorColorSchemes.create(colorScheme);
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
    private static ThemeRegistry createEditorThemeRegistry(Context context) {
        return createEditorThemeRegistry(context, null);
    }

    private static ThemeRegistry createEditorThemeRegistry(Context context, @Nullable String scope) {
        try {
            String baseName = ThemePackEditorColors.baseThemeAssetName(context);
            boolean isDark = baseName.startsWith("dark");
            java.util.Map<String, String> customColors = scope != null && EditorColorSchemes.useSyntaxColors(context)
                    ? io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.loadThemeColors(context, scope, isDark)
                    : java.util.Collections.emptyMap();
            org.eclipse.tm4e.core.registry.IThemeSource merged =
                    ThemePackEditorColors.mergedThemeSource(context, customColors);
            if (merged == null) return null;
            io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel model =
                    new io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel(
                            merged, baseName);
            model.load();
            model.setDark(isDark);
            ThemeRegistry registry = new ThemeRegistry(); // non-singleton, this editor only
            registry.loadTheme(model);
            registry.setTheme(model);
            return registry;
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Editor theme registry build failed", e);
            return null;
        }
    }

    /**
     * Fresh per-editor scheme from the given registry (global when null), so
     * pack colors can be applied without ever mutating the shared cached
     * scheme. The hard-coded match highlight only lands when the pack does
     * not ship its own.
     */
    private static EditorColorScheme createEditorColorScheme(Context context,
                                                             ThemeRegistry registry) {
        TextMateColorScheme scheme = TextMateColorScheme.create(
                registry != null ? registry : ThemeRegistry.getInstance());
        if (!ThemePackEditorColors.hasEditorToken(context,
                ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
            scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                    ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
        }
        ColorPreviewHelper.syncScheme(scheme);
        ThemePackEditorColors.applyIndentGuideColors(scheme, true);
        return scheme;
    }

    public void applyPreferences() {
        UiStorePort.Store editorPrefs = ServiceLocator.get().uiStore().open("editor_prefs");
        if (FastSyntaxRegistry.isFastLanguageActive(editor)
                || (!isSmali && syntaxPolicy.requestedScope() == null)) {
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
        if (lang instanceof TextMateLanguage tm) tm.setTabSize(tabSize);
        else if (lang instanceof FastSyntaxLanguage fast) fast.setTabSize(tabSize);
        else if (lang instanceof MtsxLanguage mtsx) mtsx.setTabSize(tabSize);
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

    // NOTE: Mirrors EditorHelper.applyCommonEditorPreferences(editor, prefs, false) on the
    // UiStorePort.Store API. Keys, defaults, and apply semantics are byte-identical to the
    // EditorHelper version. Word wrap is NOT applied here; applyWordWrapPreference() owns it.
    // Upgrade path: collapse this method when EditorHelper gains a Store overload.
    private static void applyCommonEditorPreferences(CodeEditor editor, UiStorePort.Store prefs) {
        if (editor == null || prefs == null) return;

        // 1. Line spacing
        float lineSpacingMult = 1.1f;
        try {
            lineSpacingMult = Float.parseFloat(prefs.getString("pref_line_spacing", "1.1"));
        } catch (Exception ignored) {}
        editor.setLineSpacing(2.0f, lineSpacingMult);

        // 2. Indent guides
        boolean showIndent = prefs.getBoolean("pref_show_indent_guides", true);
        editor.setBlockLineEnabled(showIndent);
        editor.setBlockLineWidth(1.0f);

        // 3. Highlight current line
        boolean highlightLine = prefs.getBoolean("pref_highlight_current_line", true);
        editor.setHighlightCurrentLine(highlightLine);

        // 4. Pin line numbers
        boolean pinLineNum = prefs.getBoolean("pref_pin_line_numbers", false);
        editor.setPinLineNumber(pinLineNum);

        // 5. Word wrap two-way key sync (wrap applied separately by applyWordWrapPreference())
        boolean wordWrap = resolveWordWrapEnabled(prefs);
        if (prefs.getBoolean("wrap_text", false) != prefs.getBoolean("pref_word_wrap", false)) {
            prefs.edit().putBoolean("wrap_text", wordWrap).putBoolean("pref_word_wrap", wordWrap).apply();
        }

        // 6. Blank symbols (whitespace) & Hide single space
        boolean showBlank = prefs.getBoolean("pref_show_blank_symbols", false);
        boolean hideSingleSpace = prefs.getBoolean("pref_hide_single_space", true);
        int flags = 0;
        if (showBlank) {
            if (hideSingleSpace) {
                // Show leading/trailing whitespace & line separators, but hide solitary inner spaces
                flags = CodeEditor.FLAG_DRAW_WHITESPACE_LEADING | CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING | CodeEditor.FLAG_DRAW_LINE_SEPARATOR;
            } else {
                // Show all whitespace including inner spaces
                flags = CodeEditor.FLAG_DRAW_WHITESPACE_LEADING | CodeEditor.FLAG_DRAW_WHITESPACE_INNER | CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING | CodeEditor.FLAG_DRAW_LINE_SEPARATOR;
            }
        }
        editor.setNonPrintablePaintingFlags(flags);

        // 7. Direct Access Props: Auto-indent, auto-pairing brackets, tab width, delete spaces,
        // sticky scroll, overscroll, bold delimiters, and enter-completion
        DirectAccessProps props = editor.getProps();
        if (props != null) {
            props.autoIndent = prefs.getBoolean("pref_auto_indent", true);
            props.symbolPairAutoCompletion = prefs.getBoolean("pref_auto_pair_brackets", true);
            props.highlightMatchingDelimiters = true;
            props.boldMatchingDelimiters = true;
            props.overScrollEnabled = true;
            props.stickyScroll = prefs.getBoolean("pref_sticky_scroll", true);
            props.stickyScrollMaxLines = 3;
            props.selectCompletionItemOnEnterForSoftKbd = prefs.getBoolean("pref_completion_on_enter", true);
            int tabSize = 4;
            try {
                tabSize = Integer.parseInt(prefs.getString("pref_tab_size", "4"));
            } catch (Exception ignored) {}
            props.deleteMultiSpaces = prefs.getBoolean("pref_use_spaces", true) ? tabSize : 1;
        }

        // 8. Invisible characters (Anti-Obfuscation)
        boolean showInvisible = prefs.getBoolean("pref_show_invisible_characters", false);
        EditorHelper.updateInvisibleCharacters(editor, showInvisible);
    }

    public CodeEditor getEditor() { return editor; }

    // Wiring scaffold. Lane U1 owns the real binding implementation.
    private EditorSession businessSession;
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
            soraBinding.setOnCommitted(this::refreshBusinessState);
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

    /** Binds the DEX business session for an editable Smali tab. */
    private void bindDexBusinessSession(String text) {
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

    private boolean largeFileMode;
    private boolean hasUltraLongLine;
    @Nullable
    private Boolean sessionWordWrapOverride;
    @Nullable
    private Boolean lastObservedPrefWordWrap;

    private boolean resolveEffectiveWordWrap() {
        return resolveEffectiveWordWrap(
                editor != null ? editor.getText() : null, sessionWordWrapOverride,
                largeFileMode, hasUltraLongLine, editorPrefs, () -> resolveWordWrapEnabled(editorPrefs));
    }

    private void applyWordWrapPreference() {
        applyWordWrapPreferenceFor(editor != null ? editor.getText() : null);
    }

    private void applyWordWrapPreferenceFor(@Nullable Content content) {
        applyWordWrapFor(
                editor, content, sessionWordWrapOverride, largeFileMode, hasUltraLongLine,
                editorPrefs, () -> resolveWordWrapEnabled(editorPrefs));
    }

    static final int AUTO_WORD_WRAP_MAX_CHARS = EditorSafetyRules.AUTO_WORD_WRAP_MAX_CHARS;
    static final int AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES = 256;

    static boolean resolveEffectiveWordWrap(@Nullable Content content,
                                            @Nullable Boolean sessionOverride,
                                            boolean largeFileMode,
                                            boolean hasUltraLongLine,
                                            @Nullable UiStorePort.Store prefs,
                                            BooleanSupplier defaultWrapSupplier) {
        if (sessionOverride != null) return sessionOverride;
        int docLen = content != null ? content.length() : 0;
        int lineCount = content != null ? content.getLineCount() : 0;
        // Auto-wrap minified ultra-long buffers; keep normal multi-line source files unwrapped.
        if (hasUltraLongLine && docLen <= AUTO_WORD_WRAP_MAX_CHARS
                && lineCount <= AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES) {
            return true;
        }
        if (largeFileMode && docLen > AUTO_WORD_WRAP_MAX_CHARS) return false;
        return defaultWrapSupplier.getAsBoolean();
    }

    static void applyWordWrapFor(@Nullable CodeEditor editor,
                                 @Nullable Content content,
                                 @Nullable Boolean sessionOverride,
                                 boolean largeFileMode,
                                 boolean hasUltraLongLine,
                                 @Nullable UiStorePort.Store prefs,
                                 BooleanSupplier defaultWrapSupplier) {
        if (editor == null) return;
        boolean antiWordBreak = prefs == null
                || prefs.getBoolean("pref_wrap_without_splitting_words", true);
        boolean wrap = resolveEffectiveWordWrap(
                content, sessionOverride, largeFileMode, hasUltraLongLine, prefs, defaultWrapSupplier);
        if (editor.isWordwrap() != wrap || (wrap && editor.isAntiWordBreaking() != antiWordBreak)) {
            editor.setWordwrap(wrap, antiWordBreak, true);
        }
    }

    static void applyLargeFileSyntax(@Nullable CodeEditor editor,
                                     @Nullable String autoScope,
                                     boolean hasUltraLongLine,
                                     Consumer<String> applySyntax) {
        int docLength = editor != null && editor.getText() != null ? editor.getText().length() : 0;
        if (FastSyntaxRegistry.supportsScope(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS) {
            applySyntax.accept(autoScope);
        } else if (EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                autoScope, docLength, hasUltraLongLine)) {
            applySyntax.accept(autoScope);
        } else {
            applySyntax.accept(null);
        }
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
        if (navigationHistory.isEmpty() ||
                Math.abs(navigationHistory.get(historyPointer)[0] - line) > 2 ||
                Math.abs(navigationHistory.get(historyPointer)[1] - col) > 5) {
            while (navigationHistory.size() > historyPointer + 1) {
                navigationHistory.remove(navigationHistory.size() - 1);
            }
            navigationHistory.add(new int[]{line, col});
            historyPointer++;
            if (navigationHistory.size() > 50) {
                navigationHistory.remove(0);
                historyPointer--;
            }
        }
    }

    public boolean canGoBack() { return historyPointer > 0; }
    public boolean canGoForward() { return historyPointer < navigationHistory.size() - 1; }

    public void navigateHistory(boolean forward) {
        if (forward) {
            if (historyPointer < navigationHistory.size() - 1) {
                historyPointer++;
                jumpToRecordedPosition();
            }
        } else {
            if (historyPointer > 0) {
                historyPointer--;
                jumpToRecordedPosition();
            }
        }
    }

    private void jumpToRecordedPosition() {
        isNavigating = true;
        int[] pos = navigationHistory.get(historyPointer);
        editor.setSelection(pos[0], pos[1]);
        isNavigating = false;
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

    public void searchFor(String query, boolean useRegex, boolean matchCase) {
        if (editor == null || !FileMenuRules.defaultInstance.hasText(query)) return;
        try {
            searchPanel.setVisibility(View.VISIBLE);
            if (searchInput != null) searchInput.setText(query);
            regex = useRegex;
            this.matchCase = matchCase;
            wholeWord = false;
            int type = useRegex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                    : EditorSearcher.SearchOptions.TYPE_NORMAL;
            startSearch(query, type, !matchCase, true);
        } catch (PatternSyntaxException e) {
            // startSearch handles this error. This catch shows the dialog only as a fallback.
            showInvalidRegexError(e);
        } catch (Exception ignored) {
        }
    }

    private void performSearch() {
        CharSequence query = searchInput.getText();
        if (TextUtils.isEmpty(query)) return;
        try {
            EditorSearcher searcher = editor.getSearcher();
            int type = regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                    : wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                    : EditorSearcher.SearchOptions.TYPE_NORMAL;
            startSearch(query.toString(), type, !matchCase, true);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(e);
        } catch (Exception e) {
            if (getContext() != null) new ErrorUtil(getActivity()).showError(e);
        }
    }

    private void startSearch(String query, int type, boolean ignoreCase, boolean next) {
        try {
            if (editor != null && editor.getColorScheme() != null
                    && !ThemePackEditorColors.hasEditorToken(requireContext(),
                            ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                        ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
            }
            EditorSearcher searcher = editor.getSearcher();
            searcher.setCyclicJumping(true); // Find wraps around instead of dying at the last match
            searcher.search(query, new EditorSearcher.SearchOptions(type, ignoreCase));
            // Record the query only after the search starts successfully.
            lastSearchQuery = query;
            lastSearchType = type;
            lastIgnoreCase = ignoreCase;
            if (!query.trim().isEmpty() && getContext() != null) {
                ServiceLocator.get().searchHistoryStore().push(KEY_EDITOR_SEARCH, query);
            }
            jumpWhenReady(searcher, 0, next);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(e);
        } catch (Exception e) {
            if (getContext() != null) new ErrorUtil(getActivity()).showError(e);
        }
    }

    /** Shows the regex error position and a copyable stack trace. */
    private void showInvalidRegexError(PatternSyntaxException e) {
        if (!isAdded() || getContext() == null || getActivity() == null) return;
        InvalidRegexDialog.show(getActivity(), e);
    }
    /**
     * Jumps to the next/previous match, (re)starting the search when the query
     * or one of the options changed since the last run - otherwise the arrows
     * would navigate a stale result set.
     */
    private void goToMatch(boolean next) {
        CharSequence query = searchInput.getText();
        if (TextUtils.isEmpty(query)) return;
        int type = regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                : wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                : EditorSearcher.SearchOptions.TYPE_NORMAL;
        boolean ignoreCase = !matchCase;
        boolean queryChanged = !query.toString().equals(lastSearchQuery)
                || lastSearchType == null || lastSearchType != type
                || lastIgnoreCase != ignoreCase;
        try {
            EditorSearcher searcher = editor.getSearcher();
            if (queryChanged || !searcher.hasQuery()) {
                startSearch(query.toString(), type, ignoreCase, next);
                return;
            }
            if (next ? searcher.gotoNext() : searcher.gotoPrevious()) return;
            // Matches may still be computing right after a search; retry briefly
            // instead of restarting the search and losing the position.
            editor.postDelayed(() -> {
                try {
                    EditorSearcher s = editor.getSearcher();
                    if (!TextUtils.isEmpty(lastSearchQuery)
                            && (next ? s.gotoNext() : s.gotoPrevious())) return;
                    if (isAdded()) MpFeedback.show(requireActivity(), getString(R.string.no_matches_found), null);
                } catch (Exception ignored) {
                }
            }, 120);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(e);
        } catch (Exception e) {
            if (getContext() != null) new ErrorUtil(getActivity()).showError(e);
        }
    }

    private void jumpWhenReady(EditorSearcher searcher, int attempt, boolean next) {
        if (!isAdded() || editor.getSearcher() != searcher) return;
        if (next ? searcher.gotoNext() : searcher.gotoPrevious()) return;
        if (attempt >= 12) {
            MpFeedback.show(requireActivity(), getString(R.string.no_matches_found), null);
            return;
        }
        editor.postDelayed(() -> jumpWhenReady(searcher, attempt + 1, next), 80);
    }

    private void performReplace() {
        String replacement = replaceInput != null && replaceInput.getText() != null
                ? replaceInput.getText().toString() : "";
        int gen = ++pendingReplaceGeneration;
        ensureSearchReadyAndRun(false, replacement, 0, gen);
    }

    private void performReplaceAll() {
        String replacement = replaceInput != null && replaceInput.getText() != null
                ? replaceInput.getText().toString() : "";
        int gen = ++pendingReplaceGeneration;
        ensureSearchReadyAndRun(true, replacement, 0, gen);
    }

    private void ensureSearchReadyAndRun(boolean replaceAll, String replacement, int attempt, int gen) {
        if (!isAdded() || editor == null || searchInput == null) return;
        if (gen != pendingReplaceGeneration) return;
        if (attempt > 0 && (searchPanel == null || searchPanel.getVisibility() != View.VISIBLE)) return;
        CharSequence q = searchInput.getText();
        if (TextUtils.isEmpty(q)) return;
        String queryStr = q.toString();
        int type = regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                : wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                : EditorSearcher.SearchOptions.TYPE_NORMAL;
        boolean ignoreCase = !matchCase;
        boolean queryChanged = !queryStr.equals(lastSearchQuery)
                || lastSearchType == null || lastSearchType != type
                || lastIgnoreCase != ignoreCase;
        try {
            EditorSearcher searcher = editor.getSearcher();
            if (queryChanged || !searcher.hasQuery()) {
                if (editor.getColorScheme() != null
                        && !ThemePackEditorColors.hasEditorToken(requireContext(),
                                ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                    editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                            ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
                }
                searcher.setCyclicJumping(true);
                searcher.search(queryStr, new EditorSearcher.SearchOptions(type, ignoreCase));
                // Record the query only after the search starts successfully.
                lastSearchQuery = queryStr;
                lastSearchType = type;
                lastIgnoreCase = ignoreCase;
                if (!queryStr.trim().isEmpty() && getContext() != null) {
                    ServiceLocator.get().searchHistoryStore().push(KEY_EDITOR_SEARCH, queryStr);
                }
                editor.postDelayed(() -> ensureSearchReadyAndRun(replaceAll, replacement, 1, gen), 60);
                return;
            }
            if (replaceAll) {
                if (searcher.getMatchedPositionCount() > 0) {
                    searcher.replaceAll(replacement);
                    return;
                }
                if (attempt < 8) {
                    editor.postDelayed(() -> ensureSearchReadyAndRun(true, replacement, attempt + 1, gen), 60);
                    return;
                }
                MpFeedback.show(requireActivity(), getString(R.string.no_matches_found), null);
                return;
            }
            if (searcher.isMatchedPositionSelected() || searcher.gotoNext()) {
                searcher.replaceCurrentMatch(replacement);
                return;
            }
            if (attempt < 8) {
                editor.postDelayed(() -> ensureSearchReadyAndRun(false, replacement, attempt + 1, gen), 60);
                return;
            }
            MpFeedback.show(requireActivity(), getString(R.string.no_matches_found), null);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(e);
        } catch (Exception e) {
            if (getContext() != null) new ErrorUtil(getActivity()).showError(e);
        }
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

    private void openSymbolDrawerScreen(boolean settings) {
        if (getContext() != null)
            startActivity(new Intent(requireContext(), SymbolDrawerActivity.class)
                    .putExtra(SymbolDrawerActivity.EXTRA_SETTINGS, settings));
    }

    @Override
    public void onDestroyView() {
        if (headerTitlePopup != null) {
            headerTitlePopup.dismiss();
            headerTitlePopup = null;
        }
        statusCursorBtn = null;
        statusEolBtn = null;
        statusCharsetBtn = null;
        if (symbolInputView != null) {
            symbolInputView.setOnSymbolActionListener(null);
            symbolInputView.setOnOpenManagerListener(null);
            symbolInputView.setOnOpenSettingsListener(null);
        }
        symbolActionHost = null;
        symbolInputView = null;
        symbolToggleBar = null;
        symbolToggleArrow = null;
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

    // Legacy custom action ids persisted in imported symbol data. These
    // values are storage format (formerly the deleted v1 module's
    // BottomBarMigration constants) and must not change.
    private static final int LEGACY_ACTION_SEARCH = 100;
    private static final int LEGACY_ACTION_FIND_REPLACE = 101;
    private static final int LEGACY_ACTION_REPLACE_LINE_CLIPBOARD = 102;

    private boolean executeBottomBarCustomAction(int actionId, String text, String secondText, String options) {
        if (editor == null || (!editor.isEditable() && actionId != LEGACY_ACTION_SEARCH)) return false;
        try {
            switch (actionId) {
                case LEGACY_ACTION_SEARCH:
                    // The old behavior ran "find next" on an empty searcher, so
                    // with no visible panel and no text it did nothing at all.
                    // First press opens the search panel and focuses the field;
                    // further presses jump to the next match.
                    if (searchPanel == null) break;
                    if (searchPanel.getVisibility() != View.VISIBLE
                            || TextUtils.isEmpty(searchInput.getText())) {
                        showSearchPanel();
                        if (searchInput != null) {
                            searchInput.requestFocus();
                            Context ctx = requireContext().getApplicationContext();
                            InputMethodManager imm = (InputMethodManager)
                                    ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
                        }
                    } else {
                        goToMatch(true);
                    }
                    break;
                case LEGACY_ACTION_FIND_REPLACE:
                    // Buttons created before the options feature behaved as regex + match case
                    performFindAndReplace(
                            this, editor, text, secondText, options == null ? "rc" : options,
                            this::showInvalidRegexError);
                    break;
                case LEGACY_ACTION_REPLACE_LINE_CLIPBOARD: {
                    Cursor cursor = editor.getCursor();
                    Content content = editor.getText();
                    int line = cursor.getLeftLine();
                    CharSequence clip = getClipboard();
                    if (clip != null)
                        content.replace(line, 0, line, content.getColumnCount(line), clip);
                    else return false;
                    break;
                }
                default: return false;
            }
            return true;
        } catch (Exception e) {
            new ErrorUtil(getActivity()).showError(e);
            return false;
        }
    }

    public void showEditMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            String[] baseOptions = { getString(R.string.copy_line), getString(R.string.cut_line), getString(R.string.delete_line), getString(R.string.empty_line), getString(R.string.replace_line_with_clipboard),
                    getString(R.string.duplicate_line), getString(R.string.convert_to_uppercase), getString(R.string.convert_to_lowercase), getString(R.string.convert_to_sentence_case),
                    getString(R.string.convert_to_camelcase), getString(R.string.increase_indent), getString(R.string.decrease_indent) };
            int[] baseIcons = {
                    R.drawable.baseline_content_copy_24, R.drawable.baseline_content_cut_24,
                    R.drawable.baseline_delete_24, R.drawable.baseline_remove_circle_24,
                    R.drawable.reset_focus_24px, R.drawable.control_point_duplicate_24px,
                    R.drawable.uppercase_24px, R.drawable.lowercase_24px,
                    R.drawable.match_case_24px, R.drawable.match_case_off_24px,
                    R.drawable.horizontal_align_right_24px, R.drawable.horizontal_align_left_24px };
            for (int i = 0; i < baseOptions.length; i++) {
                menu.add(0, i, 0, baseOptions[i]).setIcon(baseIcons[i]);
            }
            menu.add(0, EDIT_ACTION_TOGGLE_COMMENT, 0, R.string.toggle_comment).setIcon(R.drawable.ic_hash_mt);
            menu.add(0, EDIT_ACTION_COMPRESS_CODE, 0, R.string.compress_code).setIcon(R.drawable.ic_compress_code_mt);
            menu.add(0, EDIT_ACTION_FORMAT_CODE, 0, R.string.format_code).setIcon(R.drawable.ic_format_code_mt);
            menu.add(0, EDIT_ACTION_CUSTOMIZE, 0, R.string.customize).setIcon(R.drawable.ic_setting_mt);
        }, item -> {
            executeEditAction(item.getItemId());
            return true;
        });
    }

    private static final int EDIT_ACTION_TOGGLE_COMMENT = 12;
    private static final int EDIT_ACTION_COMPRESS_CODE = 13;
    private static final int EDIT_ACTION_FORMAT_CODE = 14;
    private static final int EDIT_ACTION_CUSTOMIZE = 15;

    private void executeEditAction(int which) {
        if (editor == null) return;
        if (!EditActionRules.defaultInstance.canRunEditAction(editor.isEditable(), which, EDIT_ACTION_CUSTOMIZE)) return;
        Cursor cursor = editor.getCursor();
        int line = cursor.getLeftLine();
        int rightLine = cursor.getRightLine();
        Content content = editor.getText();
        String lineText = content.getLineString(line);
        switch (which) {
            case 0: setClipboard(lineText); break;
            case 1:
                setClipboard(lineText);
                content.delete(line, 0, line, content.getColumnCount(line));
                break;
            case 2:
                content.delete(line, 0, line, content.getColumnCount(line));
                if (line < content.getLineCount() - 1)
                    content.delete(line, content.getColumnCount(line), line + 1, 0);
                break;
            case 3: content.delete(line, 0, line, content.getColumnCount(line)); break;
            case 4:
                CharSequence clip = getClipboard();
                if (clip != null) content.replace(line, 0, line, content.getColumnCount(line), clip);
                break;
            case 5: content.insert(line, content.getColumnCount(line), "\n" + lineText); break;
            case 6:
                if (line == rightLine) content.replace(line, 0, line, content.getColumnCount(line), lineText.toUpperCase());
                else content.replace(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn(),
                        content.subContent(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn()).toString().toUpperCase());
                break;
            case 7:
                if (line == rightLine) content.replace(line, 0, line, content.getColumnCount(line), lineText.toLowerCase());
                else content.replace(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn(),
                        content.subContent(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn()).toString().toLowerCase());
                break;
            case 8:
                if (!lineText.isEmpty()) content.replace(line, 0, line, content.getColumnCount(line),
                        lineText.substring(0, 1).toUpperCase() + lineText.substring(1).toLowerCase());
                break;
            case 9:
                StringBuilder camel = new StringBuilder();
                boolean nextUpper = false;
                for (char c : lineText.toCharArray()) {
                    if (c == ' ' || c == '_' || c == '-') nextUpper = true;
                    else { camel.append(nextUpper ? Character.toUpperCase(c) : Character.toLowerCase(c)); nextUpper = false; }
                }
                content.replace(line, 0, line, content.getColumnCount(line), camel);
                break;
            case 10:
                if (line == rightLine) content.insert(line, 0, "    ");
                else { content.beginBatchEdit(); for (int i = line; i <= rightLine; i++) content.insert(i, 0, "    "); content.endBatchEdit(); }
                break;
            case 11:
                if (line == rightLine) decreaseIndent(content, line);
                else { content.beginBatchEdit(); for (int i = line; i <= rightLine; i++) decreaseIndent(content, i); content.endBatchEdit(); }
                break;
            case EDIT_ACTION_TOGGLE_COMMENT:
                toggleComment();
                break;
            case EDIT_ACTION_COMPRESS_CODE:
                compressCurrentDocument();
                break;
            case EDIT_ACTION_FORMAT_CODE:
                formatCurrentDocument();
                break;
            case EDIT_ACTION_CUSTOMIZE:
                startActivity(new Intent(requireContext(), EditFloatingMenusActivity.class));
                break;
            default:
                if (which == R.id.compress_code) compressCurrentDocument();
                else if (which == R.id.format_code) formatCurrentDocument();
                break;
        }
    }

    public void formatCurrentDocument() {
        transformCurrentDocument(false);
    }

    /** Runs the Smali control-flow cleanup pass as one undoable batch edit. */
    public void cleanControlFlow() {
        if (editor == null || !isSmali || !isAdded()) return;
        String original = editor.getText().toString();
        Activity activity = getActivity();
        AppExecutors.io().execute(() -> {
            String cleaned = io.github.abdurazaaqmohammed.re.dex.DexControlFlowCleaner
                    .cleanSmaliControlFlow(original);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isAdded() || editor == null
                        || !editor.isAttachedToWindow()
                        || !editor.getText().toString().equals(original)) {
                    MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_stale), null);
                    return;
                }
                if (cleaned.equals(original)) {
                    MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_none), null);
                    return;
                }
                Content content = editor.getText();
                int lastLine = content.getLineCount() - 1;
                int lastColumn = content.getColumnCount(lastLine);
                content.beginBatchEdit();
                try {
                    content.replace(0, 0, lastLine, lastColumn, cleaned);
                } finally {
                    content.endBatchEdit();
                }
                MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_applied), null);
            });
        });
    }

    public void compressCurrentDocument() {
        transformCurrentDocument(true);
    }

    private void transformCurrentDocument(boolean compress) {
        if (editor == null) return;
        Activity act = getActivity();
        if (!editor.isEditable()) {
            if (act != null) MpFeedback.show(act, getString(R.string.read_only), null);
            return;
        }
        if (loadingProgress != null) loadingProgress.setVisibility(View.VISIBLE);
        if (act != null) {
            MpFeedback.show(act, getString(compress ? R.string.compressing_code : R.string.formatting_code), null);
        }

        final String code = getCode();
        Context ctx = getContext();
        final String currentScope = ctx != null ? currentEffectiveScope(ctx) : null;
        final String name = fileName != null ? fileName : title;
        int tabSize = 4;
        if (!compress && ctx != null) {
            try {
                tabSize = Integer.parseInt(ServiceLocator.get().uiStore().open("editor_prefs")
                        .getString("pref_tab_size", "4"));
            } catch (Exception ignored) {}
        }
        final String indent = DocumentTransformRules.DEFAULT_INSTANCE.buildIndent(tabSize);

        AppExecutors.io().execute(() -> {
            try {
                String result = compress
                        ? CodeFormatter.compress(code, name, currentScope)
                        : CodeFormatter.format(code, name, currentScope, indent);
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
                    if (editor == null || !isAdded()) return;
                    if (DocumentTransformRules.DEFAULT_INSTANCE.hasChanges(code, result)) {
                        Content content = editor.getText();
                        content.beginBatchEdit();
                        try {
                            int lastLine = content.getLineCount() - 1;
                            int lastCol = content.getColumnCount(lastLine);
                            content.replace(0, 0, lastLine, lastCol, result);
                        } finally {
                            content.endBatchEdit();
                        }
                    }
                    if (act != null) {
                        MpFeedback.show(act, getString(compress ? R.string.code_compressed : R.string.code_formatted), null);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
                    if (act != null && isAdded()) {
                        String msg = Exceptions.briefMessage(e);
                        MpFeedback.show(act, getString(R.string.format_failed, msg), null);
                    }
                });
            }
        });
    }

    private void toggleComment() {
        Content content = editor.getText();
        Cursor cursor = editor.getCursor();
        int line = cursor.getLeftLine();
        int rightLine = cursor.getRightLine();
        String commentPrefix = isSmali ? "#" : "//";
        String targetName = (fileName != null ? fileName : title);
        if (targetName != null
                && EditorModeRules.defaultInstance
                        .usesHashComment(targetName)) {
            commentPrefix = "#";
        }
        content.beginBatchEdit();
        try {
            for (int i = line; i <= rightLine; i++) {
                String lt = content.getLineString(i);
                String trimmed = lt.trim();
                if (trimmed.startsWith("#")) {
                    int idx = lt.indexOf('#');
                    int delLen = (idx + 1 < lt.length() && lt.charAt(idx + 1) == ' ') ? 2 : 1;
                    content.delete(i, idx, i, idx + delLen);
                } else if (trimmed.startsWith("//")) {
                    int idx = lt.indexOf("//");
                    int delLen = (idx + 2 < lt.length() && lt.charAt(idx + 2) == ' ') ? 3 : 2;
                    content.delete(i, idx, i, idx + delLen);
                } else {
                    int indent = lt.length() - trimmed.length();
                    content.insert(i, Math.max(indent, 0), commentPrefix + " ");
                }
            }
        } finally {
            content.endBatchEdit();
        }
    }

    private void decreaseIndent(Content content, int line) {
        String lt = content.getLineString(line);
        if (lt.startsWith("    ")) content.delete(line, 0, line, 4);
        else if (lt.startsWith("\t")) content.delete(line, 0, line, 1);
    }

    private static final int FILE_MENU_FILE = 0;
    private static final int FILE_MENU_SEARCH = 1;
    private static final int FILE_MENU_SYNTAX = 2;
    private static final int FILE_MENU_TRANSLATE_JSON = 3;
    private static final int FILE_MENU_PREV_POS = 4;
    private static final int FILE_MENU_NEXT_POS = 5;
    private static final int FILE_MENU_JUMP_LINE = 6;
    private static final int FILE_MENU_LINE_START = 7;
    private static final int FILE_MENU_LINE_END = 8;
    private static final int FILE_MENU_WORD_WRAP = 9;
    private static final int FILE_MENU_READ_ONLY = 10;
    private static final int FILE_MENU_SMALI_JAVA = 11;
    private static final int FILE_MENU_INSTRUCTIONS = 12;
    private static final int FILE_MENU_METHODS = 13;
    private static final int FILE_MENU_PREFS = 14;
    private static final int FILE_MENU_CLOSE = 15;
    private static final int FILE_MENU_PREVIEW_MARKDOWN = 16;

    public void showFileMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, FILE_MENU_FILE, 0, R.string.file).setIcon(R.drawable.baseline_insert_drive_file_24);
            menu.add(0, FILE_MENU_SEARCH, 0, R.string.search).setIcon(R.drawable.baseline_search_24);
            if (isMarkdownEditorMode()) {
                menu.add(0, FILE_MENU_PREVIEW_MARKDOWN, 0, R.string.markdown_preview).setIcon(R.drawable.language_24px);
            }
            menu.add(0, FILE_MENU_SYNTAX, 0, R.string.syntax).setIcon(R.drawable.baseline_text_snippet_24);
            if (isJsonEditorMode() || isXmlEditorMode()) {
                menu.add(0, FILE_MENU_TRANSLATE_JSON, 0, R.string.translation_mode).setIcon(R.drawable.ic_translate_mt);
            }
            menu.add(0, FILE_MENU_PREV_POS, 0, R.string.previous_position)
                    .setIcon(R.drawable.keyboard_double_arrow_left_24px)
                    .setEnabled(canGoBack());
            menu.add(0, FILE_MENU_NEXT_POS, 0, R.string.next_position)
                    .setIcon(R.drawable.keyboard_double_arrow_right_24px)
                    .setEnabled(canGoForward());
            menu.add(0, FILE_MENU_JUMP_LINE, 0, R.string.jump_to_line).setIcon(R.drawable.jump_to_element_24px);
            menu.add(0, FILE_MENU_LINE_START, 0, R.string.start_of_line).setIcon(R.drawable.text_select_jump_to_beginning_24px);
            menu.add(0, FILE_MENU_LINE_END, 0, R.string.end_of_line).setIcon(R.drawable.text_select_jump_to_end_24px);
            menu.add(0, FILE_MENU_WORD_WRAP, 0, R.string.word_wrap)
                    .setIcon(R.drawable.wrap_text_24px)
                    .setCheckable(true)
                    .setChecked(editor.isWordwrap());
            if (FileMenuRules.defaultInstance.showsReadOnlyToggle(type, TYPE_JAVA)) {
                menu.add(0, FILE_MENU_READ_ONLY, 0,
                        largeFileMode && !editor.isEditable() ? R.string.editor_enable_editing : R.string.read_only)
                        .setIcon(R.drawable.edit_off_24px)
                        .setCheckable(true)
                        .setChecked(!editor.isEditable());
            }
            if (isSmali) {
                menu.add(0, FILE_MENU_SMALI_JAVA, 0, R.string.smali_to_java).setIcon(R.drawable.ic_java_mt);
                menu.add(0, FILE_MENU_INSTRUCTIONS, 0, R.string.instructions_query).setIcon(R.drawable.ic_instruction_query_mt);
                menu.add(0, FILE_MENU_METHODS, 0, R.string.method_field_list).setIcon(R.drawable.ic_navigation);
            }
            menu.add(0, FILE_MENU_PREFS, 0, R.string.preferences).setIcon(R.drawable.baseline_settings_24);
            menu.add(0, FILE_MENU_CLOSE, 0, R.string.close_file).setIcon(R.drawable.baseline_exit_to_app_24);
        }, clicked -> {
            switch (clicked.getItemId()) {
                case FILE_MENU_FILE -> showSubFileMenu(anchor);
                case FILE_MENU_SEARCH -> searchPanel.setVisibility(View.VISIBLE);
                case FILE_MENU_PREVIEW_MARKDOWN -> openMarkdownPreview();
                case FILE_MENU_SYNTAX -> showSyntaxDialog();
                case FILE_MENU_TRANSLATE_JSON -> openJsonTranslationMode();
                case FILE_MENU_PREV_POS -> navigateHistory(false);
                case FILE_MENU_NEXT_POS -> navigateHistory(true);
                case FILE_MENU_JUMP_LINE -> showJumpToLineDialog();
                case FILE_MENU_LINE_START -> {
                    Cursor c = editor.getCursor();
                    recordPosition(c.getLeftLine(), c.getLeftColumn());
                    editor.setSelection(c.getLeftLine(), 0);
                }
                case FILE_MENU_LINE_END -> {
                    Cursor c2 = editor.getCursor();
                    recordPosition(c2.getLeftLine(), c2.getLeftColumn());
                    editor.setSelection(c2.getLeftLine(), editor.getText().getColumnCount(c2.getLeftLine()));
                }
                case FILE_MENU_WORD_WRAP -> {
                    boolean antiWordBreak = editorPrefs == null
                            || editorPrefs.getBoolean("pref_wrap_without_splitting_words", true);
                    boolean ww = !editor.isWordwrap();
                    sessionWordWrapOverride = ww;
                    lastObservedPrefWordWrap = ww;
                    editor.setWordwrap(ww, antiWordBreak, true);
                    UiStorePort.Store prefs = ServiceLocator.get().uiStore().open("editor_prefs");
                    prefs.edit()
                            .putBoolean("wrap_text", ww)
                            .putBoolean("pref_word_wrap", ww)
                            .apply();
                    editorPrefs = prefs;
                }
                case FILE_MENU_READ_ONLY -> {
                    if (!editor.isEditable()
                            && getActivity() instanceof TextEditorActivity textActivity
                            && textActivity.isCurrentTabTailPending()) {
                        MpFeedback.show(requireContext(), getString(
                                textActivity.isCurrentTabTailIncomplete()
                                        ? R.string.cannot_open_item : R.string.loading), null);
                    } else if (largeFileMode && !editor.isEditable()) {
                        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                                .setTitle(R.string.editor_enable_editing)
                                .setMessage(R.string.editor_enable_large_editing_warning)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                    editor.setEditable(true);
                                    if (getActivity() instanceof DexEditorActivity dexActivity) {
                                        dexActivity.syncCurrentTabReadOnly(false);
                                    }
                                }));
                        applyMessageDialogChrome(dialog);
                    } else {
                        boolean newEditable = !editor.isEditable();
                        editor.setEditable(newEditable);
                        if (getActivity() instanceof DexEditorActivity dexActivity) {
                            dexActivity.syncCurrentTabReadOnly(!newEditable);
                        }
                    }
                }
                case FILE_MENU_SMALI_JAVA -> smali2java();
                case FILE_MENU_INSTRUCTIONS -> showInstructionsQuery();
                case FILE_MENU_METHODS -> showMethodFieldList();
                case FILE_MENU_PREFS -> {
                    if (callback != null) {
                        callback.onPreferencesRequested();
                    } else {
                        Activity act = getActivity();
                        if (act != null) {
                            Intent settingsIntent = new Intent(act, EditorSettingsActivity.class);
                            if (isSmali) settingsIntent.putExtra("from_dex", true);
                            act.startActivity(settingsIntent);
                        }
                    }
                }
                case FILE_MENU_CLOSE -> {
                    if (callback != null) callback.onCloseRequested();
                    else if (getActivity() instanceof DexEditorActivity dexActivity) dexActivity.closeCurrentTab();
                }
            }
            return true;
        });
    }

    private boolean isMarkdownEditorMode() {
        if (isSmali || axml) return false;
        if ("text.html.markdown".equals(syntaxPolicy.requestedScope())) return true;
        return MarkdownHtmlRenderer.isMarkdownName(fileName)
                || MarkdownHtmlRenderer.isMarkdownName(title);
    }

    private void openMarkdownPreview() {
        Context ctx = getContext();
        if (ctx == null || editor == null) return;
        final String text = editor.getText().toString();
        final String displayTitle = FileMenuRules.defaultInstance.resolveViewTitle(fileName, title);
        String origPath = null;
        String baseDir = null;
        Activity host = getActivity();
        if (host instanceof TextEditorActivity tea) {
            String rootOrig = tea.getCurrentTabRootOriginalPath();
            java.io.File tabFile = tea.getCurrentTabFile();
            if (rootOrig != null && !rootOrig.isEmpty()) {
                origPath = rootOrig;
                java.io.File parent = new java.io.File(rootOrig).getParentFile();
                if (parent != null) baseDir = parent.getAbsolutePath();
            } else if (tabFile != null) {
                origPath = tabFile.getAbsolutePath();
                java.io.File parent = tabFile.getParentFile();
                if (parent != null) baseDir = parent.getAbsolutePath();
            }
        }
        final String finalOrigPath = origPath;
        final String finalBaseDir = baseDir;
        final Context appCtx = ctx.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                java.io.File staged = new java.io.File(appCtx.getCacheDir(),
                        "md_preview_" + System.currentTimeMillis() + ".md");
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(staged)) {
                    fos.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                Activity act = getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        Intent intent = new Intent(act, MarkdownPreviewActivity.class)
                                .putExtra(MarkdownPreviewActivity.EXTRA_PATH, staged.getAbsolutePath())
                                .putExtra(MarkdownPreviewActivity.EXTRA_NAME, displayTitle)
                                .putExtra(MarkdownPreviewActivity.EXTRA_FROM_EDITOR, true)
                                .putExtra(MarkdownPreviewActivity.EXTRA_DELETE_TEMP_ON_DESTROY, true);
                        if (finalOrigPath != null) {
                            intent.putExtra(MarkdownPreviewActivity.EXTRA_ORIGINAL_PATH, finalOrigPath);
                        }
                        if (finalBaseDir != null) {
                            intent.putExtra(MarkdownPreviewActivity.EXTRA_BASE_DIR, finalBaseDir);
                        }
                        act.startActivity(intent);
                    });
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    staged.delete();
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed launching Markdown preview", e);
                Activity act = getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () ->
                            MpFeedback.show(act, String.valueOf(e.getMessage()), null));
                }
            }
        });
    }

    private boolean isJsonEditorMode() {
        // Content sniffing keeps the entry available when highlighting fell
        // back to plain text (large/single-line JSON) or the file has no
        // .json name (content-provider ids). Only the head is read.
        CharSequence head = editor != null ? editor.getText() : null;
        return JsonEditorModePolicy.isJson(isSmali, axml, syntaxPolicy.requestedScope(),
                fileName, title, head);
    }

    private boolean isXmlEditorMode() {
        CharSequence head = editor != null ? editor.getText() : null;
        return XmlEditorModePolicy.isTranslatableXml(isSmali, axml, syntaxPolicy.requestedScope(),
                fileName, title, head);
    }

    private void openJsonTranslationMode() {
        Context ctx = getContext();
        if (ctx == null || editor == null) return;
        final EditorMergeDecisionRules rules = EditorMergeDecisionRules.defaultInstance;
        final boolean xmlMode = rules.isXmlTranslationMode(isJsonEditorMode(), isXmlEditorMode());
        final String text = editor.getText().toString();
        final String displayTitle = rules.translationDisplayTitle(xmlMode, fileName, title);
        final Context appCtx = ctx.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                java.io.File staged = new java.io.File(appCtx.getCacheDir(),
                        rules.translationStagingFileName(xmlMode, System.currentTimeMillis()));
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(staged)) {
                    fos.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                Activity act = getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        pendingJsonTranslationFile = staged;
                        Intent intent = new Intent(act, TranslationModeActivity.class);
                        intent.putExtra(TranslationModeActivity.EXTRA_JSON_FILE, staged.getAbsolutePath());
                        intent.putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, displayTitle);
                        jsonTranslationLauncher.launch(intent);
                    });
                } else {
                    staged.delete();
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed launching JSON translation mode", e);
                Activity act = getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () ->
                            MpFeedback.show(act, String.valueOf(e.getMessage()), null));
                }
            }
        });
    }

    private static String readUtf8File(@NonNull java.io.File file) throws Exception {
        try (java.io.FileInputStream fis = new java.io.FileInputStream(file);
             java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(
                     (int) Math.max(256, file.length()))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
            return new String(baos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private void showSubFileMenu(View anchor) {
        final int subReload = 0;
        final int subReloadCharset = 1;
        final int subSetEncoding = 2;
        final int subLinebreak = 3;
        final int subStats = 4;
        final int subAxml = 5;

        // Main builds the menu from parallel label/icon lists so item ids stay
        // stable even when encoding-aware entries are hidden.
        List<String> opts = new ArrayList<>();
        List<Integer> icns = new ArrayList<>();
        opts.add(getString(R.string.reload_file)); icns.add(R.drawable.baseline_refresh_24);
        opts.add(getString(R.string.reload_with_charset)); icns.add(R.drawable.baseline_refresh_24);
        opts.add(getString(R.string.set_encoding)); icns.add(R.drawable.baseline_settings_24);
        opts.add(getString(R.string.set_linebreak_type)); icns.add(R.drawable.baseline_swap_horiz_24);
        opts.add(getString(R.string.stats)); icns.add(R.drawable.baseline_info_24);
        boolean canReload = callback == null
                ? getActivity() instanceof DexEditorActivity
                : callback.supportsReload();
        if (callback != null && callback.supportsAxmlMode()) {
            opts.add(callback.isAxmlMode()
                    ? getString(R.string.save_as_plain_xml) : getString(R.string.save_as_axml));
            icns.add(R.drawable.baseline_text_snippet_24);
        }
        PopupMenus.show(anchor, menu -> {
            for (int i = 0; i < opts.size(); i++) {
                // PR reload capability gating + main's encoding-aware guard.
                if ((i == subReload || i == subReloadCharset) && !canReload) continue;
                if ((i == subReloadCharset || i == subSetEncoding)
                        && (!(getActivity() instanceof TextEditorActivity)
                        || ((TextEditorActivity) getActivity()).getTextFileEncoding() == null)) continue;
                menu.add(0, i, 0, opts.get(i)).setIcon(icns.get(i));
            }
        }, item -> {
            switch (item.getItemId()) {
                case subReload:
                    if (callback != null) callback.onReloadRequested();
                    else if (getActivity() instanceof DexEditorActivity dexActivity) dexActivity.reloadCurrentTab();
                    break;
                case subReloadCharset: showCharsetDialog(true); break;
                case subSetEncoding: showCharsetDialog(false); break;
                case subLinebreak: showLinebreakDialog(); break;
                case subStats: showStatistics(); break;
                case subAxml: if (callback != null) callback.onToggleAxmlMode(); break;
            }
            return true;
        });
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

    /** Builds the syntax chooser dialog. */
    public void showSyntaxDialog() {
        Context ctx = requireContext();
        List<SyntaxEntry> entries = buildVisibleSyntaxEntries(ctx);
        String activeScope = currentEffectiveScope(ctx);
        final int[] selectedIndex = { indexOfSyntaxScope(entries, activeScope) };
        final AlertDialog[] hostDialog = new AlertDialog[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctx);
        Context dialogContext = builder.getContext();

        ArrayAdapter<SyntaxEntry> adapter = new ArrayAdapter<SyntaxEntry>(dialogContext, 0, entries) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                Context itemCtx = parent.getContext();
                LinearLayout row;
                SyntaxRowHolder holder;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof SyntaxRowHolder) {
                    row = (LinearLayout) convertView;
                    holder = (SyntaxRowHolder) convertView.getTag();
                } else {
                    row = new LinearLayout(itemCtx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPaddingRelative(dpToPx(itemCtx, 16), dpToPx(itemCtx, 4),
                            dpToPx(itemCtx, 8), dpToPx(itemCtx, 4));
                    row.setMinimumHeight(dpToPx(itemCtx, 48));
                    int rowBg = resolveThemeResource(itemCtx, android.R.attr.selectableItemBackground);
                    if (rowBg != 0) row.setBackgroundResource(rowBg);

                    RadioButton radio = new RadioButton(itemCtx);
                    radio.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    radio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                    AppFont.applyTo(radio);
                    radio.setTextColor(resolveThemeColor(itemCtx, android.R.attr.textColorPrimary, 0xFF000000));
                    radio.setClickable(false);
                    radio.setFocusable(false);
                    radio.setFocusableInTouchMode(false);
                    radio.setBackground(null);

                    int iconColor = resolveThemeColor(itemCtx, android.R.attr.textColorSecondary, 0xFF757575);
                    int borderlessBg = resolveThemeResource(
                            itemCtx, android.R.attr.selectableItemBackgroundBorderless);
                    ImageButton btnExport = createSyntaxActionButton(
                            itemCtx, R.drawable.save_24px, R.string.syntax_export, iconColor, borderlessBg);
                    ImageButton btnDelete = createSyntaxActionButton(
                            itemCtx, R.drawable.baseline_delete_24, R.string.syntax_delete, iconColor, borderlessBg);

                    row.addView(radio);
                    row.addView(btnExport);
                    row.addView(btnDelete);
                    holder = new SyntaxRowHolder(radio, btnExport, btnDelete);
                    row.setTag(holder);
                }

                SyntaxEntry entry = getItem(position);
                if (entry == null) return row;

                holder.radio.setText(entry.label);
                holder.radio.setChecked(position == selectedIndex[0]);
                int actionVisibility = entry.scope != null ? View.VISIBLE : View.GONE;
                holder.btnExport.setVisibility(actionVisibility);
                holder.btnDelete.setVisibility(actionVisibility);

                row.setOnClickListener(v -> {
                    selectedIndex[0] = position;
                    if (hostDialog[0] != null) hostDialog[0].dismiss();
                    applySyntax(entry.scope);
                    if (getActivity() != null) {
                        MpFeedback.show(requireActivity(),
                                getString(R.string.syntax_set_to, entry.label), null);
                    }
                });
                holder.btnExport.setOnClickListener(v -> showExportFormatDialog(entry));
                holder.btnDelete.setOnClickListener(v ->
                        confirmDeleteSyntax(entry, entries, selectedIndex, this));
                return row;
            }
        };

        LinearLayout headerRow = new LinearLayout(dialogContext);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPaddingRelative(dpToPx(dialogContext, 24), dpToPx(dialogContext, 18),
                dpToPx(dialogContext, 16), dpToPx(dialogContext, 8));

        TextView titleView = new TextView(dialogContext);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleView.setText(R.string.choose_syntax);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleView.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        AppFont.applyTo(titleView);
        titleView.setTextColor(resolveThemeColor(dialogContext, android.R.attr.textColorPrimary, 0xFF000000));
        headerRow.addView(titleView);

        int accentColor = resolveThemeColor(dialogContext, androidx.appcompat.R.attr.colorPrimary,
                resolveThemeColor(dialogContext, android.R.attr.colorAccent, 0xFF1976D2));
        LinearLayout importBtn = new LinearLayout(dialogContext);
        importBtn.setOrientation(LinearLayout.HORIZONTAL);
        importBtn.setGravity(Gravity.CENTER_VERTICAL);
        importBtn.setClickable(true);
        importBtn.setFocusable(true);
        importBtn.setMinimumHeight(dpToPx(dialogContext, 48));
        importBtn.setContentDescription(getString(R.string.syntax_import));
        importBtn.setPaddingRelative(dpToPx(dialogContext, 10), dpToPx(dialogContext, 6),
                dpToPx(dialogContext, 12), dpToPx(dialogContext, 6));
        int itemBg = resolveThemeResource(dialogContext, android.R.attr.selectableItemBackground);
        if (itemBg != 0) importBtn.setBackgroundResource(itemBg);

        ImageView importIcon = new ImageView(dialogContext);
        int iconSize = dpToPx(dialogContext, 18);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(dpToPx(dialogContext, 4));
        importIcon.setLayoutParams(iconLp);
        importIcon.setImageResource(R.drawable.add_24px);
        importIcon.setColorFilter(accentColor);
        importBtn.addView(importIcon);

        TextView importLabel = new TextView(dialogContext);
        importLabel.setText(R.string.imports);
        importLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        importLabel.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        AppFont.applyTo(importLabel);
        importLabel.setTextColor(accentColor);
        importBtn.addView(importLabel);

        importBtn.setOnClickListener(v -> {
            pendingSyntaxImportRefresh = () -> {
                Context aliveCtx = getContext();
                if (aliveCtx == null) return;
                entries.clear();
                entries.addAll(buildVisibleSyntaxEntries(aliveCtx));
                selectedIndex[0] = indexOfSyntaxScope(entries, currentEffectiveScope(aliveCtx));
                adapter.notifyDataSetChanged();
            };
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                syntaxImportLauncher.launch(intent);
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed to launch syntax import picker", e);
                if (getActivity() != null) {
                    String reason = Exceptions.briefMessage(e);
                    MpFeedback.show(requireActivity(),
                            getString(R.string.syntax_import_failed, reason), null);
                }
            }
        });
        headerRow.addView(importBtn);

        hostDialog[0] = DialogUtil.showHorizontal(builder.setCustomTitle(headerRow)
                .setAdapter(adapter, null)
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener(d -> pendingSyntaxImportRefresh = null));
        applyMessageDialogChrome(hostDialog[0]);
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
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                .setTitle(R.string.syntax_export_format_title)
                .setItems(formats, (d, which) -> launchSyntaxExport(entry, which == 1))
                .setNegativeButton(R.string.cancel, null));
        applyMessageDialogChrome(dialog);
        applyFontToListRows(dialog);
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
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                .setTitle(R.string.syntax_delete)
                .setMessage(getString(R.string.syntax_delete_confirm, entry.label))
                .setPositiveButton(R.string.syntax_delete, (d, which) ->
                        performDeleteSyntax(entry, entries, selectedIndex, adapter))
                .setNegativeButton(R.string.cancel, null));
        applyMessageDialogChrome(dialog);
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
            String nextScope = hasSyntaxScope(entries, entry.scope)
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
        List<SyntaxEntry> entries = new ArrayList<>();
        entries.add(new SyntaxEntry(SYNTAX_LABELS[0], SYNTAX_SCOPES[0], false));
        for (int i = 1; i < SYNTAX_LABELS.length; i++) {
            if (!CustomSyntaxManager.isBuiltInHidden(context, SYNTAX_LABELS[i])) {
                entries.add(new SyntaxEntry(SYNTAX_LABELS[i], SYNTAX_SCOPES[i], false));
            }
        }
        List<CustomSyntaxManager.CustomSyntaxInfo> customList = CustomSyntaxManager.listCustomSyntaxes(context);
        for (CustomSyntaxManager.CustomSyntaxInfo info : customList) {
            entries.add(new SyntaxEntry(info.displayName, info.scopeName, true));
        }
        return entries;
    }

    @Nullable
    String currentEffectiveScope(@NonNull Context context) {
        if (syntaxPolicy.currentGeneration() == 0 && isSmali) {
            return CustomSyntaxManager.isBuiltInHidden(context, "Smali") ? null : "source.smali";
        }
        return syntaxPolicy.requestedScope();
    }

    static int indexOfSyntaxScope(@NonNull List<SyntaxEntry> entries, @Nullable String scope) {
        if (scope == null) return 0;
        for (int i = 0; i < entries.size(); i++) {
            if (scope.equals(entries.get(i).scope)) return i;
        }
        return 0;
    }

    private static boolean hasSyntaxScope(@NonNull List<SyntaxEntry> entries, @NonNull String scope) {
        for (SyntaxEntry entry : entries) {
            if (scope.equals(entry.scope)) return true;
        }
        return false;
    }

    private static boolean isBuiltInScopeVisible(@NonNull Context context, @Nullable String scope) {
        if (scope == null) return true;
        for (int i = 1; i < SYNTAX_LABELS.length; i++) {
            if (scope.equals(SYNTAX_SCOPES[i])
                    && !CustomSyntaxManager.isBuiltInHidden(context, SYNTAX_LABELS[i])) {
                return true;
            }
        }
        return false;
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
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    static int resolveThemeResource(@NonNull Context context, int attr) {
        TypedValue tv = new TypedValue();
        return context.getTheme().resolveAttribute(attr, tv, true) ? tv.resourceId : 0;
    }

    static int resolveThemeColor(@NonNull Context context, int attr, int fallback) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) {
                return ContextCompat.getColor(context, tv.resourceId);
            }
            return tv.data;
        }
        return fallback;
    }

    /** Sets the real file name used to auto-detect the syntax, then re-applies it. */
    public void setFileName(String name) {
        this.fileName = name;
        updateHeaderTitle();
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
            applyLargeFileSyntax(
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
            return (ctx == null || isBuiltInScopeVisible(ctx, "text.xml")) ? "text.xml" : null;
        }
        String customScope = ctx != null ? FastSyntaxRegistry.findCustomScope(ctx, targetName, this::onCustomSyntaxesLoaded) : null;
        if (customScope != null) return customScope;
        String builtIn = detectScope(targetName);
        if (builtIn != null && (ctx == null || isBuiltInScopeVisible(ctx, builtIn))) return builtIn;
        // Name-based detection misses extensionless JSON (content-provider
        // ids, files renamed without extension): sniff the document head so
        // such files still get JSON highlighting instead of plain text.
        if (editor != null && editor.getText() != null
                && JsonEditorModePolicy.looksLikeJson(editor.getText())
                && (ctx == null || isBuiltInScopeVisible(ctx, "source.json"))) {
            return "source.json";
        }
        return null;
    }

    private static String detectScope(String name) {
        return EditorModeRules.defaultInstance
                .detectScope(name);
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
            LoadedSyntax loaded = loadSyntaxLanguage(appContext, finalScope);
            TextMateLanguage language = loaded == null ? null : loaded.language;
            ThemeRegistry languageRegistry = loaded == null ? null : loaded.registry;
            Activity activity = getActivity();
            if (activity == null) {
                // Fragment detached mid-load: invalidate the request so the next
                // applyAutoSyntax retries instead of the dedup skipping it forever,
                // and release the loaded language since no editor will use it.
                destroyUnused(language);
                syntaxPolicy.onResultDropped(generation);
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isAdded() || editor == null) {
                    destroyUnused(language);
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
                    destroyUnused(language);
                    syntaxPolicy.onResultSuperseded(generation);
                }
            });
        });
    }

    /** Language + the TextMate registry it was built against (null registry = global). */
    private static final class LoadedSyntax {
        final TextMateLanguage language;
        final ThemeRegistry registry;
        LoadedSyntax(TextMateLanguage language, ThemeRegistry registry) {
            this.language = language;
            this.registry = registry;
        }
    }

    private static synchronized LoadedSyntax loadSyntaxLanguage(Context context, String scope) {
        try {
            ensureLanguageInitialized(context);
            // Grammars are cached by GrammarRegistry; languages own mutable analyzers
            // and must never be shared between editor instances. When the pack
            // ships syntax categories the language reads colors from a
            // per-editor registry seeded with the merged host theme instead
            // of the global one.
            ThemeRegistry editorRegistry = createEditorThemeRegistry(context, scope);
            TextMateLanguage custom = io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.loadLanguage(
                    context, scope, editorRegistry);
            return custom != null ? new LoadedSyntax(custom, editorRegistry) : null;
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Syntax load error: " + scope, e);
            return null;
        }
    }

    private void setTextMateLanguage(TextMateLanguage language, ThemeRegistry sourceRegistry, int generation) {
        if (editor == null || language == null) return;
        String reqScope = syntaxPolicy.requestedScope();
        String[] smaliInstr = isSmali ? getSmaliInstructions() : null;
        Language langToWrap = smaliInstr != null
                ? new CustomAutoComplete(editor, smaliInstr, language)
                : language;
        ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                langToWrap, editor, io.github.abdurazaaqmohammed.feature.editor.StructuredCodeFormatter.forScope(reqScope));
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
            editor.setColorScheme(createEditorColorScheme(requireContext(), sourceRegistry));
            applyPackEditorColors();
            recordAppliedThemeSignature();
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Color scheme error", e);
        }
    }

    /** Releases a fully loaded language that will never be attached to an editor. */
    private static void destroyUnused(TextMateLanguage language) {
        if (language == null) return;
        try {
            language.destroy();
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Unused language destroy error", e);
        }
    }

    public void showJumpToLineDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.jump_to_line), null, false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        // Keep TYPE_CLASS_TEXT (not number) so "line:col" targets like "15:8" work.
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
                    String raw = input.getText() != null ? input.getText().toString().trim() : "";
                    if (raw.isEmpty()) return;
                    String[] parts = raw.split(":", 2);
                    int line, col;
                    try {
                        int line1 = Integer.parseInt(parts[0].trim());
                        int col1 = parts.length == 2 && !parts[1].trim().isEmpty()
                                ? Integer.parseInt(parts[1].trim()) : 1;
                        if (line1 < 1 || col1 < 1) return;
                        line = Math.min(Math.max(1, editor.getLineCount()) - 1, line1 - 1);
                        col = col1 - 1;
                    } catch (NumberFormatException ignored) {
                        return;
                    }
                    col = Math.min(col, editor.getText().getColumnCount(line));
                    recordPosition(editor.getCursor().getLeftLine(), editor.getCursor().getLeftColumn());
                    editor.setSelection(line, col, true);
                    editor.ensureSelectionVisible();
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private void showCharsetDialog(boolean reload) {
        showCharsetDialog(requireContext(), getActivity(), reload);
    }

    private void showLinebreakDialog() {
        DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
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
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                .setTitle(R.string.stats)
                .setMessage(getString(R.string.statss, bytes, chars, words, lines))
                .setPositiveButton(android.R.string.ok, null));
        applyMessageDialogChrome(dialog);
    }

    static void applyMessageDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

        private void copySelection() {
        Cursor cursor = editor.getCursor();
        if (cursor.isSelected()) {
            Content text = editor.getText();
            StringBuilder sb = new StringBuilder();
            int startLine = cursor.getLeftLine(), startCol = cursor.getLeftColumn();
            int endLine = cursor.getRightLine(), endCol = cursor.getRightColumn();
            for (int i = startLine; i <= endLine; i++) {
                String lineStr = text.getLineString(i);
                if (startLine == endLine) sb.append(lineStr.substring(startCol, endCol));
                else if (i == startLine) sb.append(lineStr.substring(startCol)).append('\n');
                else if (i == endLine) sb.append(lineStr.substring(0, endCol));
                else sb.append(lineStr).append('\n');
            }
            setClipboard(sb);
        }
    }

    private void cutSelection() {
        Cursor cursor = editor.getCursor();
        if (cursor.isSelected()) {
            Content text = editor.getText();
            StringBuilder sb = new StringBuilder();
            int startLine = cursor.getLeftLine(), startCol = cursor.getLeftColumn();
            int endLine = cursor.getRightLine(), endCol = cursor.getRightColumn();
            for (int i = startLine; i <= endLine; i++) {
                String lineStr = text.getLineString(i);
                if (startLine == endLine) sb.append(lineStr.substring(startCol, endCol));
                else if (i == startLine) sb.append(lineStr.substring(startCol)).append('\n');
                else if (i == endLine) sb.append(lineStr.substring(0, endCol));
                else sb.append(lineStr).append('\n');
            }
            setClipboard(sb);
            text.delete(startLine, startCol, endLine, endCol);
        }
    }

    private void pasteSelection() {
        CharSequence clip = getClipboard();
        if (clip != null) {
            Cursor cursor = editor.getCursor();
            Content text = editor.getText();
            if (cursor.isSelected())
                text.replace(cursor.getLeftLine(), cursor.getLeftColumn(), cursor.getRightLine(), cursor.getRightColumn(), clip);
            else text.insert(cursor.getLeftLine(), cursor.getLeftColumn(), clip);
        }
    }

    private void setClipboard(CharSequence text) {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("editor_text", text));
    }

    private CharSequence getClipboard() {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard.hasPrimaryClip() && clipboard.getPrimaryClip().getItemCount() > 0)
            return clipboard.getPrimaryClip().getItemAt(0).getText();
        return null;
    }

        public void navigateTo(int lineNum, String query) { navigateTo(lineNum, -1, query); }

    /** Moves the cursor to a line and column without a search query. */
    public void navigateToLine(int lineNum, int column) {
        navigateTo(lineNum, column, null);
    }

    public void navigateTo(final int lineNum, final int column, final String query) {
        navigateTo(lineNum, column, query, 0);
    }

    private void navigateTo(final int lineNum, final int column, final String query, final int attempt) {
        if (editor == null) return;
        if (editor.getText().getLineCount() <= lineNum) {
            // Content still loading; retry a bounded number of times (a class
            // that fails to load would otherwise spin forever).
            if (attempt < 50) {
                AppExecutors.mainHandler().postDelayed(() -> navigateTo(lineNum, column, query, attempt + 1), 100);
            }
            return;
        }
        try {
            if (lineNum >= 0 && lineNum < editor.getText().getLineCount()) {
                String lineText = editor.getText().getLineString(lineNum);
                if (column >= 0 && column < editor.getText().getColumnCount(lineNum))
                    editor.getCursor().set(lineNum, column);
                else
                    editor.getCursor().set(lineNum, 0);
                if (query != null && !query.isEmpty() && !query.contains("\n")) {
                    int start = lineText.toLowerCase().indexOf(query.toLowerCase());
                    if (start != -1) {
                        editor.setSelectionRegion(lineNum, start, lineNum, start + query.length(), false, 0);
                        dismissEditorWindow(editor);
                        scrollSelectionIntoView();
                        return;
                    }
                }
                if (isSmali && lineText.contains("const-string")) {
                    int[] positions = SmaliHelper.getOuterQuotePositions(lineText);
                    if (positions[0] != -1 && positions[1] != -1) {
                        editor.setSelectionRegion(lineNum, positions[0] + 1, lineNum, positions[1], false, 0);
                        dismissEditorWindow(editor);
                        scrollSelectionIntoView();
                        return;
                    }
                }
                scrollSelectionIntoView();
            }
        } catch (Exception ignored) {}
    }

    private void scrollSelectionIntoView() {
        scrollSelectionIntoView(0);
    }

    /**
     * Makes sure the selection ends up on screen, with the SAME animated scroll
     * the in-editor search next/previous buttons use.
     *
     * <p>{@link CodeEditor#setSelectionRegion} already starts an animated
     * make-visible scroll itself. Calling {@link CodeEditor#ensureSelectionVisible()}
     * again right after that lands inside the editor's 100ms make-visible
     * debounce, which switches to an instant snap (duration-0 scroll that also
     * aborts the running animation) - that was the "jumps without animation"
     * behavior. So this only OBSERVES while the scroller is animating, and once
     * it settles verifies the line really is visible; only then does it issue
     * one more (animated) make-visible call.</p>
     */
    private void scrollSelectionIntoView(final int attempt) {
        if (editor == null) return;
        final int targetLine;
        try {
            targetLine = editor.getCursor().getLeftLine();
        } catch (Exception e) {
            return;
        }
        if (attempt >= 15) return;
        AppExecutors.mainHandler().postDelayed(() -> {
            if (!isAdded() || editor == null) return;
            boolean scrollerBusy = false;
            boolean visible;
            try {
                scrollerBusy = !editor.getScroller().isFinished();
                int first = editor.getFirstVisibleLine();
                int last = editor.getLastVisibleLine();
                visible = targetLine >= first && targetLine <= last;
            } catch (Exception e) {
                return;
            }
            if (scrollerBusy) {
                // An animated scroll is already heading to the selection: let it run.
                scrollSelectionIntoView(attempt + 1);
                return;
            }
            if (!visible) {
                try {
                    if (editor.isAttachedToWindow()) editor.ensureSelectionVisible();
                } catch (Exception ignored) {
                }
                scrollSelectionIntoView(attempt + 1);
            }
        }, 120);
    }

    public void showMethodFieldList() {
        if (!isSmali) return;
        AppExecutors.mainHandler().post(() -> {
            if (getActivity() instanceof DexEditorActivity activity)
                activity.showSmaliNavigationForClass(className, title, editor.getCursor().getLeftLine());
        });
    }

    public void extractMethodFieldInfo(final String target) {
        if (!isSmali) return;
        new ExtractMethodFieldInfoTask(this, target).execute();
    }

    @Override
    public void _updateEditorLineNumber(String lineNumber) {
        if (lineNumber == null || lineNumber.isEmpty()) return;
        try {
            int lineNum = (int) Math.floor(Double.parseDouble(lineNumber));
            navigateTo(lineNum, null);
        } catch (Exception e) {
           MpFeedback.show(requireActivity(), getString(R.string.invalid_line_number, lineNumber), null);
        }
    }

    public void smali2java() {
        Activity act = getActivity();
        if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).smali2java(UnifiedEditorFragment.this);
        }
    }

    public void showInstructionsQuery() {
        String instruction = getCurrentLineSmaliInstruction();
        if (instruction != null) {
            new SmaliInstructionsDialog(requireContext(), "smali_instructions.txt", instruction).show();
        } else {
            new SmaliInstructionsDialog(requireContext(), "smali_instructions.txt").show();
        }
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
        if (signature == null) return "()V";
        int p = signature.indexOf('(');
        return p != -1 ? signature.substring(p).trim() : "()V";
    }

    private void showLabelsCompletion(final String query) {
        int editorLineNumber = editor.getCursor().getLeftLine();
        List<String> labelList = SmaliCursorUtils.extractAllLabelLines(editor.getText(), currentMethodInfo);
        if (labelList.isEmpty()) labelList = SmaliCursorUtils.extractAllLabelLines(editor.getText(), editorLineNumber);
        SmaliLabelDialog dialog = new SmaliLabelDialog(requireContext(), labelList, query, editorLineNumber);
        dialog.setOnLabelClickListener(selectedLabel -> {
            int lineNumber = Integer.parseInt(selectedLabel.substring(1, selectedLabel.indexOf(']'))) - 1;
            String lineContent = editor.getText().getLineString(lineNumber);
            int columnPos = lineContent.indexOf(query);
            if (columnPos >= 0) {
                editor.setSelection(lineNumber, columnPos);
                editor.ensurePositionVisible(lineNumber, columnPos);
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    /** Test seam: when set, supplies PROCESS_TEXT resolvers instead of querying the package manager (emulator has no resolver). */
    @VisibleForTesting
    static Supplier<List<ResolveInfo>> translationServicesOverrideForTest;

    private List<ResolveInfo> queryTranslationServices() {
        if (translationServicesOverrideForTest != null) {
            List<ResolveInfo> override = translationServicesOverrideForTest.get();
            return override != null ? override : Collections.emptyList();
        }
        Intent intent = new Intent("android.intent.action.PROCESS_TEXT");
        intent.addCategory("android.intent.category.DEFAULT");
        intent.setType("text/plain");
        return packageManager.queryIntentActivities(intent, 0);
    }

    private void showAvailableTranslationDlg() {
        final List<ResolveInfo> resolveInfoList = queryTranslationServices();
        if (resolveInfoList.isEmpty()) {
            MpFeedback.show(requireActivity(), requireActivity().getString(R.string.translation_no_services), null);
            return;
        }
        String currentPkg = sharedPreferences.getString("selectedPackage", "");
        final String[] selectedPackage = { currentPkg };
        int selectedIndex = -1;
        String[] items = new String[resolveInfoList.size()];
        for (int i = 0; i < resolveInfoList.size(); i++) {
            ResolveInfo ri = resolveInfoList.get(i);
            String pkg = ri.activityInfo.packageName;
            items[i] = ri.activityInfo.applicationInfo.loadLabel(packageManager) + " - " + ri.loadLabel(packageManager);
            if (pkg.equals(currentPkg)) {
                selectedIndex = i;
            }
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                .setTitle(R.string.available_tl)
                .setSingleChoiceItems(items, selectedIndex, (d, which) -> {
                    selectedPackage[0] = resolveInfoList.get(which).activityInfo.packageName;
                })
                .setPositiveButton(R.string.save, (d, which) -> {
                    if (selectedPackage[0] == null || selectedPackage[0].isEmpty()) {
                        MpFeedback.show(requireActivity(), requireActivity().getString(R.string.translation_select_app), null);
                        return;
                    }
                    preferencesEditor.putString("selectedPackage", selectedPackage[0]);
                    preferencesEditor.apply();
                    MpFeedback.show(requireActivity(), requireActivity().getString(R.string.translation_service_saved), null);
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyMessageDialogChrome(dialog);
        applyFontToListRows(dialog);
    }

    public static void clearCache() {
        cachedInstructions = null;
        cachedThemeName = null;
    }

    private static synchronized String[] getSmaliInstructions() {
        if (cachedInstructions == null) {
            cachedInstructions = SmaliInstructionHelper.getAllSmaliInstructions();
        }
        return cachedInstructions;
    }

    public static synchronized void ensureLanguageInitialized(Context context) {
        String themeName = currentEditorThemeName(context);
        if (tmRegistered && themeName.equals(cachedThemeName)) return;
        try {
            initTMStatic(context);
            ThemeRegistry registry = ThemeRegistry.getInstance();
            cachedThemeName = themeName;
            IThemeSource themeSource;
            try {
                themeSource = IThemeSource.fromInputStream(context.getAssets().open("themes/" + themeName), themeName, null);
                io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel model =
                        new io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel(themeSource, themeName);
                model.load();
                model.setDark("dark.json".equals(themeName));
                registry.loadTheme(model);
                registry.setTheme(model);
            } catch (Exception e) { Log.e("UnifiedEditor", "Theme load error", e); }
        } catch (Exception e) { Log.e("UnifiedEditor", "Static init error", e); }
    }

    private static String currentEditorThemeName(Context context) {
        try {
            String pluginId = io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.appliedBaseId(context);
            if (pluginId != null) {
                int nightMode = io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.modeFor(context, pluginId);
                if (nightMode == AppCompatDelegate.MODE_NIGHT_YES) return "dark.json";
                if (nightMode == AppCompatDelegate.MODE_NIGHT_NO) return "light.json";
            }
        } catch (Exception ignored) {
        }
        boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        return dark ? "dark.json" : "light.json";
    }

    private static void initTMStatic(Context context) {
        if (tmRegistered) return;
        try {
            FileProviderRegistry.getInstance().addFileProvider(new AssetsFileResolver(context.getAssets()));
            tmRegistered = true;
        } catch (Exception ignored) {}
    }

    public static void dismissEditorWindow(final CodeEditor smaliEditor) {
        if (smaliEditor == null) return;
        smaliEditor.postDelayedInLifecycle(() -> {
            try { smaliEditor.hideEditorWindows(); } catch (Exception ignored) {}
        }, 50);
    }

    public String getCurrentLineSmaliInstruction() {
        if (!isSmali) return null;
        Cursor cursor = editor.getCursor();
        Content content = editor.getText();
        int line = cursor.getLeftLine();
        String lineText = content.getLineString(line);
        String trimmed = lineText.trim();
        if (trimmed.isEmpty()) return null;
        int endOfFirstWord = 0;
        while (endOfFirstWord < trimmed.length()) {
            char c = trimmed.charAt(endOfFirstWord);
            if (Character.isWhitespace(c) || c == '{' || c == '}' || c == ';') break;
            endOfFirstWord++;
        }
        String firstWord = trimmed.substring(0, endOfFirstWord);
        return SmaliInstructionHelper.isSmaliInstruction(firstWord) ? firstWord : null;
    }

        private static class ExtractMethodFieldInfoTask {
        private final WeakReference<UnifiedEditorFragment> fragmentRef;
        private final String target;
        private final Content text;
        private final Handler mainHandler = AppExecutors.mainHandler();

        ExtractMethodFieldInfoTask(UnifiedEditorFragment fragment, String target) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.target = target;
            this.text = fragment.editor.getText();
        }

        void execute() {
            AppExecutors.io().execute(() -> {
                final TextLocation location = doInBackground();
                mainHandler.post(() -> onPostExecute(location));
            });
        }

        protected TextLocation doInBackground() {
            try {
                if (target.contains(":")) return findFieldLocation(text, target);
                else return findMethodLocation(text, target);
            } catch (Exception e) { return null; }
        }

        protected void onPostExecute(TextLocation location) {
            UnifiedEditorFragment fragment = fragmentRef.get();
            if (fragment != null && fragment.isAdded() && location != null) {
                int lineNumber = location.lineNumber - 1;
                fragment.editor.jumpToLine(lineNumber);
                mainHandler.postDelayed(() -> {
                    try {
                        fragment.editor.setSelectionRegion(lineNumber, location.startColumn, lineNumber, location.endColumn);
                        dismissEditorWindow(fragment.editor);
                    } catch (Exception ignored) {}
                }, 100);
            }
        }

        private TextLocation findMethodLocation(Content text, String methodName) {
            for (int i = 0; i < text.getLineCount(); i++) {
                String line = text.getLineString(i);
                String trimmedLine = line.trim();
                if (!trimmedLine.isEmpty()) {
                    String[] parts = trimmedLine.split(" ");
                    if (parts.length > 0 && ".method".equals(parts[0]) && parts[parts.length - 1].equals(methodName)) {
                        int startIndex = line.indexOf(methodName);
                        int endIndex = (methodName.contains("(") ? methodName.indexOf("(") : methodName.length()) + startIndex;
                        return new TextLocation(i + 1, startIndex, endIndex);
                    }
                }
            }
            return null;
        }

        private TextLocation findFieldLocation(Content text, String fieldName) {
            for (int i = 0; i < text.getLineCount(); i++) {
                String line = text.getLineString(i);
                if (line.trim().startsWith(".field") && line.contains(fieldName)) {
                    int startIndex = line.indexOf(fieldName);
                    int endIndex = (fieldName.contains(":") ? fieldName.indexOf(":") : fieldName.length()) + startIndex;
                    return new TextLocation(i + 1, startIndex, endIndex);
                }
            }
            return null;
        }
    }

    /**
     * Static UI helper methods extracted from {@link UnifiedEditorFragment}.
     * Callers pass context, activity, and editor instances as explicit parameters.
     */
    public static void performFindAndReplace(Fragment fragment, CodeEditor editor, String findText,
            String replaceWith, String options, Consumer<PatternSyntaxException> invalidRegexHandler) {
        if (TextUtils.isEmpty(findText)) return;
        Cursor cursor = editor.getCursor();
        Content content = editor.getText();
        boolean regex = options != null && options.indexOf('r') >= 0;
        boolean matchCase = options != null && options.indexOf('c') >= 0;
        boolean replaceAll = options != null && options.indexOf('a') >= 0;

        String allText = content.toString();
        try {
            String pattern = regex ? findText : Pattern.quote(findText);
            int flags = Pattern.MULTILINE | (matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            Matcher m = Pattern.compile(pattern, flags).matcher(allText);
            String replacementSource = replaceWith == null ? "" : replaceWith;

            if (replaceAll) {
                StringBuffer sb = new StringBuffer();
                int count = 0;
                while (m.find()) {
                    m.appendReplacement(sb, regex ? replacementSource : Matcher.quoteReplacement(replacementSource));
                    count++;
                }
                if (count == 0) {
                    MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                    return;
                }
                m.appendTail(sb);
                int lastLine = content.getLineCount() - 1;
                content.beginBatchEdit();
                content.replace(0, 0, lastLine, content.getColumnCount(lastLine), sb.toString());
                content.endBatchEdit();
                // jumpToLine moves the caret to (line, 0); always re-apply the
                // exact caret AFTER it or the position is silently lost.
                editor.jumpToLine(0);
                editor.setSelection(0, 0);
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.symbol_replaced_matches, count), null);
                return;
            }

            // Replace next: the caret is left at the END of the previous replacement, and the
            // next search starts from there, so a replacement that still matches the pattern
            // (e.g. const/4 v0 -> const/4 v0, 0x1#) is never re-matched on the same spot.
            int from = Math.min(cursor.getRight(), allText.length());
            boolean found = m.find(from);
            if (!found && from > 0) found = m.find(0); // wrap around to the start once
            if (!found) {
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                return;
            }
            String replacement;
            if (regex) {
                StringBuffer sb = new StringBuffer();
                m.appendReplacement(sb, replacementSource);
                replacement = sb.substring(m.start()); // strip the untouched prefix
            } else {
                replacement = replacementSource;
            }
            CharPosition start = content.getIndexer().getCharPosition(m.start());
            CharPosition end = content.getIndexer().getCharPosition(m.end());
            content.beginBatchEdit();
            content.replace(start.line, start.column, end.line, end.column, replacement);
            content.endBatchEdit();
            // Caret after the replacement + scroll there, so repeated taps walk forward.
            // Select the replacement exactly like EditorSearcher.gotoNext() selects a
            // match (position 6 = caret at the region end): identical snap/scroll
            // animation to the regular search arrows, and cursor.getRight() — the
            // anchor of the next search below — lands at the END of the replacement
            // so the next press continues after it instead of re-replacing this one.
            CharPosition newEnd = content.getIndexer().getCharPosition(
                    m.start() + replacement.length());
            editor.setSelectionRegion(start.line, start.column, newEnd.line, newEnd.column, 6);
        } catch (PatternSyntaxException e) {
            invalidRegexHandler.accept(e);
        } catch (Exception e) {
            new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }

    public static void showCharsetDialog(Context context, Activity hostActivity, boolean reload) {
        if (!(hostActivity instanceof TextEditorActivity)) return;
        TextEditorActivity activity = (TextEditorActivity) hostActivity;
        io.github.abdurazaaqmohammed.util.misc.TextFileEncoding current = activity.getTextFileEncoding();
        if (current == null) return;
        List<io.github.abdurazaaqmohammed.util.misc.TextFileEncoding> encodings =
                io.github.abdurazaaqmohammed.util.misc.TextFileEncoding.choices();
        if (!encodings.contains(current)) encodings.add(0, current);
        String[] labels = new String[encodings.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = encodings.get(i).displayName();
        final MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(context.getString(reload ? R.string.reload_with_charset : R.string.set_encoding))
                .setSingleChoiceItems(labels, encodings.indexOf(current), (d, which) -> {
                    d.dismiss();
                    activity.changeTextFileEncoding(encodings.get(which), reload);
                })
                .setNeutralButton(R.string.info, (d, which) -> DialogUtil.showHorizontal(
                        BaseDialog.builder(builder.getContext())
                                .setMessage(R.string.editor_encoding_detection_hint)
                                .setPositiveButton(android.R.string.ok, null)))
                .setNegativeButton(android.R.string.cancel, null));
        applyFontToListRows(dialog);
    }

    public static void applyFontToListRows(AlertDialog dialog) {
        ListView list = dialog.getListView();
        if (list == null) return;
        list.post(() -> applyAppFontToTextViews(list));
    }

    public static void applyAppFontToTextViews(View view) {
        if (view instanceof TextView textView) {
            AppFont.applyTo(textView);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyAppFontToTextViews(group.getChildAt(i));
            }
        }
    }

    private static class TextLocation {
        final int lineNumber;
        final int startColumn;
        final int endColumn;
        TextLocation(int lineNumber, int startColumn, int endColumn) {
            this.lineNumber = lineNumber; this.startColumn = startColumn; this.endColumn = endColumn;
        }
    }
}
