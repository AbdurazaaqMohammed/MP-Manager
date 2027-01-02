# RootDirListingOps — 340L  (sha 8f69a8cf51e0)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootDirListingOps.java` · 成员 14 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 21-22 | package | `private RootDirListingOps(...)` |  |
| 24-30 | public | `static File[] listRootFilesWithStat(...)` |  |
| 32-61 | public | `static File[] listRootFilesFresh(...)` |  |
| 63-78 | public | `static File[] remapParent(...)` |  |
| 80-87 | public | `static File[] listRootFilesLsLong(...)` |  |
| 89-103 | public | `static long parseLsTime(...)` |  |
| 105-111 | public | `static long parseLsDateTime(...)` |  |
| 120-177 | public | `static long parseLsDateTimeFlexible(...)` | Parses the date field of an {@code ls -l} line. Toybox prints several |
| 179-181 | public | `static boolean isAppDataDir(...)` |  |
| 183-197 | public | `static File[] unionRootFiles(...)` |  |
| 199-257 | public | `static File[] listAppDataDirsExplicit(...)` |  |
| 259-292 | public | `static void parseStatLines(...)` |  |
| 294-318 | public | `static File[] listRootFilesPortable(...)` |  |
| 320-339 | public | `static File[] listRootFilesDetailed(...)` |  |
