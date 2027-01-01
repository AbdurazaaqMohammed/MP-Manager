# ChecksumDialogs — 832L  (sha 276d89797477)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/ChecksumDialogs.java` · 成员 31 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 66-67 | private | `static final android.os.Handler MAIN(...)` |  |
| 69-69 | private | `final Activity context(...)` |  |
| 70-70 | private | `final DialogUtil dialogUtil(...)` |  |
| 72-75 | package | `public ChecksumDialogs(...)` |  |
| 77-80 | private | `void feedback(...)` |  |
| 82-84 | private | `void feedback(...)` |  |
| 86-125 | public | `TextView addChecksumRow(...)` |  |
| 127-135 | public | `void addChecksumFileHeader(...)` |  |
| 138-138 | package | `Map<String, String> getHashes(...)` |  |
| 141-143 | public | `void addVerifySection(...)` |  |
| 145-227 | private | `void addVerifySection(...)` |  |
| 229-231 | public | `void startChecksumComputation(...)` |  |
| 233-264 | public | `void startChecksumComputation(...)` |  |
| 266-270 | public | `void addCrc32Row(...)` |  |
| 272-274 | public | `void startZipEntryChecksumComputation(...)` |  |
| 276-306 | public | `void startZipEntryChecksumComputation(...)` |  |
| 308-373 | public | `void showChecksumsDialog(...)` |  |
| 375-397 | public | `void showZipEntryChecksumsDialog(...)` |  |
| 401-414 | private | `void addGenerateSection(...)` | checked files into their common folder. */ |
| 423-457 | private | `void generateChecksumFile(...)` | Writes "folder.sfv"/"folder.md5" next to the files. All files must share |
| 459-496 | private | `void startManifestGeneration(...)` |  |
| 503-520 | private | `void writeManifestFile(...)` | Plain write first; when the folder is not app-writable and an elevated |
| 522-575 | private | `void addVerifyRow(...)` |  |
| 578-580 | public | `void showHashVerifyDialog(...)` |  |
| 588-616 | public | `void showHashVerifyDialog(...)` | Verifies manifest entries against {@code baseDir}. Entry reads go through |
| 625-633 | public | `static HashUtil.EntryOpener entryOpener(...)` | Entry opener for manifest targets that sit in {@code baseDir}: plain |
| 641-703 | public | `void showZipChecksumVerifyDialog(...)` | Verifies a .sfv/.md5 manifest stored inside an archive against its |
| 706-714 | private | `InputStream deletingStream(...)` |  |
| 716-743 | private | `void showVerifyResults(...)` |  |
| 745-827 | public | `void showCompareHashesDialog(...)` |  |
| 829-831 | private | `int dp(...)` |  |
