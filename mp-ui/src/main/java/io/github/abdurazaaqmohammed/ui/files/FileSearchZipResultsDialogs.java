package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Parcelable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.views.DialogScrollView;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.NameMatchMode;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SearchCriteria;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SizePreset;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.TimePreset;
import io.github.abdurazaaqmohammed.domain.files.SizeFilter;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.FileGlobRules;
import io.github.abdurazaaqmohammed.domain.files.SizeUnit;
import io.github.abdurazaaqmohammed.domain.files.SizeUnitRules;
import io.github.abdurazaaqmohammed.domain.files.SearchHistoryRules;

/** Zip search results dialog and its row actions. */
class FileSearchZipResultsDialogs {

    private final FileSearchController ctrl;
    private final FileSearchResultsDialogs resultsDialogs;

    FileSearchZipResultsDialogs(FileSearchController ctrl) {
        this.ctrl = ctrl;
        this.resultsDialogs = new FileSearchResultsDialogs(ctrl);
    }

    public void showZipSearchResultsDialog(File zipFile, String currentSubPath, List<ZipEntryInfo> results, boolean isPane1) {
        ctrl.lastZipResults = results;
        ctrl.lastZipFile = zipFile;
        ctrl.lastZipSubPath = currentSubPath;
        ctrl.lastSearchIsPane1 = isPane1;
        ctrl.lastSearchType = FileSearchController.SearchType.ZIP;

        List<ZipEntryInfo> allResults = new ArrayList<>(results);
        List<ZipEntryInfo> filteredResults = new ArrayList<>(results);

        FileSearchResultsDialogs.ResultsDialogChrome c = resultsDialogs.buildResultsDialogChrome(filteredResults.size(), true, true);

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new RecyclerView.ViewHolder(resultsDialogs.createResultsRowView(c.dialogContext(), true)) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ZipEntryInfo entry = filteredResults.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView icon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                title.setText(entry.getName());
                sub.setText(entry.getFullPath());
                icon.setColorFilter(null);
                icon.setImageDrawable(
                        FileIconSpec.drawableForPath(c.dialogContext(), entry.getName(), entry.isDirectory(), ctrl.activity.theme));

                row.setOnClickListener(v -> {
                    if (c.list().getLayoutManager() != null) {
                        ctrl.searchResultsScrollState = c.list().getLayoutManager().onSaveInstanceState();
                    }
                    if (entry.isDirectory()) {
                        ctrl.activity.clearGreen(isPane1);
                        ctrl.activity.paneStateOps.setSelectedPane(isPane1 ? 1 : 2);
                        ctrl.activity.loadZipFolderInPane(entry.getZipFile(), entry.getFullPath(), isPane1, false);
                    } else {
                        MainFilesArrayAdapter a = ctrl.activity.getCurrentFilesAdapter();
                        if (a == null) a = ctrl.activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOperations() != null) {
                            a.getFileOperations().handleZipEntryClick(entry);
                        }
                    }
                });

                row.setOnLongClickListener(v -> {
                    showZipResultRowActions(entry, isPane1, c.dialog(),
                            allResults, filteredResults, c.titleText(), this);
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        c.list().setAdapter(adapter);

        resultsDialogs.addResultsFilterWatcher(c.searchInput(), filteredResults, () -> allResults,
                (q, entry) -> entry.getName().toLowerCase(Locale.ROOT).contains(q)
                        || entry.getFullPath().toLowerCase(Locale.ROOT).contains(q),
                c.titleText(), adapter);

        resultsDialogs.restoreResultsListScrollState(c.list());

        c.dialog().setOnShowListener(d -> {
            if (c.dialog().getWindow() != null) {
                c.dialog().getWindow().setLayout(
                        (int) (ctrl.activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        c.dialog().show();
        DialogUtil.keepButtonsHorizontal(c.dialog());
    }

    private void showZipResultRowActions(ZipEntryInfo entry, boolean isPane1,
            AlertDialog resultsDialog, List<ZipEntryInfo> allResults,
            List<ZipEntryInfo> filteredResults, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        resultsDialogs.showLocateResultMenu(entry.getName(), isPane1,
                () -> {
                    ctrl.shouldRestoreSearchDialogOnResume = false;
                    resultsDialog.dismiss();
                    ctrl.activity.zipBindOps.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), isPane1, true);
                },
                () -> {
                    if (ctrl.activity.zipBindOps.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), !isPane1, false)) {
                        String direction = isPane1 ? "->" : "<-";
                        MpFeedback.show(ctrl.activity,
                                ctrl.activity.getString(R.string.locate) + ' ' + direction + ": " + entry.getName(),
                                null);
                    }
                },
                () -> resultsDialogs.copyTextToClipboard(entry.getFullPath()),
                () -> {
                    allResults.remove(entry);
                    filteredResults.remove(entry);
                    ctrl.lastZipResults = new ArrayList<>(allResults);
                    titleText.setText(ctrl.activity.getString(R.string.search_results_count,
                            filteredResults.size()));
                    adapter.notifyDataSetChanged();
                });
    }
}
