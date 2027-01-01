package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.os.Handler;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.smali2.Smali;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.LongEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.editor.dex.SearchQueryParseRules;

/**
 * SearchTask: A multithreaded task that scans the DEX files for the given query.
 * ENHANCED FOR ULTRA SPEED (MT Manager Style):
 * 1. DEX Pool Filtering: Skips classes instantly if query isn't in the DEX string pool.
 * 2. Object Reuse: Uses ThreadLocal for BaksmaliOptions and String buffers.
 * 3. Efficient Matching: Case-insensitive search without new string allocations.
 */
class SearchTask {
    DexEditorActivity editorActivity;

    private final WeakReference<SearchFragment> fragmentRef;
    final String query, path, type, highlightQuery;
    final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid;
    // Hoisted out of the per-class worker loop: these are constant for the whole search.
    private final boolean typeIsInteger, typeIsClassName;
    private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled;
    private final List<String> scopeClasses, excludeList = new ArrayList<>();
    /** excludeList in array form: tight per-class prefix scan without ListIterator overhead. */
    private final String[] excludeArray;
    final Pattern compiledPattern;
    private final long finalTargetValue;
    private final AtomicInteger foundCount = new AtomicInteger(0), processedCount = new AtomicInteger(0);
    private final Handler mainHandler = AppExecutors.mainHandler();
    final Map<String, String> openEditorsContent = new HashMap<>();
    private ProgressManager progressDialog;
    volatile boolean isStopped = false, warningShown = false, hasConfirmedLargeSearch = false;
    private final AtomicBoolean isFinalized = new AtomicBoolean(false);
    // Written by every worker thread and read by every worker thread -> must be atomic.
    private final AtomicLong lastProgressUpdateTime = new AtomicLong(0);
    private volatile ExecutorService executor;
    private Map<DexBackedDexFile, Set<String>> dexMatchedStrings = Collections.emptyMap();
    private final boolean queryCouldMatchHeader;

    SearchTask(SearchFragment fragment, String query, String path, String type, boolean searchSubfolders, boolean matchCase, boolean isRegex, boolean exactlyMatch, boolean isHex, List<String> scopeClasses, boolean useExcludeList) {
        this.fragmentRef = new WeakReference<>(fragment);
        this.query = query;
        this.path = path.startsWith("/") ? path : "/" + path;
        this.type = type;
        this.searchSubfolders = searchSubfolders;
        this.matchCase = matchCase;
        this.isRegex = isRegex;
        // A Smali match is a substring of the generated class text, never the
        // whole text, so an "exactly match" flag would match nothing.
        this.exactlyMatch = exactlyMatch && !"Smali".equals(type);
        this.scopeClasses = scopeClasses;

        SearchTaskOps.initSmaliKeywords();

        long targetValue = 0;
        boolean isNumberValid = false;
        String hq = query;
        if (type.equals("Integer")) {
            try {
                String q = query.trim();
                if (isHex) {
                    q = SearchQueryParseRules.defaultInstance.stripHexPrefix(query);
                    targetValue = Long.parseLong(q, 16);
                    hq = SearchQueryParseRules.defaultInstance.normalizeHexHighlight(q);
                } else {
                    targetValue = Long.parseLong(q);
                    hq = "0x" + (targetValue >= Integer.MIN_VALUE && targetValue <= Integer.MAX_VALUE ? Integer.toHexString((int) targetValue) : Long.toHexString(targetValue)).toLowerCase();
                }
                isNumberValid = true;
            } catch (Exception ignored) {}
        }
        this.finalTargetValue = targetValue;
        this.finalIsNumberValid = isNumberValid;
        this.highlightQuery = hq;

        SearchFragment frag = fragmentRef.get();
        if (frag != null && useExcludeList && (this.path.equals("/") || this.path.isEmpty())) {
            String savedExcludes = UiPortsPrefs.uiStore().open("search_prefs").getString("exclude_list", "");
            if (!savedExcludes.isEmpty()) {
                for (String s : savedExcludes.split("\n")) {
                    String t = s.trim();
                    if (!t.isEmpty()) excludeList.add(t);
                }
            }
        }
        this.compiledPattern = isRegex ? RegexGuard.compile(query, matchCase) : null;

        // Hoist everything the worker loop would otherwise recompute per class.
        // The pool pre-filter is a *conservative* filter (it can only skip a class that provably
        // cannot match), so widening the gate from >= 3 to >= 2 chars only makes it more useful;
        // a 1-char query carries no bigram information so it is left unfiltered.
        // Smali keywords/opcodes are not in the string pool, hence the isCommonSmaliWord exemption.
        this.typeIsInteger = "Integer".equals(this.type);
        this.typeIsClassName = "Class name".equals(this.type);
        this.queryHasDotOrSlash = query.indexOf('.') >= 0 || query.indexOf('/') >= 0;
        this.queryHasNewline = query.indexOf('\n') >= 0;
        String lowerQuery = query.toLowerCase(java.util.Locale.ROOT);
        this.queryCouldMatchHeader = !query.isEmpty()
                && (lowerQuery.startsWith("#") || lowerQuery.contains("classes") || lowerQuery.contains("dex"));
        this.excludeArray = excludeList.toArray(new String[0]);
        this.poolPrefilterEnabled = "Smali".equals(this.type) && !this.isRegex
                && !SmaliSyntaxCorpus.isPotentialSmaliSyntaxToken(query)
                && !SearchTaskOps.isCommonSmaliWord(query)
                && !SmaliSyntaxCorpus.containsNonPoolContextChar(query);
    }

