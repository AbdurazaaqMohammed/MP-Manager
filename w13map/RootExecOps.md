# RootExecOps — 360L  (sha 220ec859a94c)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootExecOps.java` · 成员 21 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 21-22 | package | `private RootExecOps(...)` |  |
| 24-26 | public | `static ShellResult execute(...)` |  |
| 28-33 | public | `static ShellResult execute(...)` |  |
| 35-37 | package | `ShellResult spawnSu(...)` |  |
| 48-50 | package | `ShellResult spawnSu(...)` | Runs {@code command} as root, forwarding {@link ShellProgress} markers from |
| 61-156 | package | `ShellResult spawnSu(...)` | Runs a command, honouring a pause / cancel token while it runs. |
| 164-172 | package | `void runSignalCommand(...)` | Runs a signal command with root rights. |
| 174-181 | public | `static String[] suCommandForFs(...)` |  |
| 183-190 | package | `String[] suCommandForNs(...)` |  |
| 192-194 | package | `String[] suCommandForFs(...)` |  |
| 196-198 | public | `static ShellResult executeGlobalNs(...)` |  |
| 200-202 | public | `static ShellResult executeGlobalNs(...)` |  |
| 207-217 | public | `static ShellResult executeGlobalNs(...)` | Runs a command in the global mount namespace with a pause / cancel token. |
| 219-239 | public | `static void kickNsProbe(...)` |  |
| 241-246 | public | `static boolean prefersGlobalNs(...)` |  |
| 248-258 | package | `boolean probeNamespaces(...)` |  |
| 260-266 | package | `int parseCount(...)` |  |
| 268-270 | public | `static ShellResult executeFs(...)` |  |
| 272-274 | public | `static ShellResult executeFs(...)` |  |
| 279-294 | public | `static ShellResult executeFs(...)` | Runs a command with a pause / cancel token attached. |
| 296-359 | public | `static ShellResult executeWithInput(...)` |  |
