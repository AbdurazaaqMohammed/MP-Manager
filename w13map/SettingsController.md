# SettingsController — 3261L  (sha 6122b8f0e114)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SettingsController.java` · 成员 117 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 138-138 | package | `<T extends View> T findViewById(...)` |  |
| 140-140 | private | `final BaseActivity activity(...)` |  |
| 141-141 | private | `final SettingsHost host(...)` |  |
| 142-142 | private | `final ExternalSettingLauncher externalSettingLauncher(...)` |  |
| 144-144 | private | `final boolean[] suppressChannelListeners(...)` |  |
| 145-145 | private | `final AtomicBoolean cloudBackupInFlight(...)` |  |
| 146-146 | private | `Runnable refreshBottomBarsUi(...)` |  |
| 147-153 | private | `static final String[] DATE_PRESETS(...)` |  |
| 154-154 | private | `static final String ICON_STYLE_CLASSIC(...)` |  |
| 155-155 | private | `static final String ICON_STYLE_MODERN(...)` |  |
| 156-156 | private | `static final String ICON_STYLE_3D(...)` |  |
| 158-158 | package | `final int RESULT_OK(...)` |  |
| 159-159 | private | `TextView autoBackupPathText(...)` |  |
| 160-162 | package | `public SettingsController(...)` |  |
| 164-169 | package | `public SettingsController(...)` |  |
| 171-173 | private | `void refreshTheme(...)` |  |
| 175-177 | private | `AppSettingsPrefsPort appPrefs(...)` |  |
| 180-182 | private | `static LauncherIconChoices themeEditorLauncherIcons(...)` |  |
| 184-186 | private | `void updateInstalledThemeButton(...)` |  |
| 188-190 | private | `void showInstalledThemes(...)` |  |
| 192-194 | private | `void setupClearCache(...)` |  |
| 196-198 | private | `void performClearCache(...)` |  |
| 200-202 | private | `void setupPacksSection(...)` |  |
| 204-206 | private | `void renderPacksList(...)` |  |
| 208-210 | private | `View buildPackHeaderView(...)` |  |
| 212-214 | private | `View buildPackRowView(...)` |  |
| 216-218 | private | `void confirmDeletePack(...)` |  |
| 220-222 | private | `void showPackDeleted(...)` |  |
| 224-226 | private | `void setupPluginSettings(...)` |  |
| 228-230 | private | `void openExternalSetting(...)` |  |
| 232-235 | private | `void renderPluginSettingsCard(...)` |  |
| 237-241 | private | `static void wireSingleSelect(...)` |  |
| 243-247 | public | `void attach(...)` |  |
| 249-259 | public | `void attachPage(...)` |  |
| 261-268 | private | `void bindFilesPage(...)` |  |
| 270-272 | private | `void bindRootPage(...)` |  |
| 274-453 | private | `void bindGeneralPage(...)` |  |
| 456-456 | private | `static final String GENERAL_FOLD_KEY(...)` |  |
| 464-482 | private | `MpFields.SettingsSection attachGeneralSection(...)` | Attaches one general-page section include, restores the stable section |
| 485-489 | private | `static void moveToSection(...)` |  |
| 495-500 | private | `static MpFields.SettingsSelectRow selectRowOf(...)` | Resolves one code-attached single-line select row by its stable root |
| 508-521 | private | `void wireGeneralSelect(...)` | Wires one general-page single-line select row. The value line shows |
| 528-535 | private | `void showDatePatternDialog(...)` | Opens the custom date pattern dialog. The presets list covers the |
| 537-633 | private | `void bindBehaviorPage(...)` |  |
| 640-640 | private | `static final String PREF_BEHAVIOR_FOLD(...)` | Fold persistence for the behavior page sections. Bit i follows the |
| 652-760 | private | `void wireBehaviorRows(...)` | Builds the behavior page on the section-container architecture. Each |
| 769-788 | private | `MpFields.SettingsSection attachBehaviorSection(...)` | Attaches one behavior-page section include and restores its stable |
| 796-805 | private | `MpFields.SettingsRow inflateRow(...)` | Inflates one settings row into a section content group and restores |
| 812-819 | private | `void wireSwitchRow(...)` | Wires one inline switch row. An infoId of 0 means the row has no |
| 827-847 | private | `void wireSelectRow(...)` | Wires one single-line select row. The value text shows the current |
| 850-854 | private | `static void detachFromParent(...)` |  |
| 860-860 | private | `static final String PREF_FOLD_OTHER(...)` | Fold persistence for the Other page sections. Bit i follows the |
| 861-864 | private | `static final int[] OTHER_SECTION_IDS(...)` |  |
| 865-868 | private | `static final int[] OTHER_SECTION_TITLES(...)` |  |
| 876-906 | private | `void attachOtherSections(...)` | Attaches the seven collapsible Other page sections and moves each |
| 908-984 | private | `void bindOtherPage(...)` |  |
| 986-1029 | private | `void setupBottomAndSelectionBarSettings(...)` |  |
| 1031-1149 | private | `Runnable bindConfigurableBarCard(...)` |  |
| 1151-1180 | private | `Runnable setupOverflowModeSettings(...)` |  |
| 1183-1193 | private | `void moveBarButton(...)` |  |
| 1195-1200 | private | `static void setRowControlActive(...)` |  |
| 1202-1207 | public | `void persist(...)` |  |
| 1209-1225 | private | `void setupHaptics(...)` |  |
| 1227-1261 | private | `void setupLanguageSettings(...)` |  |
| 1264-1281 | private | `void handleLanguageTagChoice(...)` |  |
| 1283-1289 | private | `void updateImportedPackControls(...)` |  |
| 1291-1305 | private | `void pickLanguagePack(...)` |  |
| 1307-1330 | private | `void importLanguagePack(...)` |  |
| 1332-1355 | private | `void confirmRemoveImportedPack(...)` |  |
| 1357-1376 | private | `void downloadLanguagePackAndApply(...)` |  |
| 1378-1406 | private | `void applyLanguageChoice(...)` |  |
| 1408-1416 | private | `static Locale resolveSystemLocale(...)` |  |
| 1418-1420 | private | `static int matchLocaleTagIndex(...)` |  |
| 1429-1431 | private | `ArrayAdapter<String> dropdownAdapter(...)` | Exposed-dropdown adapter that never filters. A plain |
| 1433-1435 | private | `ArrayAdapter<String> dropdownAdapter(...)` |  |
| 1437-1445 | private | `android.graphics.drawable.Drawable previewSampleDrawable(...)` |  |
| 1447-1746 | private | `void setupAppearanceSettings(...)` |  |
| 1748-1785 | private | `void setupPaneHighlightSettings(...)` |  |
| 1787-1847 | private | `void setupFontSettings(...)` |  |
| 1850-1857 | private | `void setFontRowValue(...)` |  |
| 1859-1887 | private | `void pickCustomFont(...)` |  |
| 1890-1899 | private | `void saveDateFormat(...)` |  |
| 1901-1913 | private | `void saveSearchHistoryLimit(...)` |  |
| 1916-1916 | private | `static final String FILES_FOLD_KEY(...)` |  |
| 1923-1941 | private | `MpFields.SettingsSection attachFilesSection(...)` | Attaches one files-page section include, restores the stable section |
| 1944-1944 | private | `static final String ROOT_FOLD_KEY(...)` |  |
| 1951-1968 | private | `MpFields.SettingsSection attachRootSection(...)` | Attaches one root-page section include, restores the stable section |
| 1970-2060 | private | `void setupFolderSettings(...)` |  |
| 2068-2093 | private | `void alignStartupDropdownPopup(...)` | Aligns the startup-folder dropdown popup with the field text and the |
| 2101-2113 | private | `void refreshStartupOptions(...)` | Rebuilds the startup-folder dropdown of one pane. Option 0 shows the |
| 2116-2116 | package | `void onPicked(...)` |  |
| 2119-2134 | private | `void pickDirInto(...)` |  |
| 2136-2283 | private | `void setupFileOpsSettings(...)` |  |
| 2285-2727 | private | `void setupAccessSettings(...)` |  |
| 2729-2836 | private | `void setupDeadManProtectionCard(...)` |  |
| 2838-2865 | private | `void requestShizukuPerm(...)` |  |
| 2867-2888 | private | `void requestDhizukuPerm(...)` |  |
| 2890-2903 | private | `void saveSuCommand(...)` |  |
| 2905-2911 | private | `void refreshFileLists(...)` |  |
| 2913-2919 | private | `void refreshSidebar(...)` |  |
| 2921-2927 | private | `void refreshRightMenu(...)` |  |
| 2929-2931 | private | `void applySystemThemeFlag(...)` |  |
| 2933-2936 | private | `boolean isLogEnabled(...)` |  |
| 2938-2944 | private | `void setLogEnabled(...)` |  |
| 2946-2949 | private | `boolean isCheckForUpdates(...)` |  |
| 2951-2957 | private | `void setCheckForUpdates(...)` |  |
| 2959-2967 | private | `String homeDirPath(...)` |  |
| 2969-3014 | private | `void showRebootDialog(...)` |  |
| 3016-3035 | private | `void performCloudBackupNow(...)` |  |
| 3037-3060 | private | `void showRemoteCloudProfilePicker(...)` |  |
| 3062-3103 | private | `void startRemoteCloudBackup(...)` |  |
| 3105-3156 | private | `void performBmgrCloudBackupNow(...)` |  |
| 3158-3164 | private | `void showCloudBackupSettingsPrompt(...)` |  |
| 3166-3179 | private | `void openSystemBackupSettings(...)` |  |
| 3181-3185 | private | `void updateAutoBackupPathText(...)` |  |
| 3187-3218 | private | `void performExportSettings(...)` |  |
| 3220-3260 | private | `void performImportSettings(...)` |  |
