package io.github.abdurazaaqmohammed.domain.compare;

import java.util.List;

/**
 * Pure diff-row classification and counting from CompareDexActivity.
 * The original classifies rows by the DiffRow.Tag field (EQUAL, DELETE,
 * INSERT, CHANGE), not by a line-prefix symbol. This class takes the tag
 * name as a String, because the tag enum lives outside java.*. Each method
 * below keeps the original condition exactly. Null tags follow the same
 * comparison result as the original enum compare; see each method.
 */
public final class DiffStatsRules {

    public static final DiffStatsRules defaultInstance = new DiffStatsRules();

    private DiffStatsRules() {
    }

    /** Original CompareDexActivity.java:475-477 and :1166-1169: a row is a
     * difference when its tag is not EQUAL. The original enum compare lets
     * a null tag pass this test, so null returns true here too. */
    public boolean isDifference(String tag) {
        return !"EQUAL".equals(tag);
    }

    /** Original CompareDexActivity.java:2162-2177, backgroundColor: the old
     * side gets the deleted background for DELETE and CHANGE. All other
     * tags, including null, return 0 there, so they return false here. */
    public boolean hasOldSideHighlight(String tag) {
        return "DELETE".equals(tag) || "CHANGE".equals(tag);
    }

    /** Original CompareDexActivity.java:2162-2177, backgroundColor: the new
     * side gets the inserted background for INSERT and CHANGE. All other
     * tags, including null, return 0 there, so they return false here. */
    public boolean hasNewSideHighlight(String tag) {
        return "INSERT".equals(tag) || "CHANGE".equals(tag);
    }

    /** Original CompareDexActivity.java:2179-2197, bindUnified: the old row
     * stays visible for every tag except INSERT. A null tag hits the default
     * branch there and shows the old row, so null returns true here. */
    public boolean unifiedShowsOldRow(String tag) {
        return !"INSERT".equals(tag);
    }

    /** Original CompareDexActivity.java:2179-2197, bindUnified: the new row
     * stays visible for INSERT and for the default branch, which covers
     * CHANGE. EQUAL and DELETE hide it. A null tag hits the default branch
     * there and shows the new row, so null returns true here. */
    public boolean unifiedShowsNewRow(String tag) {
        return !"EQUAL".equals(tag) && !"DELETE".equals(tag);
    }

    /** Counting adapted from CompareDexActivity.java:1044-1050, the status
     * counter loop, and :1165-1170, the tag scan. Returns
     * {deleted, inserted, changed, differences}. The original scan counts
     * any tag that is not EQUAL as a difference, so a null or unknown tag
     * counts only in differences. A null array returns all zeros. */
    public int[] countDiffLines(String[] tags) {
        int deleted = 0, inserted = 0, changed = 0, differences = 0;
        if (tags == null) return new int[]{0, 0, 0, 0};
        for (String tag : tags) {
            if (tag != null) {
                switch (tag) {
                    case "DELETE" -> deleted++;
                    case "INSERT" -> inserted++;
                    case "CHANGE" -> changed++;
                    default -> { }
                }
            }
            if (!"EQUAL".equals(tag)) differences++;
        }
        return new int[]{deleted, inserted, changed, differences};
    }

    /** List form of countDiffLines; same counts in the same order. */
    public int[] countDiffLines(List<String> tags) {
        if (tags == null) return new int[]{0, 0, 0, 0};
        return countDiffLines(tags.toArray(new String[0]));
    }
}
