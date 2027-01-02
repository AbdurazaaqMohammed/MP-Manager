# FileIconRowStatsOps — 320L  (sha d7b0b72bf341)

来源: `mp-ui/src/main/java/io/github/abdu/ui/main/FileIconRowStatsOps.java` · 成员 20 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 26-28 | public | `static DirSizeStore store(...)` |  |
| 31-43 | public | `static void cancel(...)` |  |
| 45-55 | public | `static boolean claimBackendStatSlot(...)` |  |
| 57-63 | public | `static void syncThemeIcons(...)` |  |
| 66-76 | public | `static void reloadDisplayPrefs(...)` |  |
| 78-80 | public | `static Drawable getCachedApkIcon(...)` |  |
| 82-90 | public | `static String detailPrefixIfPerms(...)` |  |
| 92-97 | public | `static void showFileStats(...)` |  |
| 104-106 | public | `static void applyDateTextSize(...)` | TextView.setTextSize() re-measures and requests a layout even when the size |
| 114-126 | public | `static String detailPrefix(...)` | Leading detail text for a row: the formatted date, or Unix permissions |
| 136-156 | public | `static String permOf(...)` | Permission display for a path ("rwxr-x--x (750)"), or null when unknown. |
| 159-165 | public | `static int statModeLocal(...)` |  |
| 167-169 | public | `static boolean canElevateStats(...)` |  |
| 177-198 | public | `static String backendPermissions(...)` | {@code stat -c %a} through the active backend, or null when it cannot |
| 201-215 | public | `static void maybeFetchPerms(...)` |  |
| 224-265 | public | `static void requestBackendPerms(...)` | Backend permission lookup for one path, deduped per path like the |
| 268-270 | public | `static void restoreFolderRow(...)` |  |
| 273-281 | public | `static void renderFolderDetail(...)` |  |
| 288-300 | public | `static long[] metaOf(...)` | isDir/size/mtime for a listing entry, memoized per listing. Every rebind |
| 302-319 | public | `static long[] statDirect(...)` |  |
