package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import java.util.ArrayList;
import java.util.List;

/** Lists saved organization rules and lets the user add, edit, run or delete them. */
public final class OrganizerActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = "org_rule_id";

    private static final int MENU_HELP = 1;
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
        menu.add(Menu.NONE, MENU_HELP, Menu.NONE, R.string.organizer_help_title)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == MENU_HELP) {
                showHelp();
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
        // RENAME needs no template check: an empty template falls back to the
        // safe default {name}_{index}.{ext} in OrganizerRule.renameFor().
        OrganizerRunDialog dialog = new OrganizerRunDialog(this, rule.name);
        activeDialog = dialog;
        dialog.show();
        OrganizerExecutor executor = new OrganizerExecutor(this, rule, new OrganizerExecutor.Callback() {
            @Override
            public void onLog(String message) {
                // preview() only logs here on a scan failure (permissions,
                // unreadable path). Surface it instead of silently showing a
                // misleading "No matching files" — the batch path already does.
                dialog.onPreviewError(message);
            }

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

    /** Long-press a rule: duplicate it into a new, independent rule. */
    private void confirmDuplicate(OrganizerRule rule) {
        BaseDialog.builder(this)
                .setTitle(R.string.organizer_duplicate)
                .setMessage(getString(R.string.organizer_duplicate_msg, rule.name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_duplicate, (d, w) -> {
                    OrganizerRule copy = rule.copy();
                    copy.id = OrganizerStore.newId();
                    copy.name = getString(R.string.organizer_copy_name, rule.name);
                    store.upsert(copy);
                    reload();
                    feedback(getString(R.string.organizer_duplicate_done, copy.name));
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

    private void runAllRules() {
        if (rules.isEmpty()) {
            feedback(getString(R.string.organizer_empty));
            return;
        }
        // Checkable confirmation (issue #2/#5): show each rule's exact action
        // and let the user uncheck the ones to skip. All checked by default,
        // preserving the previous "run all" behaviour when nothing is changed.
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        // Build dialog widgets with the builder context so the dialog overlay
        // theme is inherited (UI_STANDARD §4).
        Context dialogContext = builder.getContext();
        LinearLayout list = new LinearLayout(dialogContext);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 12);
        list.setPadding(pad, pad, pad, pad);
        final MaterialCheckBox[] checks = new MaterialCheckBox[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            OrganizerRule r = rules.get(i);
            String action = actionDisplayName(r.action);
            String from = r.sourceDir == null ? "-" : r.sourceDir;
            StringBuilder line = new StringBuilder();
            if (r.action == OrganizerRule.Action.DELETE) {
                line.append(getString(R.string.organizer_batch_summary_delete,
                        i + 1, r.name, action, from));
            } else if (r.action == OrganizerRule.Action.RENAME) {
                // RENAME has no destination folder: files stay in the source
                // folder. Show that folder and the exact template instead of
                // the misleading "from X to X".
                String folder = from;
                String template = r.renameTemplate == null || r.renameTemplate.trim().isEmpty()
                        ? "{name}_{index}.{ext}" : r.renameTemplate;
                line.append(getString(R.string.organizer_batch_summary_rename,
                        i + 1, r.name, action, folder, template));
            } else {
                String to = r.targetDir == null || r.targetDir.trim().isEmpty()
                        ? from : r.targetDir;
                line.append(getString(R.string.organizer_batch_summary_line,
                        i + 1, r.name, action, from, to));
            }
            // DELETE has no conflict policy; everything else does.
            if (r.action != OrganizerRule.Action.DELETE) {
                line.append('\n').append(getString(R.string.organizer_batch_summary_conflict,
                        conflictDisplayName(r.conflict)));
            }
            MaterialCheckBox cb = new MaterialCheckBox(dialogContext);
            cb.setChecked(true);
            cb.setText(line.toString());
            AppFont.applyTo(cb);
            checks[i] = cb;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = UiButtons.dp(dialogContext, 8);
            list.addView(cb, lp);
        }
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        // Cap the list height so the confirm button can never be pushed off
        // screen when many rules are checked — otherwise the dialog looked
        // like it had no "Run now" button at all.
        int maxListHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.45f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, maxListHeight));

        builder.setTitle(R.string.organizer_batch_confirm_title)
                .setMessage(R.string.organizer_batch_select_hint)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_confirm_run, (d, w) -> {
                    List<OrganizerRule> selected = new ArrayList<>();
                    for (int i = 0; i < rules.size(); i++) {
                        if (checks[i].isChecked()) selected.add(rules.get(i));
                    }
                    if (selected.isEmpty()) {
                        feedback(getString(R.string.organizer_batch_none_selected));
                        return;
                    }
                    OrganizerBatchDialog dialog =
                            new OrganizerBatchDialog(this, selected);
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

    private String conflictDisplayName(OrganizerRule.Conflict c) {
        if (c == null) return getString(R.string.organizer_conflict_skip);
        return switch (c) {
            case SKIP -> getString(R.string.organizer_conflict_skip);
            case OVERWRITE -> getString(R.string.organizer_conflict_overwrite);
            case AUTO_RENAME -> getString(R.string.organizer_conflict_auto_rename);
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
            h.itemView.setOnLongClickListener(v -> {
                confirmDuplicate(rule);
                return true;
            });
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
