package io.github.abdurazaaqmohammed.ui.files;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.feature.files.RecycleBinEntryAdapter;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Floating Material 3 dialog alternative to RecycleBinActivity.
 */
public final class RecycleBinDialog {

    private static final int SORT_DELETION_TIME = 0;
    private static final int SORT_MODIFIED_TIME = 1;
    private static final int SORT_NAME = 2;

    private final Activity activity;
    private final Consumer<String> onJump;
    private final Runnable onChanged;
    private final Context dialogContext;
    private final AlertDialog dialog;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    private final List<RecycleBin.Entry> allEntries = new ArrayList<>();
    private final List<RecycleBin.Entry> filteredEntries = new ArrayList<>();
    private final Set<String> selectedPaths = new HashSet<>();

    private final TextView titleView;
    private final TextView subtitleView;
    private final ImageButton searchBtn;
    private final ImageButton selectBtn;
    private final ImageButton sortBtn;
    private final FrameLayout searchHost;
    private final EditText searchInput;
    private final LinearLayout emptyState;
    private final TextView emptyText;
    private final RecyclerView listView;
    private final RecycleBinEntryAdapter adapter;
    private final ResponsiveButtonBar footer;

    private int sortMode = SORT_DELETION_TIME;
    private boolean searchVisible;
    private boolean loading = true;
    private String currentQuery = "";

