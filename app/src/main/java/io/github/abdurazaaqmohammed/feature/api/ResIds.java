package io.github.abdurazaaqmohammed.feature.api;

import android.content.Context;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves app resource entries by entry name. Feature classes hold the
 * stable entry name; the app resource table supplies the current id. This
 * keeps the same resource entries and language behavior as direct R reads,
 * without an app-module import. The converted names stay referenced through
 * the app-side resource keep list, so release shrinking keeps them.
 */
public final class ResIds {

    private static final Map<String, Integer> CACHE = new ConcurrentHashMap<>();

    private ResIds() {
    }

    /** The resource id for one entry name, or 0 when the entry is absent. */
    public static int id(Context context, String type, String name) {
        String key = type + '/' + name;
        Integer cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int id = context.getResources().getIdentifier(
                name, type, context.getPackageName());
        CACHE.put(key, id);
        return id;
    }

    /** The string for one entry name, or an empty string when absent. */
    public static String string(Context context, String name) {
        int id = id(context, "string", name);
        return id != 0 ? context.getString(id) : "";
    }
}
