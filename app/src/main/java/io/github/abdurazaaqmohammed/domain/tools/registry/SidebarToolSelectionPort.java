package io.github.abdurazaaqmohammed.domain.tools.registry;

import java.util.List;
import java.util.Set;

/** Pure sidebar tool selection, ordering, and hidden-key rules. */
public interface SidebarToolSelectionPort {
    String PREF_ADDED_TOOLS = "sidebar_added_tools";
    String PACK_TOOL_PREFIX = "packtool:";
    String CUSTOM_TOOL_PREFIX = "custom:";
    String HIDDEN_KEY_PREFIX = "TOOL\u0001";

    Set<String> sanitizeAdded(Set<String> raw);

    boolean isAdded(Set<String> added, String id);

    boolean ensureAdded(Set<String> added, String id);

    List<String> canonicalOrder(List<String> savedOrder);

    List<String> mergeOrder(List<String> savedOrder, List<String> defaults, Set<String> added);

    String hiddenKey(String id);

    Set<String> canonicalizeHidden(Set<String> raw);

    boolean membershipIsExplicit(String rowId, boolean registryTool, boolean shippedDefault);

    boolean isRendered(boolean explicitMembership, boolean added, boolean autoShown, boolean hidden);
}
