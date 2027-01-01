package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorSearchScan.SearchResult;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Grouped rendering and navigation for SOEditor search results:
 * results group by containing function for code sections, by section
 * otherwise; taps open the function detail screen or the hex editor.
 * Ported from upstream SOEditorActivity search-result grouping.
 */
final class SOEditorSearchNav {

    private SOEditorSearchNav() {
    }

    /** Groups results by containing function (code sections) or by section. */
    static List<SearchGroup> groupSearchResults(SOEditorActivity activity, List<SearchResult> results) {
        Map<String, SearchGroup> map = new LinkedHashMap<>();
        for (SearchResult r : results) {
            SOEditorActivity.FunctionEntry fe = isCodeSection(r.section)
                    ? activity.elfLoad.findFunctionByAddress(activity, r.va) : null;
            SearchGroup group;
            if (fe != null) {
                String key = "f:" + fe.va;
                group = map.get(key);
                if (group == null) {
                    group = new SearchGroup();
                    group.function = fe;
                    String fn = fe.name == null || fe.name.isEmpty()
                            ? activity.formatHex(fe.va) : fe.name;
                    group.title = activity.getString(R.string.so_editor_search_group_function, fn);
                    map.put(key, group);
                }
            } else {
                String sec = r.section == null || r.section.isEmpty()
                        ? activity.getString(R.string.so_editor_search_group_unknown) : r.section;
                String key = "s:" + sec;
                group = map.get(key);
                if (group == null) {
                    group = new SearchGroup();
                    group.title = activity.getString(R.string.so_editor_search_group_section, sec);
                    map.put(key, group);
                }
            }
            group.results.add(r);
        }
        List<SearchGroup> groups = new ArrayList<>(map.values());
        for (SearchGroup group : groups) {
            group.subtitle = group.function != null
                    ? activity.getString(R.string.so_editor_search_group_function_meta,
                    activity.formatHex(group.function.va), group.results.size())
                    : activity.getString(R.string.so_editor_search_group_section_meta,
                    group.results.size());
        }
        return groups;
    }

    private static boolean isCodeSection(String section) {
        if (section == null) return false;
        return section.equals(".text") || section.equals(".plt")
                || section.equals(".plt.sec") || section.equals(".plt.got")
                || section.equals(".init") || section.equals(".fini");
    }

    static LinearLayout makeSearchGroupHeader(SOEditorActivity activity, SearchGroup group, int onSurfaceVariant) {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(4));

        TextView title = new TextView(activity);
        title.setText(group.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(onSurfaceVariant);
        AppFont.applyTo(title);

        TextView sub = new TextView(activity);
        sub.setText(group.subtitle);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sub);
        header.addView(title);
        header.addView(sub);
        return header;
    }

    /** Opens a result in the function detail screen or the hex editor. */
    static void openSearchResult(SOEditorActivity activity, SearchResult r) {
        if (r == null || activity.soPath == null) return;
        SOEditorActivity.FunctionEntry fe = isCodeSection(r.section)
                ? activity.elfLoad.findFunctionByAddress(activity, r.va) : null;
        if (fe != null) {
            int tab = (r.type == SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY
                    || r.type == SOEditorSearchScan.SEARCH_TYPE_IMMEDIATE)
                    ? FunctionDetailActivity.TAB_DISASSEMBLY
                    : FunctionDetailActivity.TAB_HEX;
            activity.functionNav.openFunctionDetail(activity, fe, tab, false);
            return;
        }
        try {
            Intent intent = new Intent(activity, HexEditorActivity.class)
                    .putExtra("path", activity.soPath)
                    .putExtra("offset", Math.max(0L, r.offset));
            activity.functionNav.putWritebackMetadata(activity, intent);
            activity.startActivity(intent);
        } catch (Exception e) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_search_nav_failed,
                    Exceptions.briefMessage(e)), null);
        }
    }

    static final class SearchGroup {
        SOEditorActivity.FunctionEntry function;
        String title;
        String subtitle;
        final List<SearchResult> results = new ArrayList<>();
    }
}
