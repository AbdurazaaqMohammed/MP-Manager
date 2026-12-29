package io.github.abdurazaaqmohammed.domain.tools.registry;

/** Immutable built-in tool definition. Resource ids keep the domain free of Android types. */
public record ToolDefinition(String id, int titleRes, int subtitleRes, int iconRes,
                             int categoryRes, String sidebarSection, boolean defaultSidebar,
                             boolean rootOnly) {
}