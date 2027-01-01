# ApkInfoDialogs — 1500L  (sha b0eddd06739e)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkInfoDialogs.java` · 成员 36 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 115-115 | package | `MainActivity context(...)` |  |
| 116-116 | package | `DialogUtil dialogUtil(...)` |  |
| 117-117 | private | `final UIHelper uiHelper(...)` |  |
| 118-118 | package | `boolean pane1(...)` |  |
| 119-119 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 120-120 | private | `final ApkSignatureDialogsApi signatures(...)` |  |
| 121-121 | private | `final ApkOverlayTools overlay(...)` |  |
| 122-122 | private | `final ApkToolsDialogApi dialogs(...)` |  |
| 124-124 | private | `File nativeScanFile(...)` |  |
| 125-125 | private | `long nativeScanSize(...)` |  |
| 126-126 | private | `long nativeScanModified(...)` |  |
| 127-127 | private | `boolean[] nativeScanResult(...)` |  |
| 129-141 | package | `public ApkInfoDialogs(...)` |  |
| 149-151 | private | `void showMultiplexDialog(...)` | APK data multiplexing (full flavor): redirects entries that are identical |
| 160-166 | package | `boolean[] nativeScanCached(...)` | Last known availability for the native/Flutter More entries: |
| 169-174 | private | `synchronized void setNativeScan(...)` |  |
| 183-204 | package | `void nativeScanAsync(...)` | Ensures {@link #nativeScanCached(File)} has a result for {@code file} |
| 212-354 | private | `void showIl2CppDumpDialog(...)` | il2cppdumper: adds libil2cppdumper.so to every supported ABI folder of |
| 357-366 | private | `String targetLabel(...)` |  |
| 373-481 | private | `boolean onRefactorOk(...)` | REFACTOR dialog OK dispatch (§8.151). Returns {@code true} when the dialog |
| 483-490 | private | `static io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress resGuardProgress(...)` |  |
| 492-494 | package | `void feedback(...)` |  |
| 497-504 | package | `void discardOutput(...)` |  |
| 506-513 | package | `void applyBodyChrome(...)` |  |
| 515-517 | private | `void showApkMoreDialog(...)` |  |
| 519-989 | package | `void dispatchApkMoreAction(...)` |  |
| 991-1061 | public | `void handleApkToJava(...)` |  |
| 1063-1065 | public | `void showDecompileOptionsDialog(...)` |  |
| 1074-1108 | package | `void downloadFrameworksThen(...)` | Downloads the pinned framework archive under a controllable progress |
| 1111-1113 | public | `void showApkInfoDialog(...)` |  |
| 1116-1430 | public | `void showApkInfoDialog(...)` |  |
| 1432-1434 | private | `void openZipFile(...)` |  |
| 1436-1489 | private | `void addRootInfoRow(...)` |  |
| 1491-1493 | package | `int dp(...)` |  |
| 1494-1496 | private | `void exportApkIconZip(...)` |  |
| 1497-1499 | private | `void setupPermissionsSection(...)` |  |
