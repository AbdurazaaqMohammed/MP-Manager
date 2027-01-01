package io.github.abdurazaaqmohammed.util.text;

import java.util.ArrayList;
import java.util.List;

/** Pure helpers extracted from {@link TextDiffEngine}. */
public final class TextDiffOps {

    private TextDiffOps() {
    }

    /** Patience-style unique anchor splitting (moved verbatim from TextDiffEngine). */
    public static List<int[]> findUniqueAnchors(int[] oldIds, int[] newIds, int maxId) {
        int[] oldCount = new int[maxId];
        int[] oldPos = new int[maxId];
        for (int i = 0; i < oldIds.length; i++) {
            int id = oldIds[i];
            oldCount[id]++;
            oldPos[id] = i;
        }
        int[] newCount = new int[maxId];
        int[] newPos = new int[maxId];
        for (int j = 0; j < newIds.length; j++) {
            int id = newIds[j];
            newCount[id]++;
            newPos[id] = j;
        }

        // Collect (oldIdx, newIdx) in increasing oldIdx order for lines unique on both sides.
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < oldIds.length; i++) {
            int id = oldIds[i];
            if (oldCount[id] == 1 && newCount[id] == 1) {
                pairs.add(new int[]{i, newPos[id]});
            }
        }
        if (pairs.isEmpty()) return pairs;

        // Patience LCS on newIdx using binary search.
        int k = pairs.size();
        int[] tails = new int[k];
        int[] tailIdx = new int[k];
        int[] prev = new int[k];
        int len = 0;
        for (int i = 0; i < k; i++) {
            int val = pairs.get(i)[1];
            int lo = 0, hi = len;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (tails[mid] < val) lo = mid + 1;
                else hi = mid;
            }
            tails[lo] = val;
            tailIdx[lo] = i;
            prev[i] = lo > 0 ? tailIdx[lo - 1] : -1;
            if (lo == len) len++;
        }

        List<int[]> lcs = new ArrayList<>(len);
        int cur = tailIdx[len - 1];
        while (cur >= 0) {
            lcs.add(pairs.get(cur));
            cur = prev[cur];
        }
        java.util.Collections.reverse(lcs);
        return lcs;
    }
}