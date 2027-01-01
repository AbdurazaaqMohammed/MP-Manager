package io.github.abdurazaaqmohammed.domain.tools.registry;

/**
 * Immutable built-in tool definition. Fields hold semantic keys, not resource
 * ids. Consumers resolve keys to resources outside the domain.
 */
public record ToolDefinition(String id, String titleKey, String subtitleKey, String iconKey,
                             String categoryKey, String sidebarSection, boolean defaultSidebar,
                             boolean rootOnly) {
}
