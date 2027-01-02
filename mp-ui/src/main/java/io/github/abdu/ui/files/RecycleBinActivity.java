package io.github.abdu.ui.files;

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
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.recyclebin.RecycleBinFilterRules;
import io.github.abdu.domain.recyclebin.RecycleBinItem;
import io.github.abdu.ui.files.RecycleBinEntryAdapter;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.ListPageScaffold;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.Haptics;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.views.ResponsiveButtonBar;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.util.misc.AppExecutors;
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
            invertSelection(filteredEntries, selectedPaths, adapter);
            updateChrome();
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

    private void toggleSelectAll() { toggleSelectAll(selectToggleBtn, filteredEntries, selectedPaths, adapter, this::updateChrome); }
    public static void toggleSelectAll(View button, List<RecycleBin.Entry> filteredEntries, Set<String> selectedPaths, RecycleBinEntryAdapter adapter, Runnable updateChrome) {
        RecycleBinDialogOps.toggleSelectAll(button, filteredEntries, selectedPaths, adapter, updateChrome);
    }

    public static void invertSelection(List<RecycleBin.Entry> filteredEntries, Set<String> selectedPaths,
            RecycleBinEntryAdapter adapter) {
        RecycleBinDialogOps.invertSelection(filteredEntries, selectedPaths, adapter);
    }

    private void reloadEntries() {
        loading = true;
        AppExecutors.io().execute(() -> {
            List<RecycleBinItem> items = UiPortsFiles.recycleBinRepository().listItems();
            List<RecycleBin.Entry> loaded = RecycleBinDialogOps.toEntries(items);
            AppExecutors.runOnUiIfAlive(this, () -> {
                loading = false;
                allEntries.clear();
                allEntries.addAll(loaded);
                selectedPaths.retainAll(RecycleBinFilterRules.defaultInstance.presentKeys(allEntries));
                applyFilterAndSort();
            });
        });
    }

    private void applyFilterAndSort() {
        filteredEntries.clear();
        filteredEntries.addAll(RecycleBinFilterRules.defaultInstance.filterAndSort(
                allEntries, currentQuery, RecycleBinDialog.sortOrderFor(sortMode)));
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

    public static List<RecycleBin.Entry> selectedEntries(List<RecycleBin.Entry> allEntries,
            Set<String> selectedPaths) {
        return RecycleBinDialogOps.selectedEntries(allEntries, selectedPaths);
    }

    private void restoreSelectedAsync() {
        List<RecycleBin.Entry> targets = selectedEntries(allEntries, selectedPaths);
        if (targets.isEmpty()) return;
        AppExecutors.io().execute(() -> {
            int count = UiPortsFiles.recycleBinRepository().restoreAll(RecycleBinDialogOps.toItems(targets));
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (count > 0) changed = true;
                selectedPaths.clear();
                MpFeedback.show(this, getString(count > 0 ? R.string.restored : R.string.restore_failed), null);
                reloadEntries();
            });
        });
    }

    private void confirmEmptyBin() {
        DialogUtil.showStyled(BaseDialog.builder(this)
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
    }

    private void confirmDeleteSelected() {
        List<RecycleBin.Entry> targets = selectedEntries(allEntries, selectedPaths);
        if (targets.isEmpty()) return;
        DialogUtil.showStyled(BaseDialog.builder(this)
                .setTitle(R.string.delete_forever)
                .setMessage(getString(R.string.confirm_delete_f, targets.size() + " items"))
                .setPositiveButton(R.string.delete, (d, w) -> deleteEntriesAsync(this, targets, () -> {
                    changed = true;
                    selectedPaths.clear();
                    MpFeedback.show(this, getString(R.string.item_deleted), null);
                    reloadEntries();
                }))
                .setNegativeButton(android.R.string.cancel, null));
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
        RecycleBinDialogOps.showItemActionsDialog(host, entry, dateFormat, onRestored, onDeleted, onJump);
    }

    public static void deleteEntriesAsync(Activity host, List<RecycleBin.Entry> targets, Runnable onDone) {
        RecycleBinDialogOps.deleteEntriesAsync(host, targets, onDone);
    }

}
