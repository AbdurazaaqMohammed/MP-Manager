// Split from FileSearchController: ZIP archive search scan and results dialog.
package io.github.abdu.ui.files;

import android.content.Context;
import android.graphics.Color;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.FileSearch.NameMatchMode;
import io.github.abdu.domain.files.FileSearch.SearchCriteria;
import io.github.abdu.domain.files.SearchHistoryRules;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.FileIconSpec;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.views.ResponsiveButtonBar;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.misc.AppExecutors;

public final class FileSearchZipOps {
    private FileSearchZipOps() {}
    public static void executeZipSearch(FileSearchController host, File zipFile,
            String currentSubPath, SearchCriteria criteria, boolean isPane1) {
        MainActivity activity = host.activity;
        if (criteria.matchMode == NameMatchMode.REGEX && criteria.hasNameQuery()) {
            try {
                Pattern.compile(criteria.nameQuery, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                host.feedbackInvalidRegex(e);
                return;
            }
        }
        if (criteria.contentRegex && criteria.hasContentFilter()) {
            try {
                Pattern.compile(criteria.textInside, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                host.feedbackInvalidRegex(e);
                return;
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.rss.getString(R.string.searching));
        FileSearchScanOps.ProgressUi progressUi = FileSearchScanOps.buildSearchProgressView(activity,
                builder.getContext(), ArchiveLocationDisplay.format(zipFile, currentSubPath), builder);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};
        boolean[] finished = {false};
        boolean[] limitReached = {false};

        builder.setPositiveButton(R.string.stop, (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> cancelled[0] = true);

        AlertDialog progressDialog = builder.create();
        progressDialog.show();
        DialogUtil.keepButtonsHorizontal(progressDialog);
        DialogUtil.applyAppFont(progressDialog);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};
        AtomicInteger scannedCount = new AtomicInteger(0);
        long searchStartMs = SystemClock.elapsedRealtime();

        Runnable heartbeat = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || cancelled[0]) return;
                String elapsed = FileSearchScanOps.formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                int scanned = scannedCount.get();
                progressUi.checkingView.setText(scanned == 0
                        ? activity.getString(R.string.search_elapsed_scanning, elapsed)
                        : activity.getString(R.string.search_scanned_elapsed, scanned, elapsed));
                activity.handler.postDelayed(this, 500L);
            }
        };
        progressDialog.setOnDismissListener(d -> {
            finished[0] = true;
            activity.handler.removeCallbacks(heartbeat);
        });
        activity.handler.postDelayed(heartbeat, 500L);

        AppExecutors.io().execute(() -> {
            List<ZipEntryInfo> results = FileSearch.searchZipEntries(zipFile, currentSubPath, criteria,
                    new FileSearch.SearchCallback() {
                        @Override
                        public void onFolderEntered(File folder) {
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String path = folder.getPath();
                                activity.handler.post(() -> progressUi.folderView.setText(path));
                            }
                        }

                        @Override
                        public void onFileChecking(File file) {
                            int count = scannedCount.incrementAndGet();
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String name = file.getName();
                                String elapsed = FileSearchScanOps.formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                                activity.handler.post(() -> progressUi.checkingView.setText(
                                        activity.getString(R.string.search_scanned_elapsed, count, elapsed)
                                                + " · " + name));
                            }
                        }

                        @Override
                        public void onFileFound(File file, int totalFound) {
                            synchronized (matchedNames) {
                                String preview = SearchHistoryRules.defaultInstance
                                        .appendRecentEntry(matchedNames, file.getName());
                                activity.handler.post(() -> {
                                    progressUi.countView.setText(
                                            activity.getString(R.string.search_found_count, totalFound));
                                    progressUi.previewView.setText(preview);
                                });
                            }
                        }

                        @Override
                        public boolean isCancelled() {
                            return cancelled[0];
                        }

                        @Override
                        public void onLimitReached() {
                            limitReached[0] = true;
                        }
                    });

