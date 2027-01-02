package com.apk.axml.aXMLUtils;

/**
 * Lays out the resource id map of a binary XML.
 *
 * <p>Android reads {@code map[stringIndex]} whenever a string is used as an
 * attribute name, so the map has to stay aligned with the final string pool.
 * A map that stops at the first unresolved string (the old writer behaviour)
 * silently loses every id that sorts after it. Gaps are written as 0, which
 * means "this string is not an attribute name" to the platform.
 */
public final class ResourceIdMapLayout {

    private ResourceIdMapLayout() {
    }

    /**
     * @param idsByString resource id per string pool index, negative when the
     *                    string has none
     * @return ids to write, trimmed to the last string that carries one
     */
    public static int[] build(int[] idsByString) {
        if (idsByString == null || idsByString.length == 0) return new int[0];
        int last = -1;
        for (int i = 0; i < idsByString.length; i++) {
            if (idsByString[i] > 0) last = i;
        }
        if (last < 0) return new int[0];
        int[] map = new int[last + 1];
        for (int i = 0; i <= last; i++) {
            map[i] = Math.max(0, idsByString[i]);
        }
        return map;
    }
}
