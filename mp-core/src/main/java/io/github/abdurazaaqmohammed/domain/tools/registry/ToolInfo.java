package io.github.abdurazaaqmohammed.domain.tools.registry;

/**
 * Domain description of a built-in tool. Contains only strings and primitive
 * values; navigation and component classes are intentionally excluded.
 */
public final class ToolInfo {
    public final String id;
    public final String title;
    public final String subtitle;
    public final int iconRes;
    public final String category;
    public final String sidebarSection;
    public final boolean defaultSidebar;

    public ToolInfo(String id, String title, String subtitle, int iconRes, String category,
                    String sidebarSection, boolean defaultSidebar) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.iconRes = iconRes;
        this.category = category;
        this.sidebarSection = sidebarSection;
        this.defaultSidebar = defaultSidebar;
    }

    public String id() { return id; }

    public String title() { return title; }

    public String subtitle() { return subtitle; }

    public int iconRes() { return iconRes; }

    public String category() { return category; }

    public String sidebarSection() { return sidebarSection; }

    public boolean defaultSidebar() { return defaultSidebar; }
}
