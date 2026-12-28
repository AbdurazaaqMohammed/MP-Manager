package io.github.abdurazaaqmohammed.ui.organizer;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerRuleValidator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.feature.organizer.OrganizerStore;
import io.github.abdurazaaqmohammed.feature.organizer.OrganizerRule;
import io.github.abdurazaaqmohammed.feature.organizer.OrganizerExecutor;

/** Lists saved organization rules and lets the user add, edit, run or delete them. */
public final class OrganizerActivity extends BaseActivity {

    public static final String EXTRA_RULE_ID = "org_rule_id";

    private static final int MENU_HELP = 1;
    private static final String KEY_SCROLL = "org_list_scroll";

    private OrganizerStore store;
    private final List<OrganizerRule> rules = new ArrayList<>();
    private RuleAdapter adapter;
    private ListPageScaffold scaffold;
    private OrganizerRunDialog activeDialog;
    private ActivityResultLauncher<Intent> editLauncher;
    private boolean backupNotified;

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

        // Run-all used to live only in the toolbar overflow, where it was easy
        // to miss. It is now a first-class footer action next to "New rule".
        MaterialButton runAll = scaffold.addAction(
                getString(R.string.organizer_run_all), UiButtons.Variant.TONAL,
                v -> runAllRules());
        runAll.setContentDescription(getString(R.string.organizer_run_all));

