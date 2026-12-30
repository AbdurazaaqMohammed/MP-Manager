package io.github.abdurazaaqmohammed.feature.system.appops;

import java.util.ArrayList;
import java.util.List;

public class AppOpsCache {
    private static volatile List<AppItem> cachedAppList = null;
    private static volatile long lastAppListFetch = 0;

    public static List<AppItem> getCachedAppList() {
        if (cachedAppList != null && (System.currentTimeMillis() - lastAppListFetch < 30_000)) {
            return new ArrayList<>(cachedAppList);
        }
        return null;
    }

    public static void setCachedAppList(List<AppItem> list) {
        cachedAppList = (list != null) ? new ArrayList<>(list) : null;
        lastAppListFetch = System.currentTimeMillis();
    }

    /**
     * Drops only the app list (icons stay valid). Call after an action that
     * changes install/enabled state — uninstall, disable, suspend — so the
     * list does not keep showing the app for the next 30 s.
     */
    public static void invalidateAppList() {
        cachedAppList = null;
        lastAppListFetch = 0;
    }

    public static void clear() {
        cachedAppList = null;
        lastAppListFetch = 0;
    }
}
