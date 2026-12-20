package io.github.abdurazaaqmohammed.feature.organizer;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.appbar.MaterialToolbar;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;

/** Form editor for a single {@link OrganizerRule}: no code, just fields. */
public final class RuleEditorActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = OrganizerActivity.EXTRA_RULE_ID;

    private OrganizerStore store;
    private OrganizerRule editing;
    private boolean isNew;

    private EditText nameInput;
    private EditText sourceInput;
    private EditText patternInput;
    private EditText minSizeInput;
    private EditText daysInput;
    private CheckBox recursiveCheck;
    private Spinner actionSpinner;
    private View targetRow;
    private EditText targetInput;
    private View renameRow;
    private EditText templateInput;
    private Spinner conflictSpinner;

    private static final String[] ACTIONS = {"MOVE", "COPY", "RENAME", "DELETE"};
    private static final String[] CONFLICTS = {"SKIP", "AUTO_RENAME", "OVERWRITE"};

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rule_editor);

        MaterialToolbar toolbar = findViewById(R.id.org_edit_toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        nameInput = findViewById(R.id.org_edit_name);
        sourceInput = findViewById(R.id.org_edit_source);
        patternInput = findViewById(R.id.org_edit_pattern);
        minSizeInput = findViewById(R.id.org_edit_minsize);
        daysInput = findViewById(R.id.org_edit_days);
        recursiveCheck = findViewById(R.id.org_edit_recursive);
        actionSpinner = findViewById(R.id.org_edit_action);
        targetRow = findViewById(R.id.org_edit_target_row);
        targetInput = findViewById(R.id.org_edit_target);
        renameRow = findViewById(R.id.org_edit_rename_row);
        templateInput = findViewById(R.id.org_edit_template);
        conflictSpinner = findViewById(R.id.org_edit_conflict);

        actionSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, ACTIONS));
        actionSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                updateConditionalRows();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        conflictSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, CONFLICTS));

        store = new OrganizerStore(this);
        String id = getIntent() != null ? getIntent().getStringExtra(EXTRA_RULE_ID) : null;
        OrganizerRule found = null;
        if (id != null) {
            for (OrganizerRule r : store.load()) {
                if (id.equals(r.id)) { found = r; break; }
            }
        }
        if (found == null) {
            editing = new OrganizerRule(OrganizerStore.newId(), "", "");
            isNew = true;
            setTitle(R.string.organizer_edit_new);
        } else {
            editing = found.copy();
            setTitle(R.string.organizer_edit_existing);
        }
        fillFrom(editing);
        updateConditionalRows();
    }

    private void fillFrom(OrganizerRule r) {
        nameInput.setText(r.name == null ? "" : r.name);
        sourceInput.setText(r.sourceDir == null ? "" : r.sourceDir);
        patternInput.setText(r.pattern == null ? "" : r.pattern);
        minSizeInput.setText(r.minSizeBytes > 0 ? String.valueOf(r.minSizeBytes) : "");
        daysInput.setText(r.modifiedWithinDays > 0 ? String.valueOf(r.modifiedWithinDays) : "");
        recursiveCheck.setChecked(r.recursive);
        targetInput.setText(r.targetDir == null ? "" : r.targetDir);
        templateInput.setText(r.renameTemplate == null ? "" : r.renameTemplate);
        actionSpinner.setSelection(Math.max(0, actionIndex(r.action)));
        conflictSpinner.setSelection(Math.max(0, conflictIndex(r.conflict)));
    }

    private void updateConditionalRows() {
        String action = (String) actionSpinner.getSelectedItem();
        boolean target = "MOVE".equals(action) || "COPY".equals(action);
        boolean rename = "RENAME".equals(action);
        targetRow.setVisibility(target ? View.VISIBLE : View.GONE);
        renameRow.setVisibility(rename ? View.VISIBLE : View.GONE);
        conflictSpinner.setEnabled(target || rename);
    }

    private static int actionIndex(OrganizerRule.Action a) {
        if (a == null) return 0;
        return switch (a) {
            case MOVE -> 0; case COPY -> 1; case RENAME -> 2; case DELETE -> 3;
        };
    }

    private static int conflictIndex(OrganizerRule.Conflict c) {
        if (c == null) return 0;
        return switch (c) {
            case SKIP -> 0; case AUTO_RENAME -> 1; case OVERWRITE -> 2;
        };
    }

    private boolean collectInto(OrganizerRule r) {
        String name = nameInput.getText().toString().trim();
        String source = sourceInput.getText().toString().trim();
        if (TextUtils.isEmpty(name)) {
            nameInput.setError(getString(R.string.organizer_need_name));
            return false;
        }
        if (TextUtils.isEmpty(source)) {
            sourceInput.setError(getString(R.string.organizer_need_source));
            return false;
        }
        r.name = name;
        r.sourceDir = source;
        r.pattern = patternInput.getText().toString().trim();
        r.minSizeBytes = parseLong(minSizeInput.getText().toString());
        r.modifiedWithinDays = parseInt(daysInput.getText().toString());
        r.recursive = recursiveCheck.isChecked();
        r.action = OrganizerRule.Action.valueOf((String) actionSpinner.getSelectedItem());
        r.conflict = OrganizerRule.Conflict.valueOf((String) conflictSpinner.getSelectedItem());
        if (r.needsTargetDir()) {
            String target = targetInput.getText().toString().trim();
            if (TextUtils.isEmpty(target)) {
                targetInput.setError(getString(R.string.organizer_need_target));
                return false;
            }
            r.targetDir = target;
        } else {
            r.targetDir = null;
        }
        if (r.action == OrganizerRule.Action.RENAME) {
            String tpl = templateInput.getText().toString().trim();
            if (TextUtils.isEmpty(tpl)) {
                templateInput.setError(getString(R.string.organizer_need_template));
                return false;
            }
            r.renameTemplate = tpl;
        } else {
            r.renameTemplate = null;
        }
        return true;
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private void save() {
        if (!collectInto(editing)) return;
        store.upsert(editing);
        setResult(RESULT_OK);
        finish();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_org_editor, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_org_save) {
            save();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
