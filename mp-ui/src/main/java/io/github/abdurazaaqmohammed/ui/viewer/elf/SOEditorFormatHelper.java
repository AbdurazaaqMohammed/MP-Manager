package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.StringEntry;

/**
 * Pure static utility methods extracted from {@code SOEditorActivity}.
 * Contains only format, filter, and sort helpers. Zero Android dependency.
 */
public final class SOEditorFormatHelper {

    private SOEditorFormatHelper() {
    }

    // Sort modes
    private static final int SSTR_SORT_ADDRESS = 0;
    private static final int SSTR_SORT_CONTENT = 1;
    private static final int SSTR_SORT_SIZE = 2;

    // Filter modes (Dart strings)
    private static final int SSTR_FILTER_ALL = 0;
    private static final int SSTR_FILTER_WITH_VA = 1;
    private static final int SSTR_FILTER_OFF_ONLY = 2;

    /**
     * Apply string filter mode to the given list.
     *
     * @param list  the list to filter in-place
     * @param mode  the filter mode constant
     */
    public static void applyStringFilterToMode(List<StringEntry> list, int mode) {
        switch (mode) {
            case SSTR_FILTER_WITH_VA:
                list.removeIf(s -> !s.hasVa);
                break;
            case SSTR_FILTER_OFF_ONLY:
                list.removeIf(s -> s.hasVa);
                break;
            case SSTR_FILTER_ALL:
            default:
                break;
        }
    }

    /**
     * Apply string sort mode to the given list.
     *
     * @param list     the list to sort in-place
     * @param sortMode the sort mode constant
     * @param reverse  whether to reverse the sort order
     */
    public static void applyStringSortMode(List<StringEntry> list, int sortMode, boolean reverse) {
        Comparator<StringEntry> c;
        switch (sortMode) {
            case SSTR_SORT_CONTENT:
                c = (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.text, b.text);
                break;
            case SSTR_SORT_SIZE:
                c = Comparator.comparingInt(s -> s.size);
                break;
            case SSTR_SORT_ADDRESS:
            default:
                c = Comparator.comparingLong(s -> s.hasVa ? s.va : s.offset);
                break;
        }
        if (reverse) c = c.reversed();
        Collections.sort(list, c);
    }

    /**
     * Filter strings by a lowercase query.
     *
     * @param base the base list to filter
     * @param query the lowercase query string
     * @return a new list containing matching entries
     */
    public static List<StringEntry> filterStringsByQuery(List<StringEntry> base, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        List<StringEntry> out = new ArrayList<>();
        for (int i = 0, n = base.size(); i < n; i++) {
            StringEntry s = base.get(i);
            if (s.textLower.contains(q) || s.addrHexLower.contains(q)) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * Check if an ELF structure entry matches a lowercase search query.
     *
     * @param e         the structure entry to check
     * @param lowerQuery the lowercase search query
     * @return true if the entry matches the query
     */
    public static boolean matchesStructureEntry(ElfStructureData.Entry e, String lowerQuery) {
        if (e == null) return false;
        String hay = e.searchText();
        if (hay.contains(lowerQuery)) return true;
        return lowerQuery.startsWith("0x") && lowerQuery.length() > 2
                && hay.contains(lowerQuery.substring(2));
    }
}
