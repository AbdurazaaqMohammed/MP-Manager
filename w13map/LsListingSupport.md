# LsListingSupport — 231L  (sha 431f3e6a7393)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/LsListingSupport.java` · 成员 23 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 22-22 | package | `final String LINKS_MARKER(...)` |  |
| 23-23 | package | `final String TRAVERSABLE_FALLBACK_MARKER(...)` |  |
| 26-26 | package | `final File[] files(...)` |  |
| 27-27 | package | `final boolean traversableFallback(...)` |  |
| 29-32 | package | ` ParsedListing(...)` |  |
| 35-36 | package | `private LsListingSupport(...)` |  |
| 43-64 | package | `String buildSingleCallLsCommand(...)` | Builds a single shell script that validates {@code dirPath} as a directory, |
| 70-76 | package | `String buildSingleCallLsOrProbeCommand(...)` | Combines directory listing and traversable-child probing into one shell invocation so |
| 78-89 | package | `ParsedListing parseSinglePassOutput(...)` |  |
| 91-135 | package | `File[] parseLsWithLinksOutput(...)` |  |
| 142-163 | package | `File[] parseDirStatLines(...)` | Parses Binder {@code dirStat} lines into {@link RootFile} or {@link ShizukuFile} |
| 166-180 | package | `File[] parseTraversableProbeOutput(...)` |  |
| 182-196 | private | `static ParsedLsRow parseLsLongLine(...)` |  |
| 199-199 | package | `final char type(...)` |  |
| 200-200 | package | `final String name(...)` |  |
| 201-201 | package | `final long size(...)` |  |
| 202-202 | package | `final long mtime(...)` |  |
| 203-203 | package | `final String mode(...)` |  |
| 204-204 | package | `final boolean isDir(...)` |  |
| 205-205 | package | `final boolean isLink(...)` |  |
| 207-216 | package | ` ParsedLsRow(...)` |  |
| 219-227 | private | `static File makeEntry(...)` |  |
| 228-230 | private | `static long parseLongSafe(...)` |  |
