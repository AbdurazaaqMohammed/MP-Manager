# SidebarBuildOps — 303L  (sha 0cecc71c0cfd)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/SidebarBuildOps.java` · 成员 17 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 39-40 | package | `private SidebarBuildOps(...)` |  |
| 42-83 | package | `void rebuild(...)` |  |
| 85-91 | package | `String sectionTitle(...)` |  |
| 93-104 | private | `static void addBookmarks(...)` |  |
| 116-125 | private | `static void addPluginsAndTools(...)` | Plugins/Tools section body: built-in extra tools first (dev/auxiliary |
| 127-129 | private | `static boolean isPluginsSectionTool(...)` |  |
| 137-143 | private | `static boolean isRenderableRegistryTool(...)` | Registry tool rendered in a section: shipped default or explicitly |
| 151-183 | private | `static void addPluginGroups(...)` | Pack tools part of the section: one row per installed pack tool. Gated |
| 191-217 | private | `static void addCustomTools(...)` | Host-registered custom (non-pack, non-registry) plugin tools the user |
| 226-233 | private | `static void addTools(...)` | Core file-manager tools; the main Tools section of the sidebar. |
| 235-241 | private | `static void addRegisteredTool(...)` |  |
| 243-245 | private | `static void addTool(...)` |  |
| 247-250 | private | `static void addToolTo(...)` |  |
| 258-281 | private | `static void addExternalPluginActions(...)` | External (out-of-process) plugin sidebar actions and in-process |
| 283-288 | private | `static boolean presentAsTool(...)` |  |
| 290-295 | private | `static void addToolEntry(...)` |  |
| 297-302 | private | `static void addExternalTool(...)` |  |
