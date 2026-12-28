package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModel;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.re.api.ApkXmlTranslationDoc;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.TextTranslationDocument;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine;
import io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper;
import io.github.abdurazaaqmohammed.re.translation.JsonTranslationEngine;
import io.github.abdurazaaqmohammed.re.translation.TranslationBottomBarShortcuts;
import io.github.abdurazaaqmohammed.re.translation.TranslationNoiseFilter;
import io.github.abdurazaaqmohammed.re.translation.TranslationPlaceholderChecker;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.dex.DexEditorSession;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.domain.editor.dex.CompilationOptions;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexSaveProgress;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.AutoTranslateClient;
import io.github.abdurazaaqmohammed.ui.common.util.SavedDictionaryHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;

/**
 * Standalone MT-Manager-style DEX and JSON translation mode: a two-column
 * original/translation editor over one or more dex files or a parsed JSON file,
 * with MT's menu (Save, Save to dictionary, Dictionary manager, Filter, Replace,
 * Check, Language, Exit) and bottom bar (select all, invert selection, auto
 * translate, jump to string, untranslated filter).
 */
public class TranslationModeActivity extends BaseActivity {

    public static final String EXTRA_JSON_FILE = "jsonFilePath";
    public static final String EXTRA_JSON_TITLE = "jsonTitle";
    public static final String EXTRA_APK_XML_FILE = "apkXmlFilePath";
    public static final String EXTRA_ARSC_FILE = "arscFilePath";
    public static final String EXTRA_ARSC_PACKAGE = "arscPackage";
    public static final String EXTRA_ARSC_QUALIFIERS = "arscQualifiers";
    public static final String EXTRA_ARSC_TITLE = "arscTitle";
    public static final String EXTRA_ARSC_SESSION_ID = "arscSessionId";
    public static final String EXTRA_ARSC_APPLIED_COUNT = "arscAppliedCount";
    public static final String EXTRA_ARSC_SAVED_TO_DISK = "arscSavedToDisk";

    private static final String FILTER_HISTORY_KEY = "translation_filter_history";
    private static final String PREF_LAST_FILTER = "translation_last_filter";
    private static final String PREF_AT_PROVIDER = "at_provider";
    private static final String PREF_AT_KEY = "at_key";
    private static final String PREF_AT_ENDPOINT = "at_endpoint";
    private static final String PREF_AT_MODEL = "at_model";
    private static final String PREF_AT_DICTIONARY = "at_dictionary";
    private static final String PREF_SKIP_FORMAT_CHECK_PROMPT = "translation_skip_format_check_prompt";
    private static final String PREF_FILTER_NON_TRANSLATABLE = "translation_filter_non_translatable";
    private static final int REQUEST_AUTO_TRANSLATE = 4242;

    private List<String> dexPaths;
    private String zipFilePath;
    private String zipEntryPath;
    private String jsonTempPath;
    private String jsonTitle;
    private TextTranslationDocument jsonDocument;
    private String apkXmlFilePath;
    private ApkXmlTranslationDoc apkXmlDocument;
    private String arscFilePath;
    private String arscPackage;
    private String arscQualifiers;
    private String arscTitle;
    private long arscSessionId;
    private ArscDataPort standaloneArscData;

    private DexTreePort classTree;
    private DexEditorSession session;
    private TranslationViewState retainedView;
    private final List<String> allLoadedOriginals = new ArrayList<>();
    private final List<String> originals = new ArrayList<>();
    private boolean filterNonTranslatable = true;
    private StringAdapter adapter;
    private String lastTapped;
    private String language = "en";
    private boolean dirty;
    private boolean loaded;

    // auto-translation state
    private Iterator<String> autoTranslateQueue;
    private String autoTranslateCurrent;
    private int autoTranslateDone;
    private boolean autoTranslateActive;
    private volatile boolean autoTranslateCancelled;
    private ProgressManager autoTranslatePm;
    private int autoTranslateTotal;
    private String autoTranslatePackageName;

    private FastScrollerRecyclerView list;
    private MaterialToolbar toolbar;

    private boolean isJsonMode() {
        return jsonTempPath != null && !jsonTempPath.isEmpty();
    }

    private boolean isXmlMode() {
        return isJsonMode() && jsonTempPath.toLowerCase(Locale.ROOT).endsWith(".xml");
    }

    private boolean isApkXmlMode() {
        return apkXmlFilePath != null && !apkXmlFilePath.isEmpty();
    }

    private boolean isArscMode() {
        return arscFilePath != null && !arscFilePath.isEmpty();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_translation_mode);
        filterNonTranslatable = getSharedPreferences("translation_prefs", 0)
                .getBoolean(PREF_FILTER_NON_TRANSLATABLE, true);

        Intent launch = getIntent();
        dexPaths = launch.getStringArrayListExtra("SelectedDexFiles");
        zipFilePath = launch.getStringExtra("zipFilePath");
        zipEntryPath = launch.getStringExtra("zipEntryPath");
        jsonTempPath = launch.getStringExtra(EXTRA_JSON_FILE);
        jsonTitle = launch.getStringExtra(EXTRA_JSON_TITLE);
        apkXmlFilePath = launch.getStringExtra(EXTRA_APK_XML_FILE);
        arscFilePath = launch.getStringExtra(EXTRA_ARSC_FILE);
        arscPackage = launch.getStringExtra(EXTRA_ARSC_PACKAGE);
        arscQualifiers = launch.getStringExtra(EXTRA_ARSC_QUALIFIERS);
        arscTitle = launch.getStringExtra(EXTRA_ARSC_TITLE);
        arscSessionId = launch.getLongExtra(EXTRA_ARSC_SESSION_ID, 0L);
        retainedView = new ViewModelProvider(this).get(TranslationViewState.class);
        ParkedTranslationModeState parked = takeParkedState(ParkedTranslationModeState.class);
        if (isArscMode()) {
            language = parked != null && parked.language != null
                    ? parked.language : ArscTranslationEngine.toTranslationLanguageCode(arscQualifiers);
        } else if (!isJsonMode() && !isApkXmlMode()) {
            session = new ViewModelProvider(this).get(DexEditorSession.class);
            if (parked != null && parked.dexSession != null) {
                session.adoptFrom(parked.dexSession);
            }
            try {
                session.initialize(this, launch, savedInstanceState);
            } catch (Exception e) {
                showError(e.getMessage());
                finish();
                return;
            }
        }

        toolbar = findViewById(R.id.translation_toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            if (isArscMode() && arscTitle != null && !arscTitle.isEmpty()) {
                getSupportActionBar().setTitle(getString(R.string.translation_mode) + " (" + arscTitle + ")");
            } else {
                getSupportActionBar().setTitle(R.string.translation_mode);
            }
            getSupportActionBar().setSubtitle(R.string.loading);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> confirmExit());

        list = findViewById(R.id.translation_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setMinItemsForScroller(50);
        adapter = new StringAdapter(originals, this::onStringTapped, onSurfaceColor(),
                MaterialColors.getColor(this,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E));
        adapter.setLongClickListener(this::onStringLongTapped);
        adapter.setModifiedCountListener((modified, total) -> {
            if (getSupportActionBar() != null && !adapter.isSelectionMode()) {
                getSupportActionBar().setSubtitle(modified + "/" + total);
            }
        });
        adapter.setSelectionListener((selectionMode, count) -> {
            if (getSupportActionBar() == null) return;
            if (selectionMode) {
                getSupportActionBar().setSubtitle(getString(R.string.translation_selected_n, count));
            } else {
                getSupportActionBar().setSubtitle(
                        adapter.getTranslatedCount() + "/" + originals.size());
            }
        });
        int highlight = themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0x556750A4);
        adapter.setSelectionHighlightColor(mergeAlpha(highlight, 0x66));
        list.setAdapter(adapter);

        // Bottom bar order: select all > invert selection > auto translate >
        // jump to string > untranslated filter. Long-press actions are user-customizable.
        bindBottomButton(R.id.btn_select_all, TranslationBottomBarShortcuts.SLOT_SELECT_ALL,
                R.string.translation_select_all,
                v -> {
                    if (adapter.isSelectionMode()
                            && adapter.getSelected().size() >= displayedCount()) {
                        adapter.clearSelection(); // deselect all exits the mode
                    } else {
                        adapter.selectAll();
                    }
                });
        bindBottomButton(R.id.btn_invert, TranslationBottomBarShortcuts.SLOT_INVERT,
                R.string.translation_invert,
                v -> adapter.invertSelection());
        bindBottomButton(R.id.btn_translate, TranslationBottomBarShortcuts.SLOT_TRANSLATE,
                R.string.translation_auto,
                v -> showAutoTranslateDialog());
        bindBottomButton(R.id.btn_jump, TranslationBottomBarShortcuts.SLOT_JUMP,
                R.string.translation_jump,
                v -> showJumpDialog());
        bindBottomButton(R.id.btn_untranslated, TranslationBottomBarShortcuts.SLOT_UNTRANSLATED,
                R.string.translation_show_untranslated,
                v -> {
                    StringAdapter.FilterSpec spec = adapter.getCurrentSpec();
                    spec.whitelist = null;
                    spec.status = spec.status == 2 ? 0 : 2;
                    spec.active = spec.status != 0
                            || (spec.query != null && !spec.query.isEmpty());
                    adapter.applyFilter(spec);
                    MpFeedback.show(this, spec.status == 2
                            ? getString(R.string.translation_showing_untranslated)
                            : getString(R.string.translation_showing_all), null);
                });

