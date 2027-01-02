# ApkInfoDialogs — 2183L  (sha 00dd1fb32c9d)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkInfoDialogs.java` · 成员 38 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 156-156 | package | `MainActivity context(...)` |  |
| 157-157 | package | `DialogUtil dialogUtil(...)` |  |
| 158-158 | private | `final UIHelper uiHelper(...)` |  |
| 159-159 | package | `boolean pane1(...)` |  |
| 160-160 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 161-161 | private | `final ApkSignatureDialogsApi signatures(...)` |  |
| 162-162 | private | `final ApkOverlayTools overlay(...)` |  |
| 163-163 | private | `final ApkToolsDialogApi dialogs(...)` |  |
| 165-165 | private | `File nativeScanFile(...)` |  |
| 166-166 | private | `long nativeScanSize(...)` |  |
| 167-167 | private | `long nativeScanModified(...)` |  |
| 168-168 | private | `boolean[] nativeScanResult(...)` |  |
| 170-182 | package | `public ApkInfoDialogs(...)` |  |
| 190-192 | private | `void showMultiplexDialog(...)` | APK data multiplexing (full flavor): redirects entries that are identical |
| 201-207 | package | `boolean[] nativeScanCached(...)` | Last known availability for the native/Flutter More entries: |
| 210-215 | private | `synchronized void setNativeScan(...)` |  |
| 224-245 | package | `void nativeScanAsync(...)` | Ensures {@link #nativeScanCached(File)} has a result for {@code file} |
| 253-395 | private | `void showIl2CppDumpDialog(...)` | il2cppdumper: adds libil2cppdumper.so to every supported ABI folder of |
| 398-407 | private | `String targetLabel(...)` |  |
| 414-522 | private | `boolean onRefactorOk(...)` | REFACTOR dialog OK dispatch (§8.151). Returns {@code true} when the dialog |
| 524-531 | private | `static io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress resGuardProgress(...)` |  |
| 533-535 | package | `void feedback(...)` |  |
| 538-545 | package | `void discardOutput(...)` |  |
| 549-556 | package | `void applyChrome(...)` |  |
| 558-565 | package | `void applyBodyChrome(...)` |  |
| 567-661 | private | `void showApkMoreDialog(...)` |  |
| 663-1135 | package | `void dispatchApkMoreAction(...)` |  |
| 1137-1207 | public | `void handleApkToJava(...)` |  |
| 1209-1492 | public | `void showDecompileOptionsDialog(...)` |  |
| 1501-1535 | package | `void downloadFrameworksThen(...)` | Downloads the pinned framework archive under a controllable progress |
| 1538-1540 | public | `void showApkInfoDialog(...)` |  |
| 1543-1857 | public | `void showApkInfoDialog(...)` |  |
| 1859-1861 | private | `void openZipFile(...)` |  |
| 1863-1916 | private | `void addRootInfoRow(...)` |  |
| 1918-1920 | package | `int dp(...)` |  |
| 1921-1996 | private | `void exportApkIconZip(...)` |  |
| 1997-2176 | private | `void setupPermissionsSection(...)` |  |
| 2178-2182 | private | `static ApkPermissionAnalysis.Risk toUiRisk(...)` |  |
