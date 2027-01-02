# RootAccessOps — 201L  (sha 7e6672cc6621)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootAccessOps.java` · 成员 18 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 18-19 | package | `private RootAccessOps(...)` |  |
| 21-23 | public | `static WorkingModePrefsPort.WorkingMode getWorkingMode(...)` |  |
| 25-33 | public | `static void setWorkingMode(...)` |  |
| 35-56 | public | `static boolean autoEnableRootIfAvailable(...)` |  |
| 58-62 | public | `static boolean isRootMode(...)` |  |
| 65-67 | public | `static boolean isRootUsable(...)` |  |
| 69-71 | public | `static boolean isShizukuMode(...)` |  |
| 73-84 | public | `static String suBinary(...)` |  |
| 92-94 | public | `static boolean isRootAvailable(...)` | Blocking boolean probe kept for existing callers: {@code false} on a |
| 104-117 | public | `static Boolean probeRootAvailable(...)` | Blocking tri-state probe for IO-thread callers (Settings probes): |
| 123-125 | public | `static Boolean peekRootAvailable(...)` | Last definitive root status, or null if no probe has completed |
| 128-130 | public | `static boolean isRootAvailableCached(...)` |  |
| 132-136 | package | `void notifyDocumentRootsChanged(...)` |  |
| 138-144 | public | `static void refreshRootCache(...)` |  |
| 146-149 | public | `static boolean isSilentInstallEnabled(...)` |  |
| 151-158 | public | `static boolean isRootFileOpsEnabled(...)` |  |
| 160-163 | public | `static boolean isRootExtractorEnabled(...)` |  |
| 171-200 | package | `Boolean checkRoot(...)` | One su probe. Definitive {@code TRUE}/{@code FALSE} only when the |