        if (parked != null && parked.loaded) {
            restoreParkedState(parked);
        } else {
            loadStrings();
        }
    }

    @Override
    protected String getMinimizeTitle() {
        String detail;
        if (isArscMode()) {
            detail = !TextUtils.isEmpty(arscTitle) ? arscTitle
                    : (!TextUtils.isEmpty(arscQualifiers) ? arscQualifiers : "resources.arsc");
        } else if (isJsonMode()) {
            detail = !TextUtils.isEmpty(jsonTitle) ? jsonTitle : (isXmlMode() ? "XML" : "JSON");
        } else if (isApkXmlMode()) {
            detail = new File(apkXmlFilePath).getName();
        } else if (!TextUtils.isEmpty(zipFilePath)) {
            detail = new File(zipFilePath).getName();
        } else if (dexPaths != null && !dexPaths.isEmpty()) {
            detail = new File(dexPaths.get(0)).getName();
        } else {
            detail = null;
        }
        return MinimizedEditors.composeLabel(this, R.string.translation_mode, detail);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (session != null) session.setParked(true);
        Map<String, String> mod = adapter != null
                ? new LinkedHashMap<>(adapter.getModifiedStrings())
                : new LinkedHashMap<>();
        Map<String, String> base = adapter != null
                ? new LinkedHashMap<>(adapter.getBaselineTranslations())
                : new LinkedHashMap<>();
        return new ParkedTranslationModeState(
                session,
                standaloneArscData,
                jsonDocument,
                jsonTempPath,
                apkXmlDocument,
                new ArrayList<>(allLoadedOriginals),
                new ArrayList<>(originals),
                mod,
                base,
                language,
                copyFilterSpec(adapter != null ? adapter.getCurrentSpec() : null),
                currentScrollPosition(),
                dirty,
                loaded);
    }

    private void restoreParkedState(@NonNull ParkedTranslationModeState parked) {
        if (session != null) classTree = session.tree();
        if (parked.standaloneArscData != null) standaloneArscData = parked.standaloneArscData;
        if (parked.jsonDocument != null) jsonDocument = parked.jsonDocument;
        if (parked.apkXmlDocument != null) {
            apkXmlDocument = parked.apkXmlDocument;
            adapter.setSectionHeaders(apkXmlDocument.getSectionByString());
        }
        if (parked.language != null) language = parked.language;
        else if (retainedView != null && retainedView.language != null) language = retainedView.language;
        allLoadedOriginals.clear();
        if (parked.allLoadedOriginals != null && !parked.allLoadedOriginals.isEmpty()) {
            allLoadedOriginals.addAll(parked.allLoadedOriginals);
        } else {
            allLoadedOriginals.addAll(parked.originals);
        }
        adapter.setCountEmptyAsTranslated(!isArscMode());
        adapter.setBaselineTranslations(parked.baselineTranslations);
        adapter.loadTranslations(parked.translations);
        if (retainedView != null && !retainedView.translations.isEmpty()) {
            adapter.applyTranslations(retainedView.translations);
        }
        rebuildFilteredOriginals();
        StringAdapter.FilterSpec specToRestore = parked.filterSpec != null
                ? copyFilterSpec(parked.filterSpec)
                : (retainedView != null ? copyFilterSpec(retainedView.filterSpec) : null);
        if (specToRestore != null && specToRestore.active) {
            adapter.applyFilter(specToRestore);
        }
        dirty = parked.dirty;
        loaded = parked.loaded && !originals.isEmpty();
        int scrollPos = parked.scrollPos >= 0 ? parked.scrollPos
                : (retainedView != null ? retainedView.scrollPos : -1);
        if (scrollPos >= 0 && scrollPos < adapter.getItemCount()) {
            list.scrollToPosition(scrollPos);
        }
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(adapter.getTranslatedCount() + "/" + originals.size());
        }
    }

    private static final class ParkedTranslationModeState implements MinimizedEditors.ParkedState {
        final DexEditorSession dexSession;
        final ArscDataPort standaloneArscData;
        final TextTranslationDocument jsonDocument;
        final String jsonTempPath;
        final ApkXmlTranslationDoc apkXmlDocument;
        final List<String> allLoadedOriginals;
        final List<String> originals;
        final Map<String, String> translations;
        final Map<String, String> baselineTranslations;
        final String language;
        final StringAdapter.FilterSpec filterSpec;
        final int scrollPos;
        final boolean dirty;
        final boolean loaded;

        ParkedTranslationModeState(DexEditorSession dexSession,
                                   ArscDataPort standaloneArscData,
                                   TextTranslationDocument jsonDocument,
                                   String jsonTempPath,
                                   ApkXmlTranslationDoc apkXmlDocument,
                                   List<String> allLoadedOriginals,
                                   List<String> originals,
                                   Map<String, String> translations,
                                   Map<String, String> baselineTranslations,
                                   String language,
                                   StringAdapter.FilterSpec filterSpec,
                                   int scrollPos,
                                   boolean dirty,
                                   boolean loaded) {
            this.dexSession = dexSession;
            this.standaloneArscData = standaloneArscData;
            this.jsonDocument = jsonDocument;
            this.jsonTempPath = jsonTempPath;
            this.apkXmlDocument = apkXmlDocument;
            this.allLoadedOriginals = allLoadedOriginals;
            this.originals = originals;
            this.translations = translations;
            this.baselineTranslations = baselineTranslations;
            this.language = language;
            this.filterSpec = filterSpec;
            this.scrollPos = scrollPos;
            this.dirty = dirty;
            this.loaded = loaded;
        }

        @Override
        public void discard() {
            if (dexSession != null) dexSession.discardParked();
            if (jsonTempPath != null && !jsonTempPath.isEmpty()) {
                try {
                    new File(jsonTempPath).delete();
                } catch (Exception ignored) {
                }
            }
            allLoadedOriginals.clear();
            originals.clear();
            translations.clear();
            baselineTranslations.clear();
        }
    }

    private int displayedCount() {
        return adapter.getDisplayedStringCount();
    }

    private void bindBottomButton(int id, String slotKey, int descRes, View.OnClickListener click) {
        View button = findViewById(id);
        button.setOnClickListener(click);
        button.setOnLongClickListener(v -> {
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            executeBottomBarLongPress(slotKey, descRes);
            return true;
        });
    }

    private void executeBottomBarLongPress(String slotKey, int defaultDescRes) {
        String action = TranslationBottomBarShortcuts.getAction(this, slotKey);
        switch (action) {
            case TranslationBottomBarShortcuts.ACTION_SAVE -> saveTranslations();
            case TranslationBottomBarShortcuts.ACTION_SAVE_DICTIONARY -> saveDictionary();
            case TranslationBottomBarShortcuts.ACTION_DICTIONARY_MANAGER -> showDictionaryManager(false);
            case TranslationBottomBarShortcuts.ACTION_FILTER -> showFilterDialog();
            case TranslationBottomBarShortcuts.ACTION_REPLACE -> showReplaceDialog();
            case TranslationBottomBarShortcuts.ACTION_CHECK -> showCheckDialog();
            case TranslationBottomBarShortcuts.ACTION_LANGUAGE -> showLanguageDialog();
            case TranslationBottomBarShortcuts.ACTION_MINIMIZE ->
                    MinimizedEditors.minimize(this, getMinimizeTitle());
            case TranslationBottomBarShortcuts.ACTION_CLEAR_FILTER -> {
                adapter.applyFilter(new StringAdapter.FilterSpec());
                toast(R.string.translation_showing_all);
            }
            case TranslationBottomBarShortcuts.ACTION_CLEAR_SELECTION -> adapter.clearSelection();
            case TranslationBottomBarShortcuts.ACTION_JUMP_FIRST_UNTRANSLATED -> jumpToFirstUntranslated();
            case TranslationBottomBarShortcuts.ACTION_TOGGLE_NOISE_FILTER -> toggleNoiseFilter();
            case TranslationBottomBarShortcuts.ACTION_CUSTOMIZE -> showBottomBarLongPressDialog();
            case TranslationBottomBarShortcuts.ACTION_EXIT -> confirmExit();
            default -> MpFeedback.show(this, getString(defaultDescRes), null);
        }
    }

    private void jumpToFirstUntranslated() {
        for (String s : originals) {
            if (!adapter.hasTranslation(s)) {
                int displayed = adapter.displayedIndexOf(s);
                if (displayed < 0) {
                    adapter.applyFilter(new StringAdapter.FilterSpec());
                    displayed = adapter.displayedIndexOf(s);
                }
                int index = indexOf(s);
                if (displayed >= 0) list.scrollToPosition(displayed);
                if (index >= 0) showEditDialog(index);
                return;
            }
        }
        toast(R.string.translation_all_translated);
    }

    private String bottomSlotLabel(String slotKey) {
        return switch (slotKey) {
            case TranslationBottomBarShortcuts.SLOT_SELECT_ALL -> getString(R.string.translation_select_all);
            case TranslationBottomBarShortcuts.SLOT_INVERT -> getString(R.string.translation_invert);
            case TranslationBottomBarShortcuts.SLOT_TRANSLATE -> getString(R.string.translation_auto);
            case TranslationBottomBarShortcuts.SLOT_JUMP -> getString(R.string.translation_jump);
            case TranslationBottomBarShortcuts.SLOT_UNTRANSLATED -> getString(R.string.translation_show_untranslated);
            default -> slotKey;
        };
    }

    private String bottomActionLabel(String actionId) {
        return switch (actionId) {
            case TranslationBottomBarShortcuts.ACTION_SAVE -> getString(R.string.save);
            case TranslationBottomBarShortcuts.ACTION_SAVE_DICTIONARY -> getString(R.string.translation_save_dictionary);
            case TranslationBottomBarShortcuts.ACTION_DICTIONARY_MANAGER -> getString(R.string.translation_dictionary_manager);
            case TranslationBottomBarShortcuts.ACTION_FILTER -> getString(R.string.filter);
            case TranslationBottomBarShortcuts.ACTION_REPLACE -> getString(R.string.replace);
            case TranslationBottomBarShortcuts.ACTION_CHECK -> getString(R.string.translation_check);
            case TranslationBottomBarShortcuts.ACTION_LANGUAGE -> getString(R.string.translation_language);
            case TranslationBottomBarShortcuts.ACTION_MINIMIZE -> getString(R.string.minimize);
            case TranslationBottomBarShortcuts.ACTION_CLEAR_FILTER -> getString(R.string.translation_lp_action_clear_filter);
            case TranslationBottomBarShortcuts.ACTION_CLEAR_SELECTION -> getString(R.string.translation_lp_action_clear_selection);
            case TranslationBottomBarShortcuts.ACTION_JUMP_FIRST_UNTRANSLATED -> getString(R.string.translation_jump_first);
            case TranslationBottomBarShortcuts.ACTION_TOGGLE_NOISE_FILTER -> getString(R.string.translation_filter_non_translatable);
            case TranslationBottomBarShortcuts.ACTION_CUSTOMIZE -> getString(R.string.translation_customize_long_press);
            case TranslationBottomBarShortcuts.ACTION_EXIT -> getString(R.string.exit);
            default -> getString(R.string.translation_lp_action_hint);
        };
    }

    private void showBottomBarLongPressDialog() {
        List<String> slots = TranslationBottomBarShortcuts.allSlots();
        CharSequence[] rows = new CharSequence[slots.size()];
        for (int i = 0; i < slots.size(); i++) {
            String slot = slots.get(i);
            String currentAction = TranslationBottomBarShortcuts.getAction(this, slot);
            rows[i] = bottomSlotLabel(slot) + "\n\u21B3 " + bottomActionLabel(currentAction);
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.translation_customize_long_press)
                .setItems(rows, (d, which) -> showPickBottomBarActionDialog(slots.get(which)))
                .setNeutralButton(R.string.reset, (d, w) -> {
                    TranslationBottomBarShortcuts.resetAll(this);
                    toast(R.string.translation_lp_reset_done);
                    showBottomBarLongPressDialog();
                })
                .setPositiveButton(R.string.close, null));
        applyChrome(dialog);
        applyFontToListRows(dialog);
    }

    private void showPickBottomBarActionDialog(String slotKey) {
        List<String> actions = TranslationBottomBarShortcuts.allActions();
        String current = TranslationBottomBarShortcuts.getAction(this, slotKey);
        int checked = 0;
        CharSequence[] labels = new CharSequence[actions.size()];
        for (int i = 0; i < actions.size(); i++) {
            String act = actions.get(i);
            labels[i] = bottomActionLabel(act);
            if (act.equals(current)) checked = i;
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(bottomSlotLabel(slotKey))
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    TranslationBottomBarShortcuts.setAction(this, slotKey, actions.get(which));
                    d.dismiss();
                    showBottomBarLongPressDialog();
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> showBottomBarLongPressDialog()));
        applyChrome(dialog);
        applyFontToListRows(dialog);
    }

    private void applyFontToListRows(AlertDialog dialog) {
        ListView list = dialog.getListView();
        if (list == null) return;
        list.post(() -> applyAppFontToTextViews(list));
    }

    private static void applyAppFontToTextViews(View view) {
        if (view instanceof TextView textView) {
            AppFont.applyTo(textView);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyAppFontToTextViews(group.getChildAt(i));
            }
        }
    }

    private boolean onMenuItem(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_save) {
            saveTranslations();
            return true;
        } else if (id == R.id.action_save_dictionary) {
            saveDictionary();
            return true;
        } else if (id == R.id.action_dictionary_manager) {
            showDictionaryManager(false);
            return true;
        } else if (id == R.id.action_filter) {
            showFilterDialog();
            return true;
        } else if (id == R.id.action_filter_non_translatable) {
            toggleNoiseFilter();
            return true;
        } else if (id == R.id.action_replace) {
            showReplaceDialog();
            return true;
        } else if (id == R.id.action_check) {
            showCheckDialog();
            return true;
        } else if (id == R.id.action_language) {
            showLanguageDialog();
            return true;
        } else if (id == R.id.action_bottom_bar_long_press) {
            showBottomBarLongPressDialog();
            return true;
        } else if (id == R.id.action_exit) {
            confirmExit();
            return true;
        }
        return false;
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull Menu menu) {
        getMenuInflater().inflate(R.menu.menu_translation_mode, menu);
        ThemeRegistry.tintMenuIcons(this, menu);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(@NonNull Menu menu) {
        MenuItem filterNoiseItem = menu.findItem(R.id.action_filter_non_translatable);
        if (filterNoiseItem != null) {
            filterNoiseItem.setChecked(filterNonTranslatable);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (onMenuItem(item)) return true;
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        retainTranslations();
        if (session != null) session.saveWorkspace(state);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (session != null) session.setFinishedCleanly(shouldDiscardStateOnDestroy());
        if (!isFinishing()) retainTranslations();
        autoTranslateCancelled = true;
        autoTranslateActive = false;
        dismissAutoTranslateDialog();
        super.onDestroy();
    }

    private void retainTranslations() {
        if (retainedView == null || adapter == null) return;
        retainedView.translations.clear();
        retainedView.translations.putAll(adapter.getModifiedStrings());
        retainedView.language = language;
        retainedView.filterSpec = copyFilterSpec(adapter.getCurrentSpec());
        retainedView.scrollPos = currentScrollPosition();
    }

    private int currentScrollPosition() {
        if (list != null && list.getLayoutManager() instanceof LinearLayoutManager lm) {
            return lm.findFirstVisibleItemPosition();
        }
        return -1;
    }

    private static StringAdapter.FilterSpec copyFilterSpec(StringAdapter.FilterSpec src) {
        if (src == null) return null;
        StringAdapter.FilterSpec copy = new StringAdapter.FilterSpec();
        copy.query = src.query;
        copy.status = src.status;
        copy.exclude = src.exclude;
        copy.matchCase = src.matchCase;
        copy.regex = src.regex;
        copy.exact = src.exact;
        copy.active = src.active;
        copy.whitelist = src.whitelist == null ? null : new java.util.LinkedHashSet<>(src.whitelist);
        return copy;
    }

    public static class TranslationViewState extends ViewModel {
        final Map<String, String> translations = new LinkedHashMap<>();
        String language;
        StringAdapter.FilterSpec filterSpec;
        int scrollPos = -1;
    }

    // ------------------------------------------------------------------
    // loading
    // ------------------------------------------------------------------

    private void loadStrings() {
        if (isArscMode()) {
            loadArscStrings();
            return;
        }
        if (isJsonMode()) {
            loadJsonStrings();
            return;
        }
        if (isApkXmlMode()) {
            loadApkXmlStrings();
            return;
        }
        if (dexPaths == null || dexPaths.isEmpty()) {
            showError(getString(R.string.file_no_longer_available));
            finish();
            return;
        }
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                boolean firstLoad = session.tree() == null;
                classTree = session.load();
                pm.control().checkpoint();
                pm.setProgress(55, 100);
                if (isDestroyed() || session.isClosed()) return;
                if (firstLoad) {
                    CompilationOptions opts = new CompilationOptions();
                    opts.removeAllDebug = true;
                    classTree.setCompilationOptions(opts);
                }
                List<String> strings = classTree.getAllStrings();
                pm.control().checkpoint();
                pm.setProgress(85, 100);
                Collections.sort(strings);
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (isDestroyed() || session.isClosed()) return;
                    applyLoadedStrings(strings, R.string.translation_no_strings);
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            showError(String.valueOf(e.getMessage())));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void loadJsonStrings() {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                String raw = readUtf8File(new File(jsonTempPath));
                pm.control().checkpoint();
                pm.setProgress(40, 100);
                boolean xmlMode = isXmlMode();
                TextTranslationDocument doc = xmlMode
                        ? ReGatewayHolder.gateway().parseXmlTranslation(raw)
                        : JsonTranslationEngine.parse(raw);
                pm.control().checkpoint();
                pm.setProgress(80, 100);
                List<String> strings = new ArrayList<>(doc.getUniqueStrings());
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (isDestroyed()) return;
                    jsonDocument = doc;
                    applyLoadedStrings(strings, xmlMode
                            ? R.string.xml_translation_no_strings
                            : R.string.json_translation_no_strings);
                });
            } catch (IllegalArgumentException e) {
                boolean xmlMode = isXmlMode();
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    showError(getString(xmlMode
                            ? R.string.xml_translation_invalid
                            : R.string.json_translation_invalid, String.valueOf(e.getMessage())));
                    finish();
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                        showError(String.valueOf(e.getMessage()));
                        finish();
                    });
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void loadApkXmlStrings() {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(20, 100);
                ApkXmlTranslationDoc doc =
                        ReGatewayHolder.gateway().scanApkXmlTranslation(new File(apkXmlFilePath), pm.control());
                pm.control().checkpoint();
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (isDestroyed()) return;
                    apkXmlDocument = doc;
                    adapter.setSectionHeaders(doc.getSectionByString());
                    applyLoadedStrings(new ArrayList<>(doc.getUniqueStrings()),
                            R.string.apk_xml_translation_no_strings);
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                        showError(String.valueOf(e.getMessage()));
                        finish();
                    });
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void loadArscStrings() {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        final ArscDataPort existingSession = ServiceLocator.get().arscDataLoader().sessionData(arscSessionId);
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                ArscDataPort targetData = existingSession;
                if (targetData == null) {
                    File apk = (zipFilePath == null || zipFilePath.isEmpty()) ? null : new File(zipFilePath);
                    standaloneArscData = ServiceLocator.get().arscDataLoader().load(new File(arscFilePath), apk, zipEntryPath);
                    targetData = standaloneArscData;
                }
                pm.control().checkpoint();
                pm.setProgress(50, 100);
                ArscTranslationEngine.ConfigStrings configStrings =
                        ArscTranslationEngine.loadStringsForConfig(
                                targetData.table(), arscPackage, arscQualifiers);
                pm.control().checkpoint();
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (isDestroyed()) return;
                    adapter.setCountEmptyAsTranslated(false);
                    adapter.setBaselineTranslations(configStrings.existingTranslations);
                    applyLoadedStrings(configStrings.sources, R.string.arsc_translation_no_strings);
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                        showError(String.valueOf(e.getMessage()));
                        finish();
                    });
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private TranslationNoiseFilter.Mode currentNoiseMode() {
        if (isArscMode() || isXmlMode()) return TranslationNoiseFilter.Mode.ARSC;
        if (isJsonMode()) return TranslationNoiseFilter.Mode.JSON;
        return TranslationNoiseFilter.Mode.DEX;
    }

    private void rebuildFilteredOriginals() {
        originals.clear();
        if (filterNonTranslatable) {
            originals.addAll(TranslationNoiseFilter.filter(
                    allLoadedOriginals, currentNoiseMode(), adapter::hasTranslation));
            if (originals.isEmpty() && !allLoadedOriginals.isEmpty()) {
                originals.addAll(allLoadedOriginals);
            }
        } else {
            originals.addAll(allLoadedOriginals);
        }
        adapter.refresh();
        if (getSupportActionBar() != null && !adapter.isSelectionMode()) {
            getSupportActionBar().setSubtitle(adapter.getTranslatedCount() + "/" + originals.size());
        }
    }

    private void toggleNoiseFilter() {
        filterNonTranslatable = !filterNonTranslatable;
        getSharedPreferences("translation_prefs", 0).edit()
                .putBoolean(PREF_FILTER_NON_TRANSLATABLE, filterNonTranslatable)
                .apply();
        rebuildFilteredOriginals();
        invalidateOptionsMenu();
        if (filterNonTranslatable) {
            int hidden = Math.max(0, allLoadedOriginals.size() - originals.size());
            toast(getString(R.string.translation_noise_filter_on, hidden));
        } else {
            toast(getString(R.string.translation_noise_filter_off, originals.size()));
        }
    }

    private void applyLoadedStrings(List<String> strings, int emptyErrorRes) {
        allLoadedOriginals.clear();
        allLoadedOriginals.addAll(strings);
        if (retainedView != null) {
            if (retainedView.language != null && !retainedView.language.isEmpty()) {
                language = retainedView.language;
            }
            if (!retainedView.translations.isEmpty()) {
                adapter.applyTranslations(retainedView.translations);
            }
            dirty = !retainedView.translations.isEmpty();
        } else {
            dirty = false;
        }
        rebuildFilteredOriginals();
        loaded = !allLoadedOriginals.isEmpty();
        if (retainedView != null && retainedView.filterSpec != null && retainedView.filterSpec.active) {
            adapter.applyFilter(copyFilterSpec(retainedView.filterSpec));
        }
        if (retainedView != null && retainedView.scrollPos >= 0
                && retainedView.scrollPos < adapter.getItemCount()) {
            list.scrollToPosition(retainedView.scrollPos);
        }
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(
                    adapter.getTranslatedCount() + "/" + originals.size());
        }
        if (allLoadedOriginals.isEmpty()) {
            showError(getString(emptyErrorRes));
        } else {
            EditorLongPressHints.showIfNeeded(this, "translation_mode", R.string.translation_mode,
                    EditorLongPressHints.minimizeHint(),
                    EditorLongPressHints.hint(R.string.lp_target_translation_row, R.string.lp_action_translation_multi_select));
        }
    }

    private static String readUtf8File(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream((int) Math.max(256, file.length()))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void onStringTapped(String original) {
        lastTapped = original;
        if (adapter.isSelectionMode()) {
            adapter.toggleSelected(original);
        } else {
            showEditDialog(indexOf(original));
        }
    }

    private boolean onStringLongTapped(String original) {
        lastTapped = original;
        if (!adapter.isSelectionMode()) {
            adapter.enterSelectionMode(original);
        } else {
            adapter.toggleSelected(original);
        }
        return true;
    }

    private int indexOf(String original) {
        return originals.indexOf(original);
    }

    // ------------------------------------------------------------------
    // edit
    // ------------------------------------------------------------------

    /** MT-style: original read-only on top, editable translation below, and a
     *  Translate button that fills the field via the configured API service. */
    private void showEditDialog(int index) {
        if (index < 0 || index >= originals.size()) return;
        final String original = originals.get(index);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        final TextView originalView = new TextView(dialogContext);
        originalView.setText(original);
        originalView.setTextIsSelectable(true);
        originalView.setTextColor(onSurfaceColor());
        AppFont.applyTo(originalView);

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        container.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);
        container.addView(originalView);

        TextInputLayout translationBox = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_hint), null, true);
        final EditText translationInput = translationBox.getEditText();
        translationInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        translationInput.setHorizontallyScrolling(false);
        translationInput.setMinLines(3);
        translationInput.setMaxLines(6);
        translationInput.setVerticalScrollBarEnabled(true);
        translationInput.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        AppFont.applyTo(translationInput);
        translationInput.setOnTouchListener((v, event) -> {
            if (v.getParent() != null) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                } else if (v.canScrollVertically(-1) || v.canScrollVertically(1)) {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            return false;
        });
        translationInput.setText(adapter.getPendingValue(original));
        translationInput.setSelection(translationInput.getText().length());
        LinearLayout.LayoutParams translationParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        translationParams.topMargin = Extensions.dp2px(dialogContext, 8);
        container.addView(translationBox, translationParams);

        LinearLayout translationActions = new LinearLayout(dialogContext);
        translationActions.setOrientation(LinearLayout.HORIZONTAL);
        int actionGap = Extensions.dp2px(dialogContext, 8);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actionParams.setMarginEnd(actionGap);
        MaterialButton apiTranslateButton = UiButtons.create(dialogContext, "API",
                R.drawable.ic_translate_mt, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(apiTranslateButton);
        translationActions.addView(apiTranslateButton, actionParams);

        MaterialButton appTranslateButton = UiButtons.create(dialogContext, R.string.app,
                R.drawable.ic_translate_mt, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(appTranslateButton);
        LinearLayout.LayoutParams appActionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        translationActions.addView(appTranslateButton, appActionParams);
        container.addView(translationActions);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(container, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        final AlertDialog dialog = builder
                .setTitle(getString(R.string.translation_string_n, index + 1))
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            adapter.setTranslation(original, translationInput.getText().toString());
            dirty = true;
            dialog.dismiss();
        });
        apiTranslateButton.setOnClickListener(v ->
                translateSingle(original, translationInput, apiTranslateButton));
        appTranslateButton.setOnClickListener(v -> launchTranslationApp(original));
        showKeyboard(translationInput);
    }

    /** Opens the Android text-processing chooser so an installed translation app can handle this string. */
    private void launchTranslationApp(String text) {
        Intent intent = new Intent(Intent.ACTION_PROCESS_TEXT)
                .addCategory(Intent.CATEGORY_DEFAULT)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
        if (getPackageManager().queryIntentActivities(intent, 0).isEmpty()) {
            toast(R.string.translation_no_services);
            return;
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.translation_choose_app)));
        } catch (ActivityNotFoundException e) {
            toast(R.string.translation_no_services);
        }
    }

    /** API- or dictionary-translates one string and fills the edit field when done. */
    private void translateSingle(String text, EditText target, Button button) {
        if (!ensureServiceConfigured()) return;
        final CharSequence origLabel = button.getText();
        button.setEnabled(false);
        button.setText(R.string.translating);
        AppExecutors.io().execute(() -> {
            try {
                SharedPreferences prefs =
                        getSharedPreferences("translation_prefs", 0);
                int provider = prefs.getInt(PREF_AT_PROVIDER,
                        AutoTranslateClient.DEFAULT_PROVIDER);
                if (provider == AutoTranslateClient.PROVIDER_DICTIONARY) {
                    String dictChoice = prefs.getString(
                            PREF_AT_DICTIONARY, SavedDictionaryHelper.ALL_DICTIONARIES);
                    Map<String, String> dict = SavedDictionaryHelper.loadDictionaries(
                            dictionaryDir(), dictChoice, language);
                    String match = dict.get(text);
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                        button.setEnabled(true);
                        button.setText(origLabel);
                        if (dict.isEmpty()) {
                            toast(R.string.translation_no_dictionaries_saved);
                        } else if (match != null && !match.isEmpty()) {
                            target.setText(match);
                            target.setSelection(target.getText().length());
                        } else {
                            toast(R.string.translation_dict_not_found);
                        }
                    });
                    return;
                }
                List<String> out = AutoTranslateClient.translate(
                        provider,
                        endpointFor(provider),
                        prefs.getString(PREF_AT_KEY, ""),
                        prefs.getString(PREF_AT_MODEL, ""),
                        language,
                        Collections.singletonList(text));
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    button.setEnabled(true);
                    button.setText(origLabel);
                    if (!out.isEmpty()) {
                        target.setText(out.get(0));
                        target.setSelection(target.getText().length());
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    button.setEnabled(true);
                    button.setText(origLabel);
                    showError(String.valueOf(e.getMessage()));
                });
            }
        });
    }

    private TextInputLayout wrap(EditText editText, String hint) {
        return UiFields.wrap(this, editText, hint, 0);
    }

    private void showKeyboard(EditText editText) {
        editText.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT);
    }

    // ------------------------------------------------------------------
    // auto translation (bottom bar): API-based, all strings or the
    // multi-select selection; service options with API key and warnings
    // ------------------------------------------------------------------

    private boolean ensureServiceConfigured() {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        if (prefs.contains(PREF_AT_PROVIDER)) return true;
        showServiceOptionsDialog(null);
        return false;
    }

    private String[] providerDisplayNames() {
        String[] names = new String[AutoTranslateClient.PROVIDER_COUNT];
        for (int i = 0; i < AutoTranslateClient.PROVIDER_NAMES.length; i++) {
            names[i] = i == AutoTranslateClient.PROVIDER_DICTIONARY
                    ? getString(R.string.translation_provider_dictionary)
                    : AutoTranslateClient.PROVIDER_NAMES[i];
        }
        return names;
    }

    private static int resolveProviderIndex(String[] displayNames, String value) {
        int idx = indexIn(displayNames, value);
        return idx >= 0 ? idx : indexIn(AutoTranslateClient.PROVIDER_NAMES, value);
    }

    /** Service options: provider, endpoint, API key, model, saved dictionary, target info,
     *  and privacy warning. Passing a runnable runs it after the config is saved. */
    private void showServiceOptionsDialog(Runnable onConfigured) {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        String[] displayNames = providerDisplayNames();
        int provider = prefs.getInt(PREF_AT_PROVIDER, AutoTranslateClient.DEFAULT_PROVIDER);
        if (provider < 0 || provider >= displayNames.length) {
            provider = AutoTranslateClient.DEFAULT_PROVIDER;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout providerLayout = MpFields.exposedSelect(dialogContext,
                getString(R.string.translation_provider), displayNames, provider, null);
        final EditText providerEdit = providerLayout.getEditText();
        LinearLayout.LayoutParams providerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        providerParams.topMargin = Extensions.dp2px(dialogContext, 0);
        root.addView(providerLayout, providerParams);

        List<File> allDicts = SavedDictionaryHelper.listAllDictionaries(dictionaryDir());
        List<String> dictLabels = new ArrayList<>(allDicts.size() + 1);
        List<String> dictValues = new ArrayList<>(allDicts.size() + 1);
        dictLabels.add(getString(R.string.translation_dict_all));
        dictValues.add(SavedDictionaryHelper.ALL_DICTIONARIES);
        for (File f : allDicts) {
            dictLabels.add(f.getName());
            dictValues.add(f.getName());
        }
        String savedDict = prefs.getString(PREF_AT_DICTIONARY, SavedDictionaryHelper.ALL_DICTIONARIES);
        int dictSel = dictValues.indexOf(savedDict);
        if (dictSel < 0) dictSel = 0;

        TextInputLayout dictionaryLayout = MpFields.exposedSelect(dialogContext,
                getString(R.string.translation_dictionary_source),
                dictLabels.toArray(new String[0]), dictSel, null);
        final EditText dictionaryView = dictionaryLayout.getEditText();
        LinearLayout.LayoutParams dictionaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dictionaryParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(dictionaryLayout, dictionaryParams);

        TextInputLayout endpointLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_endpoint), null, false);
        final EditText endpointInput = endpointLayout.getEditText();
        endpointInput.setText(prefs.getString(PREF_AT_ENDPOINT,
                AutoTranslateClient.defaultEndpoint(provider)));
        endpointInput.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams endpointParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        endpointParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(endpointLayout, endpointParams);

        TextInputLayout keyLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_api_key), null, false);
        final EditText keyInput = keyLayout.getEditText();
        keyInput.setText(prefs.getString(PREF_AT_KEY, ""));
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AppFont.applyTo(keyInput);
        LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(keyLayout, keyParams);

        TextInputLayout modelLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_model), null, false);
        final EditText modelInput = modelLayout.getEditText();
        modelInput.setText(prefs.getString(PREF_AT_MODEL, "gpt-4o-mini"));
        modelInput.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams modelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modelParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(modelLayout, modelParams);

        TextView warning = smallLabel(dialogContext);
        warning.setText(R.string.translation_warning);
        warning.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorError, 0xFFB3261E));
        warning.setPadding(0, Extensions.dp2px(dialogContext, 8), 0, 0);
        root.addView(warning);

        TextView targetInfo = smallLabel(dialogContext);
        targetInfo.setText(getString(R.string.translation_target_info, language));
        targetInfo.setPadding(0, Extensions.dp2px(dialogContext, 4), 0, 0);
        root.addView(targetInfo);

        Runnable syncProviderUi = () -> {
            int p = resolveProviderIndex(displayNames, providerEdit.getText().toString());
            if (p < 0) return;
            boolean isDict = p == AutoTranslateClient.PROVIDER_DICTIONARY;
            dictionaryLayout.setVisibility(isDict ? View.VISIBLE : View.GONE);
            endpointLayout.setVisibility(isDict ? View.GONE : View.VISIBLE);
            boolean needsKey = !isDict && p != AutoTranslateClient.PROVIDER_GOOGLE_WEB;
            keyLayout.setVisibility(needsKey ? View.VISIBLE : View.GONE);
            warning.setVisibility(isDict ? View.GONE : View.VISIBLE);
            targetInfo.setVisibility(isDict ? View.GONE : View.VISIBLE);
            boolean showModel = !isDict && (p == AutoTranslateClient.PROVIDER_OPENAI
                    || p == AutoTranslateClient.PROVIDER_YANDEX
                    || p == AutoTranslateClient.PROVIDER_BAIDU
                    || p == AutoTranslateClient.PROVIDER_PLUGIN);
            modelLayout.setVisibility(showModel ? View.VISIBLE : View.GONE);
            if (!isDict && endpointLayout.getEditText() != null
                    && endpointLayout.getEditText().getText().length() == 0) {
                endpointLayout.getEditText().setText(AutoTranslateClient.defaultEndpoint(p));
            }
        };
        providerEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                syncProviderUi.run();
            }
        });
        syncProviderUi.run();

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        final AlertDialog dialog = builder
                .setTitle(R.string.translation_service_options)
                .setView(scroll)
                .setPositiveButton(R.string.save, (d, w) -> {
                    int p = resolveProviderIndex(displayNames, providerEdit.getText().toString());
                    if (p < 0) p = AutoTranslateClient.DEFAULT_PROVIDER;
                    int chosenDictIdx = dictLabels.indexOf(dictionaryView.getText().toString());
                    String chosenDict = chosenDictIdx >= 0
                            ? dictValues.get(chosenDictIdx)
                            : SavedDictionaryHelper.ALL_DICTIONARIES;
                    prefs.edit()
                            .putInt(PREF_AT_PROVIDER, p)
                            .putString(PREF_AT_ENDPOINT, String.valueOf(endpointInput.getText()).trim())
                            .putString(PREF_AT_KEY, String.valueOf(keyInput.getText()).trim())
                            .putString(PREF_AT_MODEL, String.valueOf(modelInput.getText()).trim())
                            .putString(PREF_AT_DICTIONARY, chosenDict)
                            .apply();
                    MpFeedback.show(this, getString(R.string.translation_service_saved), null);
                    if (onConfigured != null) onConfigured.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
    }

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    private static int indexIn(String[] array, String value) {
        for (int i = 0; i < array.length; i++) {
            if (array[i].equalsIgnoreCase(value)) return i;
        }
        return -1;
    }

    private String endpointFor(int provider) {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        String saved = prefs.getString(PREF_AT_ENDPOINT, "");
        return saved.isEmpty() ? AutoTranslateClient.defaultEndpoint(provider) : saved;
    }

    private void showAutoTranslateDialog() {
        if (!loaded) {
            toast(R.string.translation_not_loaded);
            return;
        }
        if (autoTranslateActive) {
            toast(R.string.translation_auto_running);
            return;
        }
        if (!ensureServiceConfigured()) return;

        // Scope: the multi-select selection when active, else untranslated strings (all if none left).
        final List<String> targets = new ArrayList<>();
        if (adapter.isSelectionMode() && !adapter.getSelected().isEmpty()) {
            for (String original : originals) {
                if (adapter.getSelected().contains(original)) targets.add(original);
            }
        } else {
            for (String original : originals) {
                if (!adapter.hasTranslation(original)) targets.add(original);
            }
            if (targets.isEmpty()) targets.addAll(originals);
        }
        String scope = adapter.isSelectionMode() && !adapter.getSelected().isEmpty()
                ? getString(R.string.translation_scope_selection)
                : getString(R.string.translation_scope_all);
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        int provider = prefs.getInt(PREF_AT_PROVIDER, AutoTranslateClient.DEFAULT_PROVIDER);
        String confirmMsg;
        if (provider == AutoTranslateClient.PROVIDER_DICTIONARY) {
            String dictChoice = prefs.getString(
                    PREF_AT_DICTIONARY, SavedDictionaryHelper.ALL_DICTIONARIES);
            String dictLabel = SavedDictionaryHelper.ALL_DICTIONARIES.equals(dictChoice)
                    ? getString(R.string.translation_dict_all)
                    : dictChoice;
            confirmMsg = getString(R.string.translation_auto_confirm_dictionary,
                    targets.size(), scope, dictLabel);
        } else {
            confirmMsg = getString(R.string.translation_auto_confirm,
                    targets.size(), scope, language);
        }
        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.translation_auto_confirm_title)
                .setMessage(confirmMsg)
                .setPositiveButton(R.string.translation_start, (d, w) -> startAutoTranslate(targets))
                .setNeutralButton(R.string.translation_service_options, (d, w) ->
                        showServiceOptionsDialog(() -> startAutoTranslate(targets)))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(confirm);
    }

    private void startAutoTranslate(List<String> targets) {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        final int provider = prefs.getInt(PREF_AT_PROVIDER,
                AutoTranslateClient.DEFAULT_PROVIDER);
        final String endpoint = endpointFor(provider);
        final String apiKey = prefs.getString(PREF_AT_KEY, "");
        final String model = prefs.getString(PREF_AT_MODEL, "");
        final String dictChoice = prefs.getString(
                PREF_AT_DICTIONARY, SavedDictionaryHelper.ALL_DICTIONARIES);

        autoTranslateCancelled = false;
        autoTranslateActive = true;
        autoTranslateDone = 0;
        autoTranslateTotal = targets.size();

        dismissAutoTranslateDialog();
        final ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.translation_auto_running_title)
                .setText(getString(R.string.translation_auto_progress, 0, targets.size()))
                .setProgress(0, Math.max(1, targets.size()))
                .setCancellable(true)
                .setHideable(false);
        pm.onCancel(() -> autoTranslateCancelled = true);
        autoTranslatePm = pm;
        pm.show();

        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                if (provider == AutoTranslateClient.PROVIDER_DICTIONARY) {
                    runDictionaryAutoTranslate(targets, dictChoice, pm);
                    return;
                }
                int chunkSize = AutoTranslateClient.batchSize(provider);
                for (int start = 0; start < targets.size(); start += chunkSize) {
                    if (autoTranslateCancelled || pm.control().isCancelled()) break;
                    int end = Math.min(start + chunkSize, targets.size());
                    List<String> chunk = targets.subList(start, end);
                    final List<String> out = AutoTranslateClient.translate(provider, endpoint,
                            apiKey, model, language, new ArrayList<>(chunk), pm.control());
                    if (autoTranslateCancelled || pm.control().isCancelled()) break;
                    Map<String, String> updates = new LinkedHashMap<>();
                    for (int i = 0; i < chunk.size() && i < out.size(); i++) {
                        updates.put(chunk.get(i), out.get(i));
                    }
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                        if (!autoTranslateCancelled && !pm.control().isCancelled()) {
                            adapter.applyTranslations(updates);
                            dirty = true;
                        }
                    });
                    autoTranslateDone = end;
                    pm.setProgress(end, targets.size());
                    pm.setText(getString(R.string.translation_auto_progress, end, autoTranslateTotal));
                }
                final int done = autoTranslateDone;
                final boolean cancelled = autoTranslateCancelled || pm.control().isCancelled();
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    dismissAutoTranslateDialog();
                    autoTranslateActive = false;
                    if (!cancelled) {
                        toast(getString(R.string.translation_auto_finished, done));
                        maybePromptFormatCheckAfterAutoTranslate();
                    } else {
                        toast(R.string.cancelled);
                    }
                });
            } catch (Exception e) {
                final boolean cancelled = autoTranslateCancelled || pm.control().isCancelled()
                        || io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    dismissAutoTranslateDialog();
                    autoTranslateActive = false;
                    if (cancelled) {
                        toast(R.string.cancelled);
                    } else {
                        showError(String.valueOf(e.getMessage()));
                    }
                });
            }
        });
        pm.bindFuture(future);
    }

    private void dismissAutoTranslateDialog() {
        ProgressManager pm = autoTranslatePm;
        autoTranslatePm = null;
        if (pm != null) {
            pm.onFinished();
            pm.dismiss();
        }
    }

    private void runDictionaryAutoTranslate(List<String> targets, String dictChoice, ProgressManager pm) {
        Map<String, String> dict = SavedDictionaryHelper.loadDictionaries(
                dictionaryDir(), dictChoice, language);
        if (dict.isEmpty()) {
            AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                dismissAutoTranslateDialog();
                autoTranslateActive = false;
                toast(R.string.translation_no_dictionaries_saved);
            });
            return;
        }
        int chunkSize = AutoTranslateClient.batchSize(AutoTranslateClient.PROVIDER_DICTIONARY);
        int matchedTotal = 0;
        for (int start = 0; start < targets.size(); start += chunkSize) {
            if (autoTranslateCancelled || pm.control().isCancelled()) break;
            int end = Math.min(start + chunkSize, targets.size());
            Map<String, String> matchedChunk = SavedDictionaryHelper.matchTargets(
                    dict, targets.subList(start, end));
            if (autoTranslateCancelled || pm.control().isCancelled()) break;
            matchedTotal += matchedChunk.size();
            if (!matchedChunk.isEmpty()) {
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (!autoTranslateCancelled && !pm.control().isCancelled()) {
                        adapter.applyTranslations(matchedChunk);
                        dirty = true;
                    }
                });
            }
            autoTranslateDone = end;
            pm.setProgress(end, targets.size());
            pm.setText(getString(R.string.translation_auto_progress, end, autoTranslateTotal));
        }
        final int finalMatched = matchedTotal;
        final int totalCount = targets.size();
        final boolean cancelled = autoTranslateCancelled || pm.control().isCancelled();
        AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
            dismissAutoTranslateDialog();
            autoTranslateActive = false;
            if (cancelled) {
                toast(R.string.cancelled);
            } else {
                toast(getString(R.string.translation_dict_auto_finished, finalMatched, totalCount));
                maybePromptFormatCheckAfterAutoTranslate();
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // Kept for the old PROCESS_TEXT flow compatibility; API translation no
        // longer needs activity results.
        if (requestCode == REQUEST_AUTO_TRANSLATE) {
            autoTranslateActive = false;
        }
    }

    // ------------------------------------------------------------------
    // save
    // ------------------------------------------------------------------

    private void saveTranslations() {
        saveTranslations(false);
    }

    private void saveTranslations(boolean exitIfEmpty) {
        boolean keepIdentical = isArscMode()
                && !ArscTranslationEngine.normalizeRawQualifiers(arscQualifiers).isEmpty();
        Map<String, String> changes = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : adapter.getModifiedStrings().entrySet()) {
            if (keepIdentical || !entry.getValue().equals(entry.getKey())) {
                changes.put(entry.getKey(), entry.getValue());
            }
        }
        if (changes.isEmpty()) {
            if (exitIfEmpty) {
                dirty = false;
                finish();
            } else {
                toast(R.string.translation_nothing_to_save);
            }
            return;
        }
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        if (!prefs.getBoolean(PREF_SKIP_FORMAT_CHECK_PROMPT, false)) {
            TranslationPlaceholderChecker.CheckReport report =
                    TranslationPlaceholderChecker.checkAll(changes.keySet(), changes);
            if (!report.isEmpty()) {
                AlertDialog warning = DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.translation_check)
                        .setMessage(getString(R.string.translation_check_save_warning, report.issues.size()))
                        .setPositiveButton(R.string.translation_check, (d, w) -> showCheckDialog())
                        .setNeutralButton(R.string.translation_never_show, (d, w) -> {
                            prefs.edit().putBoolean(PREF_SKIP_FORMAT_CHECK_PROMPT, true).apply();
                            performSaveTranslations(changes);
                        })
                        .setNegativeButton(R.string.translation_save_anyway,
                                (d, w) -> performSaveTranslations(changes)));
                applyChrome(warning);
                return;
            }
        }
        performSaveTranslations(changes);
    }

    private void performSaveTranslations(Map<String, String> changes) {
        if (isArscMode()) {
            saveArscTranslations(changes);
            return;
        }
        if (isJsonMode()) {
            saveJsonTranslations(changes);
            return;
        }
        if (isApkXmlMode()) {
            saveApkXmlTranslations(changes);
            return;
        }
        if (classTree == null) {
            showError(getString(R.string.translation_not_loaded));
            return;
        }
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                int dexVersion = classTree.getOpenedDexVersion();
                List<ClassDef> classes;
                synchronized (classTree.getClassMap()) {
                    classes = new ArrayList<>(classTree.getClassMap().values());
                }
                int total = classes.size();
                int done = 0;
                final int[] changed = {0};
                final List<String> failedClasses = new ArrayList<>();
                for (ClassDef classDef : classes) {
                    pm.control().checkpoint();
                    String fullType = classDef.getType();
                    String className = fullType.substring(1, fullType.length() - 1);
                    try {
                        String smali = classTree.getSmaliByType(classDef);
                        SmaliSearchText.ReplaceResult res = SmaliSearchText.replaceLiterals(smali, decoded -> {
                            String replacement = changes.get(decoded);
                            return replacement == null ? null : new SmaliSearchText.LiteralReplacement(replacement, 1);
                        });
                        if (res.count() > 0) {
                            String modified = res.text();
                            try {
                                ClassDef newDef =
                                        Smali.assemble(
                                                modified, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                                classTree.saveClassDefIfChanged(newDef, modified);
                                changed[0]++;
                            } catch (Exception e) {
                                failedClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                            }
                        }
                    } catch (Exception e) {
                        failedClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                    }
                    done++;
                    pm.setProgress(done, total);
                    pm.setItems(done, total);
                }
                pm.control().checkpoint();
                if (changed[0] > 0) {
                    classTree.saveAllDexFiles(new DexSaveProgress() {
                        @Override
                        public void onProgress(int progress, int total1) {
                            pm.setProgress(progress, total1);
                        }

                        @Override
                        public void onTitle(String title) {
                        }

                        @Override
                        public void onMessage(String message) {
                            pm.setText(message);
                        }
                    });
                }
                dirty = false;
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    toast(getString(R.string.translation_saved, changed[0]));
                    if (!failedClasses.isEmpty()) {
                        StringBuilder errSb = new StringBuilder();
                        int limit = Math.min(failedClasses.size(), 20);
                        for (int i = 0; i < limit; i++) {
                            if (i > 0) errSb.append("\n");
                            errSb.append(failedClasses.get(i));
                        }
                        if (failedClasses.size() > 20) {
                            errSb.append("\n... and ").append(failedClasses.size() - 20).append(" more.");
                        }
                        AlertDialog errorDialog = DialogUtil.showHorizontal(
                                BaseDialog.builder(TranslationModeActivity.this)
                                        .setTitle(R.string.replacement_errors)
                                        .setMessage(errSb.toString())
                                        .setCancelable(false)
                                        .setPositiveButton(android.R.string.ok,
                                                (d, w) -> returnResultAndFinish()));
                        applyChrome(errorDialog);
                    } else {
                        returnResultAndFinish();
                    }
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                        toast(R.string.cancelled));
            } catch (Throwable e) {
                if (pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            toast(R.string.cancelled));
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            showError(String.valueOf(e.getMessage())));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void saveApkXmlTranslations(Map<String, String> changes) {
        if (apkXmlDocument == null) {
            showError(getString(R.string.translation_not_loaded));
            return;
        }
        File src = new File(apkXmlFilePath);
        String name = src.getName();
        int dot = name.lastIndexOf('.');
        String outName = dot > 0
                ? name.substring(0, dot) + "_xml_translated" + name.substring(dot)
                : name + "_xml_translated.apk";
        File outFile = new File(src.getParentFile(), outName);

        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.xml_translation_mode)
                .setMessage(getString(R.string.apk_xml_translation_save_prompt, outName))
                .setPositiveButton(R.string.apk_xml_translation_save_and_sign,
                        (d, w) -> ReGatewayHolder.gateway().requireSigningAuth(
                                this, session -> runApkXmlSave(changes, outFile, session)))
                .setNeutralButton(R.string.apk_xml_translation_save_unsigned,
                        (d, w) -> runApkXmlSave(changes, outFile, null))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void runApkXmlSave(Map<String, String> changes, File outFile,
                               ReGateway.SigningSession signer) {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File stageUnsigned = null;
            File stageFinal = null;
            boolean ok = false;
            try {
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new java.io.IOException("Cannot create directory: " + parent);
                }
                stageUnsigned = File.createTempFile("." + outFile.getName() + ".u.", ".tmp", parent);
                ApkXmlTranslationDoc.SaveResult res = apkXmlDocument.applyToApk(
                        stageUnsigned, changes, pm.control(), (done, total, entryName) -> {
                            int pct = total > 0 ? (int) ((done * (signer != null ? 60L : 95L)) / total) : 0;
                            pm.setProgress(pct, 100);
                        });
                if (res.modifiedEntries == 0) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            toast(getString(R.string.apk_xml_translation_no_strings)));
                    return;
                }
                File ready;
                if (signer != null) {
                    stageFinal = File.createTempFile("." + outFile.getName() + ".s.", ".apk", parent);
                    signer.signApk(stageUnsigned, stageFinal, pm, 65, 98);
                    ready = stageFinal;
                } else {
                    ready = stageUnsigned;
                }
                pm.control().checkpoint();
                if (!ready.renameTo(outFile)) {
                    throw new java.io.IOException("Cannot move output APK to: " + outFile);
                }
                pm.setProgress(100, 100);
                dirty = false;
                ok = true;
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    toast(getString(R.string.apk_xml_translation_saved,
                            res.modifiedEntries, res.replacedOccurrences, outFile.getName()));
                    finish();
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            toast(getString(R.string.cancelled)));
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            showError(String.valueOf(e.getMessage())));
                }
            } finally {
                if (stageUnsigned != null && stageUnsigned.exists()) //noinspection ResultOfMethodCallIgnored
                    stageUnsigned.delete();
                if (stageFinal != null) {
                    if (stageFinal.exists()) //noinspection ResultOfMethodCallIgnored
                        stageFinal.delete();
                    String sn = stageFinal.getName();
                    if (sn.endsWith(".apk")) {
                        File sidecar = new File(stageFinal.getParentFile(),
                                sn.substring(0, sn.length() - 4) + ".idsig");
                        if (sidecar.exists()) //noinspection ResultOfMethodCallIgnored
                            sidecar.delete();
                    }
                }
                if (!ok) {
                    // Leave any pre-existing outFile untouched when staging fails.
                }
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void saveJsonTranslations(Map<String, String> changes) {
        if (jsonDocument == null) {
            showError(getString(R.string.translation_not_loaded));
            return;
        }
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File tmp = null;
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                TextTranslationDocument.ApplyTextResult applied = jsonDocument.applyTextTranslations(changes);
                pm.control().checkpoint();
                pm.setProgress(45, 100);
                File target = new File(jsonTempPath);
                File parent = target.getParentFile();
                if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                    tmp = File.createTempFile("." + target.getName() + ".", ".mp.tmp", parent);
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        fos.write(applied.text.getBytes(StandardCharsets.UTF_8));
                    }
                    pm.control().checkpoint();
                    pm.setProgress(85, 100);
                    if (!tmp.renameTo(target)) {
                        try (FileOutputStream fos = new FileOutputStream(target)) {
                            fos.write(applied.text.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                } else {
                    try (FileOutputStream fos = new FileOutputStream(target)) {
                        fos.write(applied.text.getBytes(StandardCharsets.UTF_8));
                    }
                }
                pm.control().checkpoint();
                pm.setProgress(100, 100);
                dirty = false;
                io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment
                        .deliverCompletedJsonTranslation(jsonTempPath, applied.text);
                boolean xmlMode = isXmlMode();
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    toast(getString(xmlMode
                            ? R.string.xml_translation_applied
                            : R.string.json_translation_applied, applied.replacedOccurrences));
                    Intent result = new Intent().putExtra(EXTRA_JSON_FILE, jsonTempPath);
                    setEditorResult(RESULT_OK, result);
                    finish();
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            toast(getString(R.string.cancelled)));
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            showError(String.valueOf(e.getMessage())));
                }
            } finally {
                if (tmp != null && tmp.exists()) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void saveArscTranslations(Map<String, String> changes) {
        final ArscDataPort sessionData = ServiceLocator.get().arscDataLoader().sessionData(arscSessionId);
        final ArscDataPort cachedTarget = sessionData != null ? sessionData : standaloneArscData;
        if (cachedTarget == null && (arscFilePath == null || arscFilePath.isEmpty())) {
            showError(getString(R.string.translation_not_loaded));
            return;
        }
        final boolean backedByActivity = sessionData != null;
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                ArscDataPort targetData = cachedTarget;
                if (targetData == null) {
                    File apk = (zipFilePath == null || zipFilePath.isEmpty()) ? null : new File(zipFilePath);
                    standaloneArscData = ServiceLocator.get().arscDataLoader().load(new File(arscFilePath), apk, zipEntryPath);
                    targetData = standaloneArscData;
                }
                pm.control().checkpoint();
                pm.setProgress(35, 100);
                int applied = ArscTranslationEngine.applyTranslations(
                        targetData.table(), arscPackage, arscQualifiers, changes);
                pm.control().checkpoint();
                pm.setProgress(75, 100);
                if (!backedByActivity) {
                    targetData.save();
                } else if (applied > 0) {
                    ServiceLocator.get().arscDataLoader().markSessionDirty(arscSessionId);
                }
                pm.setProgress(100, 100);
                dirty = false;
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    toast(getString(R.string.arsc_translation_applied, applied));
                    if (!backedByActivity && zipFilePath != null && !zipFilePath.isEmpty()
                            && getCallingActivity() == null) {
                        Intent apkResult = new Intent();
                        apkResult.setData(Uri.fromFile(new File(arscFilePath)));
                        apkResult.putExtra("zipFilePath", zipFilePath);
                        if (zipEntryPath != null) apkResult.putExtra("zipEntryPath", zipEntryPath);
                        setEditorResult(757, apkResult);
                    } else {
                        Intent result = new Intent()
                                .putExtra(EXTRA_ARSC_APPLIED_COUNT, applied)
                                .putExtra(EXTRA_ARSC_SAVED_TO_DISK, !backedByActivity);
                        setEditorResult(RESULT_OK, result);
                    }
                    finish();
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            toast(getString(R.string.cancelled)));
                } else {
                    AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                            showError(String.valueOf(e.getMessage())));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /** Same result contract as Dex Editor Plus: MainActivity offers the
     *  "update the APK?" prompt (with auto-sign) for archive-backed dexes. */
    private void returnResultAndFinish() {
        Intent result = new Intent();
        if (dexPaths != null && !dexPaths.isEmpty()) {
            result.setData(Uri.fromFile(new File(dexPaths.get(0))));
            result.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        if (zipFilePath != null) result.putExtra("zipFilePath", zipFilePath);
        if (zipEntryPath != null) result.putExtra("zipEntryPath", zipEntryPath);
        session.keepResult();
        setEditorResult(757, result);
        finish();
    }

    // ------------------------------------------------------------------
    // dictionaries
    // ------------------------------------------------------------------

    private File dictionaryDir() {
        return DictionaryUiHelper.dictionaryDir(this);
    }

    private String dictionaryBase() {
        if (isJsonMode() && jsonTitle != null && !jsonTitle.isEmpty()) {
            String name = new File(jsonTitle).getName();
            int dot = name.lastIndexOf('.');
            return dot > 0 ? name.substring(0, dot) : name;
        }
        String source = zipFilePath != null ? zipFilePath
                : (isApkXmlMode() ? apkXmlFilePath
                : (isArscMode() ? arscFilePath
                : (dexPaths != null && !dexPaths.isEmpty() ? dexPaths.get(0) : "dex")));
        String name = new File(source).getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void saveDictionary() {
        Map<String, String> nonEmpty = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : adapter.getBaselineTranslations().entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                nonEmpty.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<String, String> entry : adapter.getModifiedStrings().entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                if (entry.getValue().isEmpty()) {
                    nonEmpty.remove(entry.getKey());
                } else {
                    nonEmpty.put(entry.getKey(), entry.getValue());
                }
            }
        }
        if (nonEmpty.isEmpty()) {
            toast(R.string.translation_nothing_to_save);
            return;
        }
        File dir = dictionaryDir();
        if (dir == null) {
            showError(getString(R.string.translation_dict_dir_failed));
            return;
        }
        File out = new File(dir, dictionaryBase() + "_" + language + ".json");
        AppExecutors.io().execute(() -> {
            try {
                SavedDictionaryHelper.writeJsonMapFile(out, nonEmpty);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                        toast(getString(R.string.translation_dictionary_saved, out.getName())));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                        showError(String.valueOf(e.getMessage())));
            }
        });
    }

    /** @param applyOnly true hides the delete action (bottom-bar quick apply). */
    private void showDictionaryManager(boolean applyOnly) {
        DictionaryUiHelper.showDictionaryManager(this, dictionaryBase(), applyOnly, this::applyDictionary);
    }

    private void applyDictionary(File file) {
        AppExecutors.io().execute(() -> {
            try {
                Map<String, String> loadedDict = SavedDictionaryHelper.parseFile(file);
                Map<String, String> matched = SavedDictionaryHelper.matchTargets(loadedDict, originals);
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () -> {
                    if (matched.isEmpty()) {
                        toast(R.string.translation_dict_not_found);
                        return;
                    }
                    adapter.applyTranslations(matched);
                    dirty = true;
                    toast(getString(R.string.translation_dictionary_applied, matched.size()));
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(TranslationModeActivity.this, () ->
                        showError(String.valueOf(e.getMessage())));
            }
        });
    }

    // ------------------------------------------------------------------
    // filter (history + scope + match options)
    // ------------------------------------------------------------------

    /** Shows the field error and the shared regex error dialog. */
    private void showInvalidRegexError(TextInputLayout field, PatternSyntaxException e) {
        String message = e.getIndex() >= 0
                ? getString(R.string.invalid_regex_at_index, e.getIndex())
                : getString(R.string.invalid_regex);
        MpFields.setError(field, message);
        if (!isFinishing() && !isDestroyed()) InvalidRegexDialog.show(this, e);
    }

    private void showFilterDialog() {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        String lastSpecJson = prefs.getString(PREF_LAST_FILTER, null);

        StringAdapter.FilterSpec activeSpec = adapter.getCurrentSpec();
        StringAdapter.FilterSpec last = (activeSpec != null && activeSpec.active) ? activeSpec : null;
        if (last == null && lastSpecJson != null) {
            try {
                JSONObject json = new JSONObject(lastSpecJson);
                last = new StringAdapter.FilterSpec();
                last.query = json.optString("q", "");
                last.status = json.optInt("status", 0);
                last.exclude = json.optBoolean("exclude", false);
                last.matchCase = json.optBoolean("mc", false);
                last.regex = json.optBoolean("re", false);
                last.exact = json.optBoolean("ex", false);
            } catch (Exception ignored) {
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        // Query with unified search-history dropdown, auto-filled with the last query.
        TextInputLayout queryLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_filter_query), null, false);
        final EditText queryView = queryLayout.getEditText();
        queryView.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(queryLayout);
        queryView.setText(last != null ? last.query : "");
        root.addView(queryLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Scope dropdown: all / translated / untranslated.
        final String[] scopes = {getString(R.string.translation_scope_all),
                getString(R.string.translation_scope_translated),
                getString(R.string.translation_scope_untranslated)};
        int scopeIndex = last != null ? Math.max(0, Math.min(scopes.length - 1, last.status)) : 0;
        TextInputLayout scopeLayout = MpFields.exposedSelect(dialogContext,
                getString(R.string.translation_filter_scope), scopes, scopeIndex,
                position -> { /* no side effects needed; status derived from text at Apply as before */ });
        final EditText scopeEdit = scopeLayout.getEditText();
        LinearLayout.LayoutParams scopeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scopeLp.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(scopeLayout, scopeLp);

        // Option checkboxes.
        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox excludeBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exclude),
                last != null && last.exclude, null);
        excludeBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(excludeBox);
        final MaterialCheckBox caseBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case),
                last != null && last.matchCase, null);
        caseBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(caseBox);
        root.addView(optionsRow1);

        LinearLayout optionsRow2 = new LinearLayout(dialogContext);
        optionsRow2.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox regexBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_regex),
                last != null && last.regex, null);
        regexBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(regexBox);
        final MaterialCheckBox exactBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exactly),
                last != null && last.exact, null);
        exactBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(exactBox);
        root.addView(optionsRow2);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog dialog = builder
                .setTitle(R.string.filter_strings)
                .setView(scroll)
                .setPositiveButton(R.string.apply, null)
                .setNegativeButton(R.string.clear, (d, w) -> {
                    adapter.applyFilter(new StringAdapter.FilterSpec());
                    prefs.edit().remove(PREF_LAST_FILTER).apply();
                })
                .create();
        SearchHistoryDropdown.attach(queryLayout, queryView, FILTER_HISTORY_KEY, this, dialog);
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String rawQuery = String.valueOf(queryView.getText());
            if (regexBox.isChecked() && !rawQuery.isEmpty()) {
                try {
                    Pattern.compile(rawQuery,
                            caseBox.isChecked() ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    showInvalidRegexError(queryLayout, e);
                    return;
                }
            }
            StringAdapter.FilterSpec spec = new StringAdapter.FilterSpec();
            spec.query = rawQuery;
            String scope = String.valueOf(scopeEdit.getText());
            spec.status = scope.equals(scopes[1]) ? 1 : scope.equals(scopes[2]) ? 2 : 0;
            spec.exclude = excludeBox.isChecked();
            spec.matchCase = caseBox.isChecked();
            spec.regex = regexBox.isChecked();
            spec.exact = exactBox.isChecked();
            spec.active = !spec.query.isEmpty() || spec.status != 0;
            try {
                adapter.applyFilter(spec);
            } catch (PatternSyntaxException e) {
                showInvalidRegexError(queryLayout, e);
                return;
            }
            if (!spec.query.trim().isEmpty()) {
                ServiceLocator.get().searchHistoryStore().push(FILTER_HISTORY_KEY, spec.query);
            }
            // persist the whole spec for next-time autofill
            try {
                JSONObject json = new JSONObject();
                json.put("q", spec.query);
                json.put("status", spec.status);
                json.put("exclude", spec.exclude);
                json.put("mc", spec.matchCase);
                json.put("re", spec.regex);
                json.put("ex", spec.exact);
                prefs.edit().putString(PREF_LAST_FILTER, json.toString()).apply();
            } catch (Exception ignored) {
            }
            dialog.dismiss();
        });
        showKeyboard(queryView);
    }

    private TextInputLayout dropdownLayout(MaterialAutoCompleteTextView view, String hint) {
        TextInputLayout layout = UiFields.dropdownBox(this, hint);
        UiFields.ensureInputPadding(view);
        layout.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    private TextInputLayout filledLayout(EditText view, String hint) {
        return UiFields.wrap(this, view, hint, 0);
    }

    // ------------------------------------------------------------------
    // replace (Material + match/case/regex/exactly options)
    // ------------------------------------------------------------------

    private void showReplaceDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        container.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout findLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.find), null, false);
        final EditText findInput = findLayout.getEditText();
        findInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(findLayout);
        container.addView(findLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextInputLayout replaceLayout = MpFields.outlinedText(dialogContext,
                getString(R.string.replace_with), null, false);
        final EditText replaceInput = replaceLayout.getEditText();
        replaceInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(replaceLayout);
        LinearLayout.LayoutParams repLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        repLp.topMargin = Extensions.dp2px(dialogContext, 8);
        container.addView(replaceLayout, repLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox matchCaseBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        matchCaseBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(matchCaseBox);
        final MaterialCheckBox regexBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_regex), false, null);
        regexBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(regexBox);
        container.addView(optionsRow1);

        final MaterialCheckBox exactBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exactly), false, null);
        container.addView(exactBox);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(container, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog dialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(scroll)
                .setPositiveButton(R.string.replace, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = String.valueOf(findInput.getText());
            String replace = String.valueOf(replaceInput.getText());
            if (find.isEmpty()) {
                MpFields.setError(findLayout, getString(R.string.dex_search_find_empty));
                toast(R.string.dex_search_find_empty);
                return;
            }
            Pattern compiledPattern = null;
            if (regexBox.isChecked()) {
                try {
                    compiledPattern = Pattern.compile(find,
                            matchCaseBox.isChecked() ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    showInvalidRegexError(findLayout, e);
                    return;
                }
            }
            int count = applyReplaceAll(find, replace,
                    matchCaseBox.isChecked(), regexBox.isChecked(), exactBox.isChecked(),
                    compiledPattern);
            if (count < 0) return;
            dialog.dismiss();
            if (count == 0) {
                toast(R.string.translation_nothing_matched);
            } else {
                dirty = true;
                toast(getString(R.string.translation_replaced, count));
            }
        });
    }

    /** Applies find/replace over every string's current translation (or the
     *  original when untranslated outside target-locale ARSC mode). @return how many strings changed. */
    private int applyReplaceAll(String find, String replace, boolean matchCase,
                                boolean regex, boolean exact, Pattern pattern) {
        int changed = 0;
        boolean skipUntranslatedArsc = isArscMode()
                && !ArscTranslationEngine.normalizeRawQualifiers(arscQualifiers).isEmpty();
        try {
            for (String original : originals) {
                if (skipUntranslatedArsc && !adapter.hasTranslation(original)) continue;
                String current = adapter.getPendingValue(original);
                String updated;
                if (exact) {
                    boolean eq = matchCase ? current.equals(find)
                            : current.equalsIgnoreCase(find);
                    updated = eq ? replace : current;
                } else if (regex) {
                    Matcher m = pattern.matcher(current);
                    try {
                        updated = m.replaceAll(replace);
                    } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                        updated = m.replaceAll(Matcher.quoteReplacement(replace));
                    }
                } else {
                    updated = matchCase
                            ? current.replace(find, replace)
                            : Pattern.compile(Pattern.quote(find),
                                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                                    .matcher(current).replaceAll(Matcher.quoteReplacement(replace));
                }
                if (!updated.equals(current)) {
                    adapter.setTranslation(original, updated);
                    changed++;
                }
            }
        } catch (IllegalArgumentException e) {
            // Show the replacement error and keep the dialog open.
            // Return a negative value as the error sentinel.
            showError(String.valueOf(e.getMessage()));
            return -1;
        }
        return changed;
    }

    // ------------------------------------------------------------------
    // check / language / jump
    // ------------------------------------------------------------------

    private Map<String, String> collectTranslatedMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String original : originals) {
            if (adapter.hasTranslation(original)) {
                map.put(original, adapter.getPendingValue(original));
            }
        }
        return map;
    }

    private void applyPlaceholderErrorFilter(java.util.Set<String> errorOriginals) {
        StringAdapter.FilterSpec spec = new StringAdapter.FilterSpec();
        spec.whitelist = errorOriginals;
        spec.active = true;
        adapter.applyFilter(spec);
        if (list != null) list.scrollToPosition(0);
        toast(getString(R.string.translation_showing_format_errors, errorOriginals.size()));
    }

    private void maybePromptFormatCheckAfterAutoTranslate() {
        SharedPreferences prefs = getSharedPreferences("translation_prefs", 0);
        if (prefs.getBoolean(PREF_SKIP_FORMAT_CHECK_PROMPT, false)) return;
        TranslationPlaceholderChecker.CheckReport report =
                TranslationPlaceholderChecker.checkAll(originals, collectTranslatedMap());
        if (report.isEmpty()) return;
        AlertDialog prompt = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.translation_check)
                .setMessage(getString(R.string.translation_check_prompt_message, report.issues.size()))
                .setNeutralButton(R.string.translation_never_show, (d, w) ->
                        prefs.edit().putBoolean(PREF_SKIP_FORMAT_CHECK_PROMPT, true).apply())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> showCheckDialog()));
        applyChrome(prompt);
    }

    private void showCheckDialog() {
        int total = originals.size();
        int translated = 0;
        String firstUntranslated = null;
        Map<String, String> translatedMap = new LinkedHashMap<>();
        for (String original : originals) {
            if (adapter.hasTranslation(original)) {
                translated++;
                translatedMap.put(original, adapter.getPendingValue(original));
            } else if (firstUntranslated == null) {
                firstUntranslated = original;
            }
        }
        TranslationPlaceholderChecker.CheckReport report =
                TranslationPlaceholderChecker.checkAll(originals, translatedMap);
        int placeholderMismatches = report.issues.size();
        int autoFixable = report.autoFixableCount();
        final String jumpTarget = firstUntranslated;
        String message = getString(R.string.translation_check_message, total, translated, total - translated);
        if (placeholderMismatches > 0) {
            message += "\n" + getString(R.string.translation_check_placeholders, placeholderMismatches);
            if (autoFixable > 0) {
                message += "\n" + getString(R.string.translation_check_auto_fixable, autoFixable);
            }
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.translation_check)
                .setMessage(message);
        if (placeholderMismatches > 0) {
            builder.setPositiveButton(R.string.translation_check_show_errors,
                    (d, w) -> applyPlaceholderErrorFilter(report.errorOriginals()));
            if (autoFixable > 0) {
                builder.setNeutralButton(R.string.translation_check_auto_fix, (d, w) -> {
                    Map<String, String> fixes = report.autoFixes();
                    adapter.applyTranslations(fixes);
                    dirty = true;
                    toast(getString(R.string.translation_check_auto_fixed, fixes.size()));
                    if (TranslationPlaceholderChecker.checkAll(originals, collectTranslatedMap())
                            .issues.size() > 0) {
                        showCheckDialog();
                    }
                });
            }
            builder.setNegativeButton(R.string.close, null);
        } else {
            builder.setPositiveButton(android.R.string.ok, null);
            if (jumpTarget != null) {
                builder.setNeutralButton(R.string.translation_jump_first, (d, w) -> {
                    int displayed = adapter.displayedIndexOf(jumpTarget);
                    if (displayed < 0) {
                        adapter.applyFilter(new StringAdapter.FilterSpec());
                        displayed = adapter.displayedIndexOf(jumpTarget);
                    }
                    int index = indexOf(jumpTarget);
                    if (displayed >= 0) list.scrollToPosition(displayed);
                    if (index >= 0) showEditDialog(index);
                });
            }
        }
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyChrome(dialog);
    }

    private void showLanguageDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout inputBox = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_language_hint), null, false);
        EditText input = inputBox.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(language);
        root.addView(inputBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog dialog = builder
                .setTitle(R.string.translation_language)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String val = input.getText() == null ? "" : input.getText().toString().trim();
                    language = val.isEmpty() ? "en" : val;
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
    }

    private void showJumpDialog() {
        final int visibleCount = displayedCount();
        if (visibleCount <= 0) {
            toast(R.string.translation_nothing_matched);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout inputBox = MpFields.outlinedText(dialogContext,
                getString(R.string.translation_jump_hint, visibleCount), null, false);
        EditText input = inputBox.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        root.addView(inputBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);

        AlertDialog dialog = builder
                .setTitle(R.string.translation_jump)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String val = input.getText() == null ? "" : input.getText().toString().trim();
            int n;
            try {
                n = Integer.parseInt(val);
            } catch (NumberFormatException e) {
                Extensions.showMessage(dialog, getString(R.string.translation_jump_out_of_range, visibleCount));
                return;
            }
            if (n < 1 || n > visibleCount) {
                Extensions.showMessage(dialog, getString(R.string.translation_jump_out_of_range, visibleCount));
                return;
            }
            dialog.dismiss();
            String item = adapter.getDisplayedStringAt(n - 1);
            int rowPos = adapter.displayedIndexOf(item);
            if (rowPos >= 0) list.scrollToPosition(rowPos);
            if (!adapter.isSelectionMode() && item != null) {
                showEditDialog(indexOf(item));
            }
        });
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private void confirmExit() {
        if (adapter.isSelectionMode()) {
            adapter.exitSelectionMode();
            return;
        }
        if (!dirty) {
            finish();
            return;
        }
        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.unsaved_changes)
                .setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save, (d, w) -> saveTranslations(true))
                .setNegativeButton(R.string.discard, (d, w) -> finish())
                .setNeutralButton(android.R.string.cancel, null));
        applyChrome(confirm);
    }

    // Page feedback routes through MpFeedback (no bottom bar in this
    // layout: Toast without a keyboard, Snackbar above it). In-dialog
    // feedback above keeps the dialog-context Extensions overload, which
    // anchors its Snackbar inside the dialog window.
    private void toast(String message) {
        MpFeedback.show(this, message, null);
    }

    private void toast(int res) {
        MpFeedback.show(this, getString(res), null);
    }

    @SuppressWarnings("SameParameterValue")
    private void showError(String message) {
        MpFeedback.show(this, message == null ? "Error" : message, null);
    }

    private int themeColor(int attr, int fallback) {
        try {
            TypedValue value = new TypedValue();
            if (getTheme().resolveAttribute(attr, value, true)) {
                if (value.resourceId != 0) {
                    int color = ContextCompat.getColor(this, value.resourceId);
                    if (color != 0) return color;
                }
                if (value.data != 0) return value.data;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private int onSurfaceColor() {
        return themeColor(com.google.android.material.R.attr.colorOnSurface, 0xFF1C1B1F);
    }

    private static int mergeAlpha(int argb, int alpha) {
        return (argb & 0xFFFFFF) | (alpha << 24);
    }

    @Override
    public void onBackPressed() {
        if (adapter.isSelectionMode()) {
            adapter.exitSelectionMode();
            return;
        }
        if (autoTranslateActive) {
            autoTranslateCancelled = true;
            if (autoTranslatePm != null) autoTranslatePm.cancel();
        }
        confirmExit();
    }
}
