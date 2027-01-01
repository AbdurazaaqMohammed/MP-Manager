# SOEditorOverlayScreens — 634L  (sha 32f40738f72b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorOverlayScreens.java` · 成员 33 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 63-63 | package | `final String PREF_GOTO_HISTORY(...)` |  |
| 64-64 | package | `final int MAX_GOTO_HISTORY(...)` |  |
| 67-67 | package | `View overlayScreenView(...)` |  |
| 68-68 | package | `LinearLayout changesListContainer(...)` |  |
| 69-69 | package | `TextView changesEmptyView(...)` |  |
| 70-70 | package | `ImageButton overlaySaveBtn(...)` |  |
| 71-71 | package | `java.util.Deque<SOEditorShared.PatchUndoOp> patchUndoStack(...)` |  |
| 72-72 | package | `java.util.Deque<SOEditorShared.PatchUndoOp> patchRedoStack(...)` |  |
| 74-102 | package | `void showOverflowMenu(...)` |  |
| 104-136 | package | `void showChangesOverflowMenu(...)` |  |
| 138-148 | package | `void undoLastPatchChange(...)` |  |
| 150-160 | package | `void redoLastPatchChange(...)` |  |
| 162-164 | package | `void updateOverlaySaveButton(...)` |  |
| 166-174 | package | `void closeOverlayScreen(...)` |  |
| 176-191 | package | `LinearLayout createOverlayScaffold(...)` |  |
| 193-317 | package | `void showGotoDialog(...)` |  |
| 319-326 | package | `boolean soEditorShowExtraPref(...)` |  |
| 328-335 | package | `boolean soEditorReadableNamesPref(...)` |  |
| 337-343 | package | `void setSoEditorReadableNamesPref(...)` |  |
| 345-353 | package | `long convertAddress(...)` |  |
| 355-364 | package | `List<String> loadGotoHistory(...)` |  |
| 366-380 | package | `void saveGotoHistory(...)` |  |
| 382-405 | package | `void jumpToVa(...)` |  |
| 407-537 | package | `void openFileMarksScreen(...)` |  |
| 540-540 | package | `final String kind(...)` |  |
| 541-541 | package | `final String kindLabel(...)` |  |
| 542-542 | package | `final long va(...)` |  |
| 543-543 | package | `final String label(...)` |  |
| 544-549 | package | ` FileMarkItem(...)` |  |
| 552-579 | package | `List<FileMarkItem> loadFileMarks(...)` |  |
| 581-586 | package | `String findFunctionName(...)` |  |
| 588-592 | package | `void openChangesScreen(...)` |  |
| 594-632 | package | `void renderChangesList(...)` |  |
