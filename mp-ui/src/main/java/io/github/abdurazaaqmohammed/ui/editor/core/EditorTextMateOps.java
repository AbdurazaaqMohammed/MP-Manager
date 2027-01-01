package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorModeRules;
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

/** TextMate statics and per-editor theme factories extracted from UnifiedEditorFragment. */
final class EditorTextMateOps {

    private EditorTextMateOps() {
    }

    private static boolean tmRegistered = false;
    private static volatile String[] cachedInstructions;
    private static String cachedThemeName;

    /**
     * Per-editor TextMate registry when the pack ships syntax categories:
     * built from the host-owned merged theme (base editor theme + pack
     * selectors) so pack token colors are enforced without touching the
     * global registry. Null = keep the plain global registry path.
     */
    static ThemeRegistry createEditorThemeRegistry(Context context) {
        return createEditorThemeRegistry(context, null);
    }

    static ThemeRegistry createEditorThemeRegistry(Context context, @Nullable String scope) {
        try {
            String baseName = ThemePackEditorColors.baseThemeAssetName(context);
            boolean isDark = baseName.startsWith("dark");
            java.util.Map<String, String> customColors = scope != null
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
    static EditorColorScheme createEditorColorScheme(Context context,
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

    static String detectScope(String name) {
        return EditorModeRules.defaultInstance
                .detectScope(name);
    }

    /** Language + the TextMate registry it was built against (null registry = global). */
    static final class LoadedSyntax {
        final TextMateLanguage language;
        final ThemeRegistry registry;
        LoadedSyntax(TextMateLanguage language, ThemeRegistry registry) {
            this.language = language;
            this.registry = registry;
        }
    }

    static synchronized LoadedSyntax loadSyntaxLanguage(Context context, String scope) {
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

    /** Releases a fully loaded language that will never be attached to an editor. */
    static void destroyUnused(TextMateLanguage language) {
        if (language == null) return;
        try {
            language.destroy();
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Unused language destroy error", e);
        }
    }

    public static void clearCache() {
        cachedInstructions = null;
        cachedThemeName = null;
    }

    static synchronized String[] getSmaliInstructions() {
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

}
