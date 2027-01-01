# BookmarksController — 1400L  (sha 67d621ae62ce)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/BookmarksController.java` · 成员 133 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 62-62 | private | `static final String TAB_BOOKMARKS(...)` |  |
| 63-63 | private | `static final String TAB_HISTORY(...)` |  |
| 64-64 | private | `static final String TAB_GROUP_PREFIX(...)` |  |
| 68-68 | package | `Context hostContext(...)` |  |
| 69-69 | package | `android.content.res.Resources rss(...)` |  |
| 70-70 | package | `<T extends View> T findViewById(...)` |  |
| 71-71 | package | `int shownPane(...)` |  |
| 72-72 | package | `PaneNavigationController getNavigation(...)` |  |
| 73-73 | package | `void loadFolderInPane(...)` |  |
| 74-74 | package | `void closeBookmarksDrawer(...)` |  |
| 75-75 | package | `void setBookmarksDrawerDraggable(...)` |  |
| 76-76 | package | `void refreshAllPanes(...)` |  |
| 77-77 | package | `List<String> getSidebarSectionOrder(...)` |  |
| 78-78 | package | `void refreshSidebarAsync(...)` |  |
| 79-79 | package | `BookmarksAdapter createBookmarksAdapter(...)` |  |
| 80-80 | package | `void showBookmarkShortcutDialog(...)` |  |
| 82-82 | package | `int theme(...)` |  |
| 84-84 | private | `final Host host(...)` |  |
| 85-85 | private | `final BookmarkPrefsPort store(...)` |  |
| 86-86 | private | `ArrayList<File> bookmarks(...)` |  |
| 87-87 | private | `final List<String> bookmarkGroups(...)` |  |
| 88-88 | private | `final List<String> tabOrder(...)` |  |
| 89-89 | private | `final Map<String, String> bookmarkLabels(...)` |  |
| 90-90 | private | `BookmarkListController mainBookmarkController(...)` |  |
| 91-91 | private | `final Map<String, BookmarkListController> groupControllers(...)` |  |
| 92-92 | private | `BookmarkListController batchController(...)` |  |
| 93-93 | private | `final Set<Integer> batchSelected(...)` |  |
| 94-94 | private | `boolean historyBatchMode(...)` |  |
| 95-95 | private | `final Set<Integer> historySelected(...)` |  |
| 96-96 | private | `BookmarksAdapter bookmarksAdapter(...)` |  |
| 97-97 | private | `TabLayout bookmarksTabs(...)` |  |
| 98-98 | private | `ViewPager2 bookmarksPager(...)` |  |
| 99-99 | private | `TabLayoutMediator bookmarksMediator(...)` |  |
| 100-100 | private | `RecyclerView bookmarksList(...)` |  |
| 101-101 | private | `final List<View> pagerPages(...)` |  |
| 102-102 | private | `ListView historyList(...)` |  |
| 103-103 | private | `boolean organizeMode(...)` |  |
| 104-104 | private | `BookmarkListController activeOrganizeController(...)` |  |
| 105-105 | private | `boolean drawerVisible(...)` |  |
| 107-107 | private | `boolean metaLoaded(...)` |  |
| 108-111 | package | `public BookmarksController(...)` |  |
| 112-114 | private | `static BookmarkPrefsPort bookmarkPrefs(...)` |  |
| 115-117 | private | `static AppSettingsPrefsPort appSettings(...)` |  |
| 122-124 | private | `UiStorePort.Store defaultStore(...)` | Opens the default preference store by name. The name matches the |
| 126-127 | package | `final String key(...)` |  |
| 128-128 | package | `final ArrayList<File> items(...)` |  |
| 129-129 | package | `final BookmarksAdapter adapter(...)` |  |
| 130-130 | package | `ItemTouchHelper touchHelper(...)` |  |
| 134-139 | package | ` BookmarkListController(...)` |  |
| 142-148 | package | `public String labelOf(...)` |  |
| 151-153 | package | `public boolean isBatchMode(...)` |  |
| 156-158 | package | `public boolean isBatchSelected(...)` |  |
| 161-163 | package | `public boolean isOrganizeMode(...)` |  |
| 166-174 | package | `public void onBookmarkClicked(...)` |  |
| 177-179 | package | `public void onBookmarkLongClicked(...)` |  |
| 182-185 | package | `public void onEditClicked(...)` |  |
| 188-191 | package | `public void onDeleteClicked(...)` |  |
| 194-198 | package | `public void onDragHandleTouched(...)` |  |
| 200-209 | private | `RecyclerView createBookmarkRecyclerView(...)` |  |
| 210-267 | private | `void attachBookmarkTouchHelper(...)` |  |
| 272-328 | public | `void setup(...)` | Builds lists, tabs, pager and batch-bar wiring. Called from onCreate |
| 329-337 | public | `void setDrawerVisible(...)` |  |
| 338-343 | public | `ArrayList<File> getBookmarks(...)` |  |
| 344-346 | public | `List<String> bookmarkGroups(...)` |  |
| 347-349 | public | `Map<String, String> bookmarkLabels(...)` |  |
| 350-352 | public | `ArrayList<File> groupBookmarks(...)` |  |
| 353-360 | public | `void addBookmark(...)` |  |
| 361-369 | private | `int lastBookmarkTargetTab(...)` |  |
| 370-385 | private | `void addBookmarkToTab(...)` |  |
| 387-412 | private | `void showBookmarkTargetDialog(...)` |  |
| 414-422 | private | `void refreshGroupList(...)` |  |
| 424-484 | private | `void rebuildBookmarksPager(...)` |  |
| 486-490 | public | `void refreshActivePageNestedScrolling(...)` |  |
| 492-503 | private | `void updateActivePageNestedScrolling(...)` |  |
| 505-513 | private | `RecyclerView createGroupListView(...)` |  |
| 515-521 | public | `boolean handleHistoryItemClick(...)` |  |
| 523-527 | public | `boolean handleHistoryItemLongClick(...)` |  |
| 530-553 | public | `void showHistoryItemMenu(...)` |  |
| 555-558 | private | `HistoryAdapter historyAdapter(...)` |  |
| 560-565 | private | `void refreshHistorySelection(...)` |  |
| 567-576 | private | `void deleteHistoryItem(...)` |  |
| 578-582 | private | `void createHistoryShortcut(...)` |  |
| 584-592 | private | `static String historyEntryLabel(...)` |  |
| 594-596 | public | `boolean isHistoryBatchMode(...)` |  |
| 598-608 | private | `void enterHistoryBatchMode(...)` |  |
| 610-618 | private | `void exitHistoryBatchMode(...)` |  |
| 620-622 | public | `void exitHistoryBatchModeIfActive(...)` |  |
| 624-627 | private | `void showBookmarkBatchActions(...)` |  |
| 629-665 | private | `void showBookmarksBarMenu(...)` |  |
| 667-672 | private | `int selectedTabIndex(...)` |  |
| 674-676 | private | `boolean isHistoryTab(...)` |  |
| 678-680 | private | `String tabTokenAt(...)` |  |
| 682-684 | private | `int tabIndexOf(...)` |  |
| 686-692 | private | `String groupForTab(...)` |  |
| 694-699 | private | `BookmarkListController controllerForTab(...)` |  |
| 701-718 | private | `void moveBookmarkTab(...)` |  |
| 720-756 | private | `void showAddGroupDialog(...)` |  |
| 758-766 | private | `void confirmDeleteGroup(...)` |  |
| 768-813 | private | `void deleteBookmarkGroup(...)` |  |
| 816-882 | private | `void showAdjustHeightDialog(...)` |  |
| 884-893 | private | `boolean handleBookmarkListClick(...)` |  |
| 895-897 | private | `void showBookmarkItemMenu(...)` |  |
| 899-904 | public | `void showBookmarkMenu(...)` |  |
| 906-936 | private | `void showBookmarkItemMenu(...)` |  |
| 938-945 | private | `void moveBookmarkToTop(...)` |  |
| 947-981 | private | `void showEditBookmarkDialog(...)` |  |
| 983-1003 | private | `void showMoveBookmarkDialog(...)` |  |
| 1005-1018 | private | `List<String> bookmarkTargetTabs(...)` |  |
| 1020-1032 | private | `List<Integer> bookmarkTargetIndices(...)` |  |
| 1034-1052 | private | `void confirmDeleteBookmark(...)` |  |
| 1054-1067 | private | `void showClearHistoryDialog(...)` |  |
| 1069-1074 | private | `boolean clearNavigationHistory(...)` |  |
| 1076-1121 | private | `void showHistorySettingsDialog(...)` |  |
| 1123-1131 | private | `Integer parseHistoryInt(...)` |  |
| 1133-1140 | private | `void enterBookmarkBatchMode(...)` |  |
| 1142-1149 | private | `void exitBookmarkBatchMode(...)` |  |
| 1151-1169 | private | `void batchDeleteSelected(...)` |  |
| 1171-1190 | private | `void confirmDeleteSelectedHistory(...)` |  |
| 1192-1223 | private | `void batchCopyOrMove(...)` |  |
| 1225-1243 | private | `void toggleOrganizeMode(...)` |  |
| 1245-1254 | public | `void exitOrganizeModeIfActive(...)` |  |
| 1256-1262 | private | `void updateReorderButtonForTab(...)` |  |
| 1264-1270 | private | `void updateReorderButtonUi(...)` |  |
| 1272-1279 | private | `void persistBookmarkOrder(...)` |  |
| 1281-1284 | private | `void loadBookmarkLabels(...)` |  |
| 1291-1302 | public | `void ensureBookmarkMeta(...)` | Loads group/label metadata without building drawer views. Idempotent |
| 1304-1308 | private | `void applyBookmarksBarHeight(...)` |  |
| 1310-1315 | private | `void loadBookmarkGroups(...)` |  |
| 1317-1335 | private | `void loadTabOrder(...)` |  |
| 1337-1352 | private | `void syncGroupOrderFromTabs(...)` |  |
| 1354-1362 | public | `int findBookmarkIndex(...)` |  |
| 1364-1380 | public | `void moveBookmark(...)` |  |
| 1383-1399 | public | `void saveBookmarkOrder(...)` |  |
