# EntryDialogs — 1661L  (sha 55e74d48a874)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/EntryDialogs.java` · 成员 39 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 96-96 | package | `Object[] values(...)` |  |
| 98-98 | package | `Set<Integer> selectedPositions(...)` |  |
| 100-100 | package | `boolean isInZip(...)` |  |
| 102-102 | package | `String currentZipPath(...)` |  |
| 104-104 | package | `void clearSelection(...)` |  |
| 107-107 | private | `final MainActivity context(...)` |  |
| 108-108 | private | `final DialogUtil dialogUtil(...)` |  |
| 109-109 | private | `final boolean pane1(...)` |  |
| 110-110 | private | `final FileOperationsHelper fileOps(...)` |  |
| 111-111 | private | `final State state(...)` |  |
| 113-120 | package | `public EntryDialogs(...)` |  |
| 123-126 | private | `static void feedback(...)` |  |
| 128-131 | private | `static void feedback(...)` |  |
| 133-153 | public | `CharSequence getFilesToDisplay(...)` |  |
| 155-298 | public | `void showRenameDialog(...)` |  |
| 306-330 | private | `static FileUtils.TransferListener countingDeleter(...)` | Reports every entry as it is removed, so the dialog advances per file |
| 332-618 | public | `void showDeleteDialog(...)` |  |
| 627-711 | public | `static void confirmDeletePlainFiles(...)` | Unified plain-file delete confirmation for hosts outside the panes |
| 713-720 | private | `static void applyDialogFonts(...)` |  |
| 722-729 | private | `static void runAfterDelete(...)` |  |
| 731-774 | private | `static void executeDeletePlain(...)` |  |
| 776-804 | private | `static void appendPlainDeleteSize(...)` |  |
| 806-813 | private | `void deletePlainFiles(...)` |  |
| 815-908 | package | `void deletePlainFiles(...)` |  |
| 910-974 | public | `void showMoveDialog(...)` |  |
| 976-1083 | public | `void showRestoreDialog(...)` |  |
| 1085-1095 | private | `static String getDuplicateRestoreName(...)` |  |
| 1097-1111 | private | `static boolean dirHasEntry(...)` |  |
| 1119-1124 | package | `boolean isValidRestoreName(...)` | True when the typed name is a safe destination for a restored backup: |
| 1127-1131 | package | `String defaultRestoreName(...)` |  |
| 1142-1191 | public | `static void showBackupRestoreDialog(...)` | Rename-style restore dialog for one .bak file, exposed for the Restore |
| 1198-1252 | private | `static void restoreSingleBackup(...)` | Renames one backup onto {@code dest} on the caller's worker thread, |
| 1254-1260 | private | `static boolean shouldUseRecycleBinOnReplace(...)` |  |
| 1262-1278 | private | `static void removeTargetForRestoreReplace(...)` |  |
| 1280-1327 | private | `void appendDeleteSize(...)` |  |
| 1329-1410 | public | `void showCompressDialog(...)` |  |
| 1414-1417 | private | `static boolean isSingleFileFormat(...)` | make sense for a single selected file. */ |
| 1419-1656 | private | `void runCompress(...)` |  |
| 1658-1660 | private | `static UiPrefsPort uiPrefs(...)` |  |
