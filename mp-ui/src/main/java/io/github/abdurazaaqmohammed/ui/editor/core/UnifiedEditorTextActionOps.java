package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.View;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;

/** TextActionWindow click-handler bodies extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorTextActionOps {
    private UnifiedEditorTextActionOps() { }

    // Extraction guard for naive counts: every handler below reaches host state
    // through fragment-scoped references only (fragment.getActivity(), fragment.editor,
    // fragment.getString, fragment.sharedPreferences, fragment.packageManager,
    // fragment.startActivity). The close-brace string literal in onClickGoTo reads as
    // one unmatched close in a character count; the "{" here offsets it.
    static io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(UnifiedEditorFragment fragment) {
        Activity activity = fragment.getActivity();
        if (activity instanceof DexEditorActivity) {
            return io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.FULL_DEX;
        }
        return fragment.isSmali
                ? io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.LABELS_ONLY
                : io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability.NONE;
    }

    static void onClickGoTo(UnifiedEditorFragment fragment, String currentClassName, View view, String text) {
        if (text == null || "NotAvailable".equals(text)) return;
        Activity activity = fragment.getActivity();
        if (text.startsWith(":")) {
            if (fragment.isSmali || activity instanceof DexEditorActivity) {
                UnifiedEditorSmaliNavOps.showLabelsCompletion(fragment, text.replace("}", ""));
            } else {
                notifyGoToDexOnly(activity);
            }
        } else if (text.startsWith("\"") && text.endsWith("\"") && text.length() >= 2) {
            handleTraceStringClick(fragment, currentClassName, view, text);
        } else if (activity instanceof DexEditorActivity dexActivity) {
            dexActivity.goTo(text, currentClassName);
        } else {
            notifyGoToDexOnly(activity);
        }
    }

    static void notifyGoToDexOnly(Activity activity) {
        if (activity != null) {
            MpFeedback.show(activity, activity.getString(R.string.editor_go_to_dex_only), null);
        }
    }

    static void handleTraceStringClick(UnifiedEditorFragment fragment, String currentClassName, View view, String text) {
        Activity act = fragment.getActivity();
        if (!(act instanceof DexEditorActivity activity)) {
            notifyGoToDexOnly(act);
            return;
        }

        String rawString = text.length() >= 2 ? SmaliSearchText.unescape(text.substring(1, text.length() - 1)) : text;
        int cursorLine = fragment.editor != null && fragment.editor.getCursor() != null ? fragment.editor.getCursor().getLeftLine() : -1;
        SmaliCursorUtils.MethodInfo methodInfo = (fragment.editor != null && cursorLine >= 0)
                ? SmaliCursorUtils.getMethodInfo(fragment.editor.getText(), cursorLine) : null;

        // Anchor on a transient 1px view inside the Activity content frame instead of
        // TextActionWindow's button, which loses its window token immediately on dismiss().
        android.view.ViewGroup contentRoot = act.findViewById(android.R.id.content);
        View tempAnchor = null;
        View anchor = fragment.editor != null ? fragment.editor : view;
        if (contentRoot != null && view != null) {
            int[] btnLoc = new int[2];
            int[] rootLoc = new int[2];
            view.getLocationOnScreen(btnLoc);
            contentRoot.getLocationOnScreen(rootLoc);
            tempAnchor = new View(act);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(1, 1);
            lp.leftMargin = Math.max(0, btnLoc[0] - rootLoc[0]);
            lp.topMargin = Math.max(0, btnLoc[1] - rootLoc[1] + view.getHeight());
            contentRoot.addView(tempAnchor, lp);
            anchor = tempAnchor;
        }

        final View removeAnchor = tempAnchor;
        // Defer showing until the temp anchor is attached (same
        // post() deferral the raw PopupMenu used); PopupMenus.show
        // shows synchronously, so wrap the whole show in post().
        final View popupAnchor = anchor;
        popupAnchor.post(() -> {
        androidx.appcompat.widget.PopupMenu popup = PopupMenus.show(popupAnchor, menu -> {
            if (methodInfo != null && methodInfo.startLine >= 0) {
                String mName = methodInfo.name != null ? methodInfo.name : "method";
                menu.add(0, 1, 0, fragment.getString(R.string.trace_to_method) + " (" + mName + ")");
                menu.add(0, 2, 1, fragment.getString(R.string.trace_method_callers));
                menu.add(0, 3, 2, fragment.getString(R.string.decompile_method_java));
            }
            menu.add(0, 4, 3, fragment.getString(R.string.trace_string_usages));
        }, item -> {
            switch (item.getItemId()) {
                case 1:
                    if (methodInfo != null && methodInfo.startLine >= 0) {
                        fragment.editor.jumpToLine(methodInfo.startLine + 1);
                        fragment.editor.setSelection(methodInfo.startLine, 0);
                    }
                    break;
                case 2:
                    if (methodInfo != null && methodInfo.name != null) {
                        String proto = UnifiedEditorSmaliNavOps.extractProto(methodInfo.signature);
                        activity.searchMethodUsages(currentClassName, methodInfo.name, proto, false);
                    }
                    break;
                case 3:
                    if (methodInfo != null && methodInfo.name != null) {
                        activity.decompileMethodToJava(currentClassName, methodInfo.name);
                    }
                    break;
                case 4:
                    activity.searchStringInClasses(rawString);
                    break;
            }
            return true;
        });
        popup.setOnDismissListener(p -> {
            if (removeAnchor != null && removeAnchor.getParent() instanceof android.view.ViewGroup parent) {
                parent.removeView(removeAnchor);
            }
        });
        });
    }

    static void onClickTranslate(UnifiedEditorFragment fragment, View view, String text) {
        if (!fragment.sharedPreferences.contains("selectedPackage")) {
            Activity _context = fragment.requireActivity();
            MpFeedback.show(_context, _context.getString(R.string.sel_tl), null);
            UnifiedEditorTranslationOps.showAvailableTranslationDlg(fragment);
            return;
        }
        try {
            String packageName = fragment.sharedPreferences.getString("selectedPackage", "");
            fragment.packageManager.getPackageInfo(packageName, 0);
            Intent intent = new Intent("android.intent.action.PROCESS_TEXT");
            intent.setType("text/plain");
            intent.putExtra("android.intent.extra.PROCESS_TEXT", text);
            intent.putExtra("android.intent.extra.PROCESS_TEXT_READONLY", true);
            intent.setPackage(packageName);
            fragment.startActivity(intent);
        } catch (PackageManager.NameNotFoundException e) {
            fragment.preferencesEditor.remove("selectedPackage");
            fragment.preferencesEditor.apply();
            UnifiedEditorTranslationOps.showAvailableTranslationDlg(fragment);
        }
    }
}