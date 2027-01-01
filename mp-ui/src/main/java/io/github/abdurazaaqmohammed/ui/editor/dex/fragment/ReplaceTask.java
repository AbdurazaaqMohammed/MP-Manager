package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.debug.SetSourceFile;
import com.android.tools.smali.dexlib2.iface.debug.StartLocal;
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.reference.CallSiteReference;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodHandleReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.LongEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodHandleEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodTypeEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexUsageHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.TreeHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.editor.dex.SearchQueryParseRules;

/** W-13 pass 2 (R14): replace task extracted from SearchFragment. Bodies byte-identical. */
class ReplaceTask {
        private DexEditorActivity editorActivity;
        private final WeakReference<SearchFragment> fragmentRef;
        private final String findQuery;
        private final String replaceWith;
        private final String type;
        private final boolean matchCase;
        private final boolean isRegex;
        private final boolean exactlyMatch;
        private final List<String> scopeClasses;
        private final Pattern compiledPattern;
        private final Pattern stringPattern;
        private final Pattern unescapedStringPattern;
        private final List<String> errorClasses = Collections.synchronizedList(new ArrayList<>());
        private final AtomicInteger replacedCount = new AtomicInteger(0);
        private final AtomicInteger affectedClasses = new AtomicInteger(0);
        private final AtomicInteger processedCount = new AtomicInteger(0);
        private final Map<String, String> openTabsContent = new HashMap<>();
        private final Map<String, String> replacedTabsContent = new ConcurrentHashMap<>();
        private final Handler mainHandler = AppExecutors.mainHandler();
        private String firstErrorClass = null;
        private int firstErrorLine = -1;
        private int firstErrorColumn = -1;
        private volatile boolean isStopped = false;
        private ProgressManager progressDialog;

        ReplaceTask(SearchFragment fragment, String findQuery, String replaceWith, String type, boolean matchCase, boolean isRegex, boolean exactlyMatch, List<String> scopeClasses) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.findQuery = findQuery;
            this.replaceWith = replaceWith;
            this.type = type;
            this.matchCase = matchCase;
            this.isRegex = isRegex;
            this.exactlyMatch = exactlyMatch && !"Smali".equals(type);
            this.scopeClasses = scopeClasses;