            activity.handler.post(() -> {
                finished[0] = true;
                activity.handler.removeCallbacks(heartbeat);
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }
                if (limitReached[0]) {
                    host.feedback(R.string.search_exceed);
                }

                if (results.isEmpty()) {
                    host.feedback(R.string.no_files_found);
                } else {
                    host.lastZipResults = results;
                    host.lastZipFile = zipFile;
                    host.lastZipSubPath = currentSubPath;
                    host.lastSearchIsPane1 = isPane1;
                    showZipSearchResultsDialog(host, zipFile, currentSubPath, results, isPane1);
                }
            });
        });
    }
    public static void showZipSearchResultsDialog(FileSearchController host, File zipFile,
            String currentSubPath, List<ZipEntryInfo> results, boolean isPane1) {
        MainActivity activity = host.activity;
        host.lastZipResults = results;
        host.lastZipFile = zipFile;
        host.lastZipSubPath = currentSubPath;
        host.lastSearchIsPane1 = isPane1;
        host.lastSearchType = FileSearchController.SearchType.ZIP;

        List<ZipEntryInfo> allResults = new ArrayList<>(results);
        List<ZipEntryInfo> filteredResults = new ArrayList<>(results);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        header.setPadding(pad, pad, pad, UiButtons.dp(dialogContext, 8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        titleText.setTextSize(18);
        AppFont.bold(titleText);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
            AppFont.applyTo(searchInput);
        }
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                if (searchInput != null) searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                if (searchInput != null) searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        host.activeSearchDialog = dialog;
        host.shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (host.activeSearchDialog == dialog) {
                host.activeSearchDialog = null;
            }
        });

        clearBtn.setOnClickListener(v -> {
            host.shouldRestoreSearchDialogOnResume = false;
            host.searchResultsScrollState = null;
            host.clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            host.shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                host.searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(UiButtons.dp(dialogContext, 16), UiButtons.dp(dialogContext, 8), UiButtons.dp(dialogContext, 16), UiButtons.dp(dialogContext, 8));

                ImageView icon = new ImageView(dialogContext);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(UiButtons.dp(dialogContext, 28), UiButtons.dp(dialogContext, 28));
                icon.setLayoutParams(iconLp);
                icon.setImageResource(R.drawable.baseline_search_24);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                textLp.setMarginStart(UiButtons.dp(dialogContext, 12));
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                AppFont.bold(title);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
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
                        FileIconSpec.drawableForPath(dialogContext, entry.getName(), entry.isDirectory(), activity.theme));

                row.setOnClickListener(v -> {
                    if (list.getLayoutManager() != null) {
                        host.searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
                    }
                    if (entry.isDirectory()) {
                        activity.clearGreen(isPane1);
                        activity.setSelectedPane(isPane1 ? 1 : 2);
                        activity.loadZipFolderInPane(entry.getZipFile(), entry.getFullPath(), isPane1, false);
                    } else {
                        MainFilesArrayAdapter a = activity.getCurrentFilesAdapter();
                        if (a == null) a = activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOperations() != null) {
                            a.getFileOperations().handleZipEntryClick(entry);
                        }
                    }
                });

                row.setOnLongClickListener(v -> {
                    showZipResultRowActions(host, entry, isPane1, dialog,
                            allResults, filteredResults, titleText, this);
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredResults.clear();
                for (ZipEntryInfo entry : allResults) {
                    if (q.isEmpty() || entry.getName().toLowerCase(Locale.ROOT).contains(q)
                            || entry.getFullPath().toLowerCase(Locale.ROOT).contains(q)) {
                        filteredResults.add(entry);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
                adapter.notifyDataSetChanged();
            }
        });

        if (host.searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && host.searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(host.searchResultsScrollState);
                }
            });
        }

        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(
                        (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }
    private static void showZipResultRowActions(FileSearchController host,
            ZipEntryInfo entry, boolean isPane1, AlertDialog resultsDialog,
            List<ZipEntryInfo> allResults, List<ZipEntryInfo> filteredResults,
            TextView titleText, RecyclerView.Adapter<?> adapter) {
        MainActivity activity = host.activity;
        host.resultsDialogs.showLocateResultMenu(entry.getName(), isPane1,
                () -> {
                    host.shouldRestoreSearchDialogOnResume = false;
                    resultsDialog.dismiss();
                    activity.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), isPane1, true);
                },
                () -> {
                    if (activity.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), !isPane1, false)) {
                        String direction = isPane1 ? "->" : "<-";
                        MpFeedback.show(activity,
                                activity.getString(R.string.locate) + ' ' + direction + ": " + entry.getName(),
                                null);
                    }
                },
                () -> host.resultsDialogs.copyTextToClipboard(entry.getFullPath()),
                () -> {
                    allResults.remove(entry);
                    filteredResults.remove(entry);
                    host.lastZipResults = new ArrayList<>(allResults);
                    titleText.setText(activity.getString(R.string.search_results_count,
                            filteredResults.size()));
                    adapter.notifyDataSetChanged();
                });
    }
}
