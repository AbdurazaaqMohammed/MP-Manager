# TextTabFlowOps — 575L  (sha ea89d4eec552)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextTabFlowOps.java` · 成员 40 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 34-35 | package | `private TextTabFlowOps(...)` |  |
| 37-40 | package | `boolean isCurrentTabTailPending(...)` |  |
| 42-45 | package | `boolean isCurrentTabTailIncomplete(...)` |  |
| 47-52 | package | `void syncCurrentBinaryFlags(...)` |  |
| 54-56 | package | `String annotateManifestXml(...)` |  |
| 59-64 | package | `File getCurrentTabFile(...)` |  |
| 67-72 | package | `String getCurrentTabRootOriginalPath(...)` |  |
| 74-125 | package | `void selectTab(...)` |  |
| 127-132 | package | `void addTabAndOpen(...)` |  |
| 134-163 | package | `void closeTab(...)` |  |
| 165-168 | package | `void removeTabRef(...)` |  |
| 175-187 | package | `void discardTabChanges(...)` | The user chose "don't save": drop the unsaved snapshot, otherwise |
| 189-219 | package | `void removeTab(...)` |  |
| 221-224 | package | `void updateUndoRedo(...)` |  |
| 226-240 | package | `void onContentModified(...)` |  |
| 242-254 | package | `void onUndoRedoChanged(...)` |  |
| 256-259 | package | `boolean isAxmlMode(...)` |  |
| 261-276 | package | `void onToggleAxmlMode(...)` |  |
| 278-288 | package | `boolean isXmlFile(...)` |  |
| 290-293 | package | `boolean supportsCharset(...)` |  |
| 295-298 | package | `void onCharsetChanged(...)` |  |
| 300-303 | package | `boolean supportsReload(...)` |  |
| 305-308 | package | `boolean supportsAxmlMode(...)` |  |
| 311-317 | private | `static TextFileEncoding findEncoding(...)` |  |
| 319-323 | package | `void onReloadWithCharset(...)` |  |
| 325-327 | package | `void onReloadRequested(...)` |  |
| 329-353 | package | `void reloadCurrentTab(...)` |  |
| 355-370 | package | `void completeSaveAndExitResult(...)` |  |
| 373-376 | package | `TextFileEncoding getTextFileEncoding(...)` |  |
| 378-405 | package | `void changeTextFileEncoding(...)` |  |
| 407-451 | package | `void reloadWithEncoding(...)` |  |
| 453-487 | package | `void onCloseRequested(...)` |  |
| 489-505 | package | `boolean consumePendingArchiveUpdate(...)` |  |
| 507-515 | package | `boolean interceptBackPress(...)` |  |
| 517-554 | package | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 556-556 | package | `final List<TextEditorActivity.EditorTab> tabs(...)` |  |
| 557-557 | package | `final int currentIndex(...)` |  |
| 558-558 | package | `final File sessionFile(...)` |  |
| 560-564 | package | ` ParkedTextState(...)` |  |
| 567-573 | package | `public void discard(...)` |  |
