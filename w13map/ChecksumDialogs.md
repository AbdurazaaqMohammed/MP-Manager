# ChecksumDialogs — 540L  (sha 39281fdfbe0c)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/ChecksumDialogs.java` · 成员 28 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 56-57 | package | `final android.os.Handler MAIN(...)` |  |
| 59-59 | package | `Activity context(...)` |  |
| 60-60 | package | `DialogUtil dialogUtil(...)` |  |
| 62-65 | package | `public ChecksumDialogs(...)` |  |
| 67-70 | package | `void feedback(...)` |  |
| 72-74 | package | `void feedback(...)` |  |
| 76-115 | public | `TextView addChecksumRow(...)` |  |
| 117-125 | public | `void addChecksumFileHeader(...)` |  |
| 128-128 | package | `Map<String, String> getHashes(...)` |  |
| 131-131 | public | `void addVerifySection(...)` |  |
| 134-136 | public | `void startChecksumComputation(...)` |  |
| 138-169 | public | `void startChecksumComputation(...)` |  |
| 171-175 | public | `void addCrc32Row(...)` |  |
| 177-179 | public | `void startZipEntryChecksumComputation(...)` |  |
| 181-211 | public | `void startZipEntryChecksumComputation(...)` |  |
| 213-278 | public | `void showChecksumsDialog(...)` |  |
| 280-302 | public | `void showZipEntryChecksumsDialog(...)` |  |
| 304-306 | private | `void addGenerateSection(...)` |  |
| 308-361 | private | `void addVerifyRow(...)` |  |
| 364-366 | public | `void showHashVerifyDialog(...)` |  |
| 374-376 | public | `void showHashVerifyDialog(...)` | Verifies manifest entries against {@code baseDir}. Entry reads go through |
| 378-406 | public | `void showHashVerifyDialog(...)` |  |
| 415-423 | public | `static HashUtil.EntryOpener entryOpener(...)` | Entry opener for manifest targets that sit in {@code baseDir}: plain |
| 431-493 | public | `void showZipChecksumVerifyDialog(...)` | Verifies a .sfv/.md5 manifest stored inside an archive against its |
| 496-504 | private | `InputStream deletingStream(...)` |  |
| 506-533 | private | `void showVerifyResults(...)` |  |
| 535-535 | public | `void showCompareHashesDialog(...)` |  |
| 537-539 | package | `int dp(...)` |  |
