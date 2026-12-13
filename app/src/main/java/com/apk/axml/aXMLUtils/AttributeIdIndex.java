package com.apk.axml.aXMLUtils;

import com.apk.axml.serializableItems.ResEntry;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Name to resource id lookup for the attribute definitions of the APK being
 * edited.
 *
 * <p>A binary manifest only carries attribute names in its string pool; the
 * ids live in the resource map chunk, indexed by string. Protected manifests
 * ship that map empty or out of step, so an editor that writes the file back
 * has to restore the ids from {@code resources.arsc}. Without this the map is
 * rebuilt from the editor's own package, every custom attribute degrades to
 * id 0 and the edited app loses its attribute resolution at runtime.
 */
public final class AttributeIdIndex {

    private static final String ATTR_PREFIX = "@attr/";

    private final Map<String, Integer> byName = new HashMap<>();

    public AttributeIdIndex(List<ResEntry> entries) {
        if (entries == null) return;
        for (ResEntry entry : entries) {
            if (entry == null) continue;
            String name = entry.getName();
            if (name == null || !name.startsWith(ATTR_PREFIX)) continue;
            int id = entry.getResourceId();
            if (id <= 0) continue;
            String key = name.substring(ATTR_PREFIX.length());
            if (key.isEmpty() || byName.containsKey(key)) continue;
            byName.put(key, id);
        }
    }

    /** Resource id for an attribute name, or -1 when the table has none. */
    public int find(String name) {
        if (name == null) return -1;
        Integer id = byName.get(name);
        return id == null ? -1 : id;
    }

    public boolean isEmpty() {
        return byName.isEmpty();
    }
}
