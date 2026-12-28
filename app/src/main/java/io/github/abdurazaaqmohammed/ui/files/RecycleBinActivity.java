package io.github.abdurazaaqmohammed.ui.files;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinDeleteProgress;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinItem;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRepositoryPort;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRestoreResult;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinSizeStats;
import io.github.abdurazaaqmohammed.feature.files.RecycleBinEntryAdapter;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Full-screen Recycle Bin page with search, sort, multi-select, restore, and delete actions.
 */
public class RecycleBinActivity extends BaseActivity {

    public static final String EXTRA_JUMP_FILENAME = "jump_filename";
    public static final String EXTRA_CHANGED = "bin_changed";

    private static final int SORT_DELETION_TIME = 0;
    private static final int SORT_MODIFIED_TIME = 1;
    private static final int SORT_NAME = 2;

    private final List<RecycleBin.Entry> allEntries = new ArrayList<>();
    private final List<RecycleBin.Entry> filteredEntries = new ArrayList<>();
    private final Set<String> selectedPaths = new HashSet<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    private ListPageScaffold scaffold;
    private MaterialToolbar toolbar;
    private ImageButton searchBtn;
    private ImageButton selectToggleBtn;
    private ImageButton sortBtn;
    private TextInputLayout searchField;
    private EditText searchInput;
    private RecycleBinEntryAdapter adapter;
    private ResponsiveButtonBar actionBar;