            if (isRegex) {
                // The dialog validates first; this second check keeps a task
                // built from any other entry point from crashing the process.
                this.compiledPattern = RegexGuard.compile(findQuery, matchCase);
                String literal = this.exactlyMatch ? "\\A" + RegexGuard.anchorWhole(findQuery) + "\\z" : findQuery;
                this.stringPattern = RegexGuard.compile(literal, matchCase);
                this.unescapedStringPattern = null;
            } else {
                this.compiledPattern = null;
                int flags = matchCase ? 0 : Pattern.CASE_INSENSITIVE;
                this.stringPattern = Pattern.compile(
                        this.exactlyMatch ? "\\A" + Pattern.quote(findQuery) + "\\z" : Pattern.quote(findQuery),
                        flags);
                Pattern alt = null;
                if (findQuery != null && findQuery.indexOf('\\') >= 0) {
                    String unescaped = SmaliSearchText.unescape(findQuery);
                    if (!unescaped.equals(findQuery)) {
                        alt = Pattern.compile(
                                this.exactlyMatch ? "\\A" + Pattern.quote(unescaped) + "\\z" : Pattern.quote(unescaped),
                                flags);
                    }
                }
                this.unescapedStringPattern = alt;
            }
        }

        /* This process is really critical though I made it possible, but I see it unable to replace if
           any classes are being opend by user before using the replace feature, mean if you search and explore some highligted
           results in a class then you thought that I have to replace the result your new value then it will only replace the explored class only.
           I tried my best to fix this, but it's not working.
         */
        void start() {
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity == null) return;
            if (findQuery == null || findQuery.isEmpty()) return;

            int numThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
            final ExecutorService executor = AppExecutors.fixedWorkerPool(numThreads);

            progressDialog = new ProgressManager(activity, false)
                    .setOperation(R.string.processing)
                    .setText(activity.getString(R.string.processing))
                    .setCancellable(true)
                    .setHideable(false);
            progressDialog.onCancel(() -> {
                isStopped = true;
                executor.shutdownNow();
            });
            progressDialog.show();

            // Collect open tabs content (must be on UI thread)
            editorActivity = activity;
            for (int i = 0; i < activity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                if (tab.type == 0) { // Smali
                    UnifiedEditorFragment editorFrag = activity.getFragmentAtIndex(i);
                    if (editorFrag != null && editorFrag.getEditor() != null) {
                        openTabsContent.put(tab.className, editorFrag.getEditor().getText().toString());
                    } else if (tab.content != null) {
                        openTabsContent.put(tab.className, tab.content);
                    }
                }
            }

            Runnable replaceWorker = () -> {
                if (editorActivity.classTree == null) {
                    executor.shutdownNow();
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                    return;
                }

                List<String> classesToProcess = new ArrayList<>();
                if (scopeClasses != null) {
                    classesToProcess.addAll(scopeClasses);
                } else {
                    for (ClassDef classDef : editorActivity.classTree.getClassDefList()) {
                        String fullName = classDef.getType();
                        classesToProcess.add(fullName.substring(1, fullName.length() - 1));
                    }
                }

                final int total = classesToProcess.size();
                final int dexVersion = activity.dexVersion;

                for (final String className : classesToProcess) {
                    if (isStopped) break;
                    executor.execute(() -> {
                        if (isStopped) return;

                        try {
                            String originalText = null;
                            if (openTabsContent.containsKey(className)) {
                                originalText = openTabsContent.get(className);
                            } else {
                                ClassDef classDef = editorActivity.classTree.getClassMap().get(className);
                                if (classDef != null) {
                                    originalText = generateSmali(classDef);
                                }
                            }

                            if (originalText != null && type.equals("Smali") && !isRegex
                                    && (matchCase ? !originalText.contains(findQuery) : !containsIgnoreCaseStatic(originalText, findQuery))) {
                                final int processed0 = processedCount.incrementAndGet();
                                progressDialog.setProgress(processed0, total);
                                return;
                            }

                            if (originalText != null) {
                                TextChange change = computeReplacement(className, originalText);
                                if (change != null && change.count > 0) {
                                    String modifiedText = change.text;
                                    boolean isOpenTab = openTabsContent.containsKey(className);
                                    try {
                                        ClassDef newDef = Smali.assemble(modifiedText, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                                        if (!isOpenTab) {
                                            editorActivity.classTree.saveClassDefIfChanged(newDef, modifiedText);
                                        }
                                    } catch (Exception e) {
                                        if (!isOpenTab) {
                                            editorActivity.classTree.saveSmali(className, modifiedText);
                                        }
                                        String errorMsg = e.getMessage();
                                        errorClasses.add(className + (isOpenTab ? " (Open in tab): " : " (Saved as raw): ") + errorMsg);
                                        synchronized (ReplaceTask.this) {
                                            if (firstErrorClass == null) {
                                                firstErrorClass = className;
                                                try {
                                                    Matcher matcher = null;
                                                    if (errorMsg != null) {
                                                        matcher = Pattern.compile("\\[(\\d+),(\\d+)]").matcher(errorMsg);
                                                    }
                                                    if (matcher != null && matcher.find()) {
                                                        firstErrorLine = Integer.parseInt(Objects.requireNonNull(matcher.group(1))) - 1;
                                                        firstErrorColumn = Integer.parseInt(Objects.requireNonNull(matcher.group(2))) - 1;
                                                    }
                                                } catch (Exception ignored) {
                                                }
                                            }
                                        }
                                    }
                                    replacedCount.addAndGet(change.count);
                                    affectedClasses.incrementAndGet();
                                    if (isOpenTab) {
                                        replacedTabsContent.put(className, modifiedText);
                                    }
                                } else if (change == null) {
                                    final int processedErr = processedCount.incrementAndGet();
                                    progressDialog.setProgress(processedErr, total);
                                    return;
                                }
                            }
                        } catch (Exception e) {
                            errorClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                        } catch (Throwable t) {
                            // A StackOverflowError inside a nested smali literal or a
                            // backtracking regex must not kill the worker silently:
                            // the task would hang on awaitTermination forever.
                            isStopped = true;
                            errorClasses.add(className + ": " + t);
                            executor.shutdownNow();
                        }

                        final int processed = processedCount.incrementAndGet();
                        progressDialog.setProgress(processed, total);
                    });
                }

                executor.shutdown();
                try {
                    executor.awaitTermination(1, TimeUnit.HOURS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }

                if (progressDialog != null) {
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                }
                mainHandler.post(() -> onPostExecute(activity));
            };
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(replaceWorker);
            progressDialog.bindFuture(future);
        }

        private static final class TextChange {
            final String text;
            final int count;

            TextChange(String text, int count) {
                this.text = text;
                this.count = count;
            }
        }

        private TextChange computeReplacement(String className, String originalText) {
            if (type.equals("String")) {
                try {
                    SmaliSearchText.ReplaceResult repResult = SmaliSearchText.replaceLiterals(originalText, decoded -> {
                        Matcher im = stringPattern.matcher(decoded);
                        StringBuffer inner = new StringBuffer();
                        int hits = 0;
                        while (im.find()) {
                            hits++;
                            if (isRegex) {
                                RegexGuard.appendCustomReplacement(im, inner, replaceWith);
                            } else {
                                im.appendReplacement(inner, Matcher.quoteReplacement(RegexGuard.unescapeReplacement(replaceWith)));
                            }
                        }
                        if (hits == 0 && unescapedStringPattern != null) {
                            im = unescapedStringPattern.matcher(decoded);
                            inner.setLength(0);
                            while (im.find()) {
                                hits++;
                                im.appendReplacement(inner, Matcher.quoteReplacement(RegexGuard.unescapeReplacement(replaceWith)));
                            }
                        }
                        if (hits == 0) return null;
                        im.appendTail(inner);
                        return new SmaliSearchText.LiteralReplacement(inner.toString(), hits);
                    });
                    return new TextChange(repResult.text(), repResult.count());
                } catch (Exception e) {
                    errorClasses.add(className + ": invalid replacement pattern - " + e.getMessage());
                    return null;
                }
            }
            if (isRegex) {
                Matcher m = compiledPattern.matcher(originalText);
                StringBuffer sb = new StringBuffer();
                int countInClass = 0;
                while (m.find()) {
                    countInClass++;
                    try {
                        RegexGuard.appendCustomReplacement(m, sb, replaceWith);
                    } catch (Exception e) {
                        errorClasses.add(className + ": invalid replacement pattern - " + e.getMessage());
                        return null;
                    }
                }
                m.appendTail(sb);
                return new TextChange(sb.toString(), countInClass);
            }
            String search = findQuery;
            String replacement = RegexGuard.unescapeReplacement(replaceWith);
            if (matchCase) {
                int count = countOccurrences(originalText, search);
                return new TextChange(originalText.replace(search, replacement), count);
            }
            Pattern p = Pattern.compile(Pattern.quote(search), Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
            Matcher m = p.matcher(originalText);
            StringBuffer sb = new StringBuffer();
            int countInClass = 0;
            while (m.find()) {
                countInClass++;
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            }
            m.appendTail(sb);
            return new TextChange(sb.toString(), countInClass);
        }

        private int countOccurrences(String text, String find) {
            if (text == null || find == null || find.isEmpty()) return 0;
            int count = 0;
            int index = 0;
            while ((index = text.indexOf(find, index)) != -1) {
                count++;
                index += find.length();
            }
            return count;
        }

        private static boolean containsIgnoreCaseStatic(String str, String search) {
            if (str == null || search == null) return false;
            final int length = search.length();
            if (length == 0) return true;
            for (int i = str.length() - length; i >= 0; i--)
                if (str.regionMatches(true, i, search, 0, length)) return true;
            return false;
        }

        private String generateSmali(ClassDef classDef) throws Exception {
            if (editorActivity.classTree != null) return editorActivity.classTree.getSmaliByType(classDef);
            return SharedSmaliUtils.disassembleClass(classDef);
        }

        @SuppressLint("NotifyDataSetChanged")
        private void onPostExecute(DexEditorActivity activity) {
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            Notify_MT.Notify(activity, "Info", "Total replaced " + replacedCount.get() + " times in " + affectedClasses.get() + " classes." , "Close");
            if (!errorClasses.isEmpty()) {
                showErrorDialog(activity);
            }

            if (!replacedTabsContent.isEmpty()) {
                for (Map.Entry<String, String> entry : replacedTabsContent.entrySet()) {
                    String className = entry.getKey();
                    String newText = entry.getValue();

                    for (int i = 0; i < activity.tabs.size(); i++) {
                        DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                        if (tab.className.equals(className) && tab.type == 0) {
                            UnifiedEditorFragment fragment = activity.getFragmentAtIndex(i);
                            if (fragment != null && fragment.getEditor() != null) {
                                String live = fragment.getEditor().getText().toString();
                                String toApply = newText;
                                String expected = openTabsContent.get(className);
                                if (expected == null || !live.equals(expected)) {
                                    TextChange fresh = computeReplacement(className, live);
                                    if (fresh == null || fresh.count == 0) continue;
                                    toApply = fresh.text;
                                }
                                // One undoable batch replace on the open tab; saving stays with the user.
                                fragment.replaceTextUndoable(toApply);
                            } else {
                                tab.content = newText;
                                tab.isModified = !newText.equals(tab.originalContent);
                            }
                        }
                    }
                }
                activity.handleUndoRedo();
                if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
            }

            if (replacedCount.get() > 0) {
                activity.refreshExplorerPage(1);
                activity.isChanged = true;
            }
        }

        // there is some problem with replacement , i have to review this part next time but serach metod you should try
        private void showErrorDialog(DexEditorActivity activity) {
            StringBuilder sb = new StringBuilder("The following classes could not be assembled after replacement:\n\n");
            synchronized (errorClasses) {
                for (int i = 0; i < Math.min(errorClasses.size(), 20); i++) {
                    sb.append(errorClasses.get(i)).append("\n");
                }
                if (errorClasses.size() > 20) {
                    sb.append("\n... and ").append(errorClasses.size() - 20).append(" more.");
                }
            }

            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                    .setTitle(R.string.replacement_errors)
                    .setMessage(sb.toString())
                    .setNegativeButton(android.R.string.cancel, null);

            if (firstErrorClass != null) {
                builder.setPositiveButton(R.string.fix_first, (d, w) -> {
                    if (firstErrorLine != -1) {
                        activity.openClassAtLine(firstErrorClass, firstErrorLine, firstErrorColumn, null);
                    } else {
                        activity.openClass(firstErrorClass);
                    }
                });
            }
            DialogUtil.showStyled(builder);
        }
}
