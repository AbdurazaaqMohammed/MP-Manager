package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.jasm.ClassAssembler;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Method-body editor for a JVM {@code .class} file. Lists the methods, shows
 * the selected body in the restricted Jasm text format and saves through
 * {@link ClassAssembler} (ASM reassembly, backup, atomic replace).
 *
 * <p>Methods containing switches, {@code invokedynamic} or non-constant
 * bootstrap arguments are listed as read-only: the format deliberately has no
 * text form for them yet.</p>
 */
public class ClassMethodEditActivity extends BaseActivity {

    public static final String EXTRA_PATH = "class_edit_path";
    public static final String EXTRA_LABEL = "class_edit_label";

    private Spinner methodSpinner;
    private EditText editor;
    private MenuItem saveItem;

    private File classFile;
    private final List<ClassAssembler.MethodEntry> methods = new ArrayList<>();
    private ClassAssembler.MethodEntry selected;
    private boolean loading;

    public static Intent intent(Context context, File file, @Nullable String label) {
        Intent intent = new Intent(context, ClassMethodEditActivity.class);
        intent.putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_LABEL, label);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Toolbar toolbar = new Toolbar(this);
        toolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpPx(56)));
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_method_editor);
        saveItem = toolbar.getMenu().findItem(R.id.action_method_save);
        toolbar.setOnMenuItemClickListener(this::onToolbarAction);
        root.addView(toolbar);

        String path = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PATH);
        String label = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LABEL);
        classFile = path == null ? null : new File(path);
        if (label == null || label.isEmpty()) {
            label = classFile == null ? getString(R.string.class_viewer)
                    : classFile.getName();
        }
        toolbar.setTitle(label);

        methodSpinner = new Spinner(this);
        methodSpinner.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(methodSpinner);

        editor = new EditText(this);
        editor.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(12);
        editor.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setHorizontallyScrolling(true);
        editor.setPadding(dpPx(12), dpPx(8), dpPx(12), dpPx(8));
        editor.setText(R.string.jasm_method_loading);
        root.addView(editor);

        setContentView(root);
        setSavingEnabled(false);
        loadMethods();
    }

    private boolean onToolbarAction(MenuItem item) {
        if (item.getItemId() == R.id.action_method_save) {
            save();
            return true;
        }
        return false;
    }

    private void loadMethods() {
        if (classFile == null || !classFile.isFile()) {
            editor.setText(getString(R.string.class_file_unreadable,
                    getString(R.string.cannot_open_item)));
            return;
        }
        AppExecutors.io().execute(() -> {
            List<ClassAssembler.MethodEntry> loaded;
            String error = null;
            try {
                loaded = ClassAssembler.listMethods(classFile);
            } catch (Exception e) {
                loaded = new ArrayList<>();
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            List<ClassAssembler.MethodEntry> finalLoaded = loaded;
            String finalError = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (finalError != null) {
                    editor.setText(getString(R.string.class_file_unreadable, finalError));
                    return;
                }
                if (finalLoaded.isEmpty()) {
                    editor.setText(R.string.jasm_no_methods);
                    return;
                }
                methods.clear();
                methods.addAll(finalLoaded);
                List<String> labels = new ArrayList<>(finalLoaded.size());
                for (ClassAssembler.MethodEntry entry : finalLoaded) {
                    labels.add(entry.editable ? entry.signature()
                            : entry.signature() + "  [" + entry.reason + "]");
                }
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_item, labels);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                methodSpinner.setAdapter(adapter);
                methodSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent,
                                               android.view.View view, int position, long id) {
                        select(position);
                    }

                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {
                    }
                });
                select(0);
            });
        });
    }

    private void select(int position) {
        if (position < 0 || position >= methods.size()) return;
        selected = methods.get(position);
        if (!selected.editable) {
            loading = false;
            editor.setText("(" + selected.reason + ")");
            setSavingEnabled(false);
            return;
        }
        setSavingEnabled(false);
        loading = true;
        editor.setText(R.string.jasm_method_loading);
        ClassAssembler.MethodEntry entry = selected;
        AppExecutors.io().execute(() -> {
            String body;
            String error = null;
            try {
                body = ClassAssembler.readMethod(classFile, entry.name, entry.descriptor);
            } catch (Exception e) {
                body = null;
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String finalBody = body;
            String finalError = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (selected != entry) return;
                loading = false;
                if (finalError != null) {
                    editor.setText(getString(R.string.class_file_unreadable, finalError));
                    setSavingEnabled(false);
                } else {
                    editor.setText(finalBody);
                    setSavingEnabled(true);
                }
            });
        });
    }

    private void save() {
        if (selected == null || !selected.editable || loading) return;
        String text = editor.getText().toString();
        ClassAssembler.MethodEntry entry = selected;
        setSavingEnabled(false);
        loading = true;
        AppExecutors.io().execute(() -> {
            String error = null;
            try {
                ClassAssembler.saveMethod(classFile, entry.name, entry.descriptor, text);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String finalError = error;
            AppExecutors.runOnUiIfAlive(this, () -> {
                loading = false;
                if (selected != entry) return;
                if (finalError != null) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.jasm_save_failed)
                            .setMessage(finalError)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    setSavingEnabled(true);
                } else {
                    android.widget.Toast.makeText(this, R.string.jasm_saved,
                            android.widget.Toast.LENGTH_SHORT).show();
                    select(methods.indexOf(entry));
                }
            });
        });
    }

    private void setSavingEnabled(boolean enabled) {
        if (saveItem != null) saveItem.setEnabled(enabled);
    }
}
