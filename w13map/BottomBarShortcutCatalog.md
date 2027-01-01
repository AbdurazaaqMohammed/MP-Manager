# BottomBarShortcutCatalog — 499L  (sha 291dea561da8)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/BottomBarShortcutCatalog.java` · 成员 42 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 49-55 | public | `record ActionItem(...)` |  |
| 57-57 | private | `static final long ACTIONS_CACHE_TTL_MS(...)` |  |
| 58-58 | private | `static final Object ACTIONS_CACHE_LOCK(...)` |  |
| 59-59 | private | `static volatile List<ActionItem> sCachedActions(...)` |  |
| 60-60 | private | `static volatile long sCachedActionsAt(...)` |  |
| 61-61 | private | `static volatile int sCachedPackageEpoch(...)` |  |
| 63-63 | package | `private BottomBarShortcutCatalog(...)` |  |
| 65-67 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 69-71 | private | `static NetworkProfileStorePort profileStore(...)` |  |
| 73-75 | private | `static BottomBarShortcutsPort shortcutsPort(...)` |  |
| 77-83 | public | `static void invalidateCache(...)` |  |
| 85-91 | public | `static List<ActionItem> peekCachedActions(...)` |  |
| 93-107 | public | `static List<ActionItem> getActionsCached(...)` |  |
| 109-112 | public | `static BottomBarShortcutTarget getTarget(...)` |  |
| 114-117 | public | `static BottomBarShortcutTarget getTarget(...)` |  |
| 119-121 | public | `static boolean hasCustom(...)` |  |
| 123-125 | public | `static boolean hasCustom(...)` |  |
| 127-130 | public | `static boolean hasAnyCustom(...)` |  |
| 132-135 | public | `static void setTarget(...)` |  |
| 137-140 | public | `static void setTarget(...)` |  |
| 142-145 | public | `static void clearTarget(...)` |  |
| 147-150 | public | `static void clearTarget(...)` |  |
| 152-155 | public | `static void resetAll(...)` |  |
| 157-160 | public | `static BottomBarItem getSelectionTarget(...)` |  |
| 162-165 | public | `static void setSelectionTarget(...)` |  |
| 167-169 | public | `static void clearSelectionTarget(...)` |  |
| 171-174 | public | `static boolean hasAnyCustomSelection(...)` |  |
| 176-179 | public | `static void resetAllSelection(...)` |  |
| 181-189 | public | `static int buttonLabelRes(...)` |  |
| 191-199 | public | `static int buttonIconRes(...)` |  |
| 201-208 | public | `static String categoryLabel(...)` |  |
| 210-212 | public | `static String describeTarget(...)` |  |
| 214-226 | public | `static String describeTarget(...)` |  |
| 229-234 | public | `static String describeTargetFast(...)` |  |
| 236-264 | public | `static String fallbackLabel(...)` |  |
| 266-295 | public | `static int fallbackIcon(...)` |  |
| 297-299 | private | `static String fallbackLabel(...)` |  |
| 301-318 | public | `static List<ActionItem> collectAllActions(...)` |  |
| 320-334 | private | `static void collectRightMenuActions(...)` |  |
| 336-475 | private | `static void collectLeftMenuActions(...)` |  |
| 477-491 | private | `static void addBookmarkItems(...)` |  |
| 493-498 | private | `static void addLeftAction(...)` |  |
