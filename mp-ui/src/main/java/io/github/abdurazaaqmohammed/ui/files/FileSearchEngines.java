package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.domain.files.SearchHistoryRules;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.NameMatchMode;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SearchCriteria;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController.SearchScope;
import io.github.abdurazaaqmohammed.MPManager.R;
import android.content.Context;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;

/** Search engines: folder/zip/FTP scan flows feeding the results dialogs. */
final class FileSearchEngines {

    private final FileSearchController ctrl;

    FileSearchEngines(FileSearchController ctrl) {
        this.ctrl = ctrl;
    }

    private static Set<String> selectedPaths(List<File> selected) {
        Set<String> paths = new HashSet<>();
        for (File file : selected) {
            if (file != null) paths.add(file.getAbsolutePath());
        }
        return paths;
    }
    private static final class ProgressUi {
        final TextView folderView;
        final TextView checkingView;
        final TextView countView;
        final TextView previewView;

        ProgressUi(TextView folderView, TextView checkingView, TextView countView, TextView previewView) {
            this.folderView = folderView;
            this.checkingView = checkingView;
            this.countView = countView;
            this.previewView = previewView;
        }
    }

    private ProgressUi buildSearchProgressView(Context dialogContext, String headerPath,
            MaterialAlertDialogBuilder builder) {
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * ctrl.activity.getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        TextView folderView = new TextView(dialogContext);
        AppFont.applyTo(folderView);
        folderView.setEllipsize(TextUtils.TruncateAt.START);
        folderView.setSingleLine(true);
        folderView.setText(headerPath);
        folderView.setTextSize(13);
        layout.addView(folderView);

        LinearProgressIndicator progressBar = new LinearProgressIndicator(dialogContext);
        progressBar.setIndeterminate(true);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = ctrl.dp(8);
        barLp.bottomMargin = ctrl.dp(6);
        progressBar.setLayoutParams(barLp);
        layout.addView(progressBar);

        TextView checkingView = new TextView(dialogContext);
        AppFont.applyTo(checkingView);
        checkingView.setEllipsize(TextUtils.TruncateAt.START);
        checkingView.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        checkingView.setSingleLine(true);
        checkingView.setText(ctrl.activity.getString(R.string.search_elapsed_scanning, formatElapsedMs(0L)));
        checkingView.setTextSize(12);
        checkingView.setPadding(0, ctrl.dp(2), 0, ctrl.dp(6));
        layout.addView(checkingView);

        TextView countView = new TextView(dialogContext);
        countView.setText(ctrl.activity.getString(R.string.search_found_count, 0));
        countView.setTextSize(14);
        AppFont.bold(countView);
        AppFont.applyTo(countView);
        layout.addView(countView);

        TextView previewView = new TextView(dialogContext);
        AppFont.applyTo(previewView);
        previewView.setTextSize(12);
        previewView.setMaxLines(5);
        previewView.setEllipsize(TextUtils.TruncateAt.END);
        previewView.setPadding(0, ctrl.dp(6), 0, 0);
        layout.addView(previewView);

        builder.setView(layout);
        builder.setCancelable(false);
        return new ProgressUi(folderView, checkingView, countView, previewView);
    }

