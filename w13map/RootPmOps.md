# RootPmOps — 242L  (sha e1c9f6a7ddf2)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootPmOps.java` · 成员 15 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `final RootManager rm(...)` |  |
| 63-74 | public | `void uninstallSilent(...)` |  |
| 76-78 | public | `void clearAppData(...)` |  |
| 80-82 | public | `void forceStopApp(...)` |  |
| 84-86 | public | `void enableApp(...)` |  |
| 88-90 | public | `void disableApp(...)` |  |
| 97-106 | private | `void pmSimple(...)` | Guards a package operation, runs one {@code pm}/{@code am} command and |
| 108-127 | public | `List<String> getAppApkPaths(...)` |  |
| 129-142 | public | `String getAppUid(...)` |  |
| 144-173 | public | `List<String> getAppDataDirs(...)` |  |
| 175-185 | public | `List<String> getInstalledPackages(...)` |  |
| 187-199 | public | `void reboot(...)` |  |
| 201-203 | public | `String getBuildProp(...)` |  |
| 205-211 | public | `void backupAppData(...)` |  |
| 213-241 | public | `void restoreAppData(...)` |  |
