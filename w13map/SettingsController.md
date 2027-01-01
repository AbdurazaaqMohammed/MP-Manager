# SettingsController — 1594L  (sha b0689c9b957d)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SettingsController.java` · 成员 66 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 138-138 | package | `<T extends View> T findViewById(...)` |  |
| 140-140 | private | `final BaseActivity activity(...)` |  |
| 141-141 | package | `SettingsHost host(...)` |  |
| 142-142 | private | `final ExternalSettingLauncher externalSettingLauncher(...)` |  |
| 144-144 | private | `final boolean[] suppressChannelListeners(...)` |  |
| 145-145 | private | `final AtomicBoolean cloudBackupInFlight(...)` |  |
| 146-146 | private | `Runnable refreshBottomBarsUi(...)` |  |
| 148-148 | package | `final int RESULT_OK(...)` |  |
| 149-149 | private | `TextView autoBackupPathText(...)` |  |
| 150-152 | package | `public SettingsController(...)` |  |
| 154-159 | package | `public SettingsController(...)` |  |
| 161-163 | package | `void refreshTheme(...)` |  |
| 165-167 | package | `AppSettingsPrefsPort appPrefs(...)` |  |
| 170-172 | private | `static LauncherIconChoices themeEditorLauncherIcons(...)` |  |
| 174-176 | private | `void updateInstalledThemeButton(...)` |  |
| 178-180 | private | `void showInstalledThemes(...)` |  |
| 182-184 | private | `void setupClearCache(...)` |  |
| 186-188 | private | `void performClearCache(...)` |  |
| 190-192 | private | `void setupPacksSection(...)` |  |
| 194-196 | private | `void renderPacksList(...)` |  |
| 198-200 | private | `View buildPackHeaderView(...)` |  |
| 202-204 | private | `View buildPackRowView(...)` |  |
| 206-208 | private | `void confirmDeletePack(...)` |  |
| 210-212 | private | `void showPackDeleted(...)` |  |
| 214-216 | private | `void setupPluginSettings(...)` |  |
| 218-220 | private | `void openExternalSetting(...)` |  |
| 222-225 | private | `void renderPluginSettingsCard(...)` |  |
| 227-231 | private | `static void wireSingleSelect(...)` |  |
| 233-237 | public | `void attach(...)` |  |
| 239-249 | public | `void attachPage(...)` |  |
| 251-251 | private | `static final String PREF_FOLD_OTHER(...)` |  |
| 252-255 | private | `static final int[] OTHER_SECTION_IDS(...)` |  |
| 256-259 | private | `static final int[] OTHER_SECTION_TITLES(...)` |  |
| 267-297 | private | `void attachOtherSections(...)` | Attaches the seven collapsible Other page sections and moves each |
| 299-375 | private | `void bindOtherPage(...)` |  |
| 377-420 | private | `void setupBottomAndSelectionBarSettings(...)` |  |
| 422-540 | private | `Runnable bindConfigurableBarCard(...)` |  |
| 542-571 | private | `Runnable setupOverflowModeSettings(...)` |  |
| 574-584 | private | `void moveBarButton(...)` |  |
| 586-591 | private | `static void setRowControlActive(...)` |  |
| 593-598 | public | `void persist(...)` |  |
| 600-616 | package | `void setupHaptics(...)` |  |
| 618-1060 | private | `void setupAccessSettings(...)` |  |
| 1062-1169 | private | `void setupDeadManProtectionCard(...)` |  |
| 1171-1198 | private | `void requestShizukuPerm(...)` |  |
| 1200-1221 | private | `void requestDhizukuPerm(...)` |  |
| 1223-1236 | private | `void saveSuCommand(...)` |  |
| 1238-1244 | package | `void refreshFileLists(...)` |  |
| 1246-1252 | package | `void refreshSidebar(...)` |  |
| 1254-1260 | package | `void refreshRightMenu(...)` |  |
| 1262-1264 | package | `void applySystemThemeFlag(...)` |  |
| 1266-1269 | private | `boolean isLogEnabled(...)` |  |
| 1271-1277 | private | `void setLogEnabled(...)` |  |
| 1279-1282 | private | `boolean isCheckForUpdates(...)` |  |
| 1284-1290 | private | `void setCheckForUpdates(...)` |  |
| 1292-1300 | package | `String homeDirPath(...)` |  |
| 1302-1347 | private | `void showRebootDialog(...)` |  |
| 1349-1368 | private | `void performCloudBackupNow(...)` |  |
| 1370-1393 | private | `void showRemoteCloudProfilePicker(...)` |  |
| 1395-1436 | private | `void startRemoteCloudBackup(...)` |  |
| 1438-1489 | private | `void performBmgrCloudBackupNow(...)` |  |
| 1491-1497 | private | `void showCloudBackupSettingsPrompt(...)` |  |
| 1499-1512 | private | `void openSystemBackupSettings(...)` |  |
| 1514-1518 | package | `void updateAutoBackupPathText(...)` |  |
| 1520-1551 | private | `void performExportSettings(...)` |  |
| 1553-1593 | private | `void performImportSettings(...)` |  |