    private static String formatElapsedMs(long elapsedMs) {
        long totalSec = Math.max(0L, elapsedMs / 1000L);
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    void executeSearch(SearchCriteria criteria, SearchScope scope, List<File> selected) {
        boolean isPane1 = ctrl.activity.lastPaneSelected == 1;
        File startDir = isPane1 ? ctrl.activity.pane1Folder : ctrl.activity.pane2Folder;

        RecyclerView.Adapter<?> rawAdapter = ctrl.activity.getCurrentPane().getAdapter();
        if (!(rawAdapter instanceof MainFilesArrayAdapter adapter)) {
            ctrl.feedback(R.string.search_ftp_unsupported);
            return;
        }
        if (adapter.isInZip) {
            File zipFile = null;
            if (adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                zipFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
            if (zipFile == null) {
                ctrl.feedback(R.string.search_zip_unsupported);
                return;
            }
            executeZipSearch(zipFile, adapter.currentZipPath, criteria, isPane1);
            return;
        }
        if (!validateSearchQuery(criteria)) {
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
        builder.setTitle(ctrl.activity.rss.getString(R.string.searching));
        ProgressUi progressUi = buildSearchProgressView(builder.getContext(),
                startDir.getAbsolutePath(), builder);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};
        boolean[] finished = {false};
        boolean[] limitReached = {false};

        builder.setPositiveButton(R.string.stop, (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> cancelled[0] = true);

        AlertDialog progressDialog = DialogUtil.showStyled(builder);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};
        AtomicInteger scannedCount = new AtomicInteger(0);
        AtomicReference<String> lastNativeHit = new AtomicReference<>("");
        boolean[] usingNative = {false};
        long searchStartMs = SystemClock.elapsedRealtime();

        Runnable heartbeat = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || cancelled[0]) return;
                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                int scanned = scannedCount.get();
                if (usingNative[0]) {
                    progressUi.checkingView.setText(formatNativeStatus(searchStartMs, lastNativeHit.get()));
                } else if (scanned == 0) {
                    progressUi.checkingView.setText(
                            ctrl.activity.getString(R.string.search_elapsed_scanning, elapsed));
                } else {
                    progressUi.checkingView.setText(
                            ctrl.activity.getString(R.string.search_scanned_elapsed, scanned, elapsed));
                }
                ctrl.activity.handler.postDelayed(this, 500L);
            }
        };
        progressDialog.setOnDismissListener(d -> {
            finished[0] = true;
            ctrl.activity.handler.removeCallbacks(heartbeat);
        });
        ctrl.activity.handler.postDelayed(heartbeat, 500L);

