# BottomBarShortcutCatalog — 508L  (sha d34a98abafe6)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/BottomBarShortcutCatalog.java` · 成员 42 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 58-64 | public | `record ActionItem(...)` |  |
| 66-66 | private | `static final long ACTIONS_CACHE_TTL_MS(...)` |  |
| 67-67 | private | `static final Object ACTIONS_CACHE_LOCK(...)` |  |
| 68-68 | private | `static volatile List<ActionItem> sCachedActions(...)` |  |
| 69-69 | private | `static volatile long sCachedActionsAt(...)` |  |
| 70-70 | private | `static volatile int sCachedPackageEpoch(...)` |  |
| 72-72 | package | `private BottomBarShortcutCatalog(...)` |  |
| 74-76 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 78-80 | private | `static NetworkProfileStorePort profileStore(...)` |  |
| 82-84 | private | `static BottomBarShortcutsPort shortcutsPort(...)` |  |
| 86-92 | public | `static void invalidateCache(...)` |  |
| 94-100 | public | `static List<ActionItem> peekCachedActions(...)` |  |
| 102-116 | public | `static List<ActionItem> getActionsCached(...)` |  |
| 118-121 | public | `static BottomBarShortcutTarget getTarget(...)` |  |
| 123-126 | public | `static BottomBarShortcutTarget getTarget(...)` |  |
| 128-130 | public | `static boolean hasCustom(...)` |  |
| 132-134 | public | `static boolean hasCustom(...)` |  |
| 136-139 | public | `static boolean hasAnyCustom(...)` |  |
| 141-144 | public | `static void setTarget(...)` |  |
| 146-149 | public | `static void setTarget(...)` |  |
| 151-154 | public | `static void clearTarget(...)` |  |
| 156-159 | public | `static void clearTarget(...)` |  |
| 161-164 | public | `static void resetAll(...)` |  |
| 166-169 | public | `static BottomBarItem getSelectionTarget(...)` |  |
| 171-174 | public | `static void setSelectionTarget(...)` |  |
| 176-178 | public | `static void clearSelectionTarget(...)` |  |
| 180-183 | public | `static boolean hasAnyCustomSelection(...)` |  |
| 185-188 | public | `static void resetAllSelection(...)` |  |
| 190-198 | public | `static int buttonLabelRes(...)` |  |
| 200-208 | public | `static int buttonIconRes(...)` |  |
| 210-217 | public | `static String categoryLabel(...)` |  |
| 219-221 | public | `static String describeTarget(...)` |  |
| 223-235 | public | `static String describeTarget(...)` |  |
| 238-243 | public | `static String describeTargetFast(...)` |  |
| 245-273 | public | `static String fallbackLabel(...)` |  |
| 275-304 | public | `static int fallbackIcon(...)` |  |
| 306-308 | private | `static String fallbackLabel(...)` |  |
| 310-327 | public | `static List<ActionItem> collectAllActions(...)` |  |
| 329-343 | private | `static void collectRightMenuActions(...)` |  |
| 345-484 | private | `static void collectLeftMenuActions(...)` |  |
| 486-500 | private | `static void addBookmarkItems(...)` |  |
| 502-507 | private | `static void addLeftAction(...)` |  |
