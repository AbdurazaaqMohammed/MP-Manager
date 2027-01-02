# RootShellRunner — 388L  (sha 2ad176859657)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootShellRunner.java` · 成员 19 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 54-54 | private | `final RootManager rm(...)` |  |
| 60-62 | public | `ShellResult execute(...)` |  |
| 64-69 | public | `ShellResult execute(...)` |  |
| 71-73 | private | `ShellResult spawnSu(...)` |  |
| 84-86 | private | `ShellResult spawnSu(...)` | Runs {@code command} as root, forwarding {@link ShellProgress} markers from |
| 97-192 | package | `ShellResult spawnSu(...)` | Runs a command, honouring a pause / cancel token while it runs. |
| 200-208 | private | `void runSignalCommand(...)` | Runs a signal command with root rights. |
| 210-217 | public | `static String[] suCommandForFs(...)` |  |
| 219-226 | package | `String[] suCommandForNs(...)` |  |
| 230-232 | public | `ShellResult executeGlobalNs(...)` |  |
| 234-236 | public | `ShellResult executeGlobalNs(...)` |  |
| 241-251 | public | `ShellResult executeGlobalNs(...)` | Runs a command in the global mount namespace with a pause / cancel token. |
| 254-274 | public | `void kickNsProbe(...)` |  |
| 276-281 | public | `boolean prefersGlobalNs(...)` |  |
| 283-293 | private | `boolean probeNamespaces(...)` |  |
| 295-297 | public | `ShellResult executeFs(...)` |  |
| 299-301 | public | `ShellResult executeFs(...)` |  |
| 306-321 | public | `ShellResult executeFs(...)` | Runs a command with a pause / cancel token attached. |
| 323-386 | public | `ShellResult executeWithInput(...)` |  |
