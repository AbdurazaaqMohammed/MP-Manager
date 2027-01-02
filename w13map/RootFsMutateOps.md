# RootFsMutateOps — 205L  (sha 9ba752e2b289)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootFsMutateOps.java` · 成员 13 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 19-20 | package | `private RootFsMutateOps(...)` |  |
| 22-32 | public | `static void chmod(...)` |  |
| 40-55 | public | `static void chmodFs(...)` | chmod through the mount-namespace probe. Reading a file's mode uses |
| 57-76 | public | `static void chown(...)` |  |
| 78-86 | public | `static void mkdir(...)` |  |
| 88-114 | public | `static void delete(...)` |  |
| 116-133 | public | `static void deleteFile(...)` |  |
| 145-165 | package | `String rmProbe(...)` | Runs one {@code rm} followed by an existence probe of the same path. |
| 167-169 | public | `static void rename(...)` |  |
| 180-192 | public | `static void rename(...)` | Moves one path with {@code mv}, with a pause / cancel token attached. |
| 194-196 | public | `static boolean isChmodModeValid(...)` |  |
| 198-200 | public | `static boolean isChownOwnerValid(...)` |  |
| 202-204 | public | `static boolean isRebootModeValid(...)` |  |
