# UnifiedEditorFragment — 3995L  (sha e032157ff1aa)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java` · 成员 319 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 157-157 | public | `static final int TYPE_TEXT(...)` |  |
| 158-158 | public | `static final int TYPE_SMALI(...)` |  |
| 159-159 | public | `static final int TYPE_JAVA(...)` |  |
| 161-161 | private | `static final String[] LINEBREAKS(...)` |  |
| 164-164 | package | `final String KEY_EDITOR_SEARCH(...)` |  |
| 166-171 | public | `static final String[] SYMBOLS(...)` |  |
| 173-174 | public | `static final String[] SYMBOL_INSERT_TEXT(...)` |  |
| 180-180 | package | `CodeEditor editor(...)` |  |
| 181-181 | package | `TextActionWindow currentActionWindow(...)` |  |
| 182-182 | package | `String lastMenuOrderSnapshot(...)` |  |
| 183-192 | package | `ActivityResultLauncher<Intent> externalEditorLauncher(...)` |  |
| 193-193 | package | `String pendingExportSyntaxScope(...)` |  |
| 194-194 | package | `String pendingExportSyntaxLabel(...)` |  |
| 195-195 | package | `boolean pendingExportSyntaxCustom(...)` |  |
| 196-196 | package | `boolean pendingExportAsMtsx(...)` |  |
| 197-228 | package | `ActivityResultLauncher<Intent> syntaxExportLauncher(...)` |  |
| 230-230 | package | `Runnable pendingSyntaxImportRefresh(...)` |  |
| 231-267 | package | `ActivityResultLauncher<Intent> syntaxImportLauncher(...)` |  |
| 268-268 | package | `LinearLayout searchPanel, replacePanel, linearHeader(...)` |  |
| 269-269 | package | `SymbolDrawerView symbolInputView(...)` |  |
| 270-270 | package | `SoraSymbolActionHost symbolActionHost(...)` |  |
| 271-271 | package | `TextInputLayout searchInputLayout(...)` |  |
| 272-272 | package | `EditText searchInput, replaceInput(...)` |  |
| 273-273 | package | `View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch(...)` |  |
| 274-274 | package | `MaterialButton btnReplaceAll(...)` |  |
| 275-275 | package | `ProgressBar loadingProgress(...)` |  |
| 276-276 | package | `TextView textviewLineNo, methodName, textviewLeft(...)` |  |
| 278-278 | package | `String className(...)` |  |
| 279-279 | package | `String title(...)` |  |
| 281-281 | package | `String fileName(...)` |  |
| 288-288 | package | `SyntaxApplyPolicy syntaxPolicy(...)` |  |
| 289-289 | package | `int type(...)` |  |
| 290-290 | package | `boolean isSmali(...)` |  |
| 291-291 | package | `String initialContentText(...)` |  |
| 295-295 | package | `boolean saved(...)` |  |
| 296-296 | package | `boolean axml(...)` |  |
| 298-298 | package | `boolean arscResourceSyntax(...)` |  |
| 300-300 | package | `boolean matchCase(...)` |  |
| 301-301 | package | `String lastSearchQuery(...)` |  |
| 302-302 | package | `Integer lastSearchType(...)` |  |
| 303-303 | package | `boolean lastIgnoreCase(...)` |  |
| 304-304 | package | `int pendingReplaceGeneration(...)` |  |
| 305-305 | package | `List<int[]> navigationHistory(...)` |  |
| 306-306 | package | `int historyPointer(...)` |  |
| 307-307 | package | `boolean isNavigating(...)` |  |
| 309-309 | package | `boolean isClosing(...)` |  |
| 310-310 | package | `EditorPositionManager positionManager(...)` |  |
| 311-311 | package | `UiStorePort.Store editorPrefs, sharedPreferences(...)` |  |
| 312-312 | package | `UiStorePort.Store.Editor preferencesEditor(...)` |  |
| 313-313 | package | `PackageManager packageManager(...)` |  |
| 314-314 | package | `String savedFont(...)` |  |
| 315-315 | package | `SmaliCursorUtils.MethodInfo currentMethodInfo(...)` |  |
| 317-317 | private | `static boolean tmRegistered(...)` |  |
| 318-318 | private | `static volatile String[] cachedInstructions(...)` |  |
| 319-319 | private | `static String cachedThemeName(...)` |  |
| 322-322 | package | `String appliedThemeSignature(...)` |  |
| 324-324 | package | `ThemeRegistry lastTextMateRegistry(...)` |  |
| 327-330 | private | `static final String[] SYNTAX_LABELS(...)` |  |
| 331-335 | private | `static final String[] SYNTAX_SCOPES(...)` |  |
| 338-338 | package | `void onContentModified(...)` |  |
| 339-339 | package | `void onUndoRedoChanged(...)` |  |
| 340-340 | package | `void onReloadRequested(...)` |  |
| 341-341 | package | `default boolean supportsReload(...)` |  |
| 342-342 | package | `default void onReloadWithCharset(...)` |  |
| 343-343 | package | `default void onCharsetChanged(...)` |  |
| 344-344 | package | `default boolean supportsCharset(...)` |  |
| 345-345 | package | `default boolean supportsAxmlMode(...)` |  |
| 346-346 | package | `void onCloseRequested(...)` |  |
| 347-347 | package | `void onPreferencesRequested(...)` |  |
| 348-348 | package | `default boolean isAxmlMode(...)` |  |
| 349-349 | package | `default void onToggleAxmlMode(...)` |  |
| 350-350 | package | `default void onSaveAsPlainRequested(...)` |  |
| 351-351 | package | `default void onSaveAsAxmlRequested(...)` |  |
| 353-353 | package | `EditorCallback callback(...)` |  |
| 354-355 | private | `static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS(...)` |  |
| 357-361 | public | `static void deliverCompletedJsonTranslation(...)` |  |
| 363-363 | package | `java.io.File pendingJsonTranslationFile(...)` |  |
| 364-414 | package | `ActivityResultLauncher<Intent> jsonTranslationLauncher(...)` |  |
| 416-425 | public | `static UnifiedEditorFragment newInstance(...)` |  |
| 427-429 | public | `void setCallback(...)` |  |
| 432-442 | public | `void updateClassInfo(...)` |  |
| 445-454 | public | `void onCreate(...)` |  |
| 458-465 | public | `View onCreateView(...)` |  |
| 468-471 | public | `void onViewCreated(...)` |  |
| 474-504 | public | `void onResume(...)` |  |
| 506-601 | package | `void initViews(...)` |  |
| 607-621 | private | `boolean routeHistoryCommand(...)` | Routes symbol-bar history commands. A bound business session owns |
| 623-669 | private | `void setupHeaderListeners(...)` |  |
| 671-713 | private | `void setupSearchListeners(...)` |  |
| 715-780 | package | `void initializeLogic(...)` |  |
| 782-782 | package | `TextView statusCursorBtn(...)` |  |
| 783-783 | package | `TextView statusEolBtn(...)` |  |
| 784-784 | package | `TextView statusCharsetBtn(...)` |  |
| 786-809 | private | `void setupInteractiveStatusStrip(...)` |  |
| 811-814 | private | `static String eolLabel(...)` |  |
| 816-842 | package | `void updateInteractiveStatusStrip(...)` |  |
| 844-857 | private | `void toggleLineEndings(...)` |  |
| 864-871 | public | `void refreshStatusStrip(...)` | Refresh entry point used by TextEditorActivity after tab switches and |
| 873-902 | private | `void loadSmaliInBackground(...)` |  |
| 904-930 | private | `void updateSmaliCursorInfo(...)` |  |
| 932-940 | private | `void updateUndoRedoButtons(...)` |  |
| 942-978 | private | `void postInitialize(...)` |  |
| 981-985 | private | `void retryPendingNavigation(...)` |  |
| 997-1021 | public | `boolean consumePendingNavigation(...)` | Consumes the tab's pending search-result navigation when the editor is |
| 1029-1036 | package | `void reloadActionWindowIfMenuOrderChanged(...)` | Rebuilds the floating text-action menu when the customize screen changed |
| 1038-1065 | public | `void loadEditorSettings(...)` |  |
| 1067-1124 | private | `void updateEditorUI(...)` |  |
| 1126-1128 | private | `boolean tryApplyFastSyntax(...)` |  |
| 1130-1132 | private | `void onCustomSyntaxesLoaded(...)` |  |
| 1135-1155 | private | `void applySchemePreference(...)` |  |
| 1157-1161 | private | `void applyPackEditorColors(...)` |  |
| 1174-1176 | public | `void applyThemeInPlace(...)` | Rebuilds ONLY the editor color scheme (and the TextMate theme when the |
| 1182-1189 | private | `boolean themeChangedSinceLastApply(...)` | True when the theme/pack state changed since this fragment last applied |
| 1196-1202 | public | `void maybeApplyThemeInPlace(...)` | onResume fallback: applies the theme in place when the epoch/theme |
| 1205-1211 | private | `void recordAppliedThemeSignature(...)` |  |
| 1219-1221 | private | `static ThemeRegistry createEditorThemeRegistry(...)` | Per-editor TextMate registry when the pack ships syntax categories: |
| 1223-1246 | private | `static ThemeRegistry createEditorThemeRegistry(...)` |  |
| 1254-1266 | private | `static EditorColorScheme createEditorColorScheme(...)` | Fresh per-editor scheme from the given registry (global when null), so |
| 1268-1310 | public | `void applyPreferences(...)` |  |
| 1312-1322 | package | `void syncLanguageTabSize(...)` |  |
| 1325-1328 | public | `static boolean resolveShowLineNumbers(...)` |  |
| 1331-1334 | private | `static boolean resolveWordWrapEnabled(...)` |  |
| 1340-1406 | private | `static void applyCommonEditorPreferences(...)` |  |
| 1408-1408 | public | `CodeEditor getEditor(...)` |  |
| 1411-1411 | package | `EditorSession businessSession(...)` |  |
| 1412-1412 | package | `SoraEditorBinding soraBinding(...)` |  |
| 1418-1432 | public | `void bindEditorSession(...)` | Binds one business session to this view. Binding the same session |
| 1439-1452 | public | `void attachSessionAndProject(...)` | Binds a business session for any text family and projects the given text |
| 1455-1461 | private | `void bindDexBusinessSession(...)` |  |
| 1463-1465 | public | `EditorSession editorSession(...)` |  |
| 1471-1476 | public | `boolean undoFromBusiness(...)` | Undoes through the session, projects the result into the view, and |
| 1482-1487 | public | `boolean redoFromBusiness(...)` | Redoes through the session, projects the result into the view, and |
| 1489-1491 | public | `boolean canUndoFromBusiness(...)` |  |
| 1493-1495 | public | `boolean canRedoFromBusiness(...)` |  |
| 1497-1499 | public | `boolean isBusinessDirty(...)` |  |
| 1508-1523 | public | `void projectFromDocument(...)` | Projects the business snapshot into the view. After binding, the |
| 1526-1535 | private | `void refreshBusinessState(...)` |  |
| 1538-1543 | private | `void launchExternalEditor(...)` |  |
| 1544-1544 | public | `String getCode(...)` |  |
| 1545-1545 | public | `String getClassName(...)` |  |
| 1546-1546 | public | `int getType(...)` |  |
| 1547-1547 | public | `boolean isSmaliFile(...)` |  |
| 1548-1548 | public | `void setClosing(...)` |  |
| 1550-1571 | public | `void setText(...)` |  |
| 1577-1604 | public | `boolean replaceTextUndoable(...)` | Replaces the whole buffer as one undoable batch edit. Unlike setText this |
| 1606-1606 | package | `boolean largeFileMode(...)` |  |
| 1607-1607 | package | `boolean hasUltraLongLine(...)` |  |
| 1609-1609 | package | `Boolean sessionWordWrapOverride(...)` |  |
| 1611-1611 | package | `Boolean lastObservedPrefWordWrap(...)` |  |
| 1613-1617 | private | `boolean resolveEffectiveWordWrap(...)` |  |
| 1619-1621 | private | `void applyWordWrapPreference(...)` |  |
| 1623-1627 | private | `void applyWordWrapPreferenceFor(...)` |  |
| 1629-1629 | package | `final int AUTO_WORD_WRAP_MAX_CHARS(...)` |  |
| 1630-1630 | package | `final int AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES(...)` |  |
| 1632-1648 | package | `boolean resolveEffectiveWordWrap(...)` |  |
| 1650-1665 | package | `void applyWordWrapFor(...)` |  |
| 1667-1680 | package | `void applyLargeFileSyntax(...)` |  |
| 1683-1685 | public | `void setLargeFileMode(...)` |  |
| 1688-1711 | public | `void setLargeFileMode(...)` |  |
| 1713-1713 | public | `void setAxml(...)` |  |
| 1715-1715 | public | `boolean isAxml(...)` |  |
| 1719-1719 | public | `void markSaved(...)` |  |
| 1721-1735 | package | `private void recordPosition(...)` |  |
| 1737-1737 | public | `boolean canGoBack(...)` |  |
| 1738-1738 | public | `boolean canGoForward(...)` |  |
| 1740-1752 | public | `void navigateHistory(...)` |  |
| 1754-1759 | private | `void jumpToRecordedPosition(...)` |  |
| 1761-1761 | package | `public void showSearchPanel(...)` |  |
| 1764-1768 | public | `void jumpToStartOfLine(...)` |  |
| 1771-1775 | public | `void jumpToEndOfLine(...)` |  |
| 1777-1793 | public | `void searchFor(...)` |  |
| 1795-1809 | private | `void performSearch(...)` |  |
| 1811-1835 | private | `void startSearch(...)` |  |
| 1838-1841 | private | `void showInvalidRegexError(...)` |  |
| 1847-1880 | private | `void goToMatch(...)` | Jumps to the next/previous match, (re)starting the search when the query |
| 1882-1890 | private | `void jumpWhenReady(...)` |  |
| 1892-1897 | private | `void performReplace(...)` |  |
| 1899-1904 | private | `void performReplaceAll(...)` |  |
| 1906-1967 | private | `void ensureSearchReadyAndRun(...)` |  |
| 1969-1977 | public | `void loadBottomBarFunctions(...)` |  |
| 1979-1983 | private | `void openSymbolDrawerScreen(...)` |  |
| 1986-2012 | public | `void onDestroyView(...)` |  |
| 2017-2017 | private | `static final int LEGACY_ACTION_SEARCH(...)` |  |
| 2018-2018 | private | `static final int LEGACY_ACTION_FIND_REPLACE(...)` |  |
| 2019-2019 | private | `static final int LEGACY_ACTION_REPLACE_LINE_CLIPBOARD(...)` |  |
| 2021-2068 | private | `boolean executeBottomBarCustomAction(...)` |  |
| 2070-2093 | public | `void showEditMenu(...)` |  |
| 2095-2095 | private | `static final int EDIT_ACTION_TOGGLE_COMMENT(...)` |  |
| 2096-2096 | private | `static final int EDIT_ACTION_COMPRESS_CODE(...)` |  |
| 2097-2097 | private | `static final int EDIT_ACTION_FORMAT_CODE(...)` |  |
| 2098-2098 | private | `static final int EDIT_ACTION_CUSTOMIZE(...)` |  |
| 2100-2173 | private | `void executeEditAction(...)` |  |
| 2175-2177 | public | `void formatCurrentDocument(...)` |  |
| 2180-2210 | public | `void cleanControlFlow(...)` |  |
| 2212-2214 | public | `void compressCurrentDocument(...)` |  |
| 2216-2274 | private | `void transformCurrentDocument(...)` |  |
| 2276-2309 | private | `void toggleComment(...)` |  |
| 2311-2315 | private | `void decreaseIndent(...)` |  |
| 2317-2317 | private | `static final int FILE_MENU_FILE(...)` |  |
| 2318-2318 | private | `static final int FILE_MENU_SEARCH(...)` |  |
| 2319-2319 | private | `static final int FILE_MENU_SYNTAX(...)` |  |
| 2320-2320 | private | `static final int FILE_MENU_TRANSLATE_JSON(...)` |  |
| 2321-2321 | private | `static final int FILE_MENU_PREV_POS(...)` |  |
| 2322-2322 | private | `static final int FILE_MENU_NEXT_POS(...)` |  |
| 2323-2323 | private | `static final int FILE_MENU_JUMP_LINE(...)` |  |
| 2324-2324 | private | `static final int FILE_MENU_LINE_START(...)` |  |
| 2325-2325 | private | `static final int FILE_MENU_LINE_END(...)` |  |
| 2326-2326 | private | `static final int FILE_MENU_WORD_WRAP(...)` |  |
| 2327-2327 | private | `static final int FILE_MENU_READ_ONLY(...)` |  |
| 2328-2328 | private | `static final int FILE_MENU_SMALI_JAVA(...)` |  |
| 2329-2329 | private | `static final int FILE_MENU_INSTRUCTIONS(...)` |  |
| 2330-2330 | private | `static final int FILE_MENU_METHODS(...)` |  |
| 2331-2331 | private | `static final int FILE_MENU_PREFS(...)` |  |
| 2332-2332 | private | `static final int FILE_MENU_CLOSE(...)` |  |
| 2333-2333 | private | `static final int FILE_MENU_PREVIEW_MARKDOWN(...)` |  |
| 2335-2456 | public | `void showFileMenu(...)` |  |
| 2458-2463 | private | `boolean isMarkdownEditorMode(...)` |  |
| 2465-2525 | private | `void openMarkdownPreview(...)` |  |
| 2527-2534 | private | `boolean isJsonEditorMode(...)` |  |
| 2536-2540 | private | `boolean isXmlEditorMode(...)` |  |
| 2542-2578 | private | `void openJsonTranslationMode(...)` |  |
| 2580-2589 | private | `static String readUtf8File(...)` |  |
| 2591-2639 | private | `void showSubFileMenu(...)` |  |
| 2642-2642 | package | `final String label(...)` |  |
| 2644-2644 | package | `final boolean custom(...)` |  |
| 2646-2650 | package | ` SyntaxEntry(...)` |  |
| 2654-2654 | package | `final RadioButton radio(...)` |  |
| 2655-2655 | package | `final ImageButton btnExport(...)` |  |
| 2656-2656 | package | `final ImageButton btnDelete(...)` |  |
| 2658-2662 | package | ` SyntaxRowHolder(...)` |  |
| 2666-2825 | public | `void showSyntaxDialog(...)` |  |
| 2827-2841 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 2843-2855 | package | `void showExportFormatDialog(...)` |  |
| 2857-2876 | private | `void launchSyntaxExport(...)` |  |
| 2878-2888 | package | `void confirmDeleteSyntax(...)` |  |
| 2890-2916 | private | `void performDeleteSyntax(...)` |  |
| 2919-2932 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 2935-2940 | package | `String currentEffectiveScope(...)` |  |
| 2942-2948 | package | `int indexOfSyntaxScope(...)` |  |
| 2950-2955 | private | `static boolean hasSyntaxScope(...)` |  |
| 2957-2966 | private | `static boolean isBuiltInScopeVisible(...)` |  |
| 2969-2975 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 2977-2979 | package | `int dpToPx(...)` |  |
| 2981-2984 | package | `int resolveThemeResource(...)` |  |
| 2986-2995 | package | `int resolveThemeColor(...)` |  |
| 2998-3001 | public | `void setFileName(...)` |  |
| 3007-3010 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 3013-3023 | public | `void applyAutoSyntax(...)` |  |
| 3025-3031 | private | `void applyArscResourceSyntax(...)` |  |
| 3034-3053 | private | `String resolveAutoScope(...)` |  |
| 3055-3058 | private | `static String detectScope(...)` |  |
| 3061-3137 | public | `void applySyntax(...)` |  |
| 3141-3141 | package | `final TextMateLanguage language(...)` |  |
| 3142-3142 | package | `final ThemeRegistry registry(...)` |  |
| 3143-3146 | package | ` LoadedSyntax(...)` |  |
| 3149-3165 | private | `static synchronized LoadedSyntax loadSyntaxLanguage(...)` |  |
| 3167-3188 | private | `void setTextMateLanguage(...)` |  |
| 3191-3193 | private | `void ensureTextMateScheme(...)` |  |
| 3198-3207 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 3210-3217 | private | `static void destroyUnused(...)` |  |
| 3219-3249 | public | `void showJumpToLineDialog(...)` |  |
| 3251-3253 | private | `void showCharsetDialog(...)` |  |
| 3255-3265 | private | `void showLinebreakDialog(...)` |  |
| 3267-3278 | public | `void showStatistics(...)` |  |
| 3280-3286 | package | `void applyMessageDialogChrome(...)` |  |
| 3288-3304 | package | `private void copySelection(...)` |  |
| 3306-3323 | private | `void cutSelection(...)` |  |
| 3325-3334 | private | `void pasteSelection(...)` |  |
| 3336-3339 | package | `void setClipboard(...)` |  |
| 3341-3346 | package | `CharSequence getClipboard(...)` |  |
| 3348-3348 | package | `public void navigateTo(...)` |  |
| 3351-3353 | public | `void navigateToLine(...)` |  |
| 3355-3357 | public | `void navigateTo(...)` |  |
| 3359-3397 | private | `void navigateTo(...)` |  |
| 3399-3401 | private | `void scrollSelectionIntoView(...)` |  |
| 3416-3450 | private | `void scrollSelectionIntoView(...)` | Makes sure the selection ends up on screen, with the SAME animated scroll |
| 3452-3458 | public | `void showMethodFieldList(...)` |  |
| 3460-3463 | public | `void extractMethodFieldInfo(...)` |  |
| 3466-3474 | public | `void _updateEditorLineNumber(...)` |  |
| 3476-3481 | public | `void smali2java(...)` |  |
| 3483-3490 | public | `void showInstructionsQuery(...)` |  |
| 3493-3493 | package | `private final String currentClassName(...)` |  |
| 3494-3494 | package | ` TextActionCallback(...)` |  |
| 3497-3505 | package | `public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 3508-3523 | package | `public void onClickGoTo(...)` |  |
| 3526-3530 | package | `private void notifyGoToDexOnly(...)` |  |
| 3532-3607 | package | `private void handleTraceStringClick(...)` |  |
| 3610-3631 | package | `public void onClickTranslate(...)` |  |
| 3634-3634 | package | `public void onLongClickTranslate(...)` |  |
| 3637-3641 | private | `static String extractProto(...)` |  |
| 3643-3659 | private | `void showLabelsCompletion(...)` |  |
| 3663-3663 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 3665-3674 | private | `List<ResolveInfo> queryTranslationServices(...)` |  |
| 3676-3711 | private | `void showAvailableTranslationDlg(...)` |  |
| 3713-3716 | public | `static void clearCache(...)` |  |
| 3718-3723 | private | `static synchronized String[] getSmaliInstructions(...)` |  |
| 3725-3743 | public | `static synchronized void ensureLanguageInitialized(...)` |  |
| 3745-3758 | private | `static String currentEditorThemeName(...)` |  |
| 3760-3766 | private | `static void initTMStatic(...)` |  |
| 3768-3773 | public | `static void dismissEditorWindow(...)` |  |
| 3775-3791 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 3794-3794 | package | `private final WeakReference<UnifiedEditorFragment> fragmentRef(...)` |  |
| 3795-3795 | package | `private final String target(...)` |  |
| 3796-3796 | package | `private final Content text(...)` |  |
| 3797-3797 | package | `private final Handler mainHandler(...)` |  |
| 3799-3803 | package | ` ExtractMethodFieldInfoTask(...)` |  |
| 3805-3810 | package | `void execute(...)` |  |
| 3812-3817 | package | `protected TextLocation doInBackground(...)` |  |
| 3819-3831 | package | `protected void onPostExecute(...)` |  |
| 3833-3847 | package | `private TextLocation findMethodLocation(...)` |  |
| 3849-3859 | package | `private TextLocation findFieldLocation(...)` |  |
| 3866-3943 | public | `static void performFindAndReplace(...)` | Static UI helper methods extracted from {@link UnifiedEditorFragment}. |
| 3945-3968 | public | `static void showCharsetDialog(...)` |  |
| 3970-3974 | public | `static void applyFontToListRows(...)` |  |
| 3976-3985 | public | `static void applyAppFontToTextViews(...)` |  |
| 3988-3988 | package | `final int lineNumber(...)` |  |
| 3989-3989 | package | `final int startColumn(...)` |  |
| 3990-3990 | package | `final int endColumn(...)` |  |
| 3991-3993 | package | ` TextLocation(...)` |  |
