package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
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
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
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
import io.github.abdurazaaqmohammed.ui.main.FileIconSpec;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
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
    private RecycleBinAdapter adapter;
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
        adapter = new RecycleBinAdapter();
        list.setAdapter(adapter);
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
                selectedPaths.add(entryKey(entry));
            }
        }
        adapter.notifyDataSetChanged();
        updateChrome();
    }

    private void invertSelection() {
        for (RecycleBin.Entry entry : filteredEntries) {
            String key = entryKey(entry);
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
            List<RecycleBin.Entry> loaded = RecycleBin.entries(this);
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
            present.add(entryKey(e));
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
            if (selectedPaths.contains(entryKey(entry))) {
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
                        && RecycleBin.restoreEntry(this, entry) != null) {
                    restored++;
                }
            }
            int count = restored;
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
                    deleteEntriesAsync(snapshot, () -> {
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
                .setPositiveButton(R.string.delete, (d, w) -> deleteEntriesAsync(targets, () -> {
                    changed = true;
                    selectedPaths.clear();
                    MpFeedback.show(this, getString(R.string.item_deleted), null);
                    reloadEntries();
                }))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void showItemActions(RecycleBin.Entry entry) {
        String modStr = dateFormat.format(new Date(entry.lastModified));
        String delStr = dateFormat.format(new Date(entry.deletedAt));
        String reasonStr = "overwrite".equals(entry.reason)
                ? getString(R.string.recycle_bin_reason_overwrite)
                : getString(R.string.recycle_bin_reason_delete);

        StringBuilder details = new StringBuilder();
        if (entry.originPath != null && !entry.originPath.isEmpty()) {
            details.append(getString(R.string.deleted_from_x, entry.originPath)).append("\n");
        }
        details.append(getString(R.string.status_label)).append(": ").append(reasonStr).append("\n");
        details.append(getString(R.string.show_last_updated)).append(": ").append(modStr).append("\n");
        details.append(getString(R.string.sort_by_deletion_time)).append(": ").append(delStr);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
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
        boolean canRestore = entry.originPath != null && !entry.originPath.isEmpty();
        if (canRestore) {
            MaterialButton jumpBtn = UiButtons.create(
                    dialogContext, getString(R.string.action_jump), 0, UiButtons.Variant.TONAL);
            LinearLayout.LayoutParams jumpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            jumpLp.topMargin = UiButtons.dp(dialogContext, 12);
            jumpBtn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                finishWithResult(entry.file.getName());
            });
            content.addView(jumpBtn, jumpLp);
        }

        builder.setTitle(entry.displayName())
                .setView(content)
                .setNeutralButton(R.string.delete, (d, w) -> {
                    d.dismiss();
                    deleteEntriesAsync(Collections.singletonList(entry), () -> {
                        changed = true;
                        MpFeedback.show(this, getString(R.string.item_deleted), null);
                        reloadEntries();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null);

        if (canRestore) {
            builder.setPositiveButton(R.string.restore, (d, w) -> {
                d.dismiss();
                restoreSingleAsync(entry);
            });
        } else {
            builder.setPositiveButton(R.string.action_jump, (d, w) -> {
                d.dismiss();
                finishWithResult(entry.file.getName());
            });
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        holder[0] = dialog;
        applyChrome(dialog);
    }

    private void restoreSingleAsync(RecycleBin.Entry entry) {
        AppExecutors.io().execute(() -> {
            RecycleBin.RestoreResult result = RecycleBin.restoreEntry(this, entry);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (result != null) {
                    changed = true;
                    String dest = result.restoredFile != null
                            ? result.restoredFile.getAbsolutePath() : entry.originPath;
                    MpFeedback.show(this, getString(R.string.restore_to_x, dest), null);
                } else {
                    MpFeedback.show(this, getString(R.string.restore_failed), null);
                }
                reloadEntries();
            });
        });
    }

    private void deleteEntriesAsync(List<RecycleBin.Entry> targets, Runnable onDone) {
        if (targets == null || targets.isEmpty()) return;
        ProgressManager pm = new ProgressManager(this, false);
        pm.setText(getString(R.string.deleting));
        pm.setOperation(R.string.op_deleting);
        pm.setControllable(true);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int total = 0;
            try {
                PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(this);
                if (backend == PrivilegeManager.Backend.ROOT) {
                    List<String> paths = new ArrayList<>(targets.size());
                    for (RecycleBin.Entry e : targets) {
                        if (e != null && e.file != null) paths.add(e.file.getAbsolutePath());
                    }
                    if (!paths.isEmpty()) {
                        List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                                this, paths, pm.control(), 15_000L);
                        if (stats != null) {
                            long sum = 0L;
                            boolean exact = true;
                            for (DirectoryStats ds : stats) {
                                sum += ds.entries();
                                exact &= ds.complete();
                            }
                            if (exact && sum > 0 && sum <= Integer.MAX_VALUE) {
                                total = (int) sum;
                                pm.setProgress(0, total);
                            }
                        }
                    }
                }
                final int knownTotal = total;
                final boolean entryProgress = backend != PrivilegeManager.Backend.SHIZUKU
                        || PrivilegeManager.Native.isShizukuNativeReady(this);
                ShellProgress.Listener listener = new ShellProgress.Listener() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone) {
                        if (entryProgress && knownTotal > 0) {
                            pm.setProgress(Math.min(filesDone, knownTotal), knownTotal);
                        }
                    }

                    @Override
                    public void onProgress(int filesDone, long bytesDone, String currentItem) {
                        if (currentItem != null && !currentItem.isEmpty()) {
                            pm.setFile(currentItem);
                            pm.setPaths(currentItem, null);
                        }
                        onProgress(filesDone, bytesDone);
                    }
                };
                RecycleBin.deleteEntries(this, targets, listener, pm.control());
                if (knownTotal > 0) pm.setProgress(knownTotal, knownTotal);
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (onDone != null) onDone.run();
                });
            }
        });
        pm.bindFuture(future);
    }

    private static String entryKey(RecycleBin.Entry entry) {
        return entry.file != null ? entry.file.getAbsolutePath() : entry.displayName();
    }

    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private final class RecycleBinAdapter extends RecyclerView.Adapter<RecycleBinAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(RecycleBinActivity.this);
            card.setRadius(UiButtons.dp(RecycleBinActivity.this, 16));
            card.setCardElevation(0f);
            card.setClickable(true);
            card.setFocusable(true);
            RecyclerView.LayoutParams cardLp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = UiButtons.dp(RecycleBinActivity.this, 8);
            card.setLayoutParams(cardLp);

            LinearLayout row = new LinearLayout(RecycleBinActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = UiButtons.dp(RecycleBinActivity.this, 14);
            int padV = UiButtons.dp(RecycleBinActivity.this, 12);
            row.setPaddingRelative(padH, padV, padH, padV);

            MaterialCheckBox checkBox = new MaterialCheckBox(RecycleBinActivity.this);
            checkBox.setClickable(false);
            checkBox.setFocusable(false);
            checkBox.setDuplicateParentStateEnabled(false);
            LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cbLp.setMarginEnd(UiButtons.dp(RecycleBinActivity.this, 8));
            row.addView(checkBox, cbLp);

            int iconSize = UiButtons.dp(RecycleBinActivity.this, 36);
            ImageView icon = new ImageView(RecycleBinActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd(UiButtons.dp(RecycleBinActivity.this, 12));
            row.addView(icon, iconLp);

            LinearLayout textCol = new LinearLayout(RecycleBinActivity.this);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(RecycleBinActivity.this);
            TextViewCompat.setTextAppearance(
                    title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
            title.setTypeface(title.getTypeface(), Typeface.BOLD);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            AppFont.applyTo(title);
            textCol.addView(title);

            TextView origin = new TextView(RecycleBinActivity.this);
            TextViewCompat.setTextAppearance(origin, R.style.TextAppearance_MPManager_BodySmall);
            origin.setSingleLine(true);
            origin.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            LinearLayout.LayoutParams originLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            originLp.topMargin = UiButtons.dp(RecycleBinActivity.this, 2);
            AppFont.applyTo(origin);
            textCol.addView(origin, originLp);

            TextView meta = new TextView(RecycleBinActivity.this);
            TextViewCompat.setTextAppearance(meta, R.style.TextAppearance_MPManager_BodySmall);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaLp.topMargin = UiButtons.dp(RecycleBinActivity.this, 2);
            AppFont.applyTo(meta);
            textCol.addView(meta, metaLp);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new Holder(card, checkBox, icon, title, origin, meta);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            RecycleBin.Entry entry = filteredEntries.get(position);
            String key = entryKey(entry);
            boolean selectionMode = !selectedPaths.isEmpty();
            boolean selected = selectedPaths.contains(key);

            int cardBg = MaterialColors.getColor(RecycleBinActivity.this,
                    selected
                            ? com.google.android.material.R.attr.colorSecondaryContainer
                            : com.google.android.material.R.attr.colorSurfaceContainer,
                    Color.TRANSPARENT);
            int primary = MaterialColors.getColor(RecycleBinActivity.this,
                    androidx.appcompat.R.attr.colorPrimary, scaffold.onSurfaceColor());
            int onSurface = MaterialColors.getColor(RecycleBinActivity.this,
                    com.google.android.material.R.attr.colorOnSurface, scaffold.onSurfaceColor());
            int onSurfaceVariant = MaterialColors.getColor(RecycleBinActivity.this,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, scaffold.onSurfaceColor());
            int errorColor = MaterialColors.getColor(RecycleBinActivity.this,
                    androidx.appcompat.R.attr.colorError, onSurface);

            holder.card.setCardBackgroundColor(cardBg);
            holder.card.setStrokeWidth(selected ? UiButtons.dp(RecycleBinActivity.this, 2) : 0);
            holder.card.setStrokeColor(primary);

            holder.checkBox.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
            holder.checkBox.setChecked(selected);

            holder.icon.setImageDrawable(FileIconSpec.forPath(
                    entry.displayName(), entry.file != null && entry.file.isDirectory())
                    .drawable(RecycleBinActivity.this));

            holder.title.setText(entry.displayName());
            holder.title.setTextColor(onSurface);

            if (entry.originPath != null && !entry.originPath.isEmpty()) {
                holder.origin.setVisibility(View.VISIBLE);
                holder.origin.setText(entry.originPath);
                holder.origin.setTextColor(onSurfaceVariant);
            } else {
                holder.origin.setVisibility(View.GONE);
            }

            String modStr = dateFormat.format(new Date(entry.lastModified));
            String delStr = dateFormat.format(new Date(entry.deletedAt));
            SpannableStringBuilder metaBuilder = new SpannableStringBuilder();
            metaBuilder.append(modStr);
            metaBuilder.setSpan(new ForegroundColorSpan(onSurfaceVariant),
                    0, metaBuilder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            metaBuilder.append(" · ");
            int delStart = metaBuilder.length();
            metaBuilder.append(delStr);
            metaBuilder.setSpan(new ForegroundColorSpan(errorColor),
                    delStart, metaBuilder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            holder.meta.setText(metaBuilder);

            holder.card.setOnClickListener(v -> {
                if (!selectedPaths.isEmpty()) {
                    toggleEntrySelection(key);
                } else {
                    showItemActions(entry);
                }
            });
            holder.card.setOnLongClickListener(v -> {
                Haptics.perform(v, Haptics.Event.LONG_PRESS);
                toggleEntrySelection(key);
                return true;
            });
        }

        private void toggleEntrySelection(String key) {
            if (!selectedPaths.add(key)) {
                selectedPaths.remove(key);
            }
            notifyDataSetChanged();
            updateChrome();
        }

        @Override
        public int getItemCount() {
            return filteredEntries.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final MaterialCheckBox checkBox;
            final ImageView icon;
            final TextView title;
            final TextView origin;
            final TextView meta;

            Holder(MaterialCardView card, MaterialCheckBox checkBox, ImageView icon,
                   TextView title, TextView origin, TextView meta) {
                super(card);
                this.card = card;
                this.checkBox = checkBox;
                this.icon = icon;
                this.title = title;
                this.origin = origin;
                this.meta = meta;
            }
        }
    }
}
