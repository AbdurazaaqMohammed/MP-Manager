package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.JasmTools;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Restricted method editor with a separate draft and save baseline. */
public class ClassMethodEditActivity extends BaseActivity {
    public static final String EXTRA_PATH = "class_edit_path";
    public static final String EXTRA_LABEL = "class_edit_label";
    private static final String STATE_TOKEN = "jasm_draft_token";
    private static final String STATE_METHOD = "jasm_draft_method";

    private Spinner methodSpinner;
    private EditText editor;
    private MenuItem saveItem;
    private EditorState state;
    private boolean rendering;
    private boolean pickerBound;
    private boolean confirmationShowing;
    private int seenSaveCount;
    private File draftFile;
    private String draftToken;
    private Runnable afterSave;
    private final Runnable renderObserver = this::render;

    /** Retains the draft AND the owner of background operations across recreation. */
    public static final class EditorState extends ViewModel {
        final List<JasmTools.MethodInfo> methods = new ArrayList<>();
        File file;
        int position = -1;
        JasmTools.MethodDraft draft;
        boolean started;
        boolean loading;
        boolean saving;
        String error;
        String restoreSignature;
        JasmTools.MethodDraft restoredDraft;
        int saveCount;
        Runnable observer;

        void changed() { if (observer != null) observer.run(); }

        void start(File file) {
            if (started) return;
            started = true;
            this.file = file;
            loading = true;
            AppExecutors.io().execute(() -> {
                List<JasmTools.MethodInfo> loaded = new ArrayList<>();
                String failure = null;
                try { loaded = ReGatewayHolder.gateway().jasmTools().listMethods(file); }
                catch (Exception e) { failure = Exceptions.briefMessage(e); }
                List<JasmTools.MethodInfo> result = loaded;
                String finalFailure = failure;
                AppExecutors.mainHandler().post(() -> {
                    methods.addAll(result);
                    loading = false;
                    error = finalFailure;
                    int initial = 0;
                    for (int i = 0; i < methods.size(); i++) {
                        if (methods.get(i).signature().equals(restoreSignature)) initial = i;
                    }
                    if (!methods.isEmpty()) select(initial); else changed();
                });
            });
        }

        void select(int next) {
            if (loading || saving || next < 0 || next >= methods.size()) return;
            position = next;
            draft = null;
            error = null;
            JasmTools.MethodInfo entry = methods.get(next);
            if (restoredDraft != null && entry.signature().equals(restoreSignature)) {
                draft = restoredDraft;
                restoredDraft = null;
                changed();
                return;
            }
            if (!entry.editable) { changed(); return; }
            loading = true;
            changed();
            AppExecutors.io().execute(() -> {
                String body = null;
                String failure = null;
                try { body = ReGatewayHolder.gateway().jasmTools().readMethodBody(file, entry.name, entry.descriptor); }
                catch (Exception e) { failure = Exceptions.briefMessage(e); }
                String result = body;
                String finalFailure = failure;
                AppExecutors.mainHandler().post(() -> {
                    loading = false;
                    error = finalFailure;
                    if (result != null) draft = ReGatewayHolder.gateway().jasmTools().newDraft(result);
                    changed();
                });
            });
        }

        void save() {
            if (loading || saving || draft == null || !draft.dirty()) return;
            JasmTools.MethodInfo entry = methods.get(position);
            JasmTools.MethodDraft savingDraft = draft;
            String snapshot = draft.text();
            saving = true;
            error = null;
            changed();
            AppExecutors.io().execute(() -> {
                String failure = null;
                try { ReGatewayHolder.gateway().jasmTools().saveMethodBody(file, entry.name, entry.descriptor, snapshot); }
                catch (Exception e) { failure = Exceptions.briefMessage(e); }
                String finalFailure = failure;
                AppExecutors.mainHandler().post(() -> {
                    saving = false;
                    error = finalFailure;
                    if (finalFailure == null) {
                        savingDraft.saved(snapshot);
                        saveCount++;
                    }
                    changed();
                });
            });
        }
    }

