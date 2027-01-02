# TextEditorWriteOps — 469L  (sha f8ba5560be6e)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/text/TextEditorWriteOps.java` · 成员 22 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 41-41 | package | `private TextEditorWriteOps(...)` |  |
| 43-52 | package | `void writeTabText(...)` |  |
| 54-57 | package | `boolean requiresBackgroundWrite(...)` |  |
| 59-59 | package | `final int BACKGROUND_WRITE_CHARS(...)` |  |
| 61-78 | private | `static void runWriteAsync(...)` |  |
| 80-82 | private | `static void doWriteTabText(...)` |  |
| 84-162 | private | `static void doWriteTabText(...)` |  |
| 164-207 | private | `static void runPlainRepoSave(...)` |  |
| 209-219 | package | `void applyPlainRepoSaveResultUi(...)` |  |
| 221-231 | package | `void markSessionSavedForText(...)` |  |
| 241-270 | private | `static boolean handleSaveFailureElevated(...)` | The direct write failed (read-only grant from a sharing app, or a |
| 278-310 | package | `void showSaveFallbackDialog(...)` | Explains why a direct save is impossible and offers ways out: save a |
| 312-317 | package | `Charset resolveTabCharset(...)` |  |
| 319-325 | private | `static byte[] encodeTabPayload(...)` |  |
| 327-329 | package | `void writeTabPayload(...)` |  |
| 331-334 | private | `static void writeTabPayload(...)` |  |
| 336-339 | package | `boolean canEncode(...)` |  |
| 341-350 | package | `boolean canEncode(...)` |  |
| 353-374 | package | `void saveTabTextRoot(...)` |  |
| 377-436 | private | `static void saveTabTextRootInline(...)` |  |
| 438-448 | private | `static boolean originalKnownNonEmpty(...)` |  |
| 451-468 | private | `static void doRootWriteBack(...)` |  |
