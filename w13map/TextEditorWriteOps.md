# TextEditorWriteOps — 479L  (sha f2a41cda7978)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/text/TextEditorWriteOps.java` · 成员 25 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 42-42 | package | `private TextEditorWriteOps(...)` |  |
| 44-53 | package | `void writeTabText(...)` |  |
| 55-58 | package | `boolean requiresBackgroundWrite(...)` |  |
| 60-60 | package | `final int BACKGROUND_WRITE_CHARS(...)` |  |
| 62-79 | private | `static void runWriteAsync(...)` |  |
| 81-83 | private | `static void doWriteTabText(...)` |  |
| 85-163 | private | `static void doWriteTabText(...)` |  |
| 165-208 | private | `static void runPlainRepoSave(...)` |  |
| 210-220 | package | `void applyPlainRepoSaveResultUi(...)` |  |
| 222-232 | package | `void markSessionSavedForText(...)` |  |
| 242-271 | private | `static boolean handleSaveFailureElevated(...)` | The direct write failed (read-only grant from a sharing app, or a |
| 279-311 | package | `void showSaveFallbackDialog(...)` | Explains why a direct save is impossible and offers ways out: save a |
| 313-318 | package | `Charset resolveTabCharset(...)` |  |
| 320-326 | private | `static byte[] encodeTabPayload(...)` |  |
| 328-330 | package | `void writeTabPayload(...)` |  |
| 332-335 | private | `static void writeTabPayload(...)` |  |
| 337-340 | package | `boolean canEncode(...)` |  |
| 342-351 | package | `boolean canEncode(...)` |  |
| 353-355 | private | `static void saveTabTextRoot(...)` |  |
| 357-378 | package | `void saveTabTextRoot(...)` |  |
| 380-382 | private | `static void saveTabTextRootInline(...)` |  |
| 384-443 | private | `static void saveTabTextRootInline(...)` |  |
| 445-455 | private | `static boolean originalKnownNonEmpty(...)` |  |
| 457-459 | private | `static void doRootWriteBack(...)` |  |
| 461-478 | private | `static void doRootWriteBack(...)` |  |
