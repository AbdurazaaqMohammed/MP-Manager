package io.github.abdurazaaqmohammed.domain.tools.registry;

import java.util.List;

/**
 * Pure query interface for the built-in tool registry. Tool launching stays in
 * the presentation layer; only catalog data and shared extra keys live here.
 */
public interface ToolCatalogPort {
    String EXTRA_MAIN_TOOL = "mp_main_tool";
    String EXTRA_HUB_TOOL = "mp_hub_tool";
    String EXTRA_TOOL_ID = "tool_id";

    /** All built-in tools with localized labels, regardless of root availability. */
    List<ToolInfo> allTools();

    /** Visible tools after probing root availability when root mode is selected. */
    List<ToolInfo> visibleTools();

    /** Visible tools using cached root availability without triggering a root probe. */
    List<ToolInfo> visibleToolsCached();

    ToolInfo findById(String id);

    boolean isAvailable(String id);

    String canonicalId(String id);

    List<String> sidebarIds(String section);

    boolean isDefaultSidebarTool(String id);

    boolean isInSidebarSection(String id, String section);

    String sidebarSectionOf(String id);

    List<String> categoriesInOrder();

    String localizeCategory(String category);
}
