# ApkInstallDialogHelper — 896L  (sha c79ab48fd00e)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkInstallDialogHelper.java` · 成员 55 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 72-72 | public | `static final String ACTION_INSTALL_RESULT(...)` |  |
| 73-73 | public | `static final String EXTRA_INSTALL_SUCCESS(...)` |  |
| 74-74 | public | `static final String EXTRA_INSTALL_STATUS(...)` |  |
| 75-75 | public | `static final String EXTRA_INSTALL_MESSAGE(...)` |  |
| 76-76 | public | `static final String EXTRA_INSTALL_SESSION_ID(...)` |  |
| 78-78 | private | `final Activity activity(...)` |  |
| 80-82 | package | `public ApkInstallDialogHelper(...)` |  |
| 84-88 | public | `void installSingleApk(...)` |  |
| 90-94 | public | `void installSplitApks(...)` |  |
| 97-142 | public | `void installBatchApks(...)` |  |
| 151-153 | private | `static File baseSplitApk(...)` | Picks the split that carries the full install manifest for the comparison. |
| 164-191 | private | `void confirmThenInstall(...)` | Shows the install comparison before installing when the user asked for it |
| 193-227 | private | `void installPrivilegedOrFallback(...)` |  |
| 234-271 | private | `void awaitRecordedInstaller(...)` | An installer-package session is committed asynchronously, so the recorded |
| 273-282 | private | `void finishInstall(...)` |  |
| 287-362 | private | `void installSplitWithPackageInstaller(...)` |  |
| 369-371 | private | `Map<String, File> nameSplits(...)` | Split entries must keep the APK's own split names: PackageInstaller works |
| 373-383 | private | `ProgressManager showProgress(...)` |  |
| 385-390 | private | `void dismissProgress(...)` |  |
| 392-459 | private | `void showInstallCompleteDialog(...)` |  |
| 461-463 | private | `CharSequence getAppNameForApk(...)` |  |
| 465-467 | private | `String getPackageNameForApk(...)` |  |
| 469-471 | private | `int dp(...)` |  |
| 476-494 | private | `ScrollView boundedScroll(...)` |  |
| 501-501 | package | `private final List<File> queue(...)` |  |
| 502-502 | package | `private final List<String> succeeded(...)` |  |
| 503-503 | package | `private final List<String> failed(...)` |  |
| 504-504 | package | `private final List<String> cancelledList(...)` |  |
| 505-505 | package | `private final AtomicBoolean stopRequested(...)` |  |
| 506-506 | package | `private final AtomicBoolean finished(...)` |  |
| 507-507 | package | `private final Map<File, String> resolvedLabels(...)` |  |
| 508-508 | package | `private ProgressManager pm(...)` |  |
| 509-509 | package | `private BroadcastReceiver activeReceiver(...)` |  |
| 511-511 | package | `private final AtomicInteger activeSessionId(...)` |  |
| 512-512 | package | `private volatile PackageInstaller activeInstaller(...)` |  |
| 513-513 | package | `private volatile java.util.concurrent.Future<?> activePrivilegedTask(...)` |  |
| 514-514 | package | `private Application lifecycleApp(...)` |  |
| 515-515 | package | `private Application.ActivityLifecycleCallbacks lifecycleCallbacks(...)` |  |
| 517-519 | package | ` BatchInstallRunner(...)` |  |
| 521-542 | package | `void start(...)` |  |
| 544-560 | package | `private void registerDestroyCleanup(...)` |  |
| 562-573 | package | `private void unregisterDestroyCleanup(...)` |  |
| 575-579 | package | `private void finishCancelledFrom(...)` |  |
| 581-609 | package | `private void processIndex(...)` |  |
| 611-629 | package | `private void launchItem(...)` |  |
| 631-674 | package | `private void installPrivilegedOne(...)` |  |
| 677-787 | package | `private void installStandardOne(...)` |  |
| 790-804 | package | `private void abandonActiveSession(...)` |  |
| 806-810 | package | `private void clearActiveSession(...)` |  |
| 812-821 | package | `private void unregisterActiveReceiver(...)` |  |
| 823-833 | package | `private void cleanupAndFinish(...)` |  |
| 835-870 | package | `private void showSummary(...)` |  |
| 872-878 | package | `private void appendSection(...)` |  |
| 880-888 | package | `private void resolveLabelOnWorker(...)` |  |
| 890-894 | package | `private String labelForItem(...)` |  |
