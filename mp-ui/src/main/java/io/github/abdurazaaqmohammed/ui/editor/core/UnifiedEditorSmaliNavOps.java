package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliLabelDialog;
import java.util.List;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import java.util.Objects;
import android.app.Activity;
import android.view.View;

/** Smali navigation entry points extracted from UnifiedEditorFragment (W-13 pass 2). */
final class UnifiedEditorSmaliNavOps {

    private UnifiedEditorSmaliNavOps() {
    }

    static void showMethodFieldList(UnifiedEditorFragment fragment) {
        if (!fragment.isSmali) return;
        AppExecutors.mainHandler().post(() -> {
            if (fragment.getActivity() instanceof DexEditorActivity activity)
                activity.showSmaliNavigationForClass(fragment.className, fragment.title, fragment.editor.getCursor().getLeftLine());
        });
    }

    static void updateEditorLineNumber(UnifiedEditorFragment fragment, String lineNumber) {
        if (lineNumber == null || lineNumber.isEmpty()) return;
        try {
            int lineNum = (int) Math.floor(Double.parseDouble(lineNumber));
            fragment.navigateTo(lineNum, null);
        } catch (Exception e) {
            MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.invalid_line_number, lineNumber), null);
        }
    }

    static void smali2java(UnifiedEditorFragment fragment) {
        android.app.Activity act = fragment.getActivity();
        if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).smali2java(fragment);
        }
    }

    static void showInstructionsQuery(UnifiedEditorFragment fragment) {
        String instruction = fragment.getCurrentLineSmaliInstruction();
        if (instruction != null) {
            new SmaliInstructionsDialog(fragment.requireContext(), "smali_instructions.txt", instruction).show();
        } else {
            new SmaliInstructionsDialog(fragment.requireContext(), "smali_instructions.txt").show();
        }
    }

    static String extractProto(String signature) {
        if (signature == null) return "()V";
        int p = signature.indexOf('(');
        return p != -1 ? signature.substring(p).trim() : "()V";
    }

    static void showLabelsCompletion(UnifiedEditorFragment fragment, final String query) {
        int editorLineNumber = fragment.editor.getCursor().getLeftLine();
        List<String> labelList = SmaliCursorUtils.extractAllLabelLines(fragment.editor.getText(), fragment.currentMethodInfo);
        if (labelList.isEmpty()) labelList = SmaliCursorUtils.extractAllLabelLines(fragment.editor.getText(), editorLineNumber);
        SmaliLabelDialog dialog = new SmaliLabelDialog(fragment.requireContext(), labelList, query, editorLineNumber);
        dialog.setOnLabelClickListener(selectedLabel -> {
            int lineNumber = Integer.parseInt(selectedLabel.substring(1, selectedLabel.indexOf(']'))) - 1;
            String lineContent = fragment.editor.getText().getLineString(lineNumber);
            int columnPos = lineContent.indexOf(query);
            if (columnPos >= 0) {
                fragment.editor.setSelection(lineNumber, columnPos);
                fragment.editor.ensurePositionVisible(lineNumber, columnPos);
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    static void loadSmaliInBackground(UnifiedEditorFragment fragment) {
        Activity activity = fragment.getActivity();
        if (!(activity instanceof DexEditorActivity dexActivity)) return;
        if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            try {
                String smaliCode = dexActivity.classTree.getSmaliByType(
                        Objects.requireNonNull(dexActivity.classTree.getClassMap().get(fragment.className)));
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (!fragment.isAdded()) return;
                    if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.GONE);
                    fragment.initialContentText = smaliCode;
                    fragment.isInitializing = true;
                    fragment.contentApplied = true;
                    fragment.editor.setText(smaliCode);
                    UnifiedEditorSessionOps.bindDexBusinessSession(fragment, smaliCode);
                    DexEditorActivity.EditorTab tab = dexActivity.getTabForClassName(fragment.className);
                    if (tab != null) {
                        tab.content = smaliCode;
                        if (tab.originalContent == null) tab.originalContent = smaliCode;
                    }
                    postInitialize(fragment, false);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.GONE);
                });
            }
        });
    }

    static void updateSmaliCursorInfo(UnifiedEditorFragment fragment) {
        Cursor cursor = fragment.editor.getCursor();
        Content text = fragment.editor.getText();
        int line = cursor.getLeftLine() + 1;
        int column = cursor.getLeftColumn() + 1;
        if (!fragment.isReload && !fragment.isInitializing && !fragment.isClosing) {
            fragment.positionManager.savePosition(fragment.className, cursor.getLeftLine(), cursor.getLeftColumn());
        }
        fragment.currentMethodInfo = SmaliCursorUtils.getMethodInfo(text, cursor.getLeftLine());
        StringBuilder positionText = new StringBuilder();
        positionText.append(String.format("%d:%d", line, column));
        if (fragment.currentMethodInfo != null && fragment.currentMethodInfo.startLine != -1 && fragment.currentMethodInfo.endLine != -1) {
            positionText.append(" [").append(fragment.currentMethodInfo.startLine + 1).append("-").append(fragment.currentMethodInfo.endLine + 1).append("]");
        }
        if (cursor.isSelected()) {
            String selectedText = text.subSequence(cursor.getLeft(), cursor.getRight()).toString();
            positionText.append(" (").append(selectedText.length()).append(")");
        }
        if (fragment.textviewLineNo != null) fragment.textviewLineNo.setText(positionText.toString());
        String currentElement;
        if (fragment.currentMethodInfo != null && fragment.currentMethodInfo.name != null) {
            currentElement = fragment.currentMethodInfo.getDisplayName() + "()";
        } else {
            currentElement = SmaliCursorUtils.getCurrentMethodOrFieldName(text, cursor.getLeftLine());
        }
        if (fragment.methodName != null) fragment.methodName.setText(currentElement != null ? currentElement : fragment.getString(R.string.ellipsis));
    }

    static void postInitialize(UnifiedEditorFragment fragment, boolean skipRestorePosition) {
        Activity activity = fragment.getActivity();
        boolean pendingInFlight = false;
        if (fragment.isSmali && activity instanceof DexEditorActivity) {
            DexEditorActivity.EditorTab tab = null;
            for (DexEditorActivity.EditorTab t : ((DexEditorActivity) activity).tabs) {
                if (t.className.equals(fragment.className) && t.type == 0) {
                    tab = t;
                    break;
                }
            }
            if (tab != null) {
                if (fragment.type == UnifiedEditorFragment.TYPE_JAVA) fragment.editor.setEditable(false);
                else fragment.editor.setEditable(!tab.isReadOnly);
                if (tab.pendingLine >= 0) {
                    pendingInFlight = true;
                    retryPendingNavigation(fragment, 0);
                }
            }
        }
        AppExecutors.mainHandler().post(() -> fragment.isInitializing = false);
        if (!skipRestorePosition && !pendingInFlight && fragment.positionManager != null) {
            AppExecutors.mainHandler().postDelayed(() -> {
                try {
                    EditorPositionManager.Position pos = fragment.positionManager.getPosition(fragment.className);
                    if (pos != null && pos.lineno >= 0 && pos.lineno < fragment.editor.getText().getLineCount()) {
                        fragment.editor.getCursor().set(pos.lineno, 0);
                        try {
                            fragment.editor.getCursor().set(pos.lineno, pos.column);
                        } catch (Exception ignored) {
                        }
                        UnifiedEditorNavigationOps.scrollSelectionIntoView(fragment);
                    }
                } catch (Exception ignored) {}
            }, 100);
        }
    }

    /** Keeps asking {@link #consumePendingNavigation()} until the editor can scroll. */
    private static void retryPendingNavigation(UnifiedEditorFragment fragment, final int attempt) {
        if (consumePendingNavigation(fragment)) return;
        if (attempt >= 30) return; // ~3s; the pending info stays for later attempts
        AppExecutors.mainHandler().postDelayed(() -> retryPendingNavigation(fragment, attempt + 1), 100);
    }

    /**
     * Consumes the tab's pending search-result navigation when the editor is
     * actually able to scroll to it: attached, shown (the editor ViewPager can
     * still be GONE while the search list is on screen) and loaded. When it is
     * not ready yet the pending info is kept and the caller may retry, so the
     * jump lands on the right line at once instead of scrolling somewhere the
     * view only settles on later.
     *
     * @return true when there is nothing pending (or it was consumed here)
     */
    static boolean consumePendingNavigation(UnifiedEditorFragment fragment) {
        if (fragment.editor == null || !fragment.isSmali) return true;
        Activity activity = fragment.getActivity();
        if (!(activity instanceof DexEditorActivity)) return true;
        DexEditorActivity.EditorTab tab = null;
        for (DexEditorActivity.EditorTab t : ((DexEditorActivity) activity).tabs) {
            if (t.className.equals(fragment.className) && t.type == 0) {
                tab = t;
                break;
            }
        }
        if (tab == null || tab.pendingLine < 0) return true;
        if (!fragment.editor.isAttachedToWindow() || !fragment.editor.isShown() || fragment.editor.getWidth() == 0
                || fragment.editor.getText().getLineCount() <= tab.pendingLine) {
            return false; // not ready yet: keep pending so the next attempt lands correctly
        }
        int line = tab.pendingLine;
        int col = tab.pendingColumn;
        String q = tab.pendingQuery;
        tab.pendingLine = -1;
        tab.pendingColumn = -1;
        tab.pendingQuery = null;
        UnifiedEditorNavigationOps.navigateTo(fragment, line, col, q);
        return true;
    }

    static void extractMethodFieldInfo(UnifiedEditorFragment fragment, final String target) {
        if (!fragment.isSmali) return;
        new ExtractMethodFieldInfoTask(fragment, target).execute();
    }

    static String getCurrentLineSmaliInstruction(UnifiedEditorFragment fragment) {
        if (!fragment.isSmali) return null;
        Cursor cursor = fragment.editor.getCursor();
        Content content = fragment.editor.getText();
        int line = cursor.getLeftLine();
        String lineText = content.getLineString(line);
        String trimmed = lineText.trim();
        if (trimmed.isEmpty()) return null;
        int endOfFirstWord = 0;
        while (endOfFirstWord < trimmed.length()) {
            char c = trimmed.charAt(endOfFirstWord);
            if (Character.isWhitespace(c) || c == '{' || c == '}' || c == ';') break;
            endOfFirstWord++;
        }
        String firstWord = trimmed.substring(0, endOfFirstWord);
        return SmaliInstructionHelper.isSmaliInstruction(firstWord) ? firstWord : null;
    }

}
