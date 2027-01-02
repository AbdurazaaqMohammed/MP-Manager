# ChecksumDialogs — 711L  (sha 9d0364b066b1)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/ChecksumDialogs.java` · 成员 29 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 60-61 | private | `static final android.os.Handler MAIN(...)` |  |
| 63-63 | private | `final Activity context(...)` |  |
| 64-64 | private | `final DialogUtil dialogUtil(...)` |  |
| 66-69 | package | `public ChecksumDialogs(...)` |  |
| 71-74 | private | `void feedback(...)` |  |
| 76-78 | private | `void feedback(...)` |  |
| 80-119 | public | `TextView addChecksumRow(...)` |  |
| 121-129 | public | `void addChecksumFileHeader(...)` |  |
| 132-132 | package | `Map<String, String> getHashes(...)` |  |
| 135-137 | public | `void addVerifySection(...)` |  |
| 139-221 | private | `void addVerifySection(...)` |  |
| 223-225 | public | `void startChecksumComputation(...)` |  |
| 227-258 | public | `void startChecksumComputation(...)` |  |
| 260-264 | public | `void addCrc32Row(...)` |  |
| 266-268 | public | `void startZipEntryChecksumComputation(...)` |  |
| 270-300 | public | `void startZipEntryChecksumComputation(...)` |  |
| 302-367 | public | `void showChecksumsDialog(...)` |  |
| 369-391 | public | `void showZipEntryChecksumsDialog(...)` |  |
| 393-395 | private | `void addGenerateSection(...)` |  |
| 397-450 | private | `void addVerifyRow(...)` |  |
| 453-455 | public | `void showHashVerifyDialog(...)` |  |
| 463-465 | public | `void showHashVerifyDialog(...)` | Verifies manifest entries against {@code baseDir}. Entry reads go through |
| 467-495 | public | `void showHashVerifyDialog(...)` |  |
| 504-512 | public | `static HashUtil.EntryOpener entryOpener(...)` | Entry opener for manifest targets that sit in {@code baseDir}: plain |
| 520-582 | public | `void showZipChecksumVerifyDialog(...)` | Verifies a .sfv/.md5 manifest stored inside an archive against its |
| 585-593 | private | `InputStream deletingStream(...)` |  |
| 595-622 | private | `void showVerifyResults(...)` |  |
| 624-706 | public | `void showCompareHashesDialog(...)` |  |
| 708-710 | private | `int dp(...)` |  |
