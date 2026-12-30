package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.SortDirectionToggle;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.main.FolderListFilterRules;

/**
 * Listing sort/filter/hidden-files behaviour extracted from MainActivity.
 * Pure sort math lives in domain.files.FileSorting, prefs in
 * ListPrefsPort; this class owns the dialogs and pane rebinding.
 */
public class SortFilterController {

    private final MainActivity activity;
    private final ListPrefsPort prefs;
    private String currentPane1Filter = "";
    private String currentPane2Filter = "";
    private TextInputLayout filterBox;

    public SortFilterController(MainActivity activity) {
        this.activity = activity;
        this.prefs = io.github.abdurazaaqmohammed.app.ServiceLocator.get().listPrefs();
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    /**
     * TextInputLayout of the filter field, created on first use. It ships GONE
     * and is only revealed from the overflow menu, so building it lazily keeps
     * ~150ms of Material inflation off the cold-start path.
     */
    public TextInputLayout filterBarBox() {
        if (filterBox == null) setupFilterBar();
        return filterBox;
    }

    /** Same as {@link #filterBarBox()} but never triggers creation (back-press peek). */
    public TextInputLayout filterBarIfCreated() {
        return filterBox;
    }

    public void setupFilterBar() {
        LinearLayout topBar = activity.findViewById(R.id.topBar);
        TextInputLayout filterBox =
                UiFields.box(activity, "Filter...");
        this.filterBox = filterBox;
        EditText filterBar = UiFields.field(filterBox, 0);
        filterBox.setVisibility(View.GONE);
        filterBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filterBar.setSingleLine(true);
        topBar.addView(filterBox, 2);

        filterBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (activity.lastPaneSelected == 1) currentPane1Filter = s.toString().toLowerCase();
                else currentPane2Filter = s.toString().toLowerCase();
                applyFilterToCurrentPane();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    public void applyFilterToCurrentPane() {
        applyFilterToPane(activity.lastPaneSelected == 1);
    }

    /** Re-applies the pane's stored filter to that pane's (freshly bound, unfiltered) adapter. */
    public void applyFilterToPane(boolean isPane1) {
        String filter = isPane1 ? currentPane1Filter : currentPane2Filter;
        RecyclerView pane = activity.findViewById(isPane1 ? R.id.listViewPane1 : R.id.listViewPane2);

        RecyclerView.Adapter a = pane.getAdapter();
        if (a == null) return;
        if (a instanceof RemoteFilesArrayAdapter remote) {
            File[] all = activity.paneFiles(isPane1);
            if (all == null) return;
            RemoteFile[] shown = Arrays.stream(all)
                    .filter(f -> f.getName().toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))
                    .toArray(RemoteFile[]::new);
            pane.setAdapter(new RemoteFilesArrayAdapter(activity, remote.folder, shown, isPane1));
            return;
        }
        if (a instanceof FtpFilesArrayAdapter ftp) {
            File[] all = activity.paneFiles(isPane1);
            if (all == null || ftp.getItemCount() == 0) return;
            FTPFileWrapper[] shown = Arrays.stream(all).filter(f -> f.getName().toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))
                    .toArray(FTPFileWrapper[]::new);
            FTPFileWrapper[] rows = new FTPFileWrapper[shown.length + 1];
            rows[0] = ftp.getItem(0);
            System.arraycopy(shown, 0, rows, 1, shown.length);
            pane.setAdapter(new FtpFilesArrayAdapter(activity, rows, isPane1, rows[0].client));
            activity.setCurrentFolder(isPane1 ? activity.pane1Folder : activity.pane2Folder, shown);
            return;
        }
        if (!(a instanceof MainFilesArrayAdapter)) return;
        MainFilesArrayAdapter adapter = (MainFilesArrayAdapter) pane.getAdapter();

        if (adapter.isInZip) {
            List<ZipEntryInfo> entries = activity.paneZipEntries(isPane1);
            if (entries == null) return;
            List<ZipEntryInfo> filtered = new ArrayList<>();
            for (ZipEntryInfo e : entries) {
                if (FolderListFilterRules.defaultInstance.matchesNameFilter(e.getName(), filter)) {
                    filtered.add(e);
                }
            }
            MainFilesArrayAdapter filteredAdapter = new MainFilesArrayAdapter(activity,
                    filtered.toArray(new ZipEntryInfo[0]), null, isPane1, true,
                    adapter.currentZipPath, adapter.archiveMutable);
            pane.setAdapter(filteredAdapter);
            if (isPane1 == (activity.lastPaneSelected == 1)) {
                activity.setCurrentArchiveFolder(isPane1, filteredAdapter.currentZipPath, filtered);
            }
        } else {
            File[] files = activity.paneFiles(isPane1);
            File folder = isPane1 ? activity.pane1Folder : activity.pane2Folder;
            if (files == null || folder == null) return;
            List<File> filtered = new ArrayList<>();
            for (File f : files) {
                if (FolderListFilterRules.defaultInstance.matchesNameFilter(f.getName(), filter)) {
                    filtered.add(f);
                }
            }
            File[] filteredArr = filtered.toArray(new File[0]);
            pane.setAdapter(new MainFilesArrayAdapter(activity, filteredArr,
                    folder.getParentFile(), isPane1, false, null));
            if (isPane1 == (activity.lastPaneSelected == 1)) {
                activity.setCurrentFolder(folder, filteredArr);
            }
        }
    }

