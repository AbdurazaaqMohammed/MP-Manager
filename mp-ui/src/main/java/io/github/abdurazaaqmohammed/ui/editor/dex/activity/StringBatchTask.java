package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.os.Handler;

import androidx.appcompat.app.AlertDialog;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.android.tools.smali.dexlib2.iface.ClassDef;

import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity.EditorTab;

import io.github.abdurazaaqmohammed.MPManager.R;
import com.android.tools.smali.smali2.Smali;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

class StringBatchTask {
    private final WeakReference<DexEditorActivity> activityRef;
    private final Map<String, String> exactReplacements; // nullable
    private final String findSubstring;                  // nullable
    private final String replaceSubstring;
    private final boolean matchCase;
    private final Runnable onDone;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private ProgressManager progressDialog;
    private volatile boolean isStopped = false;

    StringBatchTask(DexEditorActivity activity, Map<String, String> exactReplacements,
                    String findSubstring, String replaceSubstring, boolean matchCase, Runnable onDone) {
        this.activityRef = new WeakReference<>(activity);
        this.exactReplacements = exactReplacements;
        this.findSubstring = findSubstring;
        this.replaceSubstring = replaceSubstring;
        this.matchCase = matchCase;
        this.onDone = onDone;
    }

    void start() {
        final DexEditorActivity activity = activityRef.get();
        if (activity == null || activity.classTree == null) return;

        progressDialog = new ProgressManager(activity, false)
                .setOperation(R.string.applying_changes)
                .setText(activity.getString(R.string.applying_changes))
                .setCancellable(true)
                .setHideable(false);
        progressDialog.onCancel(() -> isStopped = true);
        progressDialog.show();

        final Map<String, String> openTabsContent = new HashMap<>();
        for (int i = 0; i < activity.tabs.size(); i++) {
            EditorTab tab = activity.tabs.get(i);
            if (tab.type == 0) {
                UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                if (ef != null && ef.getEditor() != null) {
                    openTabsContent.put(tab.className, ef.getEditor().getText().toString());
                } else if (tab.content != null) {
                    openTabsContent.put(tab.className, tab.content);
                }
            }
        }

        Future<?> future = AppExecutors.io().submit(() -> {
            List<ClassDef> classes;
            synchronized (activity.classTree.getClassMap()) {
                classes = new ArrayList<>(activity.classTree.getClassMap().values());
            }
            int total = classes.size();
            int processed = 0, replacedCount = 0, affectedClasses = 0;
            final Map<String, String> updatedTabs = new HashMap<>();
            final List<String> failedClasses = new ArrayList<>();

            for (ClassDef classDef : classes) {
                if (isStopped) break;
                String fullType = classDef.getType();
                String className = fullType.substring(1, fullType.length() - 1);
                try {
                    String original = openTabsContent.containsKey(className)
                            ? openTabsContent.get(className)
                            : activity.classTree.getSmaliByType(classDef);

                    SmaliSearchText.ReplaceResult res = SmaliSearchText.replaceLiterals(original, decoded -> {
                        String replaced = applyRules(decoded);
                        return replaced.equals(decoded) ? null : new SmaliSearchText.LiteralReplacement(replaced, 1);
                    });
                    int countInClass = res.count();

                    if (countInClass > 0) {
                        String modified = res.text();
                        boolean isOpenTab = openTabsContent.containsKey(className);
                        boolean deferToOpenTab = isOpenTab && findSubstring != null;
                        try {
                            ClassDef newDef = Smali.assemble(modified, SharedSmaliUtils.ASSEMBLE_OPTIONS, activity.dexVersion);
                            if (!deferToOpenTab) {
                                activity.classTree.saveClassDefIfChanged(newDef, modified);
                            }
                        } catch (Exception e) {
                            if (!deferToOpenTab) {
                                activity.classTree.saveSmali(className, modified);
                            }
                            failedClasses.add(className + (deferToOpenTab
                                    ? " (Left in open tab): " : " (Saved as raw): ") + e.getMessage());
                        }
                        replacedCount += countInClass;
                        affectedClasses++;
                        if (isOpenTab) updatedTabs.put(className, modified);
                    }
                } catch (Exception e) {
                    failedClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                }

                processed++;
                if (progressDialog != null) progressDialog.setProgress(processed, total);
            }

            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            final int finalReplaced = replacedCount, finalAffected = affectedClasses;
            mainHandler.post(() -> {
                if (!updatedTabs.isEmpty()) {
                    for (Map.Entry<String, String> e : updatedTabs.entrySet()) {
                        for (int i = 0; i < activity.tabs.size(); i++) {
                            EditorTab tab = activity.tabs.get(i);
                            if (tab.className.equals(e.getKey()) && tab.type == 0) {
                                UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                                String toApply = e.getValue();
                                if (findSubstring != null) {
                                    String live = ef != null && ef.getEditor() != null
                                            ? ef.getEditor().getText().toString()
                                            : (tab.content != null ? tab.content : "");
                                    String expected = openTabsContent.get(e.getKey());
                                    if (expected == null || !live.equals(expected)) {
                                        SmaliSearchText.ReplaceResult fresh = computeReplace(live);
                                        if (fresh == null || fresh.count() == 0) continue;
                                        toApply = fresh.text();
                                    }
                                }
                                if (ef != null && ef.getEditor() != null) {
                                    ef.replaceTextUndoable(toApply);
                                } else {
                                    tab.content = toApply;
                                    tab.isModified = !toApply.equals(tab.originalContent);
                                }
                            }
                        }
                    }
                    activity.handleUndoRedo();
                    if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
                }
                Notify_MT.Notify(activity, "Info", "Replaced " + finalReplaced + " occurrence(s) in " + finalAffected + " class(es).", "Close");
                if (!failedClasses.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                    StringBuilder errSb = new StringBuilder();
                    int limit = Math.min(failedClasses.size(), 20);
                    for (int i = 0; i < limit; i++) {
                        if (i > 0) errSb.append("\n");
                        errSb.append(failedClasses.get(i));
                    }
                    if (failedClasses.size() > 20) {
                        errSb.append("\n... and ").append(failedClasses.size() - 20).append(" more.");
                    }
                    AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                            .setTitle(R.string.replacement_errors)
                            .setMessage(errSb.toString())
                            .setPositiveButton(android.R.string.ok, null));
                    AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                    AppFont.applyTo(dialog.findViewById(android.R.id.message));
                    AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                }
                if (finalReplaced > 0) {
                    activity.isChanged = true;
                    activity.needsModifiedTreeRebuild = true;
                    activity.refreshExplorerPage(1);
                }
                if (onDone != null) onDone.run();
            });
        });
        progressDialog.bindFuture(future);
    }

    private SmaliSearchText.ReplaceResult computeReplace(String source) {
        try {
            return SmaliSearchText.replaceLiterals(source, decoded -> {
                String replaced = applyRules(decoded);
                return replaced.equals(decoded) ? null : new SmaliSearchText.LiteralReplacement(replaced, 1);
            });
        } catch (Exception e) {
            return null;
        }
    }

    private String applyRules(String literal) {
        if (exactReplacements != null) {
            String rep = exactReplacements.get(literal);
            if (rep != null) return rep; // exact whole-literal match (used by "Apply changes")
        }
        if (findSubstring != null && !findSubstring.isEmpty()) {
            if (matchCase) {
                return literal.replace(findSubstring, replaceSubstring);
            } else {
                Pattern p = Pattern.compile(Pattern.quote(findSubstring), Pattern.CASE_INSENSITIVE);
                return p.matcher(literal).replaceAll(Matcher.quoteReplacement(replaceSubstring));
            }
        }
        return literal;
    }
}