        AppExecutors.io().execute(() -> {
            List<File> results = new ArrayList<>();
            boolean nativeHandled = false;
            String startPath = startDir.getAbsolutePath();
            boolean canUseNative = scope == SearchScope.CURRENT
                    && !SafFs.isSafPath(startPath)
                    && PrivilegeManager.Native.hasNativeBinary(ctrl.activity)
                    && FileSearch.canUseNativeSearch(criteria);
            if (canUseNative) {
                usingNative[0] = true;
                String nativeQuery = FileSearch.buildNativeQuery(criteria);
                int flags = FileSearch.buildNativeFlags(criteria);
                long nativeMin = criteria.minSize;
                long nativeMax = (criteria.maxSizeExclusive && criteria.maxSize > 0L)
                        ? criteria.maxSize - 1L : criteria.maxSize;
                boolean needFileOnly = criteria.hasSizeFilter() || criteria.hasContentFilter();
                nativeHandled = PrivilegeManager.Native.find(
                        ctrl.activity, startPath, nativeQuery, flags, criteria.textInside,
                        nativeMin, nativeMax, FileSearch.MAX_HITS,
                        hit -> {
                            if (needFileOnly && hit.isDirectory()) return;
                            File hitFile = new File(hit.path()) {
                                @Override public boolean isDirectory() { return hit.isDirectory(); }
                                @Override public boolean isFile() { return hit.isFile(); }
                                @Override public long length() { return hit.size(); }
                                @Override public long lastModified() { return hit.mtimeMs(); }
                            };
                            results.add(hitFile);
                            if (results.size() >= FileSearch.MAX_HITS) limitReached[0] = true;
                            String hitName = hitFile.getName();
                            lastNativeHit.set(hitName);
                            publishSearchHit(matchedNames, hitFile, results.size(),
                                    progressUi.checkingView, progressUi.countView, progressUi.previewView,
                                    formatNativeStatus(searchStartMs, hitName));
                        },
                        () -> cancelled[0]);
                if (!nativeHandled && !cancelled[0]) {
                    results.clear();
                    limitReached[0] = false;
                    lastNativeHit.set("");
                    synchronized (matchedNames) {
                        matchedNames.clear();
                    }
                }
            }
            if (!nativeHandled && !cancelled[0]) {
                usingNative[0] = false;
                boolean privOps = PrivilegeManager.Files.fileOpsOn(ctrl.activity);
                FileSearch.ContentOpener contentOpener = f -> {
                    try {
                        return FileUtils.getInputStream(f);
                    } catch (IOException | SecurityException e) {
                        if (privOps) {
                            return PrivilegeManager.Staging.openInputStream(ctrl.activity, f);
                        }
                        throw e;
                    }
                };
                java.util.function.Function<File, File[]> lister = dir -> {
                    try {
                        if (privOps) {
                            return PrivilegeManager.Files.listWithStat(ctrl.activity, dir.getAbsolutePath());
                        }
                    } catch (Exception ignored) {
                    }
                    return null;
                };
                FileSearch.SearchCallback javaCallback = new FileSearch.SearchCallback() {
                            @Override
                            public void onFolderEntered(File folder) {
                                postFolderEntered(lastUiUpdate, folder, progressUi);
                            }

                            @Override
                            public void onFileChecking(File file) {
                                int count = scannedCount.incrementAndGet();
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdate[0] > 100) {
                                    lastUiUpdate[0] = now;
                                    String name = file.getName();
                                    String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                                    ctrl.activity.handler.post(() -> progressUi.checkingView.setText(
                                            ctrl.activity.getString(R.string.search_scanned_elapsed, count, elapsed)
                                                    + " · " + name));
                                }
                            }

                            @Override
                            public void onFileFound(File file, int totalFound) {
                                publishSearchHit(matchedNames, file, totalFound,
                                        progressUi.checkingView, progressUi.countView,
                                        progressUi.previewView, null);
                            }

                            @Override
                            public boolean isCancelled() {
                                return cancelled[0];
                            }

                            @Override
                            public void onLimitReached() {
                                limitReached[0] = true;
                            }
                        };
                if (scope == SearchScope.SELECTED) {
                    for (File selectedItem : selected) {
                        if (cancelled[0]) break;
                        if (selectedItem.isDirectory()) {
                            results.addAll(FileSearch.searchByName(selectedItem, criteria,
                                    lister, contentOpener, javaCallback));
                        } else if (selectedItem.isFile() && selectedItem.getParentFile() != null) {
                            // A selected file: search its folder but keep that file only.
                            String wanted = selectedItem.getAbsolutePath();
                            for (File found : FileSearch.searchByName(selectedItem.getParentFile(),
                                    criteria, lister, contentOpener, javaCallback)) {
                                if (found.getAbsolutePath().equals(wanted)) results.add(found);
                            }
                        }
                    }
                } else {
                    Set<String> excluded = scope == SearchScope.EXCLUDE_SELECTED
                            ? selectedPaths(selected) : null;
                    results.addAll(FileSearch.searchByName(startDir, criteria,
                            lister, contentOpener, javaCallback, excluded));
                }
                if (results.size() > FileSearch.MAX_HITS) {
                    results.subList(FileSearch.MAX_HITS, results.size()).clear();
                    limitReached[0] = true;
                }
            }

            ctrl.activity.handler.post(() -> {
                finished[0] = true;
                ctrl.activity.handler.removeCallbacks(heartbeat);
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }
                if (limitReached[0]) {
                    ctrl.feedback(R.string.search_exceed);
                }

                if (results.isEmpty()) {
                    ctrl.feedback(R.string.no_files_found);
                } else {
                    ctrl.lastSearchResults = results;
                    ctrl.lastSearchStartDir = startDir;
                    ctrl.lastSearchIsPane1 = isPane1;
                    ctrl.resultsDialogs.showSearchResultsDialog(startDir, results, isPane1);
                }
            });
        });
    }

    private String formatNativeStatus(long searchStartMs, String lastHit) {
        String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
        String base = ctrl.activity.getString(R.string.search_elapsed_scanning, elapsed);
        return SearchHistoryRules.defaultInstance.appendEntryToStatus(base, lastHit);
    }

    private void publishSearchHit(List<String> matchedNames, File file, int totalFound,
                                  TextView checkingView, TextView countView, TextView previewView,
                                  String checkingStatus) {
        String name = file.getName();
        synchronized (matchedNames) {
            String preview = SearchHistoryRules.defaultInstance.appendRecentEntry(matchedNames, name);
            ctrl.activity.handler.post(() -> {
                if (checkingStatus != null) checkingView.setText(checkingStatus);
                countView.setText(ctrl.activity.getString(R.string.search_found_count, totalFound));
                previewView.setText(preview);
            });
        }
    }


    /** Views shared by the file and zip search results dialogs. */




    private void executeZipSearch(File zipFile, String currentSubPath, SearchCriteria criteria,
            boolean isPane1) {
        if (!validateSearchQuery(criteria)) {
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
        builder.setTitle(ctrl.activity.rss.getString(R.string.searching));
        ProgressUi progressUi = buildSearchProgressView(builder.getContext(),
                ArchiveLocationDisplay.format(zipFile, currentSubPath), builder);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};
        boolean[] finished = {false};
        boolean[] limitReached = {false};

        builder.setPositiveButton(R.string.stop, (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> cancelled[0] = true);

        AlertDialog progressDialog = DialogUtil.showStyled(builder);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};
        AtomicInteger scannedCount = new AtomicInteger(0);
        long searchStartMs = SystemClock.elapsedRealtime();

        Runnable heartbeat = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || cancelled[0]) return;
                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                int scanned = scannedCount.get();
                progressUi.checkingView.setText(scanned == 0
                        ? ctrl.activity.getString(R.string.search_elapsed_scanning, elapsed)
                        : ctrl.activity.getString(R.string.search_scanned_elapsed, scanned, elapsed));
                ctrl.activity.handler.postDelayed(this, 500L);
            }
        };
        progressDialog.setOnDismissListener(d -> {
            finished[0] = true;
            ctrl.activity.handler.removeCallbacks(heartbeat);
        });
        ctrl.activity.handler.postDelayed(heartbeat, 500L);

        AppExecutors.io().execute(() -> {
            List<ZipEntryInfo> results = FileSearch.searchZipEntries(zipFile, currentSubPath, criteria,
                    new FileSearch.SearchCallback() {
                        @Override
                        public void onFolderEntered(File folder) {
                            postFolderEntered(lastUiUpdate, folder, progressUi);
                        }

                        @Override
                        public void onFileChecking(File file) {
                            int count = scannedCount.incrementAndGet();
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String name = file.getName();
                                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                                ctrl.activity.handler.post(() -> progressUi.checkingView.setText(
                                        ctrl.activity.getString(R.string.search_scanned_elapsed, count, elapsed)
                                                + " · " + name));
                            }
                        }

                        @Override
                        public void onFileFound(File file, int totalFound) {
                            synchronized (matchedNames) {
                                String preview = SearchHistoryRules.defaultInstance
                                        .appendRecentEntry(matchedNames, file.getName());
                                ctrl.activity.handler.post(() -> {
                                    progressUi.countView.setText(
                                            ctrl.activity.getString(R.string.search_found_count, totalFound));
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

            ctrl.activity.handler.post(() -> {
                finished[0] = true;
                ctrl.activity.handler.removeCallbacks(heartbeat);
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }
                if (limitReached[0]) {
                    ctrl.feedback(R.string.search_exceed);
                }

                if (results.isEmpty()) {
                    ctrl.feedback(R.string.no_files_found);
                } else {
                    ctrl.lastZipResults = results;
                    ctrl.lastZipFile = zipFile;
                    ctrl.lastZipSubPath = currentSubPath;
                    ctrl.lastSearchIsPane1 = isPane1;
                    ctrl.zipResultsDialogs.showZipSearchResultsDialog(zipFile, currentSubPath, results, isPane1);
                }
            });
        });
    }
    private boolean validateSearchQuery(SearchCriteria criteria) {
        if (criteria.matchMode == NameMatchMode.REGEX && criteria.hasNameQuery()
                && !compilePattern(criteria.nameQuery, criteria.matchCase)) {
            return false;
        }
        if (criteria.contentRegex && criteria.hasContentFilter()
                && !compilePattern(criteria.textInside, criteria.matchCase)) {
            return false;
        }
        return true;
    }

    private boolean compilePattern(String pattern, boolean matchCase) {
        try {
            Pattern.compile(pattern, matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            return true;
        } catch (PatternSyntaxException e) {
            ctrl.feedbackInvalidRegex(e);
            return false;
        }
    }

    private void postFolderEntered(long[] lastUiUpdate, File folder, ProgressUi progressUi) {
        long now = System.currentTimeMillis();
        if (now - lastUiUpdate[0] > 100) {
            lastUiUpdate[0] = now;
            String path = folder.getAbsolutePath();
            ctrl.activity.handler.post(() -> progressUi.folderView.setText(path));
        }
    }

}
