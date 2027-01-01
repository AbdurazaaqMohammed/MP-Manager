# FileOperationProgressHelper — 325L  (sha 39ae90c95f53)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationProgressHelper.java` · 成员 19 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 92-92 | private | `final FileOperationsHelper host(...)` |  |
| 93-93 | private | `volatile ProgressManager activeProgress(...)` |  |
| 100-100 | package | `void run(...)` |  |
| 103-105 | package | `void showActiveProgress(...)` |  |
| 113-130 | package | `void showActiveProgress(...)` | Opens the dialog immediately as a spinner. The totals are filled in a |
| 133-138 | package | `void applyMeasure(...)` |  |
| 140-143 | package | `void dismissActiveProgress(...)` |  |
| 145-148 | package | `void advanceActiveProgress(...)` |  |
| 151-156 | package | `void completeActiveProgress(...)` |  |
| 158-174 | package | `void runWithProgress(...)` |  |
| 176-178 | package | `void runWithProgress(...)` |  |
| 184-203 | package | `void runWithProgress(...)` | 0 leaves it off |
| 211-215 | package | `void finishActiveProgress(...)` | Closes the dialog once the worker has stopped for good. |
| 226-280 | package | `ShellProgress.Listener shellProgress(...)` | Bridges {@link ShellProgress} counters from a single elevated shell process |
| 286-294 | package | `DestSizePoller newPoller(...)` | Starts a sampler for the item currently being written, so one large file |
| 297-300 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 306-309 | package | `TransferControl transferControl(...)` | The pause / cancel token of the live dialog, or null when there is no |
| 316-319 | package | `void checkpointTransfer(...)` | Safe point between two items of the plain (non-batch) loops. Without it a |
| 322-324 | package | `ProgressManager activeProgress(...)` |  |
