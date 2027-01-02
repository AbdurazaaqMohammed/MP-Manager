# ApkInfoDialogs — 2192L  (sha ff128eba9c19)

来源: `mp-ui/src/main/java/io/github/abdu/ui/apk/ApkInfoDialogs.java` · 成员 38 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 165-165 | package | `MainActivity context(...)` |  |
| 166-166 | package | `DialogUtil dialogUtil(...)` |  |
| 167-167 | private | `final UIHelper uiHelper(...)` |  |
| 168-168 | package | `boolean pane1(...)` |  |
| 169-169 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 170-170 | private | `final ApkSignatureDialogsApi signatures(...)` |  |
| 171-171 | private | `final ApkOverlayTools overlay(...)` |  |
| 172-172 | private | `final ApkToolsDialogApi dialogs(...)` |  |
| 174-174 | private | `File nativeScanFile(...)` |  |
| 175-175 | private | `long nativeScanSize(...)` |  |
| 176-176 | private | `long nativeScanModified(...)` |  |
| 177-177 | private | `boolean[] nativeScanResult(...)` |  |
| 179-191 | package | `public ApkInfoDialogs(...)` |  |
| 199-201 | private | `void showMultiplexDialog(...)` | APK data multiplexing (full flavor): redirects entries that are identical |
| 210-216 | package | `boolean[] nativeScanCached(...)` | Last known availability for the native/Flutter More entries: |
| 219-224 | private | `synchronized void setNativeScan(...)` |  |
| 233-254 | package | `void nativeScanAsync(...)` | Ensures {@link #nativeScanCached(File)} has a result for {@code file} |
| 262-404 | private | `void showIl2CppDumpDialog(...)` | il2cppdumper: adds libil2cppdumper.so to every supported ABI folder of |
| 407-416 | private | `String targetLabel(...)` |  |
| 423-531 | private | `boolean onRefactorOk(...)` | REFACTOR dialog OK dispatch (§8.151). Returns {@code true} when the dialog |
| 533-540 | private | `static io.github.abdu.domain.apk.extract.OperationProgress resGuardProgress(...)` |  |
| 542-544 | package | `void feedback(...)` |  |
| 547-554 | package | `void discardOutput(...)` |  |
| 558-565 | package | `void applyChrome(...)` |  |
| 567-574 | package | `void applyBodyChrome(...)` |  |
| 576-670 | private | `void showApkMoreDialog(...)` |  |
| 672-1144 | package | `void dispatchApkMoreAction(...)` |  |
| 1146-1216 | public | `void handleApkToJava(...)` |  |
| 1218-1501 | public | `void showDecompileOptionsDialog(...)` |  |
| 1510-1544 | package | `void downloadFrameworksThen(...)` | Downloads the pinned framework archive under a controllable progress |
| 1547-1549 | public | `void showApkInfoDialog(...)` |  |
| 1552-1866 | public | `void showApkInfoDialog(...)` |  |
| 1868-1870 | private | `void openZipFile(...)` |  |
| 1872-1925 | private | `void addRootInfoRow(...)` |  |
| 1927-1929 | package | `int dp(...)` |  |
| 1930-2005 | private | `void exportApkIconZip(...)` |  |
| 2006-2185 | private | `void setupPermissionsSection(...)` |  |
| 2187-2191 | private | `static ApkPermissionAnalysis.Risk toUiRisk(...)` |  |