    private int sortMode = SORT_DELETION_TIME;
    private boolean searchVisible;
    private boolean changed;
    private boolean loading = true;
    private String currentQuery = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        scaffold = ListPageScaffold.bind(this, getString(R.string.recycle_bin));
        toolbar = scaffold.toolbar();
        toolbar.setBackgroundResource(R.drawable.bg_top_bar_surface);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationIconTint(scaffold.onSurfaceColor());
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> handleBack());

        installToolbarActions();
        installSearchHeader();
        configureEmptyState();
        configureList();
        configureActionBar();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBack();
            }
        });

        updateChrome();
        reloadEntries();
    }

    private void installToolbarActions() {
        LinearLayout actionsBox = new LinearLayout(this);
        actionsBox.setOrientation(LinearLayout.HORIZONTAL);
        actionsBox.setGravity(Gravity.CENTER_VERTICAL);

        int onSurface = scaffold.onSurfaceColor();
        searchBtn = createToolbarIconButton(R.drawable.baseline_search_24,
                getString(R.string.filter), onSurface);
        searchBtn.setOnClickListener(v -> toggleSearch());

        selectToggleBtn = createToolbarIconButton(R.drawable.baseline_select_all_24,
                getString(R.string.menu_select_all), onSurface);
        selectToggleBtn.setOnClickListener(v -> toggleSelectAll());
        selectToggleBtn.setOnLongClickListener(v -> {
            if (filteredEntries.isEmpty()) return false;
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            invertSelection();
            MpFeedback.show(this, getString(R.string.invert_selection), null);
            return true;
        });

        sortBtn = createToolbarIconButton(R.drawable.baseline_sort_24,
                getString(R.string.sort_by), onSurface);
        sortBtn.setOnClickListener(v -> showSortMenu());

        actionsBox.addView(searchBtn);
        actionsBox.addView(selectToggleBtn);
        actionsBox.addView(sortBtn);

        MaterialToolbar.LayoutParams lp = new MaterialToolbar.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);
        lp.setMarginEnd(UiButtons.dp(this, 4));
        toolbar.addView(actionsBox, lp);
    }

    private ImageButton createToolbarIconButton(@DrawableRes int iconRes,
                                                CharSequence contentDescription,
                                                int tintColor) {
        int size = UiButtons.dp(this, 48);
        int pad = UiButtons.dp(this, 12);
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconRes);
        button.setContentDescription(contentDescription);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(pad, pad, pad, pad);
        button.setMinimumWidth(size);
        button.setMinimumHeight(size);
        TypedValue outValue = new TypedValue();
        getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, outValue, true);
        button.setBackgroundResource(outValue.resourceId);
        ImageViewCompat.setImageTintList(button, ColorStateList.valueOf(tintColor));
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return button;
    }

    private void installSearchHeader() {
        searchField = MpFields.searchField(this, getString(R.string.filter), null);
        searchInput = searchField.getEditText();
        if (searchInput != null) {
            searchInput.setSingleLine(true);
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    currentQuery = s != null ? s.toString() : "";
                    applyFilterAndSort();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
        }
        LinearLayout header = scaffold.header();
        header.setPaddingRelative(
                UiButtons.dp(this, 16),
                UiButtons.dp(this, 8),
                UiButtons.dp(this, 16),
                UiButtons.dp(this, 4));
        header.addView(searchField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.setVisibility(View.GONE);
    }

    private void configureEmptyState() {
        TextView emptyView = scaffold.emptyView();
        int iconSize = UiButtons.dp(this, 56);
        int tint = ColorUtils.setAlphaComponent(
                MaterialColors.getColor(this,
                        com.google.android.material.R.attr.colorOnSurfaceVariant,
                        scaffold.onSurfaceColor()),
                140);
        Drawable dustbin = ContextCompat.getDrawable(this, R.drawable.ic_dustbin);
        if (dustbin != null) {
            dustbin = dustbin.mutate();
            dustbin.setBounds(0, 0, iconSize, iconSize);
            dustbin.setTint(tint);
            emptyView.setCompoundDrawablesRelative(null, dustbin, null, null);
            emptyView.setCompoundDrawablePadding(UiButtons.dp(this, 16));
        }
        TextViewCompat.setTextAppearance(emptyView, R.style.TextAppearance_MPManager_BodyMedium);
        emptyView.setText(getString(R.string.recycle_bin_empty));
        AppFont.applyTo(emptyView);
    }

    private void configureList() {
        RecyclerView list = scaffold.list();
        int side = UiButtons.dp(this, 16);
        list.setPaddingRelative(side, UiButtons.dp(this, 8), side, UiButtons.dp(this, 16));
        list.setClipToPadding(false);
        adapter = new RecycleBinEntryAdapter(
                this,
                filteredEntries,
                selectedPaths,
                dateFormat,
                com.google.android.material.R.attr.colorSurfaceContainer,
                new RecycleBinEntryAdapter.Callback() {
                    @Override
                    public void onEntryClick(RecycleBin.Entry entry, String key) {
                        if (!selectedPaths.isEmpty()) {
                            toggleEntrySelection(key);
                        } else {
                            showItemActions(entry);
                        }
                    }

                    @Override
                    public void onEntryLongClick(RecycleBin.Entry entry, String key) {
                        toggleEntrySelection(key);
                    }
                });
        list.setAdapter(adapter);
    }

    private void toggleEntrySelection(String key) {
        if (!selectedPaths.add(key)) {
            selectedPaths.remove(key);
        }
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void configureActionBar() {
        actionBar = scaffold.actions();
        actionBar.setBackgroundResource(R.drawable.bg_bottom_bar_surface);
        int side = UiButtons.dp(this, 16);
        int vert = UiButtons.dp(this, 10);
        actionBar.setPaddingRelative(side, vert, side, vert);
        actionBar.setVisibility(View.GONE);
    }

    private void toggleSearch() {
        searchVisible = !searchVisible;
        scaffold.header().setVisibility(searchVisible ? View.VISIBLE : View.GONE);
        if (searchVisible && searchInput != null) {
            searchInput.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        } else {
            hideKeyboard();
            if (searchInput != null && !TextUtils.isEmpty(searchInput.getText())) {
                searchInput.setText("");
            }
        }
    }

    private void hideKeyboard() {
        if (searchInput == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        searchInput.clearFocus();
    }

    private void handleBack() {
        if (!selectedPaths.isEmpty()) {
            selectedPaths.clear();
            adapter.notifyDataSetChanged();
            updateChrome();
            return;
        }
        if (searchVisible) {
            toggleSearch();
            return;
        }
        finishWithResult(null);
    }

    private void finishWithResult(@Nullable String jumpFilename) {
        Intent data = new Intent();
        data.putExtra(EXTRA_CHANGED, changed);
        if (jumpFilename != null && !jumpFilename.isEmpty()) {
            data.putExtra(EXTRA_JUMP_FILENAME, jumpFilename);
        }
        setResult(changed || (jumpFilename != null && !jumpFilename.isEmpty())
                ? RESULT_OK : RESULT_CANCELED, data);
        finish();
    }

    private void showSortMenu() {
        PopupMenus.show(sortBtn, menu -> {
            menu.add(0, SORT_DELETION_TIME, 0, getString(R.string.sort_by_deletion_time))
                    .setCheckable(true).setChecked(sortMode == SORT_DELETION_TIME);
            menu.add(0, SORT_MODIFIED_TIME, 1, getString(R.string.sort_by_modified_time))
                    .setCheckable(true).setChecked(sortMode == SORT_MODIFIED_TIME);
            menu.add(0, SORT_NAME, 2, getString(R.string.sort_by_name))
                    .setCheckable(true).setChecked(sortMode == SORT_NAME);
            menu.setGroupCheckable(0, true, true);
        }, item -> {
            sortMode = item.getItemId();
            applyFilterAndSort();
            return true;
        });
    }

    private void toggleSelectAll() {
        if (filteredEntries.isEmpty()) return;
        Haptics.perform(selectToggleBtn, Haptics.Event.SELECTION);
        if (!selectedPaths.isEmpty()) {
            selectedPaths.clear();
        } else {
            for (RecycleBin.Entry entry : filteredEntries) {
                selectedPaths.add(RecycleBinEntryAdapter.entryKey(entry));
            }
        }
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void invertSelection() {
        for (RecycleBin.Entry entry : filteredEntries) {
            String key = RecycleBinEntryAdapter.entryKey(entry);
            if (!selectedPaths.add(key)) {
                selectedPaths.remove(key);
            }
        }
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void reloadEntries() {
        loading = true;
        AppExecutors.io().execute(() -> {
            List<RecycleBinItem> items = ServiceLocator.get().recycleBinRepository().listItems();
            List<RecycleBin.Entry> loaded = toEntries(items);
            AppExecutors.runOnUiIfAlive(this, () -> {
                loading = false;
                allEntries.clear();
                allEntries.addAll(loaded);
                pruneMissingSelection();
                applyFilterAndSort();
            });
        });
    }

    private void pruneMissingSelection() {
        if (selectedPaths.isEmpty()) return;
        Set<String> present = new HashSet<>(allEntries.size());
        for (RecycleBin.Entry e : allEntries) {
            present.add(RecycleBinEntryAdapter.entryKey(e));
        }
        selectedPaths.retainAll(present);
    }

    private void applyFilterAndSort() {
        filteredEntries.clear();
        String q = currentQuery.trim().toLowerCase(Locale.ROOT);
        for (RecycleBin.Entry entry : allEntries) {
            boolean matches = q.isEmpty()
                    || entry.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || (entry.originPath != null
                    && entry.originPath.toLowerCase(Locale.ROOT).contains(q));
            if (matches) filteredEntries.add(entry);
        }
        Collections.sort(filteredEntries, (a, b) -> {
            if (sortMode == SORT_DELETION_TIME) {
                return Long.compare(b.deletedAt, a.deletedAt);
            } else if (sortMode == SORT_MODIFIED_TIME) {
                return Long.compare(b.lastModified, a.lastModified);
            } else {
                return a.displayName().compareToIgnoreCase(b.displayName());
            }
        });
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void updateChrome() {
        boolean selectionMode = !selectedPaths.isEmpty();
        if (selectionMode) {
            toolbar.setTitle(getString(R.string.selected_count, selectedPaths.size()));
            selectToggleBtn.setImageResource(R.drawable.ic_close);
            selectToggleBtn.setContentDescription(getString(R.string.select_none));
        } else {
            toolbar.setTitle(getString(R.string.recycle_bin) + " (" + filteredEntries.size() + ")");
            selectToggleBtn.setImageResource(R.drawable.baseline_select_all_24);
            selectToggleBtn.setContentDescription(getString(R.string.menu_select_all));
        }

        boolean hasFiltered = !filteredEntries.isEmpty();
        selectToggleBtn.setEnabled(hasFiltered);
        selectToggleBtn.setAlpha(hasFiltered ? 1f : 0.4f);

        boolean empty = filteredEntries.isEmpty();
        if (empty && !loading) {
            scaffold.emptyView().setText(allEntries.isEmpty()
                    ? R.string.recycle_bin_empty
                    : R.string.no_items_to_display);
            scaffold.emptyView().setVisibility(View.VISIBLE);
            scaffold.list().setVisibility(View.GONE);
        } else if (!empty) {
            scaffold.emptyView().setVisibility(View.GONE);
            scaffold.list().setVisibility(View.VISIBLE);
        } else {
            scaffold.emptyView().setVisibility(View.GONE);
            scaffold.list().setVisibility(View.GONE);
        }

        rebuildActionBar(selectionMode);
    }

    private void rebuildActionBar(boolean selectionMode) {
        actionBar.removeAllViews();
        if (allEntries.isEmpty()) {
            actionBar.setVisibility(View.GONE);
            return;
        }
        actionBar.setVisibility(View.VISIBLE);
        if (selectionMode) {
            MaterialButton restoreBtn = UiButtons.create(
                    this, getString(R.string.restore_all), 0, UiButtons.Variant.TONAL);
            restoreBtn.setOnClickListener(v -> restoreSelectedAsync());

            MaterialButton deleteBtn = UiButtons.create(
                    this, getString(R.string.delete_all), R.drawable.ic_dustbin,
                    UiButtons.Variant.OUTLINED);
            UiButtons.applyErrorStyle(deleteBtn, true);
            deleteBtn.setOnClickListener(v -> confirmDeleteSelected());

            actionBar.addView(restoreBtn);
            actionBar.addView(deleteBtn);
        } else {
            MaterialButton emptyBtn = UiButtons.create(
                    this, getString(R.string.empty_recycle_bin), R.drawable.ic_dustbin,
                    UiButtons.Variant.OUTLINED);
            UiButtons.applyErrorStyle(emptyBtn, true);
            emptyBtn.setOnClickListener(v -> confirmEmptyBin());
            actionBar.addView(emptyBtn, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private List<RecycleBin.Entry> selectedEntries() {
        List<RecycleBin.Entry> out = new ArrayList<>();
        for (RecycleBin.Entry entry : allEntries) {
            if (selectedPaths.contains(RecycleBinEntryAdapter.entryKey(entry))) {
                out.add(entry);
            }
        }
        return out;
    }

    private void restoreSelectedAsync() {
        List<RecycleBin.Entry> targets = selectedEntries();
        if (targets.isEmpty()) return;
        AppExecutors.io().execute(() -> {
            int count = ServiceLocator.get().recycleBinRepository().restoreAll(toItems(targets));
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (count > 0) changed = true;
                selectedPaths.clear();
                MpFeedback.show(this, getString(count > 0 ? R.string.restored : R.string.restore_failed), null);
                reloadEntries();
            });
        });
    }

    private void confirmEmptyBin() {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.empty_recycle_bin)
                .setMessage(R.string.empty_recycle_bin_confirm)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    List<RecycleBin.Entry> snapshot = new ArrayList<>(allEntries);
                    deleteEntriesAsync(this, snapshot, () -> {
                        changed = true;
                        selectedPaths.clear();
                        MpFeedback.show(this, getString(R.string.recycle_bin_emptied), null);
                        reloadEntries();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void confirmDeleteSelected() {
        List<RecycleBin.Entry> targets = selectedEntries();
        if (targets.isEmpty()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.delete_forever)
                .setMessage(getString(R.string.confirm_delete_f, targets.size() + " items"))
                .setPositiveButton(R.string.delete, (d, w) -> deleteEntriesAsync(this, targets, () -> {
                    changed = true;
                    selectedPaths.clear();
                    MpFeedback.show(this, getString(R.string.item_deleted), null);
                    reloadEntries();
                }))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void showItemActions(RecycleBin.Entry entry) {
        showItemActionsDialog(
                this,
                entry,
                dateFormat,
                () -> {
                    changed = true;
                    reloadEntries();
                },
                () -> {
                    changed = true;
                    reloadEntries();
                },
                this::finishWithResult);
    }

    public static void showItemActionsDialog(
            Activity host,
            RecycleBin.Entry entry,
            SimpleDateFormat dateFormat,
            Runnable onRestored,
            Runnable onDeleted,
            Consumer<String> onJump) {
        RecycleBinItem item = toItem(entry);
        String modStr = dateFormat.format(new Date(item.lastModified()));
        String delStr = dateFormat.format(new Date(item.deletedAt()));
        String reasonStr = "overwrite".equals(item.reason())
                ? host.getString(R.string.recycle_bin_reason_overwrite)
                : host.getString(R.string.recycle_bin_reason_delete);

        StringBuilder details = new StringBuilder();
        if (item.originPath() != null && !item.originPath().isEmpty()) {
            details.append(host.getString(R.string.deleted_from_x, item.originPath())).append("\n");
        }
        details.append(host.getString(R.string.status_label)).append(": ").append(reasonStr).append("\n");
        details.append(host.getString(R.string.show_last_updated)).append(": ").append(modStr).append("\n");
        details.append(host.getString(R.string.sort_by_deletion_time)).append(": ").append(delStr);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        int gutter = UiButtons.dp(dialogContext, 20);
        content.setPaddingRelative(gutter, UiButtons.dp(dialogContext, 8), gutter, 0);

        TextView detailText = new TextView(dialogContext);
        detailText.setText(details.toString());
        TextViewCompat.setTextAppearance(detailText, R.style.TextAppearance_MPManager_BodyMedium);
        detailText.setTextColor(MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(detailText);
        content.addView(detailText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog[] holder = new AlertDialog[1];
        boolean canRestore = item.originPath() != null && !item.originPath().isEmpty();
        if (canRestore) {
            MaterialButton jumpBtn = UiButtons.create(
                    dialogContext, host.getString(R.string.action_jump), 0, UiButtons.Variant.TONAL);
            LinearLayout.LayoutParams jumpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            jumpLp.topMargin = UiButtons.dp(dialogContext, 12);
            jumpBtn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onJump != null) onJump.accept(entry.file.getName());
            });
            content.addView(jumpBtn, jumpLp);
        }

        builder.setTitle(item.displayName())
                .setView(content)
                .setNeutralButton(R.string.delete, (d, w) -> {
                    d.dismiss();
                    deleteEntriesAsync(host, Collections.singletonList(entry), () -> {
                        MpFeedback.show(host, host.getString(R.string.item_deleted), null);
                        if (onDeleted != null) onDeleted.run();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null);

        if (canRestore) {
            builder.setPositiveButton(R.string.restore, (d, w) -> {
                d.dismiss();
                restoreSingleAsync(host, item, onRestored);
            });
        } else {
            builder.setPositiveButton(R.string.action_jump, (d, w) -> {
                d.dismiss();
                if (onJump != null) onJump.accept(entry.file.getName());
            });
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        holder[0] = dialog;
        applyChrome(dialog);
    }

    private static void restoreSingleAsync(Activity host, RecycleBinItem item, Runnable onRestored) {
        AppExecutors.io().execute(() -> {
            RecycleBinRepositoryPort repository = ServiceLocator.get().recycleBinRepository();
            RecycleBinRestoreResult result = repository.restore(item);
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (result != null) {
                    String dest = result.restoredFile() != null
                            ? result.restoredFile().getAbsolutePath() : item.originPath();
                    MpFeedback.show(host, host.getString(R.string.restore_to_x, dest), null);
                    if (onRestored != null) onRestored.run();
                } else {
                    MpFeedback.show(host, host.getString(R.string.restore_failed), null);
                }
            });
        });
    }

    public static void deleteEntriesAsync(Activity host, List<RecycleBin.Entry> targets, Runnable onDone) {
        if (targets == null || targets.isEmpty()) return;
        ProgressManager pm = new ProgressManager(host, false);
        pm.setText(host.getString(R.string.deleting));
        pm.setOperation(R.string.op_deleting);
        pm.setControllable(true);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                RecycleBinRepositoryPort repository = ServiceLocator.get().recycleBinRepository();
                List<RecycleBinItem> items = toItems(targets);
                RecycleBinSizeStats stats = repository.measureStats(items, pm.control());
                final int knownTotal = stats != null ? stats.knownTotalCount() : 0;
                if (knownTotal > 0) {
                    pm.setProgress(0, knownTotal);
                }
                final boolean entryProgress = repository.supportsEntryProgress();
                RecycleBinDeleteProgress progress = new RecycleBinDeleteProgress() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone, String currentItem) {
                        if (currentItem != null && !currentItem.isEmpty()) {
                            pm.setFile(currentItem);
                            pm.setPaths(currentItem, null);
                        }
                        if (entryProgress && knownTotal > 0) {
                            pm.setProgress(Math.min(filesDone, knownTotal), knownTotal);
                        }
                    }
                };
                pm.control().checkpoint();
                repository.deleteAll(items, progress, pm.control());
                if (knownTotal > 0) pm.setProgress(knownTotal, knownTotal);
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (onDone != null) onDone.run();
                });
            }
        });
        pm.bindFuture(future);
    }

    private static List<RecycleBin.Entry> toEntries(List<RecycleBinItem> items) {
        List<RecycleBin.Entry> out = new ArrayList<>();
        if (items == null) return out;
        for (RecycleBinItem item : items) {
            if (item == null) continue;
            File file = item.file();
            if (file == null && item.path() != null && !item.path().isEmpty()) {
                file = new File(item.path());
            }
            if (file != null) {
                out.add(new RecycleBin.Entry(file, item.originPath(), item.deletedAt(),
                        item.reason(), item.lastModified()));
            }
        }
        return out;
    }

    private static List<RecycleBinItem> toItems(List<RecycleBin.Entry> entries) {
        List<RecycleBinItem> out = new ArrayList<>();
        if (entries == null) return out;
        for (RecycleBin.Entry entry : entries) {
            if (entry != null) out.add(toItem(entry));
        }
        return out;
    }

    private static RecycleBinItem toItem(RecycleBin.Entry entry) {
        return new EntryItemView(entry);
    }

    private static final class EntryItemView implements RecycleBinItem {
        private final RecycleBin.Entry entry;

        EntryItemView(RecycleBin.Entry entry) {
            this.entry = entry;
        }

        @Override
        public File file() {
            return entry.file;
        }

        @Override
        public String path() {
            return entry.file != null ? entry.file.getAbsolutePath() : "";
        }

        @Override
        public String key() {
            return entry.file != null ? entry.file.getAbsolutePath() : displayName();
        }

        @Override
        public String displayName() {
            return entry.file != null ? entry.displayName() : "";
        }

        @Override
        public String originPath() {
            return entry.originPath;
        }

        @Override
        public long deletedAt() {
            return entry.deletedAt;
        }

        @Override
        public long lastModified() {
            return entry.lastModified;
        }

        @Override
        public String reason() {
            return entry.reason;
        }

        @Override
        public boolean isDirectory() {
            return entry.file != null && entry.file.isDirectory();
        }

        @Override
        public long size() {
            return entry.file != null && entry.file.isFile() ? entry.file.length() : -1L;
        }
    }

    private static void applyChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }
}
