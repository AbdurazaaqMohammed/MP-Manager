# SidebarBuildOps — 294L  (sha 7f50c2155440)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SidebarBuildOps.java` · 成员 17 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 30-31 | package | `private SidebarBuildOps(...)` |  |
| 33-74 | package | `void rebuild(...)` |  |
| 76-82 | package | `String sectionTitle(...)` |  |
| 84-95 | private | `static void addBookmarks(...)` |  |
| 107-116 | private | `static void addPluginsAndTools(...)` | Plugins/Tools section body: built-in extra tools first (dev/auxiliary |
| 118-120 | private | `static boolean isPluginsSectionTool(...)` |  |
| 128-134 | private | `static boolean isRenderableRegistryTool(...)` | Registry tool rendered in a section: shipped default or explicitly |
| 142-174 | private | `static void addPluginGroups(...)` | Pack tools part of the section: one row per installed pack tool. Gated |
| 182-208 | private | `static void addCustomTools(...)` | Host-registered custom (non-pack, non-registry) plugin tools the user |
| 217-224 | private | `static void addTools(...)` | Core file-manager tools; the main Tools section of the sidebar. |
| 226-232 | private | `static void addRegisteredTool(...)` |  |
| 234-236 | private | `static void addTool(...)` |  |
| 238-241 | private | `static void addToolTo(...)` |  |
| 249-272 | private | `static void addExternalPluginActions(...)` | External (out-of-process) plugin sidebar actions and in-process |
| 274-279 | private | `static boolean presentAsTool(...)` |  |
| 281-286 | private | `static void addToolEntry(...)` |  |
| 288-293 | private | `static void addExternalTool(...)` |  |