    /**
     * Re-applies a pane's filter if one is active, e.g. right after onResume
     * re-listed the pane: the reload rebuilds the adapter from the raw
     * listing, which would silently drop the filter while the filter box
     * still shows its text.
     */
    public void applyFilterToPaneIfAny(boolean isPane1) {
        String filter = isPane1 ? currentPane1Filter : currentPane2Filter;
        if (!filter.isEmpty()) applyFilterToPane(isPane1);
    }

    public boolean isNotHidden(File f) {
        if (f == null) return false;
        String name = f.getName();
        return FolderListFilterRules.defaultInstance.isSystemHiddenVisible(prefs.showSystemHidden(), name)
                && (prefs.showManualHidden() || !prefs.manuallyHidden().contains(f.getPath()));
    }

    public File[] filterNotHidden(File[] raw) {
        if (raw == null) return null;
        boolean showSys = prefs.showSystemHidden();
        boolean showMan = prefs.showManualHidden();
        if (showSys && showMan) return raw;
        Set<String> manualHidden = showMan ? Collections.emptySet() : prefs.manuallyHidden();
        List<File> out = new ArrayList<>(raw.length);
        for (File f : raw) {
            if (f == null) continue;
            if (FolderListFilterRules.defaultInstance.shouldDropFromListing(
                    showSys, f.getName(), showMan, manualHidden.contains(f.getPath()))) continue;
            out.add(f);
        }
        return out.toArray(new File[0]);
    }

    public boolean isNotHidden(ZipEntryInfo e) {
        return FolderListFilterRules.defaultInstance.isSystemHiddenVisible(prefs.showSystemHidden(), e.getName())
                && (prefs.showManualHidden() || !prefs.manuallyHidden().contains(e.getFullPath()));
    }

