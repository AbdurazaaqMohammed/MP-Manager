# FileIconThumbnailOps — 412L  (sha 5b884a6df422)

来源: `mp-ui/src/main/java/io/github/abdu/ui/main/FileIconThumbnailOps.java` · 成员 17 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 40-41 | package | `private FileIconThumbnailOps(...)` |  |
| 43-67 | public | `static void loadApkIconAsync(...)` |  |
| 68-95 | public | `static void loadThumbnailAsync(...)` |  |
| 97-104 | public | `static void applyLoadedThumbnail(...)` |  |
| 111-145 | public | `static void loadRiveThumbnailAsync(...)` | Rive rows keep the branded type icon until a real frame exists. The |
| 146-161 | public | `static boolean isZipFileFormat(...)` |  |
| 162-224 | public | `static void ensureCachedIcons(...)` |  |
| 225-227 | public | `static String resolveAccessiblePath(...)` |  |
| 228-265 | public | `static Bitmap loadImageThumbnail(...)` |  |
| 266-283 | public | `static Bitmap loadImageThumbnailElevated(...)` |  |
| 284-312 | public | `static Bitmap decodeBitmapFromFile(...)` |  |
| 313-326 | public | `static Bitmap decodeBitmapViaRootStream(...)` |  |
| 332-343 | public | `static Bitmap decodeBitmapViaShizukuStream(...)` | Mirrors {@link #decodeBitmapViaRootStream} for the Shizuku backend, so |
| 344-366 | public | `static Bitmap decodeBitmapFromBytes(...)` |  |
| 373-396 | public | `static Bitmap loadVideoThumbnailElevated(...)` | MP4 metadata usually sits at the file tail, so streaming the head yields no |
| 397-408 | public | `static Bitmap loadVideoThumbnail(...)` |  |
| 409-411 | public | `static UiPrefsPort uiPrefs(...)` |  |
