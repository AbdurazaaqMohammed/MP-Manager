# TextEditorLoadOps — 515L  (sha ce02d95204c0)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/text/TextEditorLoadOps.java` · 成员 17 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 53-53 | package | `private TextEditorLoadOps(...)` |  |
| 55-159 | package | `void offerLargeFileWarning(...)` |  |
| 161-245 | package | `void loadTabContent(...)` |  |
| 248-248 | package | `final long MAX_TEXT_OPEN_BYTES(...)` |  |
| 250-265 | package | `long tabSize(...)` |  |
| 275-286 | package | `boolean ensureReadableFile(...)` | Makes sure {@code tab.file} still points at something readable. |
| 288-298 | package | `boolean restage(...)` |  |
| 300-306 | package | `long originalSize(...)` |  |
| 313-315 | package | `Content readTabText(...)` | never becomes an empty-but-loaded tab, which is what left the |
| 317-381 | package | `Content readTabText(...)` |  |
| 383-398 | private | `static Content readStreamAsContent(...)` |  |
| 405-424 | package | `void markLoadFailed(...)` | Records a failed load without marking the tab loaded, so selecting it again |
| 426-428 | package | `void applyLoadedText(...)` |  |
| 430-433 | package | `void applyLoadedText(...)` |  |
| 436-439 | public | `static TextFileEncoding getTextFileEncoding(...)` |  |
| 441-468 | public | `static void changeTextFileEncoding(...)` |  |
| 470-514 | private | `static void reloadWithEncoding(...)` |  |
