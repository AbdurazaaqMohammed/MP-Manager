# MainFilesAdapterRowOps — 186L  (sha 2ffa66af2f73)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/MainFilesAdapterRowOps.java` · 成员 10 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 18-18 | package | `private MainFilesAdapterRowOps(...)` |  |
| 21-24 | public | `static File[] getShownFiles(...)` |  |
| 33-40 | public | `static boolean isDir(...)` | Directory test that also works for root-only paths. A plain |
| 47-62 | public | `static boolean isSymlink(...)` | Symlink detection for the row badge. Shizuku listings carry the flag |
| 70-87 | public | `static boolean resolveDirViaBackend(...)` | Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the |
| 93-147 | public | `static void handleRowClick(...)` | Opens a row: navigate when it is a folder, open it otherwise. Restricted |
| 150-166 | public | `static boolean isDirCached(...)` |  |
| 168-170 | public | `static void openWithForFile(...)` |  |
| 173-175 | public | `static void openWithForFile(...)` |  |
| 178-185 | public | `static boolean isSafTarget(...)` |  |
