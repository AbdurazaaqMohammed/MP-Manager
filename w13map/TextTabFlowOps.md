# TextTabFlowOps — 572L  (sha d303d7fb331a)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextTabFlowOps.java` · 成员 40 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 31-32 | package | `private TextTabFlowOps(...)` |  |
| 34-37 | package | `boolean isCurrentTabTailPending(...)` |  |
| 39-42 | package | `boolean isCurrentTabTailIncomplete(...)` |  |
| 44-49 | package | `void syncCurrentBinaryFlags(...)` |  |
| 51-53 | package | `String annotateManifestXml(...)` |  |
| 56-61 | package | `File getCurrentTabFile(...)` |  |
| 64-69 | package | `String getCurrentTabRootOriginalPath(...)` |  |
| 71-122 | package | `void selectTab(...)` |  |
| 124-129 | package | `void addTabAndOpen(...)` |  |
| 131-160 | package | `void closeTab(...)` |  |
| 162-165 | package | `void removeTabRef(...)` |  |
| 172-184 | package | `void discardTabChanges(...)` | The user chose "don't save": drop the unsaved snapshot, otherwise |
| 186-216 | package | `void removeTab(...)` |  |
| 218-221 | package | `void updateUndoRedo(...)` |  |
| 223-237 | package | `void onContentModified(...)` |  |
| 239-251 | package | `void onUndoRedoChanged(...)` |  |
| 253-256 | package | `boolean isAxmlMode(...)` |  |
| 258-273 | package | `void onToggleAxmlMode(...)` |  |
| 275-285 | package | `boolean isXmlFile(...)` |  |
| 287-290 | package | `boolean supportsCharset(...)` |  |
| 292-295 | package | `void onCharsetChanged(...)` |  |
| 297-300 | package | `boolean supportsReload(...)` |  |
| 302-305 | package | `boolean supportsAxmlMode(...)` |  |
| 308-314 | private | `static TextFileEncoding findEncoding(...)` |  |
| 316-320 | package | `void onReloadWithCharset(...)` |  |
| 322-324 | package | `void onReloadRequested(...)` |  |
| 326-350 | package | `void reloadCurrentTab(...)` |  |
| 352-367 | package | `void completeSaveAndExitResult(...)` |  |
| 370-373 | package | `TextFileEncoding getTextFileEncoding(...)` |  |
| 375-402 | package | `void changeTextFileEncoding(...)` |  |
| 404-448 | package | `void reloadWithEncoding(...)` |  |
| 450-484 | package | `void onCloseRequested(...)` |  |
| 486-502 | package | `boolean consumePendingArchiveUpdate(...)` |  |
| 504-512 | package | `boolean interceptBackPress(...)` |  |
| 515-552 | package | `MinimizedEditors.ParkedState createParkedStateForMinimize(...)` |  |
| 554-554 | package | `final List<TextEditorActivity.EditorTab> tabs(...)` |  |
| 555-555 | package | `final int currentIndex(...)` |  |
| 556-556 | package | `final File sessionFile(...)` |  |
| 558-562 | package | ` ParkedTextState(...)` |  |
| 565-571 | package | `public void discard(...)` |  |
