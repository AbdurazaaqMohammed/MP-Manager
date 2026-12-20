package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

import java.util.ArrayList;
import java.util.List;

/** Lists saved organization rules and lets the user add, edit, run or delete them. */
public final class OrganizerActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = "org_rule_id";

    private static final int REQ_EDIT = 1001;

    private OrganizerStore store;
    private final List<OrganizerRule> rules = new ArrayList<>();
    private RuleAdapter adapter;
    private TextView emptyView;
    private OrganizerRunDialog activeDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_organizer);

        MaterialToolbar toolbar = findViewById(R.id.org_toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_org_help) {
                showHelp();
                return true;
            }
            return false;
        });

        emptyView = findViewById(R.id.org_empty);
        RecyclerView recycler = findViewById(R.id.org_recycler);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RuleAdapter();
        recycler.setAdapter(adapter);

        FloatingActionButton fab = findViewById(R.id.org_fab);
        fab.setOnClickListener(v -> openEditor(null));

        store = new OrganizerStore(this);
        reload();
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_org_list, menu);
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) reload();
    }

    private void reload() {
        rules.clear();
        rules.addAll(store.load());
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(rules.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openEditor(OrganizerRule rule) {
        Intent intent = new Intent(this, RuleEditorActivity.class);
        if (rule != null) intent.putExtra(EXTRA_RULE_ID, rule.id);
        startActivityForResult(intent, REQ_EDIT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EDIT && resultCode == RESULT_OK) reload();
    }

    private void runRule(OrganizerRule rule) {
        if (rule.sourceDir == null || rule.sourceDir.trim().isEmpty()) {
            Toast.makeText(this, R.string.organizer_need_source, Toast.LENGTH_SHORT).show();
            return;
        }
        if (rule.needsTargetDir() && (rule.targetDir == null || rule.targetDir.trim().isEmpty())) {
            Toast.makeText(this, R.string.organizer_need_target, Toast.LENGTH_SHORT).show();
            return;
        }
        if (rule.action == OrganizerRule.Action.RENAME
                && (rule.renameTemplate == null || rule.renameTemplate.trim().isEmpty())) {
            Toast.makeText(this, R.string.organizer_need_template, Toast.LENGTH_SHORT).show();
            return;
        }
        OrganizerRunDialog dialog = new OrganizerRunDialog(this, rule.name);
        activeDialog = dialog;
        dialog.show();
        OrganizerExecutor executor = new OrganizerExecutor(this, rule, new OrganizerExecutor.Callback() {
            @Override
            public void onLog(String message) { /* preview has no streaming logs */ }

            @Override
            public void onProgress(int done, int total) {}

            @Override
            public void onPlan(List<OrganizerExecutor.Plan> plans) {
                dialog.onPreview(plans, rule);
            }

            @Override
            public void onFinished(boolean stopped, int done, int failed, boolean preview) {
                // The dialog handles its own finish state during execution.
            }
        });
        dialog.attachPreviewExecutor(executor);
        executor.preview();
    }

    @Override
    protected void onDestroy() {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.release();
        }
        activeDialog = null;
        super.onDestroy();
    }

    private void confirmDelete(OrganizerRule rule) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.organizer_delete_title)
                .setMessage(getString(R.string.organizer_delete_msg, rule.name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_delete, (d, w) -> {
                    store.delete(rule.id);
                    reload();
                })
                .show();
    }

    private void showHelp() {
        BaseDialog.builder(this)
                .setTitle(R.string.organizer_help_title)
                .setMessage(R.string.organizer_help_msg)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private final class RuleAdapter extends RecyclerView.Adapter<RuleAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_organizer_rule, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            OrganizerRule rule = rules.get(position);
            h.name.setText(rule.name);
            h.summary.setText(getString(R.string.organizer_rule_summary,
                    OrganizerRule.actionLabel(rule.action), rule.sourceDir));
            h.actionIcon.setImageResource(iconFor(rule.action));
            h.run.setOnClickListener(v -> runRule(rule));
            h.edit.setOnClickListener(v -> openEditor(rule));
            h.delete.setOnClickListener(v -> confirmDelete(rule));
        }

        @Override
        public int getItemCount() { return rules.size(); }

        private int iconFor(OrganizerRule.Action a) {
            if (a == null) return R.drawable.folder_24px;
            return switch (a) {
                case MOVE -> R.drawable.baseline_sort_24;
                case COPY -> R.drawable.folder_24px;
                case RENAME -> R.drawable.ic_tune_24;
                case DELETE -> R.drawable.baseline_delete_24;
            };
        }

        final class VH extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView summary;
            final ImageView actionIcon;
            final View run;
            final View edit;
            final View delete;

            VH(View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.org_item_name);
                summary = itemView.findViewById(R.id.org_item_summary);
                actionIcon = itemView.findViewById(R.id.org_item_icon);
                run = itemView.findViewById(R.id.org_item_run);
                edit = itemView.findViewById(R.id.org_item_edit);
                delete = itemView.findViewById(R.id.org_item_delete);
            }
        }
    }
}