        // "Run all" exists exactly once - the footer action above. The second
        // copy in the toolbar overflow is gone: two buttons for one command on
        // the same screen only made it unclear which one was the real one.
        Menu menu = scaffold.toolbar().getMenu();
        menu.add(Menu.NONE, MENU_HELP, Menu.NONE, R.string.organizer_help_title)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_HELP) {
                showHelp();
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
        if (store == null) return;
        reload();
        // A quarantined payload would otherwise look like "all my rules vanished".
        if (!backupNotified && store.hasBackup()) {
            backupNotified = true;
            feedback(getString(R.string.organizer_rules_backup_notice));
        }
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
        String action = rule.action == null ? null : rule.action.name();
        if (!ServiceLocator.get().organizerRuleValidator().isSourceDirValid(rule.sourceDir)) {
            feedback(getString(R.string.organizer_need_source));
            return;
        }
        if (!ServiceLocator.get().organizerRuleValidator().isTargetDirValid(action, rule.targetDir)) {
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
            public void onFinished(boolean stopped, int done, int failed, int skipped,
                                   boolean preview) {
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
        // Snapshot so the dialog always describes exactly what it will run,
        // even if the list reloads behind it.
        final List<OrganizerRule> snapshot = new ArrayList<>(rules);
        final int count = snapshot.size();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        View content = LayoutInflater.from(dialogContext)
                .inflate(R.layout.dialog_organizer_batch_confirm, null, false);
        final TextView summary = content.findViewById(R.id.org_batch_summary);
        final RecyclerView listView = content.findViewById(R.id.org_batch_list);
        FrameLayout toggleSlot = content.findViewById(R.id.org_batch_toggle_slot);
        listView.setLayoutManager(new LinearLayoutManager(dialogContext));

        final boolean[] checked = new boolean[count];
        for (int i = 0; i < count; i++) checked[i] = true;
        final BatchRowAdapter rowAdapter = new BatchRowAdapter(snapshot, checked);
        listView.setAdapter(rowAdapter);

        final MaterialButton toggle =
                UiButtons.create(dialogContext, R.string.organizer_batch_clear_all, UiButtons.Variant.TEXT);
        toggleSlot.addView(toggle);

        builder.setTitle(R.string.organizer_batch_confirm_title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_confirm_run, null);
        final AlertDialog dialog = builder.show();

        final Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final Runnable refresh = () -> {
            int selected = 0;
            for (boolean b : checked) {
                if (b) selected++;
            }
            summary.setText(getString(R.string.organizer_batch_summary, selected, count));
            boolean all = selected == count;
            toggle.setText(all ? R.string.organizer_batch_clear_all
                    : R.string.organizer_batch_select_all);
            if (positive != null) {
                positive.setEnabled(selected > 0);
                positive.setText(selected > 0
                        ? getString(R.string.organizer_batch_run_count, selected)
                        : getString(R.string.organizer_confirm_run));
            }
        };
        rowAdapter.onSelectionChanged = refresh;

        toggle.setOnClickListener(v -> {
            boolean selectAll = false;
            for (boolean b : checked) {
                if (!b) {
                    selectAll = true;
                    break;
                }
            }
            for (int i = 0; i < checked.length; i++) checked[i] = selectAll;
            rowAdapter.notifyDataSetChanged();
            refresh.run();
        });

        if (positive != null) {
            positive.setOnClickListener(v -> {
                List<OrganizerRule> selected = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    if (checked[i]) selected.add(snapshot.get(i));
                }
                if (selected.isEmpty()) {
                    feedback(getString(R.string.organizer_batch_none_selected));
                    return;
                }
                dialog.dismiss();
                OrganizerBatchDialog batch = new OrganizerBatchDialog(this, selected);
                activeBatchDialog = batch;
                batch.show();
            });
        }
        refresh.run();

        // The list is measured at its natural height first; only when it would
        // overflow do we clamp it, so short lists stay compact and long lists
        // can never cover the button bar.
        final View root = content;
        root.post(() -> {
            int maxList = (int) (getResources().getDisplayMetrics().heightPixels
                    * (isLandscape() ? 0.32f : 0.45f));
            if (listView.getHeight() > maxList) {
                ViewGroup.LayoutParams lp = listView.getLayoutParams();
                lp.height = maxList;
                listView.setLayoutParams(lp);
            }
            Window window = dialog.getWindow();
            if (window == null) {
                return;
            }
            View decor = window.getDecorView();
            int maxWindow = (int) (getResources().getDisplayMetrics().heightPixels
                    * (isLandscape() ? 0.7f : 0.85f));
            if (decor.getHeight() > maxWindow) {
                WindowManager.LayoutParams wlp = window.getAttributes();
                wlp.height = maxWindow;
                window.setAttributes(wlp);
            }
        });
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    /** Checkable rows for the run-all dialog; state lives in the caller's array. */
    private final class BatchRowAdapter extends RecyclerView.Adapter<BatchRowAdapter.VH> {
        private final List<OrganizerRule> source;
        private final boolean[] checked;
        Runnable onSelectionChanged;

        BatchRowAdapter(List<OrganizerRule> source, boolean[] checked) {
            this.source = source;
            this.checked = checked;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            MaterialCheckBox box = new MaterialCheckBox(ctx);
            box.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            int padH = UiButtons.dp(ctx, 10);
            int padV = UiButtons.dp(ctx, 6);
            box.setPadding(padH, padV, padH, padV);
            AppFont.applyTo(box);
            return new VH(box);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            h.box.setOnCheckedChangeListener(null);
            h.box.setText(batchLine(source.get(position), position + 1));
            h.box.setChecked(checked[position]);
            h.box.setOnCheckedChangeListener((v, isChecked) -> {
                int pos = h.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                checked[pos] = isChecked;
                if (onSelectionChanged != null) onSelectionChanged.run();
            });
        }

        @Override
        public int getItemCount() { return source.size(); }

        final class VH extends RecyclerView.ViewHolder {
            final MaterialCheckBox box;

            VH(MaterialCheckBox box) {
                super(box);
                this.box = box;
            }
        }
    }

    /** Two-line recap of what a rule will do, used in the run-all dialog. */
    private CharSequence batchLine(OrganizerRule r, int index) {
        String action = actionDisplayName(r.action);
        String from = r.sourceDir == null || r.sourceDir.trim().isEmpty() ? "-" : r.sourceDir;
        StringBuilder line = new StringBuilder();
        if (r.action == OrganizerRule.Action.DELETE) {
            line.append(getString(r.trashOnDelete
                            ? R.string.organizer_batch_summary_trash
                            : R.string.organizer_batch_summary_delete,
                    index, r.name, action, from));
        } else if (r.action == OrganizerRule.Action.RENAME) {
            String template = r.renameTemplate == null || r.renameTemplate.trim().isEmpty()
                    ? "{name}_{index}.{ext}" : r.renameTemplate;
            line.append(getString(R.string.organizer_batch_summary_rename,
                    index, r.name, action, from, template));
        } else {
            String to = r.targetDir == null || r.targetDir.trim().isEmpty() ? from : r.targetDir;
            line.append(getString(R.string.organizer_batch_summary_line,
                    index, r.name, action, from, to));
        }
        if (r.usesConflict()) {
            line.append('\n').append(getString(R.string.organizer_batch_summary_conflict,
                    conflictDisplayName(r.conflict)));
        }
        return line.toString();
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

    private static final int MAX_CHIPS = 6;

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
            Context ctx = h.itemView.getContext();
            h.name.setText(rule.name);
            h.path.setText(pathLine(rule));

            // Accent comes from the theme so dark mode and custom themes stay
            // consistent; destructive rules read red, renames stay neutral.
            int accent = accentColor(h.itemView, rule.action);
            h.badge.setText(actionDisplayName(rule.action));
            h.badge.setTextColor(accent);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(UiButtons.dp(ctx, 6));
            badgeBg.setColor(withAlpha(accent, 0.14f));
            h.badge.setBackground(badgeBg);

            bindChips(h.chips, h.chipScroll, rule);
            h.run.setOnClickListener(v -> runRule(rule));
            h.more.setOnClickListener(v -> showCardMenu(v, rule));
            // Tapping the card edits the rule. The overflow keeps the same
            // command, and the old long-press-to-duplicate shortcut is gone so
            // no gesture hides a second, differently-named entry point.
            h.itemView.setOnClickListener(v -> openEditor(rule));
        }

        @Override
        public int getItemCount() { return rules.size(); }

        final class VH extends RecyclerView.ViewHolder {
            final TextView badge;
            final TextView name;
            final TextView path;
            final LinearLayout chips;
            final View chipScroll;
            final MaterialButton run;
            final ImageButton more;

            VH(View itemView) {
                super(itemView);
                badge = itemView.findViewById(R.id.org_item_badge);
                name = itemView.findViewById(R.id.org_item_name);
                path = itemView.findViewById(R.id.org_item_path);
                chips = itemView.findViewById(R.id.org_item_chips);
                chipScroll = itemView.findViewById(R.id.org_item_chip_scroll);
                more = itemView.findViewById(R.id.org_item_more);
                FrameLayout slot = itemView.findViewById(R.id.org_item_run_slot);
                run = UiButtons.create(itemView.getContext(),
                        R.string.organizer_run, UiButtons.Variant.TONAL);
                slot.addView(run);
            }
        }
    }

    /** One-line source/destination summary; RENAME shows its template instead. */
    private CharSequence pathLine(OrganizerRule rule) {
        String source = rule.sourceDir == null || rule.sourceDir.trim().isEmpty()
                ? getString(R.string.organizer_rule_no_source) : rule.sourceDir.trim();
        if (rule.action == OrganizerRule.Action.RENAME) {
            String template = rule.renameTemplate == null || rule.renameTemplate.trim().isEmpty()
                    ? "{name}_{index}.{ext}" : rule.renameTemplate.trim();
            return getString(R.string.organizer_rule_path_rename, source, template);
        }
        if (rule.needsTargetDir()) {
            String target = rule.targetDir == null || rule.targetDir.trim().isEmpty()
                    ? getString(R.string.organizer_rule_no_target) : rule.targetDir.trim();
            return getString(R.string.organizer_rule_path, source, target);
        }
        return source;
    }

    /**
     * At most {@link #MAX_CHIPS} condition chips. Long pattern lists shrink to
     * one ellipsised chip instead of wrapping the card to three lines.
     */
    private void bindChips(LinearLayout container, View chipScroll, OrganizerRule rule) {
        container.removeAllViews();
        int added = 0;
        if (rule.category != null && rule.category != OrganizerRule.Category.ALL && added < MAX_CHIPS) {
            addChip(container, categoryDisplayName(rule.category));
            added++;
        }
        if (rule.keyword != null && !rule.keyword.trim().isEmpty() && added < MAX_CHIPS) {
            addChip(container, getString(R.string.organizer_chip_keyword, rule.keyword.trim()));
            added++;
        }
        if (rule.excludeKeyword != null && !rule.excludeKeyword.trim().isEmpty()
                && added < MAX_CHIPS) {
            addChip(container, getString(R.string.organizer_chip_exclude_keyword,
                    rule.excludeKeyword.trim()));
            added++;
        }
        if (rule.pattern != null && !rule.pattern.trim().isEmpty() && added < MAX_CHIPS) {
            addChip(container, rule.pattern.trim());
            added++;
        }
        if (rule.minSizeBytes > 0 && added < MAX_CHIPS) {
            addChip(container, getString(R.string.organizer_chip_size,
                    Formatter.formatFileSize(this, rule.minSizeBytes)));
            added++;
        }
        if (rule.modifiedWithinDays > 0 && added < MAX_CHIPS) {
            addChip(container, getString(R.string.organizer_chip_days, rule.modifiedWithinDays));
            added++;
        }
        if (rule.recursive && added < MAX_CHIPS) {
            addChip(container, getString(R.string.organizer_chip_recursive));
            added++;
        }
        chipScroll.setVisibility(added == 0 ? View.GONE : View.VISIBLE);
    }

    private void addChip(LinearLayout container, CharSequence text) {
        Context ctx = container.getContext();
        TextView chip = new TextView(ctx);
        chip.setText(text);
        chip.setTextSize(11f);
        chip.setMaxLines(1);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setTextColor(MaterialColors.getColor(container,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiButtons.dp(ctx, 6));
        bg.setColor(MaterialColors.getColor(container,
                com.google.android.material.R.attr.colorSurfaceVariant));
        chip.setBackground(bg);
        int padH = UiButtons.dp(ctx, 6);
        int padV = UiButtons.dp(ctx, 3);
        chip.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(UiButtons.dp(ctx, 6));
        container.addView(chip, lp);
    }

    private int accentColor(View v, OrganizerRule.Action a) {
        if (a == OrganizerRule.Action.DELETE) {
            return MaterialColors.getColor(v, com.google.android.material.R.attr.colorError);
        }
        if (a == OrganizerRule.Action.RENAME) {
            return MaterialColors.getColor(v,
                    com.google.android.material.R.attr.colorOnSurfaceVariant);
        }
        Context ctx = v.getContext();
        // Move and copy both leave the source alone, so they sit on the same
        // blue axis and differ only by shade: light blue for the move that
        // clears the folder, deep blue for the copy that keeps it. Delete
        // stays red.
        if (a == OrganizerRule.Action.MOVE) {
            return ContextCompat.getColor(ctx, R.color.org_accent_move);
        }
        if (a == OrganizerRule.Action.COPY) {
            return ContextCompat.getColor(ctx, R.color.org_accent_copy);
        }
        return MaterialColors.getColor(v, com.google.android.material.R.attr.colorPrimary);
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(alpha * 255f) << 24);
    }

    private String categoryDisplayName(OrganizerRule.Category c) {
        return switch (c) {
            case IMAGE -> getString(R.string.org_category_image);
            case VIDEO -> getString(R.string.org_category_video);
            case AUDIO -> getString(R.string.org_category_audio);
            case DOCUMENT -> getString(R.string.org_category_document);
            case ARCHIVE -> getString(R.string.org_category_archive);
            case APK -> getString(R.string.org_category_apk);
            case ALL -> getString(R.string.org_category_all);
        };
    }

    /** Edit / duplicate / delete live behind one overflow anchor per card. */
    private void showCardMenu(View anchor, OrganizerRule rule) {
        PopupMenus.show(anchor, menu -> new MenuInflater(anchor.getContext())
                .inflate(R.menu.menu_organizer_card, menu), item -> {
            int id = item.getItemId();
            if (id == R.id.org_card_edit) {
                openEditor(rule);
                return true;
            }
            if (id == R.id.org_card_duplicate) {
                confirmDuplicate(rule);
                return true;
            }
            if (id == R.id.org_card_delete) {
                confirmDelete(rule);
                return true;
            }
            return false;
        });
    }
}
