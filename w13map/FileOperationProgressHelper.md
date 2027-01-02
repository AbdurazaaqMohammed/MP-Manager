# FileOperationProgressHelper — 263L  (sha 4b472812bfa0)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationProgressHelper.java` · 成员 19 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 30-30 | private | `final FileOperationsHelper host(...)` |  |
| 31-31 | private | `volatile ProgressManager activeProgress(...)` |  |
| 38-38 | package | `void run(...)` |  |
| 41-43 | package | `void showActiveProgress(...)` |  |
| 51-68 | package | `void showActiveProgress(...)` | Opens the dialog immediately as a spinner. The totals are filled in a |
| 71-76 | package | `void applyMeasure(...)` |  |
| 78-81 | package | `void dismissActiveProgress(...)` |  |
| 83-86 | package | `void advanceActiveProgress(...)` |  |
| 89-94 | package | `void completeActiveProgress(...)` |  |
| 96-112 | package | `void runWithProgress(...)` |  |
| 114-116 | package | `void runWithProgress(...)` |  |
| 122-141 | package | `void runWithProgress(...)` | 0 leaves it off |
| 149-153 | package | `void finishActiveProgress(...)` | Closes the dialog once the worker has stopped for good. |
| 164-218 | package | `ShellProgress.Listener shellProgress(...)` | Bridges {@link ShellProgress} counters from a single elevated shell process |
| 224-232 | package | `DestSizePoller newPoller(...)` | Starts a sampler for the item currently being written, so one large file |
| 235-238 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 244-247 | package | `TransferControl transferControl(...)` | The pause / cancel token of the live dialog, or null when there is no |
| 254-257 | package | `void checkpointTransfer(...)` | Safe point between two items of the plain (non-batch) loops. Without it a |
| 260-262 | package | `ProgressManager activeProgress(...)` |  |