    public static Intent intent(Context context, File file, @Nullable String label) {
        return new Intent(context, ClassMethodEditActivity.class)
                .putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath())
                .putExtra(EXTRA_LABEL, label);
    }

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        state = new ViewModelProvider(this).get(EditorState.class);
        seenSaveCount = state.saveCount;
        draftToken = savedInstanceState == null ? null : savedInstanceState.getString(STATE_TOKEN);
        if (draftToken == null || !draftToken.matches("[0-9a-f-]{36}")) draftToken = UUID.randomUUID().toString();
        File draftDir = new File(getFilesDir(), "jasm-drafts");
        draftDir.mkdirs();
        draftFile = new File(draftDir, draftToken + ".draft");
        if (!state.started && savedInstanceState != null) {
            state.restoreSignature = savedInstanceState.getString(STATE_METHOD);
            if (draftFile.isFile()) {
                try {
                    state.restoredDraft = ReGatewayHolder.gateway().jasmTools().readDraft(draftFile);
                } catch (IOException e) {
                    MpFeedback.show(this, Exceptions.briefMessage(e), null);
                }
            }
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpPx(56)));
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> requestLeave());
        toolbar.inflateMenu(R.menu.menu_method_editor);
        saveItem = toolbar.getMenu().findItem(R.id.action_method_save);
        toolbar.setOnMenuItemClickListener(this::onToolbarAction);
        root.addView(toolbar);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        String label = getIntent().getStringExtra(EXTRA_LABEL);
        File file = path == null ? null : new File(path);
        toolbar.setTitle(label == null || label.isEmpty()
                ? file == null ? getString(R.string.class_viewer) : file.getName() : label);

        methodSpinner = new Spinner(this);
        methodSpinner.setSaveEnabled(false);
        root.addView(methodSpinner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        editor = new EditText(this);
        editor.setSaveEnabled(false);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, 0));
        editor.setTextSize(12);
        editor.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editor.setHorizontallyScrolling(true);
        editor.setPadding(dpPx(12), dpPx(8), dpPx(12), dpPx(8));
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(JasmTools.MAX_METHOD_CHARS)});
        root.addView(editor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!rendering && state.draft != null && !state.loading && !state.saving) {
                    state.draft.edit(s.toString());
                    saveItem.setEnabled(state.draft.dirty());
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestLeave(); }
        });
        state.start(file);
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        state.observer = renderObserver;
        render();
    }

    @Override protected void onStop() {
        if (state.observer == renderObserver) state.observer = null;
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString(STATE_TOKEN, draftToken);
        if (state.position >= 0) outState.putString(STATE_METHOD, state.methods.get(state.position).signature());
        if (state.draft != null) {
            try { state.draft.writeTo(draftFile); }
            catch (IOException e) { MpFeedback.show(this, Exceptions.briefMessage(e), null); }
        } else {
            draftFile.delete();
        }
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        if (state.observer == renderObserver) state.observer = null;
        if (isFinishing()) draftFile.delete();
        super.onDestroy();
    }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        if (!pickerBound && !state.methods.isEmpty()) {
            pickerBound = true;
            List<String> labels = new ArrayList<>();
            for (JasmTools.MethodInfo entry : state.methods) {
                labels.add(entry.signature() + (entry.editable ? "" : "  [" + entry.reason + "]"));
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, labels) {
                @Override public android.view.View getView(int position, android.view.View recycled, ViewGroup parent) {
                    android.view.View row = super.getView(position, recycled, parent);
                    if (row instanceof android.widget.TextView) AppFont.applyTo((android.widget.TextView) row);
                    return row;
                }
                @Override public android.view.View getDropDownView(int position, android.view.View recycled, ViewGroup parent) {
                    android.view.View row = super.getDropDownView(position, recycled, parent);
                    if (row instanceof android.widget.TextView) AppFont.applyTo((android.widget.TextView) row);
                    return row;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            methodSpinner.setAdapter(adapter);
            methodSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                    if (position == state.position) return;
                    if (state.position >= 0) methodSpinner.setSelection(state.position);
                    if (!state.loading && !state.saving) confirmDraft(() -> state.select(position));
                }
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            });
        }
        if (state.position >= 0 && methodSpinner.getSelectedItemPosition() != state.position) methodSpinner.setSelection(state.position);
        boolean busy = state.loading || state.saving;
        methodSpinner.setEnabled(!busy);
        editor.setEnabled(!busy && state.draft != null);
        saveItem.setEnabled(!busy && state.draft != null && state.draft.dirty());
        String body = state.draft != null ? state.draft.text()
                : state.loading ? getString(R.string.jasm_method_loading)
                : state.error != null ? getString(R.string.class_file_unreadable, state.error)
                : state.position >= 0 ? "(" + state.methods.get(state.position).reason + ")"
                : getString(R.string.jasm_no_methods);
        if (!editor.getText().toString().equals(body)) {
            rendering = true;
            editor.setText(body);
            rendering = false;
        }
        if (state.error != null && state.draft != null) {
            String error = state.error;
            state.error = null;
            afterSave = null;
            DialogUtil.showHorizontal(BaseDialog.builder(this).setTitle(R.string.jasm_save_failed)
                    .setMessage(error).setPositiveButton(android.R.string.ok, null));
        }
        if (seenSaveCount != state.saveCount) {
            seenSaveCount = state.saveCount;
            MpFeedback.show(this, getString(R.string.jasm_saved), null);
            reportSavedFile();
            Runnable proceed = afterSave;
            afterSave = null;
            if (proceed != null && !state.draft.dirty()) proceed.run();
        }
    }

    /**
     * Hands the saved staged copy to the viewer. The viewer decides whether it
     * has an archive context; the archive prompt stays with the opener.
     */
    private void reportSavedFile() {
        Intent intent = getIntent();
        String path = intent == null ? null : intent.getStringExtra(EXTRA_PATH);
        if (path == null) return;
        Intent result = new Intent();
        result.setData(Uri.fromFile(new File(path)));
        String zip = intent.getStringExtra(ClassFileViewerActivity.EXTRA_ZIP_FILE);
        String entry = intent.getStringExtra(ClassFileViewerActivity.EXTRA_ZIP_ENTRY);
        if (zip != null) result.putExtra(ClassFileViewerActivity.EXTRA_ZIP_FILE, zip);
        if (entry != null) result.putExtra(ClassFileViewerActivity.EXTRA_ZIP_ENTRY, entry);
        setResult(RESULT_OK, result);
    }

    private boolean onToolbarAction(MenuItem item) {
        if (item.getItemId() != R.id.action_method_save) return false;
        state.save();
        return true;
    }

    private void requestLeave() {
        if (!state.saving) confirmDraft(this::finish);
    }

    private void confirmDraft(Runnable proceed) {
        if (confirmationShowing) return;
        if (state.draft == null || !state.draft.dirty()) { proceed.run(); return; }
        confirmationShowing = true;
        androidx.appcompat.app.AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setMessage(R.string.jasm_unsaved_message)
                .setPositiveButton(R.string.jasm_save, (d, which) -> {
                    afterSave = proceed;
                    state.save();
                })
                .setNeutralButton(R.string.discard, (d, which) -> {
                    state.draft.discard();
                    render();
                    proceed.run();
                })
                .setNegativeButton(android.R.string.cancel, null));
        dialog.setOnDismissListener(d -> confirmationShowing = false);
    }
}
