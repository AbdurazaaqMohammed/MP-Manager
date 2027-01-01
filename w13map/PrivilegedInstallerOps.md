# PrivilegedInstallerOps — 83L  (sha 12c60ce3bb0d)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/PrivilegedInstallerOps.java` · 成员 9 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 12-12 | package | `final int FLAG_REPLACE_EXISTING(...)` |  |
| 13-13 | package | `final int FLAG_ALLOW_TEST(...)` |  |
| 14-14 | package | `final int FLAG_REQUEST_DOWNGRADE(...)` |  |
| 15-15 | package | `final int FLAG_BYPASS_LOW_TARGET(...)` |  |
| 17-18 | package | `private PrivilegedInstallerOps(...)` |  |
| 22-44 | public | `static String buildCreateCommand(...)` |  |
| 54-67 | public | `static String downgradeCreateCommand(...)` | Some ROMs ship an older {@code pm} that rejects a switch we passed |
| 69-73 | public | `static String combinedOutput(...)` |  |
| 75-82 | public | `static String stripInstallerFlag(...)` |  |
