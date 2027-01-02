# RootBatchOps — 422L  (sha 9a91a1c17d29)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootBatchOps.java` · 成员 17 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `final RootManager rm(...)` |  |
| 72-74 | public | `void copyAllPreserving(...)` | Runs every copy in one shell process. Copying item by item cost one |
| 76-78 | public | `void copyAllPreserving(...)` |  |
| 83-86 | public | `void copyAllPreserving(...)` | Copies a batch, with a pause / cancel token attached to the shell. |
| 94-133 | private | `void runBatch(...)` | Shared batch core for {@code copyAllPreserving} and {@code moveAll}. |
| 144-146 | public | `void moveAll(...)` | Moves a whole selection in one {@code su} round trip. |
| 151-154 | public | `void moveAll(...)` | Moves a batch, with a pause / cancel token attached to the shell. |
| 169-181 | private | `boolean moveCompletedDespiteError(...)` | True when a "failed" {@code mv} batch actually landed. |
| 196-198 | public | `List<String> deleteAll(...)` | Removes every path in one shell process. Deleting a selection item by |
| 200-202 | public | `List<String> deleteAll(...)` |  |
| 207-258 | public | `List<String> deleteAll(...)` | Deletes a batch, with a pause / cancel token attached to the shell. |
| 261-290 | private | `List<String> deleteSharedPaths(...)` |  |
| 305-307 | public | `List<String> deleteTree(...)` | Deletes each path recursively, reporting progress as it goes. |
| 312-362 | public | `List<String> deleteTree(...)` | Deletes each path recursively, with a pause / cancel token attached. |
| 368-378 | public | `int countDirs(...)` | Number of directories under {@code paths}, which is the unit |
| 388-390 | public | `FileUtils.Measure measure(...)` | Counts files and totals bytes across {@code paths} using the root shell, |
| 399-421 | public | `FileUtils.MeasureSet measureSet(...)` | Same as {@link #measure} but also returns one entry per input path, so a |