    private RecycleBinDialog(Activity activity, Consumer<String> onJump, Runnable onChanged) {
        this.activity = activity;
        this.onJump = onJump;
        this.onChanged = onChanged;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        this.dialogContext = builder.getContext();
        View root = BaseDialog.inflate(dialogContext, R.layout.dialog_recycle_bin);

        titleView = root.findViewById(R.id.recycleBinDialogTitle);
        subtitleView = root.findViewById(R.id.recycleBinDialogSubtitle);
        searchBtn = root.findViewById(R.id.recycleBinSearchBtn);
        selectBtn = root.findViewById(R.id.recycleBinSelectBtn);
        sortBtn = root.findViewById(R.id.recycleBinSortBtn);
        searchHost = root.findViewById(R.id.recycleBinSearchHost);
        FrameLayout body = root.findViewById(R.id.recycleBinBody);
        emptyState = root.findViewById(R.id.recycleBinEmptyState);
        emptyText = root.findViewById(R.id.recycleBinEmptyText);
        footer = root.findViewById(R.id.recycleBinFooter);

        AppFont.applyTo(titleView);
        AppFont.applyTo(subtitleView);
        AppFont.applyTo(emptyText);

        TextInputLayout searchField = MpFields.searchField(
                dialogContext, activity.getString(R.string.filter), null);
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
        searchHost.addView(searchField, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listView = new RecyclerView(dialogContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec, KeyboardUtil.boundedHeightSpec(this, heightSpec, 0.52f));
            }
        };
        listView.setLayoutManager(new LinearLayoutManager(dialogContext));
        int side = UiButtons.dp(dialogContext, 16);
        listView.setPaddingRelative(side, UiButtons.dp(dialogContext, 10), side, UiButtons.dp(dialogContext, 6));
        listView.setClipToPadding(false);
        adapter = new RecycleBinEntryAdapter(
                dialogContext,
                filteredEntries,
                selectedPaths,
                dateFormat,
                com.google.android.material.R.attr.colorSurfaceContainerLow,
                new RecycleBinEntryAdapter.Callback() {
                    @Override
                    public void onEntryClick(RecycleBin.Entry entry, String key) {
                        if (!selectedPaths.isEmpty()) {
                            toggleEntrySelection(key);
                        } else {
                            RecycleBinActivity.showItemActionsDialog(
                                    activity,
                                    entry,
                                    dateFormat,
                                    () -> {
                                        notifyChanged();
                                        reloadEntries();
                                    },
                                    () -> {
                                        notifyChanged();
                                        reloadEntries();
                                    },
                                    fileName -> {
                                        dismiss();
                                        if (onJump != null) onJump.accept(fileName);
                                    });
                        }
                    }

                    @Override
                    public void onEntryLongClick(RecycleBin.Entry entry, String key) {
                        toggleEntrySelection(key);
                    }
                });
        listView.setAdapter(adapter);
        body.addView(listView, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        searchBtn.setOnClickListener(v -> toggleSearch());
        selectBtn.setOnClickListener(v -> toggleSelectAll());
        selectBtn.setOnLongClickListener(v -> {
            if (filteredEntries.isEmpty()) return false;
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            invertSelection();
            MpFeedback.show(activity, activity.getString(R.string.invert_selection), null);
            return true;
        });
        sortBtn.setOnClickListener(v -> showSortMenu());

        dialog = builder.setView(root).create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                if (!selectedPaths.isEmpty()) {
                    selectedPaths.clear();
                    adapter.notifyDataSetChanged();
                    updateChrome();
                    return true;
                }
                if (searchVisible) {
                    toggleSearch();
                    return true;
                }
            }
            return false;
        });
        dialog.setOnDismissListener(d -> hideKeyboard());
    }

    public static void show(Activity activity, Consumer<String> onJump, Runnable onChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        RecycleBinDialog instance = new RecycleBinDialog(activity, onJump, onChanged);
        instance.updateChrome();
        instance.dialog.show();
        instance.reloadEntries();
    }

    private void dismiss() {
        hideKeyboard();
        if (dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    private void notifyChanged() {
        if (onChanged != null) onChanged.run();
    }

    private void toggleSearch() {
        searchVisible = !searchVisible;
        searchHost.setVisibility(searchVisible ? View.VISIBLE : View.GONE);
        if (searchVisible && searchInput != null) {
            searchInput.requestFocus();
            InputMethodManager imm = (InputMethodManager) dialogContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        } else {
            hideKeyboard();
            if (searchInput != null && !TextUtils.isEmpty(searchInput.getText())) {
                searchInput.setText("");
            }
        }
        updateChrome();
    }

    private void hideKeyboard() {
        if (searchInput == null) return;
        InputMethodManager imm = (InputMethodManager) dialogContext.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        searchInput.clearFocus();
    }

    private void showSortMenu() {
        PopupMenus.show(sortBtn, menu -> {
            menu.add(0, SORT_DELETION_TIME, 0, activity.getString(R.string.sort_by_deletion_time))
                    .setCheckable(true).setChecked(sortMode == SORT_DELETION_TIME);
            menu.add(0, SORT_MODIFIED_TIME, 1, activity.getString(R.string.sort_by_modified_time))
                    .setCheckable(true).setChecked(sortMode == SORT_MODIFIED_TIME);
            menu.add(0, SORT_NAME, 2, activity.getString(R.string.sort_by_name))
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
        Haptics.perform(selectBtn, Haptics.Event.SELECTION);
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

    private void toggleEntrySelection(String key) {
        if (!selectedPaths.add(key)) {
            selectedPaths.remove(key);
        }
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void reloadEntries() {
        loading = true;
        AppExecutors.io().execute(() -> {
            List<RecycleBin.Entry> loaded = RecycleBin.entries(activity);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!dialog.isShowing()) return;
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
            titleView.setText(activity.getString(R.string.selected_count, selectedPaths.size()));
            subtitleView.setText(activity.getString(R.string.items, filteredEntries.size()));
            subtitleView.setVisibility(View.VISIBLE);
            selectBtn.setImageResource(R.drawable.ic_close);
            selectBtn.setContentDescription(activity.getString(R.string.select_none));
        } else {
            titleView.setText(R.string.recycle_bin);
            if (loading) {
                subtitleView.setText("");
                subtitleView.setVisibility(View.GONE);
            } else {
                subtitleView.setText(activity.getString(R.string.items, filteredEntries.size()));
                subtitleView.setVisibility(View.VISIBLE);
            }
            selectBtn.setImageResource(R.drawable.baseline_select_all_24);
            selectBtn.setContentDescription(activity.getString(R.string.menu_select_all));
        }

        boolean hasAny = !allEntries.isEmpty();
        boolean hasFiltered = !filteredEntries.isEmpty();
        setIconEnabled(searchBtn, hasAny || searchVisible);
        setIconEnabled(selectBtn, hasFiltered);
        setIconEnabled(sortBtn, hasAny);

        if (filteredEntries.isEmpty() && !loading) {
            emptyText.setText(hasAny ? R.string.no_items_to_display : R.string.recycle_bin_empty);
            emptyState.setVisibility(View.VISIBLE);
            listView.setVisibility(View.GONE);
        } else if (!filteredEntries.isEmpty()) {
            emptyState.setVisibility(View.GONE);
            listView.setVisibility(View.VISIBLE);
        } else {
            emptyState.setVisibility(View.GONE);
            listView.setVisibility(View.GONE);
        }

        rebuildFooter(selectionMode, hasAny);
    }

    private static void setIconEnabled(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.4f);
    }

    private void rebuildFooter(boolean selectionMode, boolean hasAny) {
        footer.removeAllViews();
        if (!hasAny) {
            footer.setAlignEnd(true);
            MaterialButton closeBtn = UiButtons.create(
                    dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
            closeBtn.setOnClickListener(v -> dismiss());
            AppFont.applyTo(closeBtn);
            footer.addView(closeBtn);
            return;
        }

        footer.setAlignEnd(false);
        if (selectionMode) {
            MaterialButton restoreBtn = UiButtons.create(
                    dialogContext, R.string.restore_all, R.drawable.ic_refresh, UiButtons.Variant.TONAL);
            restoreBtn.setOnClickListener(v -> restoreSelectedAsync());
            AppFont.applyTo(restoreBtn);

            MaterialButton deleteBtn = UiButtons.create(
                    dialogContext, R.string.delete_all, R.drawable.ic_dustbin, UiButtons.Variant.OUTLINED);
            UiButtons.applyErrorStyle(deleteBtn, true);
            deleteBtn.setOnClickListener(v -> confirmDeleteSelected());
            AppFont.applyTo(deleteBtn);

            footer.addView(restoreBtn);
            footer.addView(deleteBtn);
        } else {
            MaterialButton emptyBtn = UiButtons.create(
                    dialogContext, R.string.empty_recycle_bin, R.drawable.ic_dustbin, UiButtons.Variant.OUTLINED);
            UiButtons.applyErrorStyle(emptyBtn, true);
            emptyBtn.setOnClickListener(v -> confirmEmptyBin());
            AppFont.applyTo(emptyBtn);

            MaterialButton closeBtn = UiButtons.create(
                    dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
            closeBtn.setOnClickListener(v -> dismiss());
            AppFont.applyTo(closeBtn);

            footer.addView(emptyBtn);
            footer.addView(closeBtn);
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
            int restored = 0;
            for (RecycleBin.Entry entry : targets) {
                if (entry.originPath != null && !entry.originPath.isEmpty()
                        && RecycleBin.restoreEntry(activity, entry) != null) {
                    restored++;
                }
            }
            int count = restored;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (count > 0) notifyChanged();
                selectedPaths.clear();
                MpFeedback.show(activity,
                        activity.getString(count > 0 ? R.string.restored : R.string.restore_failed), null);
                reloadEntries();
            });
        });
    }

    private void confirmEmptyBin() {
        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.empty_recycle_bin)
                .setMessage(R.string.empty_recycle_bin_confirm)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    List<RecycleBin.Entry> snapshot = new ArrayList<>(allEntries);
                    RecycleBinActivity.deleteEntriesAsync(activity, snapshot, () -> {
                        notifyChanged();
                        selectedPaths.clear();
                        MpFeedback.show(activity, activity.getString(R.string.recycle_bin_emptied), null);
                        reloadEntries();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(confirm);
    }

    private void confirmDeleteSelected() {
        List<RecycleBin.Entry> targets = selectedEntries();
        if (targets.isEmpty()) return;
        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.delete_forever)
                .setMessage(activity.getString(R.string.confirm_delete_f, targets.size() + " items"))
                .setPositiveButton(R.string.delete, (d, w) ->
                        RecycleBinActivity.deleteEntriesAsync(activity, targets, () -> {
                            notifyChanged();
                            selectedPaths.clear();
                            MpFeedback.show(activity, activity.getString(R.string.item_deleted), null);
                            reloadEntries();
                        }))
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(confirm);
    }
}