    void start() {
        SearchFragment fragment = fragmentRef.get();
        if (fragment == null) return;
        DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
        if (activity == null) return;

        final List<TreeNode> results = Collections.synchronizedList(new ArrayList<>());

        // Prepare the progress dialog
        progressDialog = new ProgressManager(activity, false)
                .setOperation(R.string.searching)
                .setText("Found: 0")
                .setCancellable(true)
                .setHideable(false);
        progressDialog.onCancel(() -> {
            if (isFinalized.compareAndSet(false, true)) {
                isStopped = true;
                ExecutorService ex = executor;
                if (ex != null) ex.shutdownNow();
                // On cancel/back press, show what was found so far
                AppExecutors.io().execute(() -> finalizeResults(results));
            }
        });
        progressDialog.show();

        // Cache the content of open editors only if they have unsaved/modified changes
        editorActivity = activity;
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (tab.type == 0 && tab.isModified) {
                UnifiedEditorFragment editorFrag = activity.getFragmentAtIndex(i);
                if (editorFrag != null && editorFrag.getEditor() != null) {
                    String text = editorFrag.getEditor().getText().toString();
                    if (!text.isEmpty()) {
                        openEditorsContent.put(tab.className, text);
                    }
                } else if (tab.content != null && !tab.content.isEmpty()) {
                    openEditorsContent.put(tab.className, tab.content);
                }
            }
        }

