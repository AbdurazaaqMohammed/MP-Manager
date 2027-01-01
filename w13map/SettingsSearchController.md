# SettingsSearchController — 432L  (sha 12d0bf3a8cf3)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SettingsSearchController.java` · 成员 32 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | package | `void onFilterApplied(...)` | / |
| 62-62 | package | `public final int index(...)` |  |
| 63-63 | package | `public final String title(...)` |  |
| 64-64 | package | `public final ViewGroup contentRoot(...)` |  |
| 67-73 | package | `public Section(...)` |  |
| 76-76 | private | `final List<Section> sections(...)` |  |
| 77-77 | private | `final Map<View, Integer> hiddenBySearch(...)` |  |
| 78-78 | private | `final List<MpFields.SettingsSection> expandedBySearch(...)` |  |
| 79-91 | private | `final ViewGroup.OnHierarchyChangeListener hierarchyListener(...)` |  |
| 93-93 | private | `String lastQuery(...)` |  |
| 94-94 | private | `boolean applying(...)` |  |
| 96-98 | public | `void setListener(...)` |  |
| 101-104 | public | `void addSection(...)` |  |
| 106-108 | public | `boolean isActive(...)` |  |
| 111-113 | public | `String getQuery(...)` |  |
| 120-127 | public | `void watchHierarchy(...)` | Watches a page tree for hierarchy changes (dynamically rendered rows, |
| 129-154 | public | `void filter(...)` |  |
| 157-159 | public | `void reapply(...)` |  |
| 162-165 | public | `void restoreAll(...)` |  |
| 167-171 | private | `int[] countsArray(...)` |  |
| 173-195 | private | `int filterSection(...)` |  |
| 197-221 | private | `int filterCard(...)` |  |
| 230-318 | private | `int processContainer(...)` | Filters one container's direct rows. A row is an interactive control |
| 320-324 | private | `static boolean isPlainTextChild(...)` |  |
| 326-329 | private | `static boolean isSummaryLine(...)` |  |
| 332-336 | private | `static boolean isItemPrimary(...)` |  |
| 338-346 | private | `static boolean isInteractiveUnit(...)` |  |
| 349-360 | private | `static int countInteractives(...)` |  |
| 362-367 | private | `void hideView(...)` |  |
| 369-378 | private | `void restoreHidden(...)` |  |
| 380-393 | private | `static String firstVisibleText(...)` |  |
| 395-431 | private | `static void collectVisibleText(...)` |  |
