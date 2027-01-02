# RootPipeStreamOps — 187L  (sha 958c50e03461)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootPipeStreamOps.java` · 成员 5 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 19-20 | package | `private RootPipeStreamOps(...)` |  |
| 30-65 | public | `static ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 67-72 | public | `static void closeQuietly(...)` |  |
| 74-132 | public | `static long streamFromRoot(...)` |  |
| 140-186 | public | `static void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
