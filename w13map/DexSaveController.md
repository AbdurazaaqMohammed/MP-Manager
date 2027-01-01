# DexSaveController — 543L  (sha a1455a359832)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexSaveController.java` · 成员 19 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 171-171 | private | `final DexEditorActivity activity(...)` |  |
| 174-179 | package | `void saveCurrentTab(...)` |  |
| 181-183 | package | `void showCompilationOptionsDialog(...)` |  |
| 190-203 | package | `void applyPersistedCompilationOptions(...)` | Restores the persisted compilation options (and starts the background compiler when the |
| 206-214 | package | `void resetSessionCompilationOptions(...)` |  |
| 216-225 | package | `boolean isCompilationOptionsActive(...)` |  |
| 228-228 | package | `final DexEditorActivity.EditorTab tab(...)` |  |
| 229-229 | package | `final String code(...)` |  |
| 230-233 | package | ` TabSaveEntry(...)` |  |
| 237-239 | public | `void saveMultipleTabs(...)` |  |
| 242-247 | package | `boolean isBusinessDirtyTab(...)` |  |
| 250-256 | public | `List<DexEditorActivity.EditorTab> businessDirtyTabs(...)` |  |
| 258-283 | package | `void saveMultipleTabsInternal(...)` |  |
| 285-323 | private | `void saveType0Sequentially(...)` |  |
| 325-387 | private | `void runLegacyTabSaves(...)` |  |
| 389-404 | private | `void applySavedTabsState(...)` |  |
| 408-491 | package | `void saveTab(...)` |  |
| 498-507 | private | `void observeSaveCompletion(...)` | Observes one session-owned save future: applies the completion rule on |
| 510-542 | private | `void finishSaveUi(...)` |  |
