# TranslationEntriesUiHelper — 791L  (sha 6c3106d33be2)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationEntriesUiHelper.java` · 成员 61 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 63-63 | package | `final int REQUEST_EXPORT_ENTRIES(...)` |  |
| 64-64 | package | `final int REQUEST_IMPORT_ENTRIES(...)` |  |
| 65-65 | private | `static final String PREF_LAST_EXPORT_DIR(...)` |  |
| 67-67 | private | `final AppCompatActivity activity(...)` |  |
| 68-68 | private | `final Supplier<List<String>> originalsSupplier(...)` |  |
| 69-69 | private | `final Supplier<Map<String, String>> baselineSupplier(...)` |  |
| 70-70 | private | `final Supplier<Map<String, String>> modifiedSupplier(...)` |  |
| 71-71 | private | `final Supplier<File> dictDirSupplier(...)` |  |
| 72-72 | private | `final Supplier<String> baseNameSupplier(...)` |  |
| 73-73 | private | `final Supplier<String> languageSupplier(...)` |  |
| 74-74 | private | `final Consumer<Map<String, String>> applyUpdates(...)` |  |
| 75-75 | private | `final BooleanSupplier countEmptyAsTranslated(...)` |  |
| 76-76 | private | `final IntConsumer toastRes(...)` |  |
| 77-77 | private | `final Consumer<String> showError(...)` |  |
| 79-79 | private | `TranslationEntriesCodec.Format pendingExportFormat(...)` |  |
| 80-80 | private | `boolean pendingExportIncludeUntranslated(...)` |  |
| 81-81 | private | `boolean pendingExportOnlyUntranslated(...)` |  |
| 82-82 | private | `Uri pendingImportUri(...)` |  |
| 83-83 | private | `String pendingImportFileName(...)` |  |
| 84-84 | private | `boolean launchingImportPicker(...)` |  |
| 85-85 | private | `AlertDialog activeImportDialog(...)` |  |
| 86-86 | private | `TextView activeImportFileNameView(...)` |  |
| 87-87 | private | `TextView activeImportFormatView(...)` |  |
| 88-88 | private | `boolean importOverwrite(...)` |  |
| 89-89 | private | `boolean importSkipEmpty(...)` |  |
| 90-90 | private | `boolean restoreImportDialog(...)` |  |
| 91-91 | private | `AlertDialog activeExportDialog(...)` |  |
| 92-92 | private | `FilePickerDialog exportPicker(...)` |  |
| 93-93 | private | `String exportPathDraft(...)` |  |
| 94-94 | private | `boolean restoreExportDialog(...)` |  |
| 95-95 | private | `Uri pendingExportUri(...)` |  |
| 97-112 | package | `void saveState(...)` |  |
| 114-130 | package | `void restoreState(...)` |  |
| 132-154 | package | `void restoreDialogWhenReady(...)` |  |
| 180-199 | package | `boolean onActivityResult(...)` |  |
| 201-210 | package | `void onDestroy(...)` |  |
| 212-217 | private | `static CharSequence stripNewlines(...)` |  |
| 219-221 | private | `String defaultBaseName(...)` |  |
| 223-234 | private | `File defaultExportDir(...)` |  |
| 236-241 | private | `void rememberExportDir(...)` |  |
| 243-253 | private | `String resolveExportPathInput(...)` |  |
| 255-258 | private | `List<TranslationEntriesCodec.Entry> snapshotAll(...)` |  |
| 260-262 | private | `List<TranslationEntriesCodec.Entry> snapshotFiltered(...)` |  |
| 264-271 | private | `static TranslationEntriesCodec.Format selectedFormat(...)` |  |
| 273-400 | package | `void showExportDialog(...)` |  |
| 402-431 | private | `void showFolderPicker(...)` |  |
| 433-449 | private | `void confirmOrExportFile(...)` |  |
| 451-461 | private | `void launchExportSystemPicker(...)` |  |
| 463-538 | package | `void showImportDialog(...)` |  |
| 540-544 | private | `static void bindControl(...)` |  |
| 546-559 | private | `void onImportFileSelected(...)` |  |
| 561-583 | private | `void updateImportDialogFileUi(...)` |  |
| 585-603 | private | `void startImportEntriesPicker(...)` |  |
| 610-615 | package | `List<TranslationEntriesCodec.Entry> snapshotAllEntries(...)` | Background snapshot, encode, file/SAF export, and import I/O helpers |
| 617-644 | package | `List<TranslationEntriesCodec.Entry> snapshotAllEntries(...)` |  |
| 646-648 | package | `String formatDisplayName(...)` |  |
| 650-667 | package | `String encodeEntriesPayload(...)` |  |
| 669-701 | package | `void exportToFile(...)` |  |
| 703-727 | package | `void exportToUri(...)` |  |
| 729-786 | package | `void importFromUri(...)` |  |
| 788-790 | package | `String queryDisplayName(...)` |  |
