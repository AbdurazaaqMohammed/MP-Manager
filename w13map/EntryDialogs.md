# EntryDialogs — 1660L  (sha 0ed7bf398b36)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/EntryDialogs.java` · 成员 39 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 95-95 | package | `Object[] values(...)` |  |
| 97-97 | package | `Set<Integer> selectedPositions(...)` |  |
| 99-99 | package | `boolean isInZip(...)` |  |
| 101-101 | package | `String currentZipPath(...)` |  |
| 103-103 | package | `void clearSelection(...)` |  |
| 106-106 | private | `final MainActivity context(...)` |  |
| 107-107 | private | `final DialogUtil dialogUtil(...)` |  |
| 108-108 | private | `final boolean pane1(...)` |  |
| 109-109 | private | `final FileOperationsHelper fileOps(...)` |  |
| 110-110 | private | `final State state(...)` |  |
| 112-119 | package | `public EntryDialogs(...)` |  |
| 122-125 | private | `static void feedback(...)` |  |
| 127-130 | private | `static void feedback(...)` |  |
| 132-152 | public | `CharSequence getFilesToDisplay(...)` |  |
| 154-297 | public | `void showRenameDialog(...)` |  |
| 305-329 | private | `static FileUtils.TransferListener countingDeleter(...)` | Reports every entry as it is removed, so the dialog advances per file |
| 331-617 | public | `void showDeleteDialog(...)` |  |
| 626-710 | public | `static void confirmDeletePlainFiles(...)` | Unified plain-file delete confirmation for hosts outside the panes |
| 712-719 | private | `static void applyDialogFonts(...)` |  |
| 721-728 | private | `static void runAfterDelete(...)` |  |
| 730-773 | private | `static void executeDeletePlain(...)` |  |
| 775-803 | private | `static void appendPlainDeleteSize(...)` |  |
| 805-812 | private | `void deletePlainFiles(...)` |  |
| 814-907 | package | `void deletePlainFiles(...)` |  |
| 909-973 | public | `void showMoveDialog(...)` |  |
| 975-1082 | public | `void showRestoreDialog(...)` |  |
| 1084-1094 | private | `static String getDuplicateRestoreName(...)` |  |
| 1096-1110 | private | `static boolean dirHasEntry(...)` |  |
| 1118-1123 | package | `boolean isValidRestoreName(...)` | True when the typed name is a safe destination for a restored backup: |
| 1126-1130 | package | `String defaultRestoreName(...)` |  |
| 1141-1190 | public | `static void showBackupRestoreDialog(...)` | Rename-style restore dialog for one .bak file, exposed for the Restore |
| 1197-1251 | private | `static void restoreSingleBackup(...)` | Renames one backup onto {@code dest} on the caller's worker thread, |
| 1253-1259 | private | `static boolean shouldUseRecycleBinOnReplace(...)` |  |
| 1261-1277 | private | `static void removeTargetForRestoreReplace(...)` |  |
| 1279-1326 | private | `void appendDeleteSize(...)` |  |
| 1328-1411 | public | `void showCompressDialog(...)` |  |
| 1415-1418 | private | `static boolean isSingleFileFormat(...)` | make sense for a single selected file. */ |
| 1420-1655 | private | `void runCompress(...)` |  |
| 1657-1659 | private | `static UiPrefsPort uiPrefs(...)` |  |
