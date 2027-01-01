# ApkInstallDialogHelper — 955L  (sha 7cfdf1666275)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkInstallDialogHelper.java` · 成员 56 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 286-342 | private | `void installWithIntent(...)` |  |
| 346-421 | private | `void installSplitWithPackageInstaller(...)` |  |
| 428-430 | private | `Map<String, File> nameSplits(...)` | Split entries must keep the APK's own split names: PackageInstaller works |
| 432-442 | private | `ProgressManager showProgress(...)` |  |
| 444-449 | private | `void dismissProgress(...)` |  |
| 451-518 | private | `void showInstallCompleteDialog(...)` |  |
| 520-522 | private | `CharSequence getAppNameForApk(...)` |  |
| 524-526 | private | `String getPackageNameForApk(...)` |  |
| 528-530 | private | `int dp(...)` |  |
| 535-553 | private | `ScrollView boundedScroll(...)` |  |
| 560-560 | package | `private final List<File> queue(...)` |  |
| 561-561 | package | `private final List<String> succeeded(...)` |  |
| 562-562 | package | `private final List<String> failed(...)` |  |
| 563-563 | package | `private final List<String> cancelledList(...)` |  |
| 564-564 | package | `private final AtomicBoolean stopRequested(...)` |  |
| 565-565 | package | `private final AtomicBoolean finished(...)` |  |
| 566-566 | package | `private final Map<File, String> resolvedLabels(...)` |  |
| 567-567 | package | `private ProgressManager pm(...)` |  |
| 568-568 | package | `private BroadcastReceiver activeReceiver(...)` |  |
| 570-570 | package | `private final AtomicInteger activeSessionId(...)` |  |
| 571-571 | package | `private volatile PackageInstaller activeInstaller(...)` |  |
| 572-572 | package | `private volatile java.util.concurrent.Future<?> activePrivilegedTask(...)` |  |
| 573-573 | package | `private Application lifecycleApp(...)` |  |
| 574-574 | package | `private Application.ActivityLifecycleCallbacks lifecycleCallbacks(...)` |  |
| 576-578 | package | ` BatchInstallRunner(...)` |  |
| 580-601 | package | `void start(...)` |  |
| 603-619 | package | `private void registerDestroyCleanup(...)` |  |
| 621-632 | package | `private void unregisterDestroyCleanup(...)` |  |
| 634-638 | package | `private void finishCancelledFrom(...)` |  |
| 640-668 | package | `private void processIndex(...)` |  |
| 670-688 | package | `private void launchItem(...)` |  |
| 690-733 | package | `private void installPrivilegedOne(...)` |  |
| 736-846 | package | `private void installStandardOne(...)` |  |
| 849-863 | package | `private void abandonActiveSession(...)` |  |
| 865-869 | package | `private void clearActiveSession(...)` |  |
| 871-880 | package | `private void unregisterActiveReceiver(...)` |  |
| 882-892 | package | `private void cleanupAndFinish(...)` |  |
| 894-929 | package | `private void showSummary(...)` |  |
| 931-937 | package | `private void appendSection(...)` |  |
| 939-947 | package | `private void resolveLabelOnWorker(...)` |  |
| 949-953 | package | `private String labelForItem(...)` |  |