        Runnable searchWorker = () -> {
            if (editorActivity.classTree == null) {
                mainHandler.post(() -> onPostExecute(new ArrayList<>()));
                return;
            }

            try {
                java.util.Collection<DexBackedDexFile> live = editorActivity.classTree.getDexFiles();
                synchronized (DexPoolPrefilter.POOL_MATCH_CACHE_LOCK) { DexPoolPrefilter.POOL_TEXT_CACHE.keySet().retainAll(live); DexPoolPrefilter.POOL_FILTER_CACHE.keySet().retainAll(live); DexPoolPrefilter.POOL_MATCH_CACHE.keySet().retainAll(live); }
            } catch (Exception ignored) {}

            // Building the list of classes to search based on the scope
            List<ClassDef> classesToSearch = new ArrayList<>();
            if (scopeClasses != null) {
                for (String className : scopeClasses) {
                    synchronized (editorActivity.classTree) {
                        ClassDef classDef = editorActivity.classTree.getClassMap().get(className);
                        if (classDef != null) classesToSearch.add(classDef);
                    }
                }
            } else {
                synchronized (editorActivity.classTree) {
                    classesToSearch.addAll(editorActivity.classTree.getClassMap().values());
                }
            }

            int total = classesToSearch.size();
            String tempFilterPath = path.isEmpty() ? "" : path.substring(1);
            if (tempFilterPath.endsWith("/"))
                tempFilterPath = tempFilterPath.substring(0, tempFilterPath.length() - 1);
            final String filterPath = tempFilterPath;

            int numThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
            executor = AppExecutors.fixedWorkerPool(numThreads);
            final int finalTotal = total;

            if (poolPrefilterEnabled && total > 0) {
                dexMatchedStrings = SearchTaskOps.buildDexMatchedStrings(this, classesToSearch, numThreads);
            }

            final AtomicInteger nextIndex = new AtomicInteger(0);
            final int chunkSize = 64;
            for (int worker = 0; worker < numThreads; worker++) {
                executor.execute(() -> {
                    while (!isStopped && !Thread.currentThread().isInterrupted()) {
                        int chunkStart = nextIndex.getAndAdd(chunkSize);
                        if (chunkStart >= finalTotal) break;
                        int chunkEnd = Math.min(finalTotal, chunkStart + chunkSize);
                        for (int idx = chunkStart; idx < chunkEnd; idx++) {
                            if (isStopped || Thread.currentThread().isInterrupted()) return;
                            final ClassDef classDef = classesToSearch.get(idx);

                            if (typeIsInteger && !finalIsNumberValid) {
                                updateProgress(processedCount.incrementAndGet(), finalTotal);
                                continue;
                            }

                            if (foundCount.get() >= 250000) {
                                stopSearchWithLimit(activity);
                                return;
                            }

                            if (foundCount.get() >= 1000 && !hasConfirmedLargeSearch) {
                                synchronized (this) {
                                    if (!hasConfirmedLargeSearch) {
                                        if (!warningShown) {
                                            warningShown = true;
                                            mainHandler.post(this::showWarningDialog);
                                        }
                                        while (warningShown && !isStopped) {
                                            try {
                                                this.wait();
                                            } catch (InterruptedException e) {
                                                isStopped = true;
                                            }
                                        }
                                    }
                                }
                            }
                            if (isStopped) return;

                            String fullType = classDef.getType();
                            String className = fullType.substring(1, fullType.length() - 1);

                            String[] excludes = excludeArray;
                            if (excludes.length > 0) {
                                boolean excluded = false;
                                for (String excludePath : excludes) {
                                    if (className.startsWith(excludePath)) {
                                        excluded = true;
                                        break;
                                    }
                                }
                                if (excluded) {
                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                    continue;
                                }
                            }

                            if (scopeClasses == null && !filterPath.isEmpty()) {
                                boolean inPath;
                                if (searchSubfolders) {
                                    inPath = className.startsWith(filterPath);
                                } else {
                                    String parentPath = className.contains("/") ? className.substring(0, className.lastIndexOf('/')) : "";
                                    inPath = parentPath.equals(filterPath);
                                }
                                if (!inPath) {
                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                    continue;
                                }
                            }

                            if (typeIsClassName) {
                                String clsNamePart = className.contains("/") ? className.substring(className.lastIndexOf('/') + 1) : className;
                                boolean matchCls = false;
                                if (queryHasDotOrSlash) {
                                    if (SearchTaskOps.checkMatch(this, className) || SearchTaskOps.checkMatch(this, className.replace('/', '.')))
                                        matchCls = true;
                                } else {
                                    if (SearchTaskOps.checkMatch(this, clsNamePart)) matchCls = true;
                                }
                                if (matchCls) {
                                    if (foundCount.incrementAndGet() >= 250000) {
                                        stopSearchWithLimit(activity);
                                        return;
                                    }
                                    results.add(new TreeNode(clsNamePart, className, 0, false));
                                }
                                updateProgress(processedCount.incrementAndGet(), finalTotal);
                                continue;
                            }

                            List<TreeNode> snippets = new ArrayList<>();
                            boolean match = false;
                            String smali = null;

                            switch (type) {
                                case "Smali":
                                    try {
                                        String openContent = openEditorsContent.get(className);
                                        String pendingSmali = (openContent == null && editorActivity.classTree != null)
                                                ? editorActivity.classTree.getPendingSmaliMap().get(className) : null;

                                        if (openContent != null) {
                                            smali = openContent;
                                        } else if (pendingSmali != null) {
                                            String dexFileName = editorActivity.classTree.findDexFileNameForClass(classDef);
                                            smali = "# " + dexFileName + "\n\n" + SmaliHelper.stripSmaliHeader(pendingSmali);
                                        } else {
                                            if (poolPrefilterEnabled && classDef instanceof DexBackedClassDef) {
                                                DexBackedDexFile dex = ((DexBackedClassDef) classDef).dexFile;
                                                if (dexMatchedStrings.containsKey(dex)) {
                                                    Set<String> matched = dexMatchedStrings.get(dex);
                                                    if (matched != null && matched != DexPoolPrefilter.SKIP_REF_FILTER
                                                            && (matched.isEmpty() || !DexReferenceScan.classReferencesAnyString(classDef, matched))) {
                                                        updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                        continue;
                                                    }
                                                } else if (!DexPoolPrefilter.checkDexPool(dex, query, matchCase)) {
                                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                    continue;
                                                }
                                            }
                                            String rawSmali = SharedSmaliUtils.disassembleClassRaw(classDef);
                                            if (!isRegex && !queryHasNewline && !SmaliSyntaxCorpus.hasWhitespace(query) && !queryCouldMatchHeader && !SearchTaskOps.checkMatch(this, rawSmali)) {
                                                updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                continue;
                                            }
                                            smali = SearchTaskOps.generateSmaliUnpooled(this, classDef, rawSmali);
                                        }

                                        if (!isRegex && !queryHasNewline) {
                                            if (!SearchTaskOps.checkMatch(this, smali)) {
                                                updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                continue;
                                            }
                                        }

                                        if (isRegex || queryHasNewline) {
                                            Pattern pattern = isRegex ? compiledPattern : Pattern.compile(Pattern.quote(query), matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                                            Matcher matcher = RegexGuard.boundedMatcher(pattern, smali);
                                            int lastLineStart = 0;
                                            int lineIdx = 0;
                                            while (true) {
                                                if (isStopped || Thread.currentThread().isInterrupted()) return;
                                                boolean found;
                                                try {
                                                    found = matcher.find();
                                                } catch (StackOverflowError | OutOfMemoryError e) {
                                                    stopSearchWithLimit(activity);
                                                    return;
                                                }
                                                if (!found) break;
                                                if (foundCount.incrementAndGet() >= 250000) {
                                                    stopSearchWithLimit(activity);
                                                    return;
                                                }
                                                int startPos = matcher.start();
                                                int lineStart = smali.lastIndexOf('\n', startPos) + 1;
                                                int lineEnd = smali.indexOf('\n', startPos);
                                                if (lineEnd == -1) lineEnd = smali.length();
                                                if (lineStart != lastLineStart) {
                                                    lineIdx += SearchTaskOps.countNewlines(smali, lastLineStart, lineStart);
                                                    lastLineStart = lineStart;
                                                }
                                                String lineText = smali.substring(lineStart, lineEnd);
                                                TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                snippet.setSnippet(true);
                                                snippet.setLineNumber(lineIdx);
                                                snippets.add(snippet);
                                                match = true;
                                            }
                                        } else {
                                            int start = 0, lineIdx = 0, end;
                                            while ((end = smali.indexOf('\n', start)) != -1) {
                                                if (SearchTaskOps.checkMatchInRange(this, smali, start, end)) {
                                                    if (foundCount.incrementAndGet() >= 250000) {
                                                        stopSearchWithLimit(activity);
                                                        return;
                                                    }
                                                    String lineText = smali.substring(start, end);
                                                    TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                    snippet.setSnippet(true);
                                                    snippet.setLineNumber(lineIdx);
                                                    snippets.add(snippet);
                                                    match = true;
                                                }
                                                start = end + 1;
                                                lineIdx++;
                                            }
                                            if (start < smali.length() && SearchTaskOps.checkMatchInRange(this, smali, start, smali.length())) {
                                                if (foundCount.incrementAndGet() >= 250000) {
                                                    stopSearchWithLimit(activity);
                                                    return;
                                                }
                                                String lineText = smali.substring(start);
                                                TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                snippet.setSnippet(true);
                                                snippet.setLineNumber(lineIdx);
                                                snippets.add(snippet);
                                                match = true;
                                            }
                                        }
                                    } catch (Exception ignored) {
                                    }
                                    break;
                                case "Field name":
                                    for (Field field : classDef.getFields()) {
                                        if (SearchTaskOps.checkMatch(this, field.getName())) {
                                            if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                            if (smali == null) smali = SearchTaskOps.generateSmaliSafe(this, classDef);
                                            String snippetText = ".field " + AccessFlags.formatAccessFlagsForField(field.getAccessFlags()) + " " + field.getName() + ":" + field.getType();
                                            int lineIdx = SmaliSearchText.declarationLine(smali, ".field", field.getName() + ":" + field.getType());
                                            TreeNode snippet = new TreeNode(snippetText, className, 0, false);
                                            snippet.setSnippet(true);
                                            snippet.setLineNumber(lineIdx != -1 ? lineIdx : 0);
                                            SearchTaskOps.preHighlightSnippet(snippet, highlightQuery);
                                            snippets.add(snippet);
                                            match = true;
                                        }
                                    }
                                    break;
                                case "Method name":
                                    for (Method method : classDef.getMethods()) {
                                        if (SearchTaskOps.checkMatch(this, method.getName())) {
                                            if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                            if (smali == null) smali = SearchTaskOps.generateSmaliSafe(this, classDef);
                                            StringBuilder desc = new StringBuilder("(");
                                            for (MethodParameter param : method.getParameters()) desc.append(param.getType());
                                            desc.append(")").append(method.getReturnType());
                                            String snippetText = ".method " + AccessFlags.formatAccessFlagsForMethod(method.getAccessFlags()) + " " + method.getName() + desc;
                                            int lineIdx = SmaliSearchText.declarationLine(smali, ".method", method.getName() + desc);
                                            TreeNode snippet = new TreeNode(snippetText, className, 0, false);
                                            snippet.setSnippet(true);
                                            snippet.setLineNumber(lineIdx != -1 ? lineIdx : 0);
                                            SearchTaskOps.preHighlightSnippet(snippet, highlightQuery);
                                            snippets.add(snippet);
                                            match = true;
                                        }
                                    }
                                    break;
                                case "String":
                                    String openContentStr = openEditorsContent.get(className);
                                    boolean hasPendingStr = editorActivity.classTree.getPendingSmaliMap().containsKey(className);
                                    if (openContentStr != null || hasPendingStr || SearchTaskOps.hasMatchingString(this, classDef)) {
                                        smali = openContentStr != null ? openContentStr : SearchTaskOps.generateSmaliSafe(this, classDef);
                                        for (SmaliSearchText.Literal literal : SmaliSearchText.literals(smali)) {
                                            if (isStopped || Thread.currentThread().isInterrupted()) return;
                                            if (!SearchTaskOps.checkMatch(this, literal.value())) continue;
                                            if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                            TreeNode snippet = new TreeNode(literal.source(), className, 0, false);
                                            snippet.setSnippet(true);
                                            snippet.setLineNumber(literal.line());
                                            if (literal.enclosingMethod() != null) {
                                                snippet.setEnclosingMethod(literal.enclosingMethod());
                                                snippet.setMethodLineNumber(literal.methodStartLine());
                                                snippet.setSubtitle(literal.enclosingMethod() + " · Line " + (literal.line() + 1));
                                            } else {
                                                snippet.setSubtitle("Line " + (literal.line() + 1));
                                            }
                                            SearchTaskOps.preHighlightSnippet(snippet, highlightQuery);
                                            snippets.add(snippet);
                                            match = true;
                                        }
                                    }
                                    break;
                                case "Integer":
                                    boolean hasMatched = false;
                                    for (Method method : classDef.getMethods()) {
                                        MethodImplementation impl = method.getImplementation();
                                        if (impl != null) {
                                            for (Instruction inst : impl.getInstructions()) {
                                                if (inst instanceof NarrowLiteralInstruction) {
                                                    if (((NarrowLiteralInstruction) inst).getNarrowLiteral() == (int) finalTargetValue) { hasMatched = true; break; }
                                                } else if (inst instanceof WideLiteralInstruction) {
                                                    if (((WideLiteralInstruction) inst).getWideLiteral() == finalTargetValue) { hasMatched = true; break; }
                                                }
                                            }
                                        }
                                        if (hasMatched) break;
                                    }
                                    if (!hasMatched) {
                                        for (Field field : classDef.getFields()) {
                                            EncodedValue initialValue = field.getInitialValue();
                                            if (initialValue instanceof IntEncodedValue) {
                                                if (((IntEncodedValue) initialValue).getValue() == (int) finalTargetValue) { hasMatched = true; break; }
                                            } else if (initialValue instanceof LongEncodedValue) {
                                                if (((LongEncodedValue) initialValue).getValue() == finalTargetValue) { hasMatched = true; break; }
                                            }
                                        }
                                    }

                                    if (hasMatched) {
                                        try {
                                            smali = SearchTaskOps.generateSmali(this, classDef);
                                            String[] lines = smali.split("\n");
                                            String pattern = highlightQuery;
                                            for (int i = 0; i < lines.length; i++) {
                                                String line = lines[i];
                                                if (line.toLowerCase().contains(pattern)) {
                                                    int idxLine = line.toLowerCase().indexOf(pattern);
                                                    char next = (idxLine + pattern.length() < line.length()) ? line.charAt(idxLine + pattern.length()) : ' ';
                                                    if (Character.isLetterOrDigit(next))
                                                        continue;
                                                    if (foundCount.incrementAndGet() >= 250000) {
                                                        stopSearchWithLimit(activity);
                                                        return;
                                                    }
                                                    TreeNode snippet = new TreeNode(line.trim(), className, 0, false);
                                                    snippet.setSnippet(true);
                                                    snippet.setLineNumber(i);
                                                    SearchTaskOps.preHighlightSnippet(snippet, highlightQuery);
                                                    snippets.add(snippet);
                                                    match = true;
                                                }
                                            }
                                        } catch (Exception ignored) {
                                        }
                                    }
                                    break;
                            }

                            if (match) {
                                TreeNode classNode = new TreeNode(className.substring(className.lastIndexOf('/') + 1), className, 0, false);
                                if (!snippets.isEmpty()) {
                                    classNode.setChildren(snippets);
                                    classNode.setExpanded(true);
                                }
                                results.add(classNode);
                            }
                            updateProgress(processedCount.incrementAndGet(), finalTotal);
                        }
                    }
                });
            }

            executor.shutdown();
            try {
                executor.awaitTermination(1, TimeUnit.HOURS);
            } catch (InterruptedException ignored) {
            }

            if (isFinalized.compareAndSet(false, true)) {
                finalizeResults(results);
            }
        };
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(searchWorker);
        progressDialog.bindFuture(future);
    }

