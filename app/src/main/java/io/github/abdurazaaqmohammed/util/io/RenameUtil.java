package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.util.io.BatchRenameNaturalSorter;
import io.github.abdurazaaqmohammed.util.io.BatchTextReplaceEngine;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import io.github.codehasan.colorpicker.extensions.Extensions;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;


public class RenameUtil {

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    private static class RenamePlan {
        final Object item;
        final String originalName;
        String newName;
        String error;
        boolean noop;

        RenamePlan(Object item, String originalName, String newName) {
            this.item = item;
            this.originalName = originalName;
            this.newName = newName;
        }
    }

    public static void showMultiRenameDialog(MainActivity context, Set<Integer> selectedPositions, boolean isInZip, Object[] values, boolean pane1, String currentZipPath) {
        List<Integer> sorted = new ArrayList<>(selectedPositions);
        Collections.sort(sorted);
        List<Object> items = new ArrayList<>();
        for (int i : sorted) {
            if (isInZip) {
                ZipEntryInfo ze = (ZipEntryInfo) values[i];
                if (ze.getFullPath() == null) continue; // ".." up folder
                items.add(ze);
            } else if (i != 0) items.add(values[i]); // position 0 is ".."
        }
        if (items.isEmpty()) {
            feedback(context, R.string.rename_no_files_selected);
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_multi_rename);
        TextInputEditText patternInput = view.findViewById(R.id.rename_pattern_input);
        TextInputEditText findInput = view.findViewById(R.id.find_input);
        TextInputEditText replaceInput = view.findViewById(R.id.replace_input);
        MaterialCheckBox regexCheck = view.findViewById(R.id.regex_checkbox);
        MaterialCheckBox caseSensitiveCheck = view.findViewById(R.id.case_sensitive_checkbox);
        MaterialCheckBox naturalSortCheck = view.findViewById(R.id.natural_sort_checkbox);
        patternInput.setText("{P}{S}");

        // Live order that numbering tokens follow. Drag handles reorder it;
        // ticking natural order re-sorts once and unchecking restores the
        // pre-sort order so toggling cannot lose the selection/drag order.
        final List<Object> orderBeforeNaturalSort = new ArrayList<>(items);
        final List<Object> workingOrder = new ArrayList<>(items);
        if (naturalSortCheck.isChecked()) {
            List<Object> naturallySorted = BatchRenameNaturalSorter.sortNaturally(workingOrder);
            workingOrder.clear();
            workingOrder.addAll(naturallySorted);
        }
        RecyclerView orderList = view.findViewById(R.id.rename_order_list);
        orderList.setLayoutManager(new LinearLayoutManager(dialogContext));
        OrderAdapter orderAdapter = new OrderAdapter(dialogContext, workingOrder);
        orderList.setAdapter(orderAdapter);
        final boolean[] suppressNaturalListener = {false};

        ItemTouchHelper.SimpleCallback dragCallback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                int from = viewHolder.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                boolean moved = orderAdapter.moveItem(from, to);
                if (moved && naturalSortCheck.isChecked()) {
                    suppressNaturalListener[0] = true;
                    naturalSortCheck.setChecked(false);
                    suppressNaturalListener[0] = false;
                }
                return moved;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }
        };
        ItemTouchHelper dragHelper = new ItemTouchHelper(dragCallback);
        dragHelper.attachToRecyclerView(orderList);
        orderAdapter.setDragHelper(dragHelper);

        naturalSortCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressNaturalListener[0]) return;
            if (isChecked) {
                orderBeforeNaturalSort.clear();
                orderBeforeNaturalSort.addAll(workingOrder);
                List<Object> naturallySorted = BatchRenameNaturalSorter.sortNaturally(workingOrder);
                workingOrder.clear();
                workingOrder.addAll(naturallySorted);
                orderAdapter.notifyDataSetChanged();
            } else {
                workingOrder.clear();
                workingOrder.addAll(orderBeforeNaturalSort);
                orderAdapter.notifyDataSetChanged();
            }
        });

        int[] quickButtonIds = {R.id.btn_insert_empty, R.id.btn_insert_prefix, R.id.btn_insert_suffix, R.id.btn_insert_number, R.id.btn_insert_padded_number};
        String[] quickButtonTokens = {"{}", "{P}", "{S}", "{0}", "{z0}"};
        for (int i = 0; i < quickButtonIds.length; i++) {
            String token = quickButtonTokens[i];
            view.findViewById(quickButtonIds[i]).setOnClickListener(v -> insertAtCursor(patternInput, token));
        }

        // Renaming entries rewrites the archive, which breaks an APK's
        // signature. Offer to re-sign when the archive being edited is an APK.
        final File zipFile = isInZip && !items.isEmpty() && items.get(0) instanceof ZipEntryInfo
                ? ((ZipEntryInfo) items.get(0)).getZipFile() : null;
        final boolean deferStage = isInZip && ArchiveStagingStore.shouldStage(context, zipFile);
        final boolean zipIsApk = zipFile != null && !deferStage && StoragePathChecks.isApkArchiveName(zipFile.getName());
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final boolean[] sign = {zipIsApk && settings.getBoolean("autosign", true)};
        if (zipIsApk && view instanceof ViewGroup
                && ((ViewGroup) view).getChildAt(0) instanceof ViewGroup) {
            ViewGroup root = (ViewGroup) ((ViewGroup) view).getChildAt(0);
            View signRow = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_sign_option, root, false);
            MaterialCheckBox autosign = signRow.findViewById(R.id.autosign);
            autosign.setChecked(sign[0]);
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> {
                sign[0] = isChecked;
                settings.edit().putBoolean("autosign", isChecked).apply();
            });
            signRow.findViewById(R.id.sign_settings).setOnClickListener(context.uiHelper.showSignSettingsDialog());
            root.addView(signRow);
        }

        builder.setTitle(context.rss.getString(R.string.rename_numitems, items.size()))
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.preview, null)
                .setPositiveButton(R.string.rename, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        KeyboardUtil.resizeForIme(dialog);

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            String find = findInput.getText() == null ? "" : findInput.getText().toString();
            String replace = replaceInput.getText() == null ? "" : replaceInput.getText().toString();
            boolean regex = regexCheck.isChecked();
            boolean caseSensitive = caseSensitiveCheck.isChecked();
            Pattern compiledFind = validateFindAndReplacement(context, findInput, replaceInput,
                    find, replace, regex, caseSensitive);
            if (regex && !TextUtils.isEmpty(find) && compiledFind == null) return;
            showRenamePreview(context, new ArrayList<>(workingOrder),
                    patternInput.getText().toString(), find, replace, regex, caseSensitive, pane1, currentZipPath, sign[0], compiledFind);
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = findInput.getText() == null ? "" : findInput.getText().toString();
            String replace = replaceInput.getText() == null ? "" : replaceInput.getText().toString();
            boolean regex = regexCheck.isChecked();
            boolean caseSensitive = caseSensitiveCheck.isChecked();
            Pattern compiledFind = validateFindAndReplacement(context, findInput, replaceInput,
                    find, replace, regex, caseSensitive);
            if (regex && !TextUtils.isEmpty(find) && compiledFind == null) return;
            executeRename(context, buildRenamePlan(new ArrayList<>(workingOrder),
                    patternInput.getText().toString(), find, replace, regex, caseSensitive, compiledFind), pane1, currentZipPath, sign[0]);
        });
    }

    private static void showRenamePreview(MainActivity context, List<Object> items, String pattern, String find, String replace, boolean regex, boolean caseSensitive, boolean pane1, String currentZipPath, boolean sign, Pattern compiledFind) {
        List<RenamePlan> plans = buildRenamePlan(items, pattern, find, replace, regex, caseSensitive, compiledFind);
        resolveConflicts(plans);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        ListView listView = new ListView(dialogContext);
        listView.setDivider(null);
        listView.setAdapter(new RenamePreviewAdapter(dialogContext, plans));
        LinearLayout container = new LinearLayout(dialogContext);
        container.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (420 * context.getResources().getDisplayMetrics().density + 0.5f)));
        container.addView(listView, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        builder.setTitle(dialogContext.getString(R.string.rename_preview))
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(dialogContext.getString(R.string.rename),
                        (d, w) -> executeRename(context, plans, pane1, currentZipPath, sign));
        DialogUtil.showHorizontal(builder);
    }

    private static void executeRename(MainActivity context, List<RenamePlan> plans, boolean pane1, String currentZipPath) {
        executeRename(context, plans, pane1, currentZipPath, false);
    }

    private static void executeRename(MainActivity context, List<RenamePlan> plans, boolean pane1, String currentZipPath, boolean sign) {
        resolveConflicts(plans);
        for (RenamePlan p : plans) {
            if (p.error != null) {
                feedback(context, R.string.invalid_names);
                return;
            }
        }
        boolean any = false;
        for (RenamePlan p : plans) if (!p.noop) any = true;
        if (!any) {
            feedback(context, R.string.no_files_need_renaming);
            return;
        }
        if (plans.get(0).item instanceof ZipEntryInfo) executeRenameZip(context, plans, currentZipPath, pane1, sign);
        else executeRenameFiles(context, plans, pane1);
    }

    private static List<RenamePlan> buildRenamePlan(List<Object> items, String pattern, String find, String replace, boolean regex, boolean caseSensitive) {
        Pattern compiledFind = regex && !TextUtils.isEmpty(find)
                ? Pattern.compile(find, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE) : null;
        return buildRenamePlan(items, pattern, find, replace, regex, caseSensitive, compiledFind);
    }

    private static List<RenamePlan> buildRenamePlan(List<Object> items, String pattern, String find, String replace, boolean regex, boolean caseSensitive, Pattern compiledFind) {
        List<RenamePlan> plans = new ArrayList<>();
        int startNumber = extractStartNumber(pattern);
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            String original = item instanceof File ? ((File) item).getName() : ((ZipEntryInfo) item).getName();
            String processed = applyFindReplace(original, find, replace, regex, caseSensitive, compiledFind);
            String newName = applyRenameTemplate(pattern, processed, i, startNumber, items.size());
            plans.add(new RenamePlan(item, original, newName));
        }
        return plans;
    }

    private static void resolveConflicts(List<RenamePlan> plans) {
        Set<String> originalNames = new HashSet<>();
        Set<String> used = new HashSet<>();
        File parent = null;
        for (RenamePlan p : plans) {
            originalNames.add(p.originalName);
            if (p.item instanceof File) parent = ((File) p.item).getParentFile();
            // Untouched files are never staged by the worker. Reserve their
            // destinations before assigning any names, regardless of row order.
            p.noop = p.originalName.equals(p.newName);
            if (p.noop) used.add(p.originalName);
        }
        Set<String> existing = new HashSet<>();
        File[] files = parent == null ? null : parent.listFiles();
        if (files != null) for (File f : files) existing.add(f.getName());
        for (RenamePlan p : plans) {
            String name = p.newName;
            if (name == null || name.isEmpty() || name.equals(".") || name.equals("..")
                    || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) {
                p.error = "Invalid file name";
                continue;
            }
            if (p.noop) continue;
            String candidate = name;
            int counter = 1;
            while (used.contains(candidate) || (existing.contains(candidate) && !originalNames.contains(candidate))) {
                candidate = name + " (" + counter + ")";
                counter++;
            }
            used.add(candidate);
            if (!candidate.equals(name)) p.newName = candidate;
            p.noop = candidate.equals(p.originalName);
        }
    }

    private static void executeRenameFiles(MainActivity context, List<RenamePlan> plans, boolean pane1) {
        File parent = ((File) plans.get(0).item).getParentFile();
        if (parent == null) {
            feedback(context, R.string.rename_failed_generic);
            return;
        }
        int totalSteps = 0;
        for (RenamePlan p : plans) {
            if (!p.noop && p.error == null) totalSteps++;
        }
        final int maxSteps = Math.max(1, totalSteps * 2);
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setOperation(context.getString(R.string.renaming))
                .show();
        Handler handler = context.handler;
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            Map<File, File> oldToTemp = new LinkedHashMap<>();
            Map<File, File> tempToOld = new HashMap<>();
            Map<File, File> tempToFinal = new HashMap<>();
            Map<File, File> finalToTemp = new HashMap<>();
            int t = 0;
            for (RenamePlan p : plans) {
                if (p.noop || p.error != null) continue;
                File temp;
                do {
                    temp = new File(parent, "__MP_RENAME_TMP_" + (t++) + "_");
                } while (temp.exists());
                oldToTemp.put((File) p.item, temp);
                tempToOld.put(temp, (File) p.item);
                tempToFinal.put(temp, new File(parent, p.newName));
                finalToTemp.put(new File(parent, p.newName), temp);
            }
            List<Map.Entry<File, File>> movedToTemp = new ArrayList<>();
            List<Map.Entry<File, File>> movedToFinal = new ArrayList<>();
            try {
                pm.control().checkpoint();
                int doneSteps = 0;
                for (Map.Entry<File, File> e : oldToTemp.entrySet()) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        for (int i = movedToTemp.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToTemp.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        throw new TransferCancelledException("Batch rename cancelled");
                    }
                    pm.setText(context.getString(R.string.renaming));
                    pm.setFile(e.getKey().getName());
                    if (!e.getKey().renameTo(e.getValue())) {
                        for (int i = movedToTemp.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToTemp.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        throw new IOException(context.getString(R.string.rename_failed, e.getKey().getName()));
                    }
                    movedToTemp.add(e);
                    doneSteps++;
                    pm.setProgress(doneSteps, maxSteps);
                    pm.setItems(doneSteps, maxSteps);
                }
                for (Map.Entry<File, File> e : tempToFinal.entrySet()) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        for (int i = movedToFinal.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToFinal.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        for (int i = movedToTemp.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToTemp.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        throw new TransferCancelledException("Batch rename cancelled");
                    }
                    pm.setText(context.getString(R.string.renaming));
                    pm.setFile(e.getValue().getName());
                    if (!e.getKey().renameTo(e.getValue())) {
                        for (int i = movedToFinal.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToFinal.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        for (int i = movedToTemp.size() - 1; i >= 0; i--) {
                            Map.Entry<File, File> r = movedToTemp.get(i);
                            r.getValue().renameTo(r.getKey());
                        }
                        throw new IOException(context.getString(R.string.rename_failed, e.getKey().getName()));
                    }
                    movedToFinal.add(e);
                    doneSteps++;
                    pm.setProgress(doneSteps, maxSteps);
                    pm.setItems(doneSteps, maxSteps);
                }
                handler.post(() -> {
                    context.clearPaneSelection(pane1);
                    List<String> newNames = new ArrayList<>();
                    for (RenamePlan p : plans) {
                        if (p != null && p.newName != null) newNames.add(p.newName);
                    }
                    context.highlightAndFocusItems(pane1, newNames);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    handler.post(() -> feedback(context, context.getString(R.string.cancelled)));
                } else {
                    new ErrorUtil(context).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /**
     * Renames a single archive entry. Folders are renamed by rewriting every
     * entry beneath them; the folder's own header is renamed too when the
     * archive actually stores one (many do not, in which case the folder name is
     * implied by its children and they alone carry the change).
     *
     * <p>The entry's full path is used as the zip key, not its display name:
     * inside {@code res/}, a row reads "drawable" but its entry is
     * {@code res/drawable/}. Renaming by display name silently matches nothing
     * below the archive root.
     */
    public static void renameZipEntry(MainActivity context, ZipEntryInfo entry, String newName,
                                      String currentZipPath, boolean pane1, Runnable onDone) {
        if (entry == null || entry.getZipFile() == null || entry.getFullPath() == null) {
            feedback(context, R.string.invalid_names);
            return;
        }
        RenamePlan plan = new RenamePlan(entry, entry.getName(), newName);
        resolveConflicts(Collections.singletonList(plan));
        if (plan.error != null) {
            feedback(context, R.string.invalid_names);
            return;
        }
        executeRenameZip(context, Collections.singletonList(plan), currentZipPath, pane1, onDone);
    }

    private static void executeRenameZip(MainActivity context, List<RenamePlan> plans, String currentZipPath, boolean pane1) {
        executeRenameZip(context, plans, currentZipPath, pane1, null);
    }

    /**
     * Same rename with an optional re-sign step. The rename rewrites every
     * entry of the archive, which invalidates the signature of an APK, so the
     * caller authenticates a signer first and the onDone of the rename performs
     * the signing.
     */
    private static void executeRenameZip(MainActivity context, List<RenamePlan> plans, String currentZipPath,
                                         boolean pane1, boolean sign) {
        final File zipFile = ((ZipEntryInfo) plans.get(0).item).getZipFile();
        if (ArchiveStagingStore.shouldStage(context, zipFile)) {
            executeRenameZip(context, plans, currentZipPath, pane1, null);
            return;
        }
        final Runnable afterRename = () -> context.offerOuterUpdate(zipFile, pane1);
        if (!sign || zipFile == null || !StoragePathChecks.isApkArchiveName(zipFile.getName())) {
            executeRenameZip(context, plans, currentZipPath, pane1, afterRename);
            return;
        }
        ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(context, sw ->
                executeRenameZip(context, plans, currentZipPath, pane1, () ->
                        signArchiveAfterEdit(context, zipFile, sw, currentZipPath, pane1, afterRename)));
    }

    /**
     * Re-signs an APK that was just edited inside the file manager, showing the
     * signing progress and reloading the pane when done.
     */
    public static void signArchiveAfterEdit(MainActivity context, File zipFile, SigningKey wrapper,
                                            String currentZipPath, boolean pane1, Runnable onDone) {
        if (context == null || zipFile == null || wrapper == null) return;
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setOperation(context.getString(R.string.signing_card))
                .setFile(zipFile.getName())
                .setProgress(0, 100)
                .show();
        pm.setText(context.getString(R.string.signing, zipFile.getName()));
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                wrapper.signApk(zipFile, pm);
                context.handler.post(() -> {
                    try {
                        context.loadZipFolderInPane(zipFile, currentZipPath, pane1, false);
                    } catch (Exception ignored) {
                    }
                    if (onDone != null) onDone.run();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    context.handler.post(() -> feedback(context, context.getString(R.string.cancelled)));
                } else {
                    new ErrorUtil(context).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void executeRenameZip(MainActivity context, List<RenamePlan> plans, String currentZipPath,
                                         boolean pane1, Runnable onDone) {
        File zipFile = ((ZipEntryInfo) plans.get(0).item).getZipFile();
        if (ArchiveStagingStore.shouldStage(context, zipFile)) {
            AppExecutors.io().execute(() -> {
                try {
                    MainActivity.ArchiveParent outer = context.archiveParentOf(zipFile.getAbsolutePath());
                    ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                            context.getCacheDir(),
                            zipFile,
                            outer != null && outer.outerZip() != null ? outer.outerZip().getAbsolutePath() : null,
                            outer != null ? outer.entryPath() : null);
                    List<String> newNames = new ArrayList<>();
                    for (RenamePlan p : plans) {
                        if (p.noop || p.error != null) continue;
                        ZipEntryInfo ze = (ZipEntryInfo) p.item;
                        String oldPath = ze.getFullPath();
                        if (oldPath == null) continue;
                        String cleanPath = oldPath.replaceAll("/+$", "");
                        String parentPath = "";
                        int slash = cleanPath.lastIndexOf('/');
                        if (slash >= 0) parentPath = cleanPath.substring(0, slash + 1);
                        boolean isDir = ze.isDirectory();
                        String newPath = parentPath + p.newName + (isDir ? "/" : "");
                        session.stageRename(oldPath, newPath, isDir);
                        newNames.add(p.newName);
                    }
                    final int pending = session.pendingCount();
                    context.handler.post(() -> {
                        context.clearPaneSelection(pane1);
                        context.refreshPanesViewingArchive(zipFile);
                        context.highlightAndFocusItems(pane1, newNames);
                        if (pending > 0) {
                            feedback(context,
                                    context.getString(R.string.archive_staged_notice, pending));
                        }
                        if (onDone != null) onDone.run();
                    });
                } catch (Exception e) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            });
            return;
        }
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setOperation(context.getString(R.string.renaming))
                .setFile(zipFile.getName())
                .setProgress(0, 100)
                .show();
        Handler handler = context.handler;
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try (ZipFile zf = new ZipFile(zipFile)) {
                pm.control().checkpoint();
                Map<String, String> oldToTemp = new LinkedHashMap<>();
                Map<String, String> tempToOld = new LinkedHashMap<>();
                Map<String, String> tempToFinal = new LinkedHashMap<>();
                int totalPlans = 0;
                for (RenamePlan p : plans) {
                    if (!p.noop && p.error == null) totalPlans++;
                }
                int idx = 0;
                int t = 0;
                for (RenamePlan p : plans) {
                    if (p.noop || p.error != null) continue;
                    pm.control().checkpoint();
                    pm.setScaledProgress(idx++, Math.max(1, totalPlans), 0, 20);
                    ZipEntryInfo ze = (ZipEntryInfo) p.item;
                    String oldPath = ze.getFullPath();
                    String cleanPath = oldPath.replaceAll("/+$", "");
                    String parentPath = "";
                    int slash = cleanPath.lastIndexOf('/');
                    if (slash >= 0) parentPath = cleanPath.substring(0, slash + 1);
                    String tempBase = parentPath + "__MP_RENAME_TMP_" + (t++) + "_";
                    if (ze.isDirectory()) {
                        String dirEntry = oldPath.endsWith("/") ? oldPath : oldPath + "/";
                        // zip4j only renames a whole subtree when the KEY ends with
                        // "/", so the directory itself is keyed slash-terminated too.
                        String dirTemp = tempBase.endsWith("/") ? tempBase : tempBase + "/";
                        oldToTemp.put(dirEntry, dirTemp);
                        tempToOld.put(dirTemp, dirEntry);
                        tempToFinal.put(dirTemp, parentPath + p.newName + "/");
                        for (FileHeader fh : zf.getFileHeaders()) {
                            String fhName = fh.getFileName();
                            if (fhName.startsWith(dirEntry) && fhName.length() > dirEntry.length() && !oldToTemp.containsKey(fhName)) {
                                String rest = fhName.substring(dirEntry.length());
                                String tmpEntry = tempBase + rest;
                                oldToTemp.put(fhName, tmpEntry);
                                tempToOld.put(tmpEntry, fhName);
                                tempToFinal.put(tmpEntry, parentPath + p.newName + "/" + rest);
                            }
                        }
                    } else if (!oldToTemp.containsKey(oldPath)) {
                        String tempName = tempBase + FilenameUtils.getBaseName(oldPath);
                        oldToTemp.put(oldPath, tempName);
                        tempToOld.put(tempName, oldPath);
                        tempToFinal.put(tempName, parentPath + p.newName);
                    }
                }
                if (!oldToTemp.isEmpty()) {
                    pm.control().checkpoint();
                    pm.setProgress(20, 100);
                    pm.setText(context.getString(R.string.renaming));
                    zf.renameFiles(oldToTemp);
                    pm.setProgress(50, 100);
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        try {
                            zf.renameFiles(tempToOld);
                        } catch (Exception ignored) {
                        }
                        throw new TransferCancelledException("Archive entry rename cancelled");
                    }
                    zf.renameFiles(tempToFinal);
                    pm.setProgress(100, 100);
                }
                handler.post(() -> {
                    context.clearPaneSelection(pane1);
                    List<String> newNames = new ArrayList<>();
                    for (RenamePlan p : plans) {
                        if (p != null && p.newName != null) newNames.add(p.newName);
                    }
                    context.highlightAndFocusItems(pane1, newNames);
                    if (onDone != null) onDone.run();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    handler.post(() -> feedback(context, context.getString(R.string.cancelled)));
                } else {
                    handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    // Build the field error text for an invalid regex pattern.
    private static String invalidRegexMessage(Context context, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                : context.getString(R.string.invalid_regex);
    }

    // Compile the pattern one time.
    // Pass the compiled pattern to the rename loop.
    // Return null and show the field error for invalid input.
    private static Pattern validateFindAndReplacement(Activity activity, TextInputEditText findInput,
            TextInputEditText replaceInput, String find, String replace, boolean regex, boolean caseSensitive) {
        findInput.setError(null);
        replaceInput.setError(null);
        if (!regex || TextUtils.isEmpty(find)) return null;
        Pattern pattern;
        try {
            pattern = Pattern.compile(find, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE);
        } catch (PatternSyntaxException e) {
            findInput.setError(invalidRegexMessage(activity, e));
            InvalidRegexDialog.show(activity, e);
            return null;
        }
        try {
            BatchTextReplaceEngine.validateRegexReplacement(pattern, replace == null ? "" : replace);
        } catch (IllegalArgumentException e) {
            replaceInput.setError(activity.getString(R.string.batch_replace_invalid_replacement));
            return null;
        }
        return pattern;
    }

    private static String applyFindReplace(String name, String find, String replace, boolean regex, boolean caseSensitive) {
        return applyFindReplace(name, find, replace, regex, caseSensitive, null);
    }

    private static String applyFindReplace(String name, String find, String replace, boolean regex, boolean caseSensitive, Pattern compiledFind) {
        if (find == null || find.isEmpty()) return name;
        String replacement = replace == null ? "" : replace;
        if (!regex) return name.replace(find, replacement);
        Pattern pattern = compiledFind != null ? compiledFind
                : Pattern.compile(find, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE);
        return pattern.matcher(name).replaceAll(replacement);
    }

    private static String applyRenameTemplate(String pattern, String name, int index, int startNumber, int total) {
        if (pattern == null || pattern.isEmpty()) return name;
        String prefix = FilenameUtils.getBaseName(name);
        String ext = FilenameUtils.getExtension(name);
        String suffix = ext.isEmpty() ? "" : "." + ext;
        StringBuilder sb = new StringBuilder();
        int i = 0, len = pattern.length();
        while (i < len) {
            char c = pattern.charAt(i);
            if (c == '{') {
                int close = pattern.indexOf('}', i + 1);
                if (close > i) {
                    String token = pattern.substring(i + 1, close);
                    if (token.equals("P")) {
                        sb.append(prefix);
                        i = close + 1;
                        continue;
                    }
                    if (token.equals("S")) {
                        sb.append(suffix);
                        i = close + 1;
                        continue;
                    }
                    if (token.startsWith("z") && token.length() > 1 && isDigits(token.substring(1))) {
                        int start = Integer.parseInt(token.substring(1));
                        int num = start + index;
                        int width = Math.max(2, String.valueOf(start + total - 1).length());
                        sb.append(String.format(Locale.US, "%0" + width + "d", num));
                        i = close + 1;
                        continue;
                    }
                    if (isDigits(token)) {
                        int start = Integer.parseInt(token);
                        sb.append(start + index);
                        i = close + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    private static int extractStartNumber(String pattern) {
        if (pattern == null) return 0;
        Matcher m = Pattern.compile("\\{(z?)(\\d+)\\}").matcher(pattern);
        return m.find() ? Integer.parseInt(m.group(2)) : 0;
    }

    private static boolean isDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static void insertAtCursor(EditText editText, String s) {
        int start = Math.max(editText.getSelectionStart(), 0);
        int end = Math.max(editText.getSelectionEnd(), 0);
        int min = Math.min(start, end), max = Math.max(start, end);
        editText.getText().replace(min, max, s);
        int cursor = min + s.length();
        if (s.endsWith("}") && s.length() > 1) {
            cursor = min + s.length() - 1;
        }
        editText.setSelection(cursor);
        editText.requestFocus();
        InputMethodManager imm = (InputMethodManager) editText.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    // ------------------------------------------------------------------
    // Methods merged verbatim from util/io/RenameHelper.java (deleted).
    // ------------------------------------------------------------------

    public static void selectBaseName(EditText input, boolean isFile) {
        try {
            String text = input.getText() == null ? "" : input.getText().toString();
            int len = input.length();
            int end = len;
            if (isFile) {
                int dot = text.lastIndexOf('.');
                if (dot > 0 && dot < len) end = dot;
            }
            if (end < 0) end = 0;
            if (end > len) end = len;
            input.setSelection(0, end);
        } catch (Exception ignored) {
            try {
                input.setSelection(input.length());
            } catch (Exception ignored2) {}
        }
    }

    public static boolean sameFile(File a, File b) {
        return FileUtils.sameFile(a, b);
    }

    public static boolean renameFile(Context context, File from, File to) {
        try {
            if (from.renameTo(to)) return true;
        } catch (Exception ignored) {}
        if (PrivilegeManager.Files.fileOpsOn(context)) {
            try {
                PrivilegeManager.Files.rename(context, from.getAbsolutePath(), to.getAbsolutePath(), true);
                return true;
            } catch (Exception ignored) {}
        }
        return false;
    }

    public static void askSwapName(MainActivity activity, DialogUtil dialogUtil,
                                   File src, File dest, String newName, boolean pane1,
                                   Runnable onDone) {
        dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                .setTitle(activity.rss.getString(R.string.rename_taken_title))
                .setMessage(activity.rss.getString(R.string.rename_taken_msg, dest.getName()))
                .setPositiveButton(activity.rss.getString(R.string.swap_names), (d, w) -> {
                    AppExecutors.io().execute(() -> {
                        String err = swapNames(activity, src, dest);
                        activity.handler.post(() -> {
                            if (err == null) {
                                activity.refreshPaneAfterChange(pane1, newName);
                                activity.flashPaneItem(pane1, newName);
                                if (onDone != null) onDone.run();
                            } else {
                                new ErrorUtil(activity).showError(new Exception(err));
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create());
    }

    private static String swapNames(Context context, File a, File b) {
        File parent = a.getParentFile();
        if (parent == null) return "no parent";
        File tmp = new File(parent, ".swap_" + System.currentTimeMillis());
        if (tmp.exists())
            tmp = new File(parent, ".swap_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 100000));
        String aName = a.getName();
        String bName = b.getName();
        if (!renameFile(context, a, tmp)) return "swap failed at first move";
        if (!renameFile(context, b, new File(parent, aName))) {
            renameFile(context, tmp, a);
            return "swap failed at second move";
        }
        if (!renameFile(context, tmp, new File(parent, bName))) {
            renameFile(context, new File(parent, aName), b);
            renameFile(context, tmp, a);
            return "swap failed at third move";
        }
        return null;
    }

    private static class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.Holder> {
        private final LayoutInflater inflater;
        private final List<Object> rows;
        private ItemTouchHelper dragHelper;

        OrderAdapter(Context context, List<Object> rows) {
            this.inflater = LayoutInflater.from(context);
            this.rows = rows;
        }

        void setDragHelper(ItemTouchHelper helper) {
            this.dragHelper = helper;
        }

        boolean moveItem(int from, int to) {
            if (from < 0 || to < 0 || from >= rows.size() || to >= rows.size() || from == to) {
                return false;
            }
            rows.add(to, rows.remove(from));
            notifyItemMoved(from, to);
            // Refresh numbering and available actions throughout the affected
            // range. A payload keeps focused handles in their existing views.
            notifyItemRangeChanged(Math.min(from, to), Math.abs(from - to) + 1, Boolean.TRUE);
            return true;
        }

        private boolean moveBy(Holder holder, int offset) {
            int from = holder.getBindingAdapterPosition();
            return from != RecyclerView.NO_POSITION && moveItem(from, from + offset);
        }

        private void showMoveMenu(Holder holder) {
            int position = holder.getBindingAdapterPosition();
            if (position == RecyclerView.NO_POSITION) return;
            PopupMenus.show(holder.handle, menu -> {
                menu.add(Menu.NONE, R.id.rename_order_move_up, 0, R.string.plugin_move_up)
                        .setEnabled(position > 0);
                menu.add(Menu.NONE, R.id.rename_order_move_down, 1, R.string.plugin_move_down)
                        .setEnabled(position < rows.size() - 1);
            }, item -> moveBy(holder, item.getItemId() == R.id.rename_order_move_up ? -1 : 1));
        }

        private static String nameOf(Object item) {
            return item instanceof File ? ((File) item).getName() : ((ZipEntryInfo) item).getName();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(inflater.inflate(R.layout.item_batch_rename_order, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.name.setText(nameOf(rows.get(position)));
            holder.position.setText(String.valueOf(position + 1));
            holder.handle.setContentDescription(holder.handle.getContext().getString(
                    R.string.batch_rename_reorder_item, nameOf(rows.get(position)), position + 1, rows.size()));
            holder.handle.setEnabled(rows.size() > 1);
            holder.handle.setOnClickListener(v -> showMoveMenu(holder));
            ViewCompat.removeAccessibilityAction(holder.handle, R.id.rename_order_move_up);
            ViewCompat.removeAccessibilityAction(holder.handle, R.id.rename_order_move_down);
            if (position > 0) {
                ViewCompat.replaceAccessibilityAction(holder.handle,
                        new AccessibilityActionCompat(R.id.rename_order_move_up, null),
                        holder.handle.getContext().getString(R.string.plugin_move_up),
                        (v, arguments) -> moveBy(holder, -1));
            }
            if (position < rows.size() - 1) {
                ViewCompat.replaceAccessibilityAction(holder.handle,
                        new AccessibilityActionCompat(R.id.rename_order_move_down, null),
                        holder.handle.getContext().getString(R.string.plugin_move_down),
                        (v, arguments) -> moveBy(holder, 1));
            }
            holder.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && dragHelper != null) {
                    dragHelper.startDrag(holder);
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView position;
            final ImageButton handle;

            Holder(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.rename_order_name);
                position = itemView.findViewById(R.id.rename_order_position);
                handle = itemView.findViewById(R.id.rename_order_handle);
            }
        }
    }

    private static class RenamePreviewAdapter extends ArrayAdapter<RenamePlan> {
        private final Context ctx;
        private final List<RenamePlan> plans;
        private final int defaultColor;

        RenamePreviewAdapter(Context context, List<RenamePlan> plans) {
            super(context, R.layout.item_rename_preview, plans);
            this.ctx = context;
            this.plans = plans;
            this.defaultColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, Color.WHITE);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) convertView = LayoutInflater.from(ctx).inflate(R.layout.item_rename_preview, parent, false);
            TextView oldView = convertView.findViewById(R.id.preview_old);
            TextView newView = convertView.findViewById(R.id.preview_new);
            AppFont.applyTo(oldView);
            AppFont.applyTo(newView);
            RenamePlan p = plans.get(position);
            oldView.setText(p.originalName);
            if (p.error != null) {
                newView.setText(ctx.getString(R.string.error_x, p.error));
                newView.setTextColor(MaterialColors.getColor(ctx,
                        com.google.android.material.R.attr.colorError, Color.RED));
            } else if (p.noop) {
                newView.setText(ctx.getString(R.string.x_unchanged, p.newName));
                newView.setTextColor(defaultColor);
            } else {
                newView.setText(ctx.getString(R.string.newName, p.newName));
                newView.setTextColor(defaultColor);
            }
            return convertView;
        }
    }
}
