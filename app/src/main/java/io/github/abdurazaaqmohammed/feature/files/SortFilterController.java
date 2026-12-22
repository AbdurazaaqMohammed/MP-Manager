package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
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
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.data.prefs.ListPrefs;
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

/**
 * Listing sort/filter/hidden-files behaviour extracted from MainActivity.
 * Pure sort math lives in domain.files.FileSorting, prefs in
 * data.prefs.ListPrefs; this class owns the dialogs and pane rebinding.
 */
public class SortFilterController {

    private final MainActivity activity;
    private final ListPrefs prefs;
    private String currentPane1Filter = "";
    private String currentPane2Filter = "";
    private TextInputLayout filterBox;

    public SortFilterController(MainActivity activity) {
        this.activity = activity;
        this.prefs = new ListPrefs(activity);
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
                if (e.getName().toLowerCase().contains(filter) || e.getName().equals("..")) {
                    filtered.add(e);
                }
            }
            pane.setAdapter(new MainFilesArrayAdapter(activity, filtered.toArray(new ZipEntryInfo[0]), null, isPane1, true,
                    adapter.currentZipPath));
        } else {
            File[] files = activity.paneFiles(isPane1);
            if (files == null) return;
            List<File> filtered = new ArrayList<>();
            for (File f : files) {
                if (f.getName().toLowerCase().contains(filter) || f.getName().equals("..")) {
                    filtered.add(f);
                }
            }
            pane.setAdapter(new MainFilesArrayAdapter(activity, filtered.toArray(new File[0]),
                    (isPane1 ? activity.pane1Folder : activity.pane2Folder).getParentFile(), isPane1, false, null));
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
        return (prefs.showSystemHidden() || name == null || !name.startsWith("."))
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
            if (!showSys) {
                String name = f.getName();
                if (name != null && name.startsWith(".")) continue;
            }
            if (!showMan && manualHidden.contains(f.getPath())) continue;
            out.add(f);
        }
        return out.toArray(new File[0]);
    }

    public boolean isNotHidden(ZipEntryInfo e) {
        return (prefs.showSystemHidden() || !e.getName().startsWith("."))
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
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int gutter = UiButtons.dp(context, 16);
        int spacing = UiButtons.dp(context, 8);
        layout.setPadding(gutter, spacing, gutter, spacing);

        int primaryColor = MaterialColors.getColor(
                context, androidx.appcompat.R.attr.colorPrimary, 0);
        int onSurfaceColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, 0);
        int variantColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        int cardBg = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorSurfaceContainer, Color.TRANSPARENT);
        int strokeColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, variantColor);
        int strokeWidth = UiButtons.dp(context, 1);

        TextView sortByLabel = new TextView(context);
        sortByLabel.setText(activity.getString(R.string.sort_by));
        TextViewCompat.setTextAppearance(sortByLabel, R.style.TextAppearance_MPManager_SectionHeader);
        sortByLabel.setTextColor(primaryColor);
        sortByLabel.setPaddingRelative(UiButtons.dp(context, 4), 0, 0, UiButtons.dp(context, 6));
        AppFont.applyTo(sortByLabel);
        layout.addView(sortByLabel);

        String[] sortOptions = {activity.rss.getString(R.string.name), activity.rss.getString(R.string.size),
                activity.rss.getString(R.string.sort_date), activity.rss.getString(R.string.type)};
        int[] sortIcons = {
                R.drawable.ic_font_aa_24px,
                R.drawable.ic_database_24px,
                R.drawable.ic_calendar_today_24,
                R.drawable.ic_grid
        };
        int iconSize = UiButtons.dp(context, 20);
        int iconPad = UiButtons.dp(context, 12);
        int rowMinH = UiButtons.dp(context, 52);
        int rowPadStart = UiButtons.dp(context, 12);
        int rowPadEnd = UiButtons.dp(context, 16);

        RadioGroup radioGroup = new RadioGroup(context);
        GradientDrawable dividerShape = new GradientDrawable();
        dividerShape.setShape(GradientDrawable.RECTANGLE);
        dividerShape.setColor(ColorUtils.setAlphaComponent(strokeColor, 90));
        dividerShape.setSize(ViewGroup.LayoutParams.MATCH_PARENT, strokeWidth);
        radioGroup.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        radioGroup.setDividerDrawable(new InsetDrawable(
                dividerShape, UiButtons.dp(context, 48), 0, rowPadEnd, 0));

        for (int i = 0; i < sortOptions.length; i++) {
            MaterialRadioButton rb = new MaterialRadioButton(context);
            rb.setText(sortOptions[i]);
            // These IDs are the persisted sort indices, including zero for name.
            rb.setId(i);
            rb.setMinimumHeight(rowMinH);
            rb.setPaddingRelative(rowPadStart, 0, rowPadEnd, 0);
            TextViewCompat.setTextAppearance(
                    rb, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
            rb.setTextColor(onSurfaceColor);
            rb.setUseMaterialThemeColors(true);
            rb.setCompoundDrawablePadding(iconPad);
            android.graphics.drawable.Drawable icon =
                    ContextCompat.getDrawable(context, sortIcons[i]);
            if (icon != null) {
                icon = icon.mutate();
                icon.setBounds(0, 0, iconSize, iconSize);
                rb.setCompoundDrawablesRelative(null, null, icon, null);
            }
            AppFont.applyTo(rb);
            radioGroup.addView(rb, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        radioGroup.check(sortBy);
        updateRadioIcons(radioGroup, sortBy, primaryColor, variantColor);
        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            updateRadioIcons(group, checkedId, primaryColor, variantColor);
            Haptics.perform(group, Haptics.Event.SELECTION);
        });

        MaterialCardView criteriaCard = createSortCard(context, cardBg, strokeColor, strokeWidth, 16);
        criteriaCard.addView(radioGroup, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        layout.addView(criteriaCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        SortDirectionToggle directionToggle = new SortDirectionToggle(context);
        directionToggle.setDescending(reverse);
        int toggleMargin = UiButtons.dp(context, 4);
        directionToggle.setPaddingRelative(
                UiButtons.dp(context, 8), UiButtons.dp(context, 2),
                UiButtons.dp(context, 8), UiButtons.dp(context, 2));
        for (int i = 0; i < directionToggle.getChildCount(); i++) {
            View child = directionToggle.getChildAt(i);
            if (child instanceof MaterialSwitch switchView) {
                switchView.setMinimumHeight(UiButtons.dp(context, 48));
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) switchView.getLayoutParams();
                params.setMarginStart(toggleMargin);
                params.setMarginEnd(toggleMargin);
                switchView.setLayoutParams(params);
                // Keep the toggle's listener and reverse mapping; refresh only presentation.
                switchView.setOnClickListener(v -> styleSortDirection(directionToggle));
            } else if (child instanceof TextView label) {
                label.setGravity(Gravity.CENTER);
                label.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
        }
        styleSortDirection(directionToggle);

        MaterialCardView orderCard = createSortCard(context, cardBg, strokeColor, strokeWidth, 24);
        orderCard.addView(directionToggle, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams orderParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orderParams.topMargin = UiButtons.dp(context, 12);
        layout.addView(orderCard, orderParams);

        MaterialCheckBox cbOnlyThisFolder = MpFields.checkBox(context,
                activity.rss.getString(R.string.only_for_this_folder),
                prefs.hasFolderSort(currentPath), null);
        cbOnlyThisFolder.setMinimumHeight(rowMinH);
        cbOnlyThisFolder.setPaddingRelative(rowPadStart, 0, rowPadEnd, 0);
        AppFont.applyTo(cbOnlyThisFolder);

        MaterialCardView scopeCard = createSortCard(context, cardBg, strokeColor, strokeWidth, 16);
        scopeCard.addView(cbOnlyThisFolder, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scopeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scopeParams.topMargin = UiButtons.dp(context, 10);
        layout.addView(scopeCard, scopeParams);

        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.addView(layout);
        DialogUtil.showHorizontal(builder
                .setTitle(activity.getString(R.string.sort))
                .setView(scroll)
                .setPositiveButton(activity.getString(R.string.apply), (dialog, which) -> {
                    int selectedSort = radioGroup.getCheckedRadioButtonId();
                    boolean selectedReverse = directionToggle.isDescending();
                    if (cbOnlyThisFolder.isChecked()) {
                        prefs.saveSort(currentPath, selectedSort, selectedReverse);
                    } else {
                        // User chose global sorting: remove this folder's specific override so the global sort applies immediately
                        prefs.removeFolderSort(currentPath);
                        prefs.saveSort(null, selectedSort, selectedReverse);
                    }
                    activity.reloadCurrentFolder();
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static MaterialCardView createSortCard(Context context, int bgColor,
                                                   int strokeColor, int strokeWidth, int radiusDp) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(bgColor);
        card.setCardElevation(0f);
        card.setStrokeWidth(strokeWidth);
        card.setStrokeColor(strokeColor);
        card.setRadius(UiButtons.dp(context, radiusDp));
        return card;
    }

    private static void updateRadioIcons(RadioGroup group, int checkedId,
                                         int primaryColor, int variantColor) {
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i) instanceof MaterialRadioButton rb) {
                int tint = rb.getId() == checkedId ? primaryColor : variantColor;
                TextViewCompat.setCompoundDrawableTintList(rb, ColorStateList.valueOf(tint));
            }
        }
    }

    private static void styleSortDirection(SortDirectionToggle toggle) {
        // The shared toggle resets typefaces and dims inactive text on each click.
        // Keep its bold selection cue and tinted direction arrow readable.
        int primary = MaterialColors.getColor(toggle,
                androidx.appcompat.R.attr.colorPrimary, 0);
        int variant = MaterialColors.getColor(toggle,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        for (int i = 0; i < toggle.getChildCount(); i++) {
            if (toggle.getChildAt(i) instanceof TextView label && !(label instanceof MaterialSwitch)) {
                boolean selected = i == 0 ? toggle.isDescending() : !toggle.isDescending();
                label.setTextColor(MaterialColors.getColor(label, selected
                        ? com.google.android.material.R.attr.colorOnSurface
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                        label, android.content.res.ColorStateList.valueOf(selected ? primary : variant));
                label.setAlpha(1f);
                AppFont.applyTo(label);
            }
        }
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
        FileSorting.sortFiles(files, prefs.sortBy(folderPath), prefs.sortReverse(folderPath));
    }

    public void sortZipEntries(List<ZipEntryInfo> entries, String folderPath) {
        FileSorting.sortZipEntries(entries, folderPath, prefs.sortBy(folderPath), prefs.sortReverse(folderPath));
    }

    public static void forceShowIcons(PopupMenu popupMenu) {
        PopupMenus.forceShowIcons(popupMenu);
    }
}
