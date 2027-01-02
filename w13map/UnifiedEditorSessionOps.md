# UnifiedEditorSessionOps — 211L  (sha 8bb81fbe55fe)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorSessionOps.java` · 成员 15 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 14-14 | package | `private UnifiedEditorSessionOps(...)` |  |
| 20-33 | package | `void bindEditorSession(...)` | Binds one business session to this view. Binding the same session |
| 40-53 | package | `void attachSessionAndProject(...)` | Binds a business session for any text family and projects the given text |
| 60-66 | package | `void bindDexBusinessSession(...)` | Obtains the DEX business session for this tab and binds it. DEX smali |
| 72-77 | package | `boolean undoFromBusiness(...)` | Undoes through the session, projects the result into the view, and |
| 83-88 | package | `boolean redoFromBusiness(...)` | Redoes through the session, projects the result into the view, and |
| 90-92 | package | `boolean canUndoFromBusiness(...)` |  |
| 94-96 | package | `boolean canRedoFromBusiness(...)` |  |
| 98-100 | package | `boolean isBusinessDirty(...)` |  |
| 109-124 | package | `void projectFromDocument(...)` | Projects the business snapshot into the view. After binding, the |
| 127-136 | private | `static void refreshBusinessState(...)` |  |
| 139-144 | package | `void launchExternalEditor(...)` |  |
| 146-167 | package | `void setText(...)` |  |
| 173-200 | package | `boolean replaceTextUndoable(...)` | Replaces the whole buffer as one undoable batch edit. Unlike setText this |
| 202-210 | package | `void updateUndoRedoButtons(...)` |  |
