package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.List;
import java.util.Set;

/** APK More menu order, visibility, labels, and plugin result formatting rules. */
public interface ApkMoreMenuStore {

    /** Upper bound for plugin-supplied result text. */
    int MAX_PLUGIN_MESSAGE_CHARS = 512;

    List<String> defaultOrder();

    List<String> loadOrder();

    void saveOrder(List<String> order);

    Set<String> getHiddenIds();

    void setHiddenIds(Set<String> hiddenIds);

    String labelFor(String id);

    int iconFor(String id);

    List<ApkMoreMenuItem> loadItems();

    void resetToDefault();

    void setHidden(String id, boolean hidden);

    List<String> moveItem(List<String> order, int fromIndex, int toIndex);

    String boundedPluginMessage(String message);

    String sanitizePluginOutputName(String fileName, String proposedName);
}
