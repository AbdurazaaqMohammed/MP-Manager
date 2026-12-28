package io.github.abdurazaaqmohammed.ui.editor.arsc;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.re.api.EditorNavigation;
import io.github.abdurazaaqmohammed.re.api.EditorNavigationHolder;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.re.apk.ArscWriteBack;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine.AddConfigResult;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine.ConfigEntry;
import io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * MT-Manager-style {@code resources.arsc} Translation Mode entry screen: lists string
 * configurations ({@code [DEFAULT]}, {@code af}, {@code ar}, …), opens two-column editing per
 * config via {@code TranslationModeActivity}, and provides {@code Generate dictionary},
 * {@code Dictionary manager}, and atomic {@code resources.arsc} persistence.
 */
public class ArscTranslationActivity extends BaseActivity {

    private static final AtomicLong SESSION_SEQ = new AtomicLong(1L);
    private static final ConcurrentHashMap<Long, ArscDataPort> ACTIVE_SESSIONS = new ConcurrentHashMap<>();
    private static final Set<Long> DIRTY_SESSIONS = ConcurrentHashMap.newKeySet();

    static {
    }

    /** Returns the live in-memory {@link ArscDataPort} session for {@code TranslationModeActivity}. */
    @Nullable
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort getSessionData(long sessionId) {
        return sessionId != 0L ? ACTIVE_SESSIONS.get(sessionId) : null;
    }

    /** Marks a parent ARSC session dirty when {@code TranslationModeActivity} applied changes in memory. */
    public static void markSessionDirty(long sessionId) {
        if (sessionId != 0L && ACTIVE_SESSIONS.containsKey(sessionId)) {
            DIRTY_SESSIONS.add(sessionId);
        }
    }

    private MaterialToolbar toolbar;
    private RecyclerView recyclerView;
    private ConfigListAdapter adapter;
    private final List<ConfigEntry> configs = new ArrayList<>();

    private long mySessionId;
    private ArscDataPort data;
    private File arscFile;
    private File apkFile;
    private String zipEntryPath;
    private String sourceFilePath;
    private boolean dirty;
    private boolean savedThisSession;

    private ActivityResultLauncher<Intent> editorLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent launch = getIntent();
        String arscPath = launch.getStringExtra("path");
        String apkPath = launch.getStringExtra("apkPath");
        zipEntryPath = launch.getStringExtra("zipEntryPath");
        sourceFilePath = launch.getStringExtra("sourceFilePath");
        if (arscPath == null || arscPath.isEmpty()) {
            feedback(getString(R.string.file_no_longer_available));
            finish();
            return;
        }
        arscFile = new File(arscPath);
        apkFile = (apkPath == null || apkPath.isEmpty()) ? null : new File(apkPath);

        if (savedInstanceState != null) {
            savedThisSession = savedInstanceState.getBoolean("arsc_saved_this_session", false);
        }

        editorLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        int applied = result.getData().getIntExtra(
                                EditorNavigation.EXTRA_ARSC_APPLIED_COUNT, 0);
                        boolean savedToDisk = result.getData().getBooleanExtra(
                                EditorNavigation.EXTRA_ARSC_SAVED_TO_DISK, false);
                        if (savedToDisk) {
                            dirty = false;
                            savedThisSession = true;
                            loadArsc();
                        } else if (applied > 0) {
                            dirty = true;
                            updateToolbarSubtitle();
                            refreshConfigList();
                        }
                    }
                });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.translation_mode);
        toolbar.setSubtitle(arscFile.getName());
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setSupportActionBar(toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> confirmExit());

        recyclerView = new RecyclerView(this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        adapter = new ConfigListAdapter();
        recyclerView.setAdapter(adapter);
        root.addView(recyclerView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        ParkedArscTranslationState parked = takeParkedState(ParkedArscTranslationState.class);
        if (parked != null && parked.data != null) {
            data = parked.data;
            mySessionId = parked.sessionId != 0L ? parked.sessionId : SESSION_SEQ.getAndIncrement();
            ACTIVE_SESSIONS.put(mySessionId, data);
            dirty = parked.dirty;
            savedThisSession = parked.savedThisSession;
            refreshConfigList();
            updateToolbarSubtitle();
        } else {
            loadArsc();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mySessionId != 0L && DIRTY_SESSIONS.remove(mySessionId) && data != null) {
            dirty = true;
            updateToolbarSubtitle();
            refreshConfigList();
        }
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.translation_mode,
                arscFile != null ? arscFile.getName() : "resources.arsc");
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedArscTranslationState(data, mySessionId, dirty, savedThisSession);
    }

    private static final class ParkedArscTranslationState implements MinimizedEditors.ParkedState {
        final ArscDataPort data;
        final long sessionId;
        final boolean dirty;
        final boolean savedThisSession;

        ParkedArscTranslationState(ArscDataPort data, long sessionId, boolean dirty, boolean savedThisSession) {
            this.data = data;
            this.sessionId = sessionId;
            this.dirty = dirty;
            this.savedThisSession = savedThisSession;
        }

        @Override
        public void discard() {
            if (sessionId != 0L) {
                ACTIVE_SESSIONS.remove(sessionId);
                DIRTY_SESSIONS.remove(sessionId);
            }
        }
    }

    // Activity-level feedback only: the in-dialog validation sites below
    // deliberately stay on Extensions.showMessage(dialog, ...) so the notice
    // remains visible while the modal dialog stays open (TranslationMode
    // precedent). This programmatic layout has no bottom bar, so MpFeedback
    // falls back to Toast presentation.
    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void loadArsc() {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                ArscDataPort loaded = ServiceLocator.get().arscDataLoader().load(arscFile, apkFile, zipEntryPath);
                pm.control().checkpoint();
                pm.setProgress(70, 100);
                List<ConfigEntry> entries = ArscTranslationEngine.listStringConfigs(loaded.table());
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    data = loaded;
                    if (mySessionId == 0L) {
                        mySessionId = SESSION_SEQ.getAndIncrement();
                    }
                    ACTIVE_SESSIONS.put(mySessionId, loaded);
                    configs.clear();
                    configs.addAll(entries);
                    adapter.notifyDataSetChanged();
                    updateToolbarSubtitle();
                    if (entries.isEmpty()) {
                        feedback(getString(R.string.arsc_translation_no_strings));
                    } else {
                        EditorLongPressHints.showMinimizeOnlyHint(
                                ArscTranslationActivity.this, "arsc_translation", R.string.translation_mode);
                    }
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(this, this::finish);
                    return;
                }
                AppExecutors.runOnUiIfAlive(this, () -> {
                    new ErrorUtil(this).showError(e);
                    finish();
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void refreshConfigList() {
        if (data == null || data.table() == null) return;
        List<ConfigEntry> updated = ArscTranslationEngine.listStringConfigs(data.table());
        configs.clear();
        configs.addAll(updated);
        adapter.notifyDataSetChanged();
    }

    private void updateToolbarSubtitle() {
        if (getSupportActionBar() == null) return;
        String base = arscFile != null ? arscFile.getName() : "resources.arsc";
        getSupportActionBar().setSubtitle(dirty ? (base + " *") : base);
    }

    private void openConfigTranslation(ConfigEntry config) {
        if (data == null || arscFile == null) return;
        if (mySessionId == 0L) {
            mySessionId = SESSION_SEQ.getAndIncrement();
        }
        ACTIVE_SESSIONS.put(mySessionId, data);
        Intent intent = EditorNavigationHolder.gateway().arscTranslationModeIntent(
                this, arscFile, config.packageName, config.qualifiers, config.displayLabel,
                mySessionId, apkFile, zipEntryPath);
        editorLauncher.launch(intent);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_arsc_translation, menu);
        ThemeRegistry.tintMenuIcons(this, menu);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_arsc_save) {
            saveArsc(null);
            return true;
        } else if (id == R.id.action_arsc_dictionary_manager) {
            DictionaryUiHelper.showDictionaryManager(this, dictionaryBaseName(), false, null);
            return true;
        } else if (id == R.id.action_arsc_generate_dictionary) {
            showGenerateDictionaryDialog();
            return true;
        } else if (id == R.id.action_arsc_add_language) {
            showAddLanguageDialog();
            return true;
        } else if (id == R.id.action_arsc_exit) {
            confirmExit();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private String dictionaryBaseName() {
        File source = apkFile != null ? apkFile : arscFile;
        if (source == null) return "resources";
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void showGenerateDictionaryDialog() {
        if (data == null || configs.isEmpty()) {
            feedback(getString(R.string.arsc_translation_no_strings));
            return;
        }
        String[] labels = new String[configs.size()];
        boolean[] checked = new boolean[configs.size()];
        for (int i = 0; i < configs.size(); i++) {
            labels[i] = configs.get(i).listTitle;
        }
        final String[] format = {ArscTranslationEngine.FORMAT_MTD};

        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(R.string.arsc_generate_dictionary)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.arsc_dict_format_mtd, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean toJson = ArscTranslationEngine.FORMAT_MTD.equals(format[0]);
            format[0] = toJson ? ArscTranslationEngine.FORMAT_JSON : ArscTranslationEngine.FORMAT_MTD;
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(
                    toJson ? R.string.arsc_dict_format_json : R.string.arsc_dict_format_mtd);
        });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<ConfigEntry> selected = new ArrayList<>();
            for (int i = 0; i < configs.size(); i++) {
                if (checked[i]) selected.add(configs.get(i));
            }
            if (selected.isEmpty()) {
                Extensions.showMessage(dialog, getString(R.string.translation_select_at_least_one));
                return;
            }
            String firstPkg = selected.get(0).packageName;
            for (ConfigEntry c : selected) {
                if (!Objects.equals(firstPkg, c.packageName)) {
                    Extensions.showMessage(dialog, getString(R.string.arsc_generate_dict_same_package));
                    return;
                }
            }
            dialog.dismiss();
            resolveSourceAndGenerate(selected, format[0]);
        });
    }

    private void resolveSourceAndGenerate(List<ConfigEntry> selected, String format) {
        if (selected.size() == 2) {
            ConfigEntry first = selected.get(0);
            ConfigEntry second = selected.get(1);
            // Put [DEFAULT] -> target first when one of the pair is [DEFAULT].
            if (second.qualifiers.isEmpty() && !first.qualifiers.isEmpty()) {
                first = selected.get(1);
                second = selected.get(0);
            }
            final ConfigEntry a = first;
            final ConfigEntry b = second;
            String[] directions = {
                    a.displayLabel + " -> " + b.displayLabel,
                    b.displayLabel + " -> " + a.displayLabel
            };
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.arsc_generate_dict_direction)
                    .setItems(directions, (d, which) -> {
                        ConfigEntry src = which == 0 ? a : b;
                        performGenerateDictionary(selected, src.qualifiers, format);
                    })
                    .setNegativeButton(android.R.string.cancel, null)));
            return;
        }
        boolean hasDefault = false;
        for (ConfigEntry c : selected) {
            if (c.qualifiers.isEmpty()) {
                hasDefault = true;
                break;
            }
        }
        if (selected.size() > 2 && !hasDefault) {
            String[] choices = new String[selected.size()];
            for (int i = 0; i < selected.size(); i++) choices[i] = selected.get(i).displayLabel;
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.arsc_generate_dict_pick_source)
                    .setItems(choices, (d, which) ->
                            performGenerateDictionary(selected, selected.get(which).qualifiers, format))
                    .setNegativeButton(android.R.string.cancel, null)));
            return;
        }
        performGenerateDictionary(selected, null, format);
    }

    private void performGenerateDictionary(
            List<ConfigEntry> selected,
            @Nullable String sourceQualifierOverride,
            String format) {
        File dir = DictionaryUiHelper.dictionaryDir(this);
        if (dir == null) {
            feedback(getString(R.string.translation_dict_dir_failed));
            return;
        }
        List<String> qualifiers = new ArrayList<>(selected.size());
        for (ConfigEntry c : selected) qualifiers.add(c.qualifiers);
        String pkgName = selected.get(0).packageName;

        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.setProgress(10, 100);
                File out = ArscTranslationEngine.generateDictionaryFile(
                        data.table(),
                        pkgName,
                        dictionaryBaseName(),
                        qualifiers,
                        sourceQualifierOverride,
                        dir,
                        format);
                pm.setProgress(100, 100);
                if (pm.isCancelling()) return;
                AppExecutors.runOnUiIfAlive(this, () ->
                        feedback(getString(R.string.translation_dictionary_saved, out.getName())));
            } catch (Exception e) {
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(this, () ->
                        feedback(String.valueOf(e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showAddLanguageDialog() {
        if (data == null || data.table() == null) return;
        Set<String> pkgs = new LinkedHashSet<>();
        for (ConfigEntry c : configs) {
            if (c.packageName != null && !c.packageName.isEmpty()) pkgs.add(c.packageName);
        }
        if (pkgs.size() > 1) {
            String[] pkgList = pkgs.toArray(new String[0]);
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.arsc_add_language)
                    .setItems(pkgList, (d, which) -> promptAddLanguageForPackage(pkgList[which]))
                    .setNegativeButton(android.R.string.cancel, null)));
        } else {
            String singlePkg = pkgs.isEmpty() ? null : pkgs.iterator().next();
            promptAddLanguageForPackage(singlePkg);
        }
    }

    private void promptAddLanguageForPackage(@Nullable String targetPkg) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = builder
                .setTitle(R.string.arsc_add_language)
                .setView(UiFields.wrap(dialogContext, input, getString(R.string.arsc_add_language_hint), 16))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = input.getText() == null ? "" : input.getText().toString().trim();
            if (raw.isEmpty()) {
                Extensions.showMessage(dialog, getString(R.string.arsc_add_language_hint));
                return;
            }
            AddConfigResult res = ArscTranslationEngine.createConfig(data.table(), targetPkg, raw);
            if (!res.success) {
                Extensions.showMessage(dialog, res.errorMessage);
                return;
            }
            dialog.dismiss();
            if (!res.alreadyExisted) {
                dirty = true;
                updateToolbarSubtitle();
            }
            refreshConfigList();
            for (ConfigEntry c : configs) {
                if (Objects.equals(targetPkg, c.packageName) && res.qualifiers.equals(c.qualifiers)) {
                    openConfigTranslation(c);
                    break;
                }
            }
        });
    }

    private void saveArsc(@Nullable Runnable onDone) {
        if (data == null) return;
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                data.save();
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    dirty = false;
                    savedThisSession = true;
                    refreshConfigList();
                    updateToolbarSubtitle();
                    feedback(getString(R.string.saved));
                    if (onDone != null) onDone.run();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.cancelled)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(this, () -> new ErrorUtil(this).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void confirmExit() {
        if (!dirty) {
            finishWithApkResult();
            return;
        }
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.unsaved_changes)
                .setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save, (d, w) -> saveArsc(this::finishWithApkResult))
                .setNegativeButton(R.string.discard, (d, w) -> finishWithApkResult())
                .setNeutralButton(android.R.string.cancel, null)));
    }

    private void finishWithApkResult() {
        if (data != null && savedThisSession && data.arscFile() != null) {
            if (data.apkFile() != null) {
                Intent result = new Intent();
                result.setData(Uri.fromFile(data.arscFile()));
                result.putExtra("zipFilePath", data.apkFile().getAbsolutePath());
                if (data.zipEntryPath() != null) result.putExtra("zipEntryPath", data.zipEntryPath());
                setEditorResult(757, result);
                finish();
                return;
            }
            if (sourceFilePath != null) {
                // Standalone file opened from the browser: edits live in the
                // staged copy, so write it back over the original on exit.
                // On failure stay open so the user can retry exiting.
                AppExecutors.io().execute(() -> {
                    try {
                        ArscWriteBack.writeBack(this, data.arscFile(), sourceFilePath);
                        AppExecutors.runOnUiIfAlive(this, this::finish);
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(this, () -> new ErrorUtil(this).showError(e));
                    }
                });
                return;
            }
        }
        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean("arsc_dirty", dirty);
        outState.putBoolean("arsc_saved_this_session", savedThisSession);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (shouldDiscardStateOnDestroy() && mySessionId != 0L) {
            ACTIVE_SESSIONS.remove(mySessionId);
            DIRTY_SESSIONS.remove(mySessionId);
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        confirmExit();
    }

    private final class ConfigListAdapter extends RecyclerView.Adapter<ConfigListAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int hPad = dp(16);
            int vPad = dp(14);
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(hPad, vPad, hPad, vPad);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TypedValue ripple = new TypedValue();
            if (parent.getContext().getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackground, ripple, true)) {
                row.setBackgroundResource(ripple.resourceId);
            }

            TextView title = new TextView(parent.getContext());
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(title, titleLp);

            TextView count = new TextView(parent.getContext());
            count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            count.setAlpha(0.65f);
            row.addView(count, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new Holder(row, title, count);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ConfigEntry item = configs.get(position);
            holder.title.setText(item.listTitle);
            holder.count.setText(item.translatedCount + "/" + item.totalDefaultCount);
            holder.itemView.setOnClickListener(v -> openConfigTranslation(item));
        }

        @Override
        public int getItemCount() {
            return configs.size();
        }

        private int dp(int value) {
            return Math.round(value * getResources().getDisplayMetrics().density);
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView count;

            Holder(View itemView, TextView title, TextView count) {
                super(itemView);
                this.title = title;
                this.count = count;
            }
        }
    }
}
