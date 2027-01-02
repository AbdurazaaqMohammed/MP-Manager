# RootStreamOps — 228L  (sha 5576247717a8)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootStreamOps.java` · 成员 5 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `final RootManager rm(...)` |  |
| 71-106 | public | `ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 108-113 | private | `static void closeQuietly(...)` |  |
| 115-173 | public | `long streamFromRoot(...)` |  |
| 181-227 | public | `void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
