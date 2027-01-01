package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxInfo;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment.SyntaxEntry;

/** Built-in syntax catalog plus dp and theme helpers extracted from UnifiedEditorFragment (W-13 pass 1). */
final class UnifiedEditorSyntaxCatalog {

    private UnifiedEditorSyntaxCatalog() {
    }

    // Built-in scopes use assets/fast_syntaxes; TextMate initializes lazily only for user custom syntaxes.
    private static final String[] SYNTAX_LABELS = {
            "Plain Text", "Smali", "XML", "AXML", "Java", "C", "C++", "Python", "Lua", "JavaScript",
            "HTML", "CSS", "Markdown", "JSON", "Rust", "Shell", "Prop"
    };
    private static final String[] SYNTAX_SCOPES = {
            null, "source.smali", "text.xml", "text.xml", "source.java", "source.c", "source.cpp", "source.python",
            "source.lua", "source.js", "text.html.basic", "source.css", "text.html.markdown", "source.json",
            "source.rust", "source.shell", "source.prop"
    };

    @NonNull
    static List<SyntaxEntry> buildVisibleSyntaxEntries(@NonNull Context context) {
        List<SyntaxEntry> entries = new ArrayList<>();
        entries.add(new SyntaxEntry(SYNTAX_LABELS[0], SYNTAX_SCOPES[0], false));
        for (int i = 1; i < SYNTAX_LABELS.length; i++) {
            if (!CustomSyntaxManager.isBuiltInHidden(context, SYNTAX_LABELS[i])) {
                entries.add(new SyntaxEntry(SYNTAX_LABELS[i], SYNTAX_SCOPES[i], false));
            }
        }
        List<CustomSyntaxInfo> customList = CustomSyntaxManager.listCustomSyntaxes(context);
        for (CustomSyntaxInfo info : customList) {
            entries.add(new SyntaxEntry(info.displayName, info.scopeName, true));
        }
        return entries;
    }

    static int indexOfSyntaxScope(@NonNull List<SyntaxEntry> entries, @Nullable String scope) {
        if (scope == null) return 0;
        for (int i = 0; i < entries.size(); i++) {
            if (scope.equals(entries.get(i).scope)) return i;
        }
        return 0;
    }

    static boolean hasSyntaxScope(@NonNull List<SyntaxEntry> entries, @NonNull String scope) {
        for (SyntaxEntry entry : entries) {
            if (scope.equals(entry.scope)) return true;
        }
        return false;
    }

    static boolean isBuiltInScopeVisible(@NonNull Context context, @Nullable String scope) {
        if (scope == null) return true;
        for (int i = 1; i < SYNTAX_LABELS.length; i++) {
            if (scope.equals(SYNTAX_SCOPES[i])
                    && !CustomSyntaxManager.isBuiltInHidden(context, SYNTAX_LABELS[i])) {
                return true;
            }
        }
        return false;
    }

    static int dpToPx(@NonNull Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    static int resolveThemeResource(@NonNull Context context, int attr) {
        TypedValue tv = new TypedValue();
        return context.getTheme().resolveAttribute(attr, tv, true) ? tv.resourceId : 0;
    }

    static int resolveThemeColor(@NonNull Context context, int attr, int fallback) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) {
                return ContextCompat.getColor(context, tv.resourceId);
            }
            return tv.data;
        }
        return fallback;
    }
}