    private void finalizeResults(List<TreeNode> results) {
        List<TreeNode> tree;
        if (results.isEmpty()) {
            tree = new ArrayList<>();
        } else {
            List<TreeNode> snapshot;
            synchronized (results) {
                snapshot = new ArrayList<>(results);
            }
            
            snapshot.sort(Comparator.comparing(TreeNode::getFullName));

            tree = SearchFragment.buildSearchTreeStructure(snapshot);
            tree.sort((n1, n2) -> {
                if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                return n1.getName().compareTo(n2.getName());
            });
        }

        mainHandler.post(() -> onPostExecute(tree));
    }

    private void stopSearchWithLimit(final DexEditorActivity activity) {
        if (!isStopped) {
            isStopped = true;
            ExecutorService ex = executor;
            if (ex != null) ex.shutdownNow();
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            mainHandler.post(() ->
                    MpFeedback.show(activity, activity.getString(R.string.search_exceed), null));
        }
    }

    private void updateProgress(int processed, int total) {
        long now = System.currentTimeMillis();
        long last = lastProgressUpdateTime.get();
        // The final update (processed == total) is always delivered so the dialog reaches 100%.
        boolean isFinalUpdate = processed >= total;
        if (!isFinalUpdate) {
            // Rate limit: at most one UI post per interval, and only one worker wins the window.
            // Previously `isStopped` forced a post for every remaining class, flooding the main thread.
            if (now - last <= SearchFragment.PROGRESS_UPDATE_INTERVAL_MS) return;
            if (!lastProgressUpdateTime.compareAndSet(last, now)) return;
        } else {
            lastProgressUpdateTime.set(now);
        }
        if (progressDialog != null) {
            progressDialog.setProgress(processed, total);
            progressDialog.setText("Found: " + foundCount.get());
        }
    }

    private void showWarningDialog() {
        SearchFragment fragment = fragmentRef.get();
        if (fragment == null) return;
        DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.warning)
                .setMessage(R.string.kres)
                .setPositiveButton(R.string.cont, (dialog, which) -> {
                    synchronized (this) {
                        hasConfirmedLargeSearch = true;
                        warningShown = false;
                        this.notifyAll();
                    }
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> {
                    isStopped = true;
                    synchronized (this) {
                        warningShown = false;
                        this.notifyAll();
                    }
                })
                .setCancelable(false));
    }

    private void onPostExecute(final List<TreeNode> tree) {
        if (progressDialog != null) {
            progressDialog.onFinished(); progressDialog.dismiss();
        }
        SearchFragment fragment = fragmentRef.get(); if (fragment == null) return; fragment.currentQuery = query; final DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
        if (activity != null) {
            activity.searchNodes.clear(); activity.searchNodes.addAll(tree); fragment.updateSearchInfoBar(); fragment.updateUIState();
            if (fragment.adapter != null) {
                fragment.adapter.setSearchList(true, highlightQuery); fragment.adapter.refreshVisibleNodes(); fragment.adapter.notifyDataSetChanged();
            }
        }
    }

}
