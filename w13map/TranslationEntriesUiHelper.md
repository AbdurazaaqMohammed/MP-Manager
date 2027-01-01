# TranslationEntriesUiHelper — 566L  (sha 6fd40c14c658)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationEntriesUiHelper.java` · 成员 51 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 53-53 | package | `final int REQUEST_EXPORT_ENTRIES(...)` |  |
| 54-54 | package | `final int REQUEST_IMPORT_ENTRIES(...)` |  |
| 55-55 | private | `static final String PREF_LAST_EXPORT_DIR(...)` |  |
| 57-57 | private | `final AppCompatActivity activity(...)` |  |
| 58-58 | private | `final Supplier<List<String>> originalsSupplier(...)` |  |
| 59-59 | private | `final Supplier<Map<String, String>> baselineSupplier(...)` |  |
| 60-60 | private | `final Supplier<Map<String, String>> modifiedSupplier(...)` |  |
| 61-61 | private | `final Supplier<File> dictDirSupplier(...)` |  |
| 62-62 | private | `final Supplier<String> baseNameSupplier(...)` |  |
| 63-63 | private | `final Supplier<String> languageSupplier(...)` |  |
| 64-64 | private | `final Consumer<Map<String, String>> applyUpdates(...)` |  |
| 65-65 | private | `final BooleanSupplier countEmptyAsTranslated(...)` |  |
| 66-66 | private | `final IntConsumer toastRes(...)` |  |
| 67-67 | private | `final Consumer<String> showError(...)` |  |
| 69-69 | private | `TranslationEntriesCodec.Format pendingExportFormat(...)` |  |
| 70-70 | private | `boolean pendingExportIncludeUntranslated(...)` |  |
| 71-71 | private | `boolean pendingExportOnlyUntranslated(...)` |  |
| 72-72 | private | `Uri pendingImportUri(...)` |  |
| 73-73 | private | `String pendingImportFileName(...)` |  |
| 74-74 | private | `boolean launchingImportPicker(...)` |  |
| 75-75 | private | `AlertDialog activeImportDialog(...)` |  |
| 76-76 | private | `TextView activeImportFileNameView(...)` |  |
| 77-77 | private | `TextView activeImportFormatView(...)` |  |
| 78-78 | private | `boolean importOverwrite(...)` |  |
| 79-79 | private | `boolean importSkipEmpty(...)` |  |
| 80-80 | private | `boolean restoreImportDialog(...)` |  |
| 81-81 | private | `AlertDialog activeExportDialog(...)` |  |
| 82-82 | private | `String exportPathDraft(...)` |  |
| 83-83 | private | `boolean restoreExportDialog(...)` |  |
| 84-84 | private | `Uri pendingExportUri(...)` |  |
| 86-101 | package | `void saveState(...)` |  |
| 103-119 | package | `void restoreState(...)` |  |
| 121-143 | package | `void restoreDialogWhenReady(...)` |  |
| 169-188 | package | `boolean onActivityResult(...)` |  |
| 190-195 | package | `void onDestroy(...)` |  |
| 197-199 | private | `String defaultBaseName(...)` |  |
| 201-212 | private | `File defaultExportDir(...)` |  |
| 214-219 | private | `void rememberExportDir(...)` |  |
| 221-231 | private | `String resolveExportPathInput(...)` |  |
| 233-236 | private | `List<TranslationEntriesCodec.Entry> snapshotAll(...)` |  |
| 238-240 | private | `List<TranslationEntriesCodec.Entry> snapshotFiltered(...)` |  |
| 242-249 | private | `static TranslationEntriesCodec.Format selectedFormat(...)` |  |
| 251-365 | package | `void showExportDialog(...)` |  |
| 367-393 | private | `void showFolderPicker(...)` |  |
| 395-411 | private | `void confirmOrExportFile(...)` |  |
| 413-423 | private | `void launchExportSystemPicker(...)` |  |
| 425-500 | package | `void showImportDialog(...)` |  |
| 502-506 | private | `static void bindControl(...)` |  |
| 508-521 | private | `void onImportFileSelected(...)` |  |
| 523-545 | private | `void updateImportDialogFileUi(...)` |  |
| 547-565 | private | `void startImportEntriesPicker(...)` |  |