    public void showSortDialog() {
        boolean isPane1 = activity.lastPaneSelected == 1;
        RecyclerView.Adapter a = activity.getCurrentPane().getAdapter();
        String currentPath;
        if (a instanceof RemoteFilesArrayAdapter remote) {
            currentPath = remote.folder.displayPath();
        } else if (a instanceof FtpFilesArrayAdapter && (isPane1 ? activity.pane1Folder : activity.pane2Folder) instanceof FTPFileWrapper ftp) {
            currentPath = ftp.displayPath();
        } else if (a instanceof MainFilesArrayAdapter adapter) {
            currentPath = adapter.isInZip ? adapter.currentZipPath
                    : (isPane1 ? activity.pane1Folder.getPath() : activity.pane2Folder.getPath());
        } else return;

        int sortBy = prefs.sortBy(currentPath);
        boolean reverse = prefs.sortReverse(currentPath);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        View content = BaseDialog.inflate(context, R.layout.dialog_sort);

        MaterialButton[] sortButtons = {
                content.findViewById(R.id.sortOptionName),
                content.findViewById(R.id.sortOptionSize),
                content.findViewById(R.id.sortOptionDate),
                content.findViewById(R.id.sortOptionType)
        };
        String[] sortLabels = {
                activity.rss.getString(R.string.name),
                activity.rss.getString(R.string.size),
                activity.rss.getString(R.string.sort_date),
                activity.rss.getString(R.string.type)
        };

        int primaryColor = MaterialColors.getColor(
                context, androidx.appcompat.R.attr.colorPrimary, 0);
        int secondaryContainer = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorSecondaryContainer, Color.TRANSPARENT);
        int onSurfaceColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, 0);
        int onSurfaceVariantColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurfaceVariant, onSurfaceColor);
        int outlineColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutline, onSurfaceVariantColor);
        int strokePx = context.getResources().getDimensionPixelSize(R.dimen.mp_stroke_thin);

        final int[] selectedSort = {sortBy >= 0 && sortBy < sortButtons.length ? sortBy : 0};
        for (int i = 0; i < sortButtons.length; i++) {
            final int index = i;
            MaterialButton button = sortButtons[i];
            button.setText(sortLabels[i]);
            applySortOptionStyle(button, i == selectedSort[0], secondaryContainer,
                    primaryColor, onSurfaceColor, onSurfaceVariantColor, outlineColor, strokePx);
            button.setOnClickListener(v -> {
                boolean changed = selectedSort[0] != index;
                selectedSort[0] = index;
                for (int j = 0; j < sortButtons.length; j++) {
                    applySortOptionStyle(sortButtons[j], j == index, secondaryContainer,
                            primaryColor, onSurfaceColor, onSurfaceVariantColor, outlineColor, strokePx);
                }
                if (changed) {
                    Haptics.perform(v, Haptics.Event.SELECTION);
                }
            });
        }

        SortDirectionToggle directionToggle = content.findViewById(R.id.sortDirectionToggle);
        directionToggle.setDescending(reverse);
        directionToggle.refreshStyle();

        MaterialCheckBox cbOnlyThisFolder = content.findViewById(R.id.sortOnlyThisFolder);
        cbOnlyThisFolder.setText(activity.rss.getString(R.string.only_for_this_folder));
        cbOnlyThisFolder.setChecked(prefs.hasFolderSort(currentPath));
        AppFont.applyTo(cbOnlyThisFolder);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(activity.getString(R.string.sort_by))
                .setView(content)
                .setPositiveButton(activity.getString(R.string.apply), (d, which) -> {
                    boolean selectedReverse = directionToggle.isDescending();
                    if (cbOnlyThisFolder.isChecked()) {
                        prefs.saveSort(currentPath, selectedSort[0], selectedReverse);
                    } else {
                        // User chose global sorting: remove this folder's specific override so the global sort applies immediately
                        prefs.removeFolderSort(currentPath);
                        prefs.saveSort(null, selectedSort[0], selectedReverse);
                    }
                    activity.reloadCurrentFolder();
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(dialog);
    }

    private static void applySortOptionStyle(
            MaterialButton button, boolean selected, int secondaryContainer,
            int primaryColor, int onSurfaceColor, int onSurfaceVariantColor,
            int outlineColor, int strokePx) {
        button.setChecked(selected);
        button.setBackgroundTintList(
                ColorStateList.valueOf(selected ? secondaryContainer : Color.TRANSPARENT));
        button.setStrokeWidth(selected ? 0 : strokePx);
        button.setStrokeColor(ColorStateList.valueOf(outlineColor));
        button.setTextColor(selected ? onSurfaceColor : onSurfaceVariantColor);
        button.setIconTint(ColorStateList.valueOf(selected ? primaryColor : onSurfaceVariantColor));
        button.setTypeface(button.getTypeface(), selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setAlpha(1f);
        AppFont.applyTo(button);
    }

    public void showEditHiddenFilesDialog() {
        List<String> hiddenList = new ArrayList<>(prefs.manuallyHidden());

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        ListView listView = new ListView(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, 0, hiddenList) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView row = convertView instanceof TextView ? (TextView) convertView : new TextView(context);
                row.setText(getItem(position));
                row.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
                row.setTextColor(MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnSurface));
                row.setMaxLines(2);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int horizontalPadding = UiButtons.dp(context, 16);
                int verticalPadding = UiButtons.dp(context, 8);
                row.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding);
                row.setMinimumHeight(UiButtons.dp(context, 48));
                AppFont.applyTo(row);
                return row;
            }
        };
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, view, position, id) -> {
            String path = hiddenList.get(position);
            hiddenList.remove(position);
            prefs.unhide(path);
            adapter.notifyDataSetChanged();
            feedback(activity.getString(R.string.unhidden, path));
        });

        DialogUtil.showHorizontal(builder
                .setTitle(R.string.edit_hidden_files)
                .setView(listView)
                .setPositiveButton(R.string.done, (d, w) -> activity.reloadCurrentFolder()));
    }

    public void sortFiles(File[] files, String folderPath) {
        FileSorting.sortFiles(files, prefs.sortBy(folderPath), prefs.sortReverse(folderPath),
                io.github.abdurazaaqmohammed.app.ServiceLocator.get().dirSizeStore(),
                io.github.abdurazaaqmohammed.app.ServiceLocator.get().elevatedDirSizer());
    }

    public void sortZipEntries(List<ZipEntryInfo> entries, String folderPath) {
        FileSorting.sortZipEntries(entries, folderPath, prefs.sortBy(folderPath), prefs.sortReverse(folderPath));
    }

    public static void forceShowIcons(PopupMenu popupMenu) {
        PopupMenus.forceShowIcons(popupMenu);
    }
}
