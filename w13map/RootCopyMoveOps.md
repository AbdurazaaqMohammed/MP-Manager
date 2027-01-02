# RootCopyMoveOps — 195L  (sha 711bb4e04e71)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootCopyMoveOps.java` · 成员 12 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 17-18 | package | `private RootCopyMoveOps(...)` |  |
| 21-23 | public | `static boolean isGone(...)` |  |
| 25-29 | public | `static void copyFile(...)` |  |
| 36-40 | public | `static void copyFilePreserving(...)` | Copies with mode, ownership and timestamps in one step. Copying and then |
| 42-46 | public | `static void copyDir(...)` |  |
| 48-52 | public | `static void copyDirPreserving(...)` |  |
| 63-65 | public | `static void copyAllPreserving(...)` | Runs every copy in one shell process. Copying item by item cost one |
| 67-69 | public | `static void copyAllPreserving(...)` |  |
| 74-111 | public | `static void copyAllPreserving(...)` | Copies a batch, with a pause / cancel token attached to the shell. |
| 122-124 | public | `static void moveAll(...)` | Moves a whole selection in one {@code su} round trip. |
| 129-167 | public | `static void moveAll(...)` | Moves a batch, with a pause / cancel token attached to the shell. |
| 182-194 | public | `static boolean moveCompletedDespiteError(...)` | True when a "failed" {@code mv} batch actually landed. |
