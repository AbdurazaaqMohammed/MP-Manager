package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import java.util.ArrayList;
import java.util.List;

/** Lists saved organization rules and lets the user add, edit, run or delete them. */
public final class OrganizerActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = "org_rule_id";

    private static final int MENU_HELP = 1;
    private static final int MENU_EXPORT = 2;
    private static final int MENU_IMPORT = 3;
    private static final int MENU_RUN_ALL = 4;
    private static final String KEY_SCROLL = "org_list_scroll";

    private OrganizerStore store;
    private final List<OrganizerRule> rules = new ArrayList<>();
    private RuleAdapter adapter;
    private ListPageScaffold scaffold;
    private OrganizerRunDialog activeDialog;
    private ActivityResultLauncher<Intent> editLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        scaffold = ListPageScaffold.bind(this, getString(R.string.organizer_title));
        scaffold.setEmptyText(getString(R.string.organizer_empty));
        adapter = new RuleAdapter();
        scaffold.list().setAdapter(adapter);

        editLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) reload();
                });

        MaterialButton newRule = scaffold.addAction(
                getString(R.string.organizer_new), UiButtons.Variant.PRIMARY,
                v -> openEditor(null));
        newRule.setContentDescription(getString(R.string.organizer_new));

        Menu menu = scaffold.toolbar().getMenu();
        menu.add(Menu.NONE, MENU_RUN_ALL, Menu.NONE, R.string.organizer_run_all)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_EXPORT, Menu.NONE, R.string.organizer_export)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_IMPORT, Menu.NONE, R.string.organizer_import)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_HELP, Menu.NONE, R.string.organizer_help_title)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == MENU_HELP) {
                showHelp();
                return true;
            } else if (id == MENU_EXPORT) {
                exportRules();
                return true;
            } else if (id == MENU_IMPORT) {
                importRules();
                return true;
            } else if (id == MENU_RUN_ALL) {
                runAllRules();
                return true;
            }
            return false;
        });

        store = new OrganizerStore(this);
        reload();
        if (savedInstanceState != null) {
            scaffold.restoreScrollState(savedInstanceState.getParcelable(KEY_SCROLL));
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scaffold != null) outState.putParcelable(KEY_SCROLL, scaffold.saveScrollState());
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
        boolean empty = rules.isEmpty();
        scaffold.emptyView().setVisibility(empty ? View.VISIBLE : View.GONE);
        scaffold.list().setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void openEditor(OrganizerRule rule) {
        Intent intent = new Intent(this, RuleEditorActivity.class);
        if (rule != null) intent.putExtra(EXTRA_RULE_ID, rule.id);
        editLauncher.launch(intent);
    }

    private void runRule(OrganizerRule rule) {
        if (rule.sourceDir == null || rule.sourceDir.trim().isEmpty()) {
            feedback(getString(R.string.organizer_need_source));
            return;
        }
        if (rule.needsTargetDir() && (rule.targetDir == null || rule.targetDir.trim().isEmpty())) {
            feedback(getString(R.string.organizer_need_target));
            return;
        }
        if (rule.action == OrganizerRule.Action.RENAME
                && (rule.renameTemplate == null || rule.renameTemplate.trim().isEmpty())) {
            feedback(getString(R.string.organizer_need_template));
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

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, scaffold == null ? null : scaffold.actions());
    }

    @Override
    protected void onDestroy() {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.release();
        }
        activeDialog = null;
        if (activeBatchDialog != null && activeBatchDialog.isShowing()) {
            activeBatchDialog.release();
        }
        activeBatchDialog = null;
        super.onDestroy();
    }

    private void confirmDelete(OrganizerRule rule) {
        BaseDialog.builder(this)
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

    private void exportRules() {
        String json = store.exportJson();
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("organizer_rules", json));
            feedback(getString(R.string.organizer_export_done, rules.size()));
        } catch (Throwable t) {
            feedback(getString(R.string.organizer_export_fail));
        }
    }

    private void importRules() {
        EditText input = new EditText(this);
        input.setHint(R.string.organizer_import_hint);
        input.setSingleLine(false);
        input.setMinLines(4);
        input.setMaxLines(8);
        BaseDialog.builder(this)
                .setTitle(R.string.organizer_import)
                .setMessage(R.string.organizer_import_msg)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_import, (d, w) -> {
                    int n = store.importJson(input.getText().toString(), false);
                    reload();
                    feedback(getString(R.string.organizer_import_done, n));
                })
                .show();
    }

    private void runAllRules() {
        if (rules.isEmpty()) {
            feedback(getString(R.string.organizer_empty));
            return;
        }
        // Confirmation with an exact summary of what each rule will do (issue #2/#5)
        // so the chosen action can be verified before anything is executed.
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < rules.size(); i++) {
            OrganizerRule r = rules.get(i);
            String action = actionDisplayName(r.action);
            String from = r.sourceDir == null ? "-" : r.sourceDir;
            if (i > 0) summary.append('\n');
            if (r.action == OrganizerRule.Action.DELETE) {
                summary.append(getString(R.string.organizer_batch_summary_delete,
                        i + 1, r.name, action, from));
            } else {
                String to = r.targetDir == null || r.targetDir.trim().isEmpty()
                        ? from : r.targetDir;
                summary.append(getString(R.string.organizer_batch_summary_line,
                        i + 1, r.name, action, from, to));
            }
        }
        BaseDialog.builder(this)
                .setTitle(R.string.organizer_batch_confirm_title)
                .setMessage(getString(R.string.organizer_batch_confirm_msg, summary.toString()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_confirm_run, (d, w) -> {
                    OrganizerBatchDialog dialog =
                            new OrganizerBatchDialog(this, new ArrayList<>(rules));
                    activeBatchDialog = dialog;
                    dialog.show();
                })
                .show();
    }

    private String actionDisplayName(OrganizerRule.Action a) {
        if (a == null) return getString(R.string.organizer_action_move);
        return switch (a) {
            case MOVE -> getString(R.string.organizer_action_move);
            case COPY -> getString(R.string.organizer_action_copy);
            case RENAME -> getString(R.string.organizer_action_rename);
            case DELETE -> getString(R.string.organizer_action_delete);
        };
    }

    private OrganizerBatchDialog activeBatchDialog;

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
                    actionDisplayName(rule.action), rule.sourceDir));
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
