# PaneNavigationController — 380L  (sha c547a680aafa)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/PaneNavigationController.java` · 成员 36 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 19-19 | package | `void loadFolder(...)` |  |
| 21-21 | package | `void loadZip(...)` |  |
| 23-23 | package | `void applyNavButtons(...)` |  |
| 25-25 | package | `void showHistory(...)` |  |
| 27-27 | package | `String shownPath(...)` |  |
| 30-30 | package | `int shownPane(...)` |  |
| 32-33 | package | `default void openFile(...)` |  |
| 35-37 | package | `default void guardPaneExit(...)` |  |
| 40-40 | private | `final Host host(...)` |  |
| 41-41 | private | `Context persistenceContext(...)` |  |
| 42-42 | private | `final List<NavigationHistoryEntry> pane1History(...)` |  |
| 43-43 | private | `final List<NavigationHistoryEntry> pane2History(...)` |  |
| 44-44 | private | `int pane1HistoryIndex(...)` |  |
| 45-45 | private | `int pane2HistoryIndex(...)` |  |
| 47-49 | package | `public PaneNavigationController(...)` |  |
| 51-67 | public | `void restore(...)` |  |
| 69-74 | private | `void persist(...)` |  |
| 76-78 | public | `List<NavigationHistoryEntry> historyFor(...)` |  |
| 80-108 | public | `boolean navigateBack(...)` |  |
| 110-122 | public | `void navigateForward(...)` |  |
| 125-141 | public | `void jumpTo(...)` |  |
| 143-187 | public | `void push(...)` |  |
| 190-193 | private | `static NavigationHistoryEntry stamped(...)` |  |
| 196-214 | private | `boolean prunePane(...)` |  |
| 220-222 | public | `boolean removeHistoryEntry(...)` | Removes one history entry. Index 0 is the newest entry in the history list. |
| 228-264 | public | `int removeHistoryEntries(...)` | Removes history entries. Index 0 is the newest entry in the history list. |
| 267-275 | public | `void clearAllHistory(...)` |  |
| 278-284 | public | `void applyHistoryLimits(...)` |  |
| 291-302 | public | `void updateCurrentZipPath(...)` | Updates the zip subfolder recorded on the current history slot if it matches |
| 308-331 | public | `boolean syncBackToArchive(...)` | Rewinds the history cursor across contiguous slots belonging to {@code leavingZip} |
| 333-335 | public | `void refresh(...)` |  |
| 337-351 | public | `void refreshButtons(...)` |  |
| 353-358 | private | `static int currentFolderIndex(...)` |  |
| 360-365 | private | `static int nextFolderIndex(...)` |  |
| 367-371 | private | `void setIndex(...)` |  |
| 373-379 | private | `void open(...)` |  |
