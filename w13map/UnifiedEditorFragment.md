# UnifiedEditorFragment — 3928L  (sha f99480ca8bb1)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/core/UnifiedEditorFragment.java` · 成员 314 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 152-152 | public | `static final int TYPE_TEXT(...)` |  |
| 153-153 | public | `static final int TYPE_SMALI(...)` |  |
| 154-154 | public | `static final int TYPE_JAVA(...)` |  |
| 156-156 | private | `static final String[] LINEBREAKS(...)` |  |
| 159-159 | package | `final String KEY_EDITOR_SEARCH(...)` |  |
| 161-166 | public | `static final String[] SYMBOLS(...)` |  |
| 168-169 | public | `static final String[] SYMBOL_INSERT_TEXT(...)` |  |
| 175-175 | package | `CodeEditor editor(...)` |  |
| 176-176 | package | `TextActionWindow currentActionWindow(...)` |  |
| 177-177 | package | `String lastMenuOrderSnapshot(...)` |  |
| 178-187 | package | `ActivityResultLauncher<Intent> externalEditorLauncher(...)` |  |
| 188-188 | package | `String pendingExportSyntaxScope(...)` |  |
| 189-189 | package | `String pendingExportSyntaxLabel(...)` |  |
| 190-190 | package | `boolean pendingExportSyntaxCustom(...)` |  |
| 191-191 | package | `boolean pendingExportAsMtsx(...)` |  |
| 192-223 | package | `ActivityResultLauncher<Intent> syntaxExportLauncher(...)` |  |
| 225-225 | package | `Runnable pendingSyntaxImportRefresh(...)` |  |
| 226-262 | package | `ActivityResultLauncher<Intent> syntaxImportLauncher(...)` |  |
| 263-263 | package | `LinearLayout searchPanel, replacePanel, linearHeader(...)` |  |
| 264-264 | package | `SymbolDrawerView symbolInputView(...)` |  |
| 265-265 | package | `SoraSymbolActionHost symbolActionHost(...)` |  |
| 266-266 | package | `TextInputLayout searchInputLayout(...)` |  |
| 267-267 | package | `EditText searchInput, replaceInput(...)` |  |
| 268-268 | package | `View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch(...)` |  |
| 269-269 | package | `MaterialButton btnReplaceAll(...)` |  |
| 270-270 | package | `ProgressBar loadingProgress(...)` |  |
| 271-271 | package | `TextView textviewLineNo, methodName, textviewLeft(...)` |  |
| 273-273 | package | `String className(...)` |  |
| 274-274 | package | `String title(...)` |  |
| 276-276 | package | `String fileName(...)` |  |
| 283-283 | package | `SyntaxApplyPolicy syntaxPolicy(...)` |  |
| 284-284 | package | `int type(...)` |  |
| 285-285 | package | `boolean isSmali(...)` |  |
| 286-286 | package | `String initialContentText(...)` |  |
| 290-290 | package | `boolean saved(...)` |  |
| 291-291 | package | `boolean axml(...)` |  |
| 293-293 | package | `boolean arscResourceSyntax(...)` |  |
| 295-295 | package | `boolean matchCase(...)` |  |
| 296-296 | package | `String lastSearchQuery(...)` |  |
| 297-297 | package | `Integer lastSearchType(...)` |  |
| 298-298 | package | `boolean lastIgnoreCase(...)` |  |
| 299-299 | package | `int pendingReplaceGeneration(...)` |  |
| 300-300 | package | `List<int[]> navigationHistory(...)` |  |
| 301-301 | package | `int historyPointer(...)` |  |
| 302-302 | package | `boolean isNavigating(...)` |  |
| 304-304 | package | `boolean isClosing(...)` |  |
| 305-305 | package | `EditorPositionManager positionManager(...)` |  |
| 306-306 | package | `UiStorePort.Store editorPrefs, sharedPreferences(...)` |  |
| 307-307 | package | `UiStorePort.Store.Editor preferencesEditor(...)` |  |
| 308-308 | package | `PackageManager packageManager(...)` |  |
| 309-309 | package | `String savedFont(...)` |  |
| 310-310 | package | `SmaliCursorUtils.MethodInfo currentMethodInfo(...)` |  |
| 312-312 | private | `static boolean tmRegistered(...)` |  |
| 313-313 | private | `static volatile String[] cachedInstructions(...)` |  |
| 314-314 | private | `static String cachedThemeName(...)` |  |
| 317-317 | package | `String appliedThemeSignature(...)` |  |
| 319-319 | package | `ThemeRegistry lastTextMateRegistry(...)` |  |
| 322-325 | private | `static final String[] SYNTAX_LABELS(...)` |  |
| 326-330 | private | `static final String[] SYNTAX_SCOPES(...)` |  |
| 333-333 | package | `void onContentModified(...)` |  |
| 334-334 | package | `void onUndoRedoChanged(...)` |  |
| 335-335 | package | `void onReloadRequested(...)` |  |
| 336-336 | package | `default boolean supportsReload(...)` |  |
| 337-337 | package | `default void onReloadWithCharset(...)` |  |
| 338-338 | package | `default void onCharsetChanged(...)` |  |
| 339-339 | package | `default boolean supportsCharset(...)` |  |
| 340-340 | package | `default boolean supportsAxmlMode(...)` |  |
| 341-341 | package | `void onCloseRequested(...)` |  |
| 342-342 | package | `void onPreferencesRequested(...)` |  |
| 343-343 | package | `default boolean isAxmlMode(...)` |  |
| 344-344 | package | `default void onToggleAxmlMode(...)` |  |
| 345-345 | package | `default void onSaveAsPlainRequested(...)` |  |
| 346-346 | package | `default void onSaveAsAxmlRequested(...)` |  |
| 348-348 | package | `EditorCallback callback(...)` |  |
| 349-350 | private | `static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS(...)` |  |
| 352-356 | public | `static void deliverCompletedJsonTranslation(...)` |  |
| 358-358 | package | `java.io.File pendingJsonTranslationFile(...)` |  |
| 359-409 | package | `ActivityResultLauncher<Intent> jsonTranslationLauncher(...)` |  |
| 411-420 | public | `static UnifiedEditorFragment newInstance(...)` |  |
| 422-424 | public | `void setCallback(...)` |  |
| 427-437 | public | `void updateClassInfo(...)` |  |
| 440-449 | public | `void onCreate(...)` |  |
| 453-460 | public | `View onCreateView(...)` |  |
| 463-466 | public | `void onViewCreated(...)` |  |
| 469-499 | public | `void onResume(...)` |  |
| 501-596 | package | `void initViews(...)` |  |
| 602-616 | private | `boolean routeHistoryCommand(...)` | Routes symbol-bar history commands. A bound business session owns |
| 618-664 | private | `void setupHeaderListeners(...)` |  |
| 666-708 | private | `void setupSearchListeners(...)` |  |
| 710-775 | package | `void initializeLogic(...)` |  |
| 777-777 | package | `TextView statusCursorBtn(...)` |  |
| 778-778 | package | `TextView statusEolBtn(...)` |  |
| 779-779 | package | `TextView statusCharsetBtn(...)` |  |
| 781-804 | private | `void setupInteractiveStatusStrip(...)` |  |
| 806-809 | private | `static String eolLabel(...)` |  |
| 811-837 | package | `void updateInteractiveStatusStrip(...)` |  |
| 839-852 | private | `void toggleLineEndings(...)` |  |
| 859-866 | public | `void refreshStatusStrip(...)` | Refresh entry point used by TextEditorActivity after tab switches and |
| 868-897 | private | `void loadSmaliInBackground(...)` |  |
| 899-925 | private | `void updateSmaliCursorInfo(...)` |  |
| 927-935 | private | `void updateUndoRedoButtons(...)` |  |
| 937-973 | private | `void postInitialize(...)` |  |
| 976-980 | private | `void retryPendingNavigation(...)` |  |
| 992-1016 | public | `boolean consumePendingNavigation(...)` | Consumes the tab's pending search-result navigation when the editor is |
| 1024-1031 | package | `void reloadActionWindowIfMenuOrderChanged(...)` | Rebuilds the floating text-action menu when the customize screen changed |
| 1033-1060 | public | `void loadEditorSettings(...)` |  |
| 1062-1119 | private | `void updateEditorUI(...)` |  |
| 1121-1123 | private | `boolean tryApplyFastSyntax(...)` |  |
| 1125-1127 | private | `void onCustomSyntaxesLoaded(...)` |  |
| 1130-1150 | private | `void applySchemePreference(...)` |  |
| 1152-1156 | private | `void applyPackEditorColors(...)` |  |
| 1169-1171 | public | `void applyThemeInPlace(...)` | Rebuilds ONLY the editor color scheme (and the TextMate theme when the |
| 1177-1184 | private | `boolean themeChangedSinceLastApply(...)` | True when the theme/pack state changed since this fragment last applied |
| 1191-1197 | public | `void maybeApplyThemeInPlace(...)` | onResume fallback: applies the theme in place when the epoch/theme |
| 1200-1206 | private | `void recordAppliedThemeSignature(...)` |  |
| 1209-1232 | private | `static ThemeRegistry createEditorThemeRegistry(...)` |  |
| 1240-1252 | private | `static EditorColorScheme createEditorColorScheme(...)` | Fresh per-editor scheme from the given registry (global when null), so |
| 1254-1296 | public | `void applyPreferences(...)` |  |
| 1298-1308 | package | `void syncLanguageTabSize(...)` |  |
| 1311-1314 | public | `static boolean resolveShowLineNumbers(...)` |  |
| 1317-1320 | private | `static boolean resolveWordWrapEnabled(...)` |  |
| 1326-1392 | private | `static void applyCommonEditorPreferences(...)` |  |
| 1394-1394 | public | `CodeEditor getEditor(...)` |  |
| 1397-1397 | package | `EditorSession businessSession(...)` |  |
| 1398-1398 | package | `SoraEditorBinding soraBinding(...)` |  |
| 1404-1418 | public | `void bindEditorSession(...)` | Binds one business session to this view. Binding the same session |
| 1425-1438 | public | `void attachSessionAndProject(...)` | Binds a business session for any text family and projects the given text |
| 1441-1447 | private | `void bindDexBusinessSession(...)` |  |
| 1449-1451 | public | `EditorSession editorSession(...)` |  |
| 1457-1462 | public | `boolean undoFromBusiness(...)` | Undoes through the session, projects the result into the view, and |
| 1468-1473 | public | `boolean redoFromBusiness(...)` | Redoes through the session, projects the result into the view, and |
| 1475-1477 | public | `boolean canUndoFromBusiness(...)` |  |
| 1479-1481 | public | `boolean canRedoFromBusiness(...)` |  |
| 1483-1485 | public | `boolean isBusinessDirty(...)` |  |
| 1494-1509 | public | `void projectFromDocument(...)` | Projects the business snapshot into the view. After binding, the |
| 1512-1521 | private | `void refreshBusinessState(...)` |  |
| 1524-1529 | private | `void launchExternalEditor(...)` |  |
| 1530-1530 | public | `String getCode(...)` |  |
| 1531-1531 | public | `String getClassName(...)` |  |
| 1532-1532 | public | `int getType(...)` |  |
| 1533-1533 | public | `boolean isSmaliFile(...)` |  |
| 1534-1534 | public | `void setClosing(...)` |  |
| 1536-1557 | public | `void setText(...)` |  |
| 1563-1590 | public | `boolean replaceTextUndoable(...)` | Replaces the whole buffer as one undoable batch edit. Unlike setText this |
| 1592-1592 | package | `boolean largeFileMode(...)` |  |
| 1593-1593 | package | `boolean hasUltraLongLine(...)` |  |
| 1595-1595 | package | `Boolean sessionWordWrapOverride(...)` |  |
| 1597-1597 | package | `Boolean lastObservedPrefWordWrap(...)` |  |
| 1600-1602 | private | `void applyWordWrapPreference(...)` |  |
| 1604-1608 | private | `void applyWordWrapPreferenceFor(...)` |  |
| 1610-1610 | package | `final int AUTO_WORD_WRAP_MAX_CHARS(...)` |  |
| 1611-1611 | package | `final int AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES(...)` |  |
| 1613-1629 | package | `boolean resolveEffectiveWordWrap(...)` |  |
| 1631-1646 | package | `void applyWordWrapFor(...)` |  |
| 1648-1661 | package | `void applyLargeFileSyntax(...)` |  |
| 1664-1666 | public | `void setLargeFileMode(...)` |  |
| 1669-1692 | public | `void setLargeFileMode(...)` |  |
| 1694-1694 | public | `void setAxml(...)` |  |
| 1696-1696 | public | `boolean isAxml(...)` |  |
| 1700-1700 | public | `void markSaved(...)` |  |
| 1702-1716 | package | `private void recordPosition(...)` |  |
| 1718-1718 | public | `boolean canGoBack(...)` |  |
| 1719-1719 | public | `boolean canGoForward(...)` |  |
| 1721-1733 | public | `void navigateHistory(...)` |  |
| 1735-1740 | private | `void jumpToRecordedPosition(...)` |  |
| 1742-1742 | package | `public void showSearchPanel(...)` |  |
| 1745-1749 | public | `void jumpToStartOfLine(...)` |  |
| 1752-1756 | public | `void jumpToEndOfLine(...)` |  |
| 1758-1774 | public | `void searchFor(...)` |  |
| 1776-1790 | private | `void performSearch(...)` |  |
| 1792-1816 | private | `void startSearch(...)` |  |
| 1819-1822 | private | `void showInvalidRegexError(...)` |  |
| 1828-1861 | private | `void goToMatch(...)` | Jumps to the next/previous match, (re)starting the search when the query |
| 1863-1871 | private | `void jumpWhenReady(...)` |  |
| 1873-1878 | private | `void performReplace(...)` |  |
| 1880-1885 | private | `void performReplaceAll(...)` |  |
| 1887-1948 | private | `void ensureSearchReadyAndRun(...)` |  |
| 1950-1958 | public | `void loadBottomBarFunctions(...)` |  |
| 1960-1964 | private | `void openSymbolDrawerScreen(...)` |  |
| 1967-1993 | public | `void onDestroyView(...)` |  |
| 1998-1998 | private | `static final int LEGACY_ACTION_SEARCH(...)` |  |
| 1999-1999 | private | `static final int LEGACY_ACTION_FIND_REPLACE(...)` |  |
| 2000-2000 | private | `static final int LEGACY_ACTION_REPLACE_LINE_CLIPBOARD(...)` |  |
| 2002-2049 | private | `boolean executeBottomBarCustomAction(...)` |  |
| 2051-2074 | public | `void showEditMenu(...)` |  |
| 2076-2076 | private | `static final int EDIT_ACTION_TOGGLE_COMMENT(...)` |  |
| 2077-2077 | private | `static final int EDIT_ACTION_COMPRESS_CODE(...)` |  |
| 2078-2078 | private | `static final int EDIT_ACTION_FORMAT_CODE(...)` |  |
| 2079-2079 | private | `static final int EDIT_ACTION_CUSTOMIZE(...)` |  |
| 2081-2154 | private | `void executeEditAction(...)` |  |
| 2156-2158 | public | `void formatCurrentDocument(...)` |  |
| 2161-2191 | public | `void cleanControlFlow(...)` |  |
| 2193-2195 | public | `void compressCurrentDocument(...)` |  |
| 2197-2255 | private | `void transformCurrentDocument(...)` |  |
| 2257-2290 | private | `void toggleComment(...)` |  |
| 2292-2296 | private | `void decreaseIndent(...)` |  |
| 2298-2298 | private | `static final int FILE_MENU_FILE(...)` |  |
| 2299-2299 | private | `static final int FILE_MENU_SEARCH(...)` |  |
| 2300-2300 | private | `static final int FILE_MENU_SYNTAX(...)` |  |
| 2301-2301 | private | `static final int FILE_MENU_TRANSLATE_JSON(...)` |  |
| 2302-2302 | private | `static final int FILE_MENU_PREV_POS(...)` |  |
| 2303-2303 | private | `static final int FILE_MENU_NEXT_POS(...)` |  |
| 2304-2304 | private | `static final int FILE_MENU_JUMP_LINE(...)` |  |
| 2305-2305 | private | `static final int FILE_MENU_LINE_START(...)` |  |
| 2306-2306 | private | `static final int FILE_MENU_LINE_END(...)` |  |
| 2307-2307 | private | `static final int FILE_MENU_WORD_WRAP(...)` |  |
| 2308-2308 | private | `static final int FILE_MENU_READ_ONLY(...)` |  |
| 2309-2309 | private | `static final int FILE_MENU_SMALI_JAVA(...)` |  |
| 2310-2310 | private | `static final int FILE_MENU_INSTRUCTIONS(...)` |  |
| 2311-2311 | private | `static final int FILE_MENU_METHODS(...)` |  |
| 2312-2312 | private | `static final int FILE_MENU_PREFS(...)` |  |
| 2313-2313 | private | `static final int FILE_MENU_CLOSE(...)` |  |
| 2314-2314 | private | `static final int FILE_MENU_PREVIEW_MARKDOWN(...)` |  |
| 2316-2437 | public | `void showFileMenu(...)` |  |
| 2439-2444 | private | `boolean isMarkdownEditorMode(...)` |  |
| 2446-2506 | private | `void openMarkdownPreview(...)` |  |
| 2508-2515 | private | `boolean isJsonEditorMode(...)` |  |
| 2517-2521 | private | `boolean isXmlEditorMode(...)` |  |
| 2523-2559 | private | `void openJsonTranslationMode(...)` |  |
| 2561-2570 | private | `static String readUtf8File(...)` |  |
| 2572-2620 | private | `void showSubFileMenu(...)` |  |
| 2623-2623 | package | `final String label(...)` |  |
| 2625-2625 | package | `final boolean custom(...)` |  |
| 2627-2631 | package | ` SyntaxEntry(...)` |  |
| 2635-2635 | package | `final RadioButton radio(...)` |  |
| 2636-2636 | package | `final ImageButton btnExport(...)` |  |
| 2637-2637 | package | `final ImageButton btnDelete(...)` |  |
| 2639-2643 | package | ` SyntaxRowHolder(...)` |  |
| 2647-2806 | public | `void showSyntaxDialog(...)` |  |
| 2808-2822 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 2824-2836 | package | `void showExportFormatDialog(...)` |  |
| 2838-2857 | private | `void launchSyntaxExport(...)` |  |
| 2859-2869 | package | `void confirmDeleteSyntax(...)` |  |
| 2871-2897 | private | `void performDeleteSyntax(...)` |  |
| 2900-2913 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 2916-2921 | package | `String currentEffectiveScope(...)` |  |
| 2923-2929 | package | `int indexOfSyntaxScope(...)` |  |
| 2931-2936 | private | `static boolean hasSyntaxScope(...)` |  |
| 2938-2947 | private | `static boolean isBuiltInScopeVisible(...)` |  |
| 2950-2956 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 2958-2960 | package | `int dpToPx(...)` |  |
| 2962-2965 | package | `int resolveThemeResource(...)` |  |
| 2967-2976 | package | `int resolveThemeColor(...)` |  |
| 2979-2982 | public | `void setFileName(...)` |  |
| 2988-2991 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 2994-3004 | public | `void applyAutoSyntax(...)` |  |
| 3006-3012 | private | `void applyArscResourceSyntax(...)` |  |
| 3015-3034 | private | `String resolveAutoScope(...)` |  |
| 3036-3039 | private | `static String detectScope(...)` |  |
| 3042-3118 | public | `void applySyntax(...)` |  |
| 3122-3122 | package | `final TextMateLanguage language(...)` |  |
| 3123-3123 | package | `final ThemeRegistry registry(...)` |  |
| 3124-3127 | package | ` LoadedSyntax(...)` |  |
| 3130-3146 | private | `static synchronized LoadedSyntax loadSyntaxLanguage(...)` |  |
| 3148-3169 | private | `void setTextMateLanguage(...)` |  |
| 3172-3174 | private | `void ensureTextMateScheme(...)` |  |
| 3179-3188 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 3191-3198 | private | `static void destroyUnused(...)` |  |
| 3200-3230 | public | `void showJumpToLineDialog(...)` |  |
| 3232-3234 | private | `void showCharsetDialog(...)` |  |
| 3236-3246 | private | `void showLinebreakDialog(...)` |  |
| 3248-3259 | public | `void showStatistics(...)` |  |
| 3261-3267 | package | `void applyMessageDialogChrome(...)` |  |
| 3269-3272 | package | `void setClipboard(...)` |  |
| 3274-3279 | package | `CharSequence getClipboard(...)` |  |
| 3281-3281 | package | `public void navigateTo(...)` |  |
| 3284-3286 | public | `void navigateToLine(...)` |  |
| 3288-3290 | public | `void navigateTo(...)` |  |
| 3292-3330 | private | `void navigateTo(...)` |  |
| 3332-3334 | private | `void scrollSelectionIntoView(...)` |  |
| 3349-3383 | private | `void scrollSelectionIntoView(...)` | Makes sure the selection ends up on screen, with the SAME animated scroll |
| 3385-3391 | public | `void showMethodFieldList(...)` |  |
| 3393-3396 | public | `void extractMethodFieldInfo(...)` |  |
| 3399-3407 | public | `void _updateEditorLineNumber(...)` |  |
| 3409-3414 | public | `void smali2java(...)` |  |
| 3416-3423 | public | `void showInstructionsQuery(...)` |  |
| 3426-3426 | package | `private final String currentClassName(...)` |  |
| 3427-3427 | package | ` TextActionCallback(...)` |  |
| 3430-3438 | package | `public io.github.abdu.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 3441-3456 | package | `public void onClickGoTo(...)` |  |
| 3459-3463 | package | `private void notifyGoToDexOnly(...)` |  |
| 3465-3540 | package | `private void handleTraceStringClick(...)` |  |
| 3543-3564 | package | `public void onClickTranslate(...)` |  |
| 3567-3567 | package | `public void onLongClickTranslate(...)` |  |
| 3570-3574 | private | `static String extractProto(...)` |  |
| 3576-3592 | private | `void showLabelsCompletion(...)` |  |
| 3596-3596 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 3598-3607 | private | `List<ResolveInfo> queryTranslationServices(...)` |  |
| 3609-3644 | private | `void showAvailableTranslationDlg(...)` |  |
| 3646-3649 | public | `static void clearCache(...)` |  |
| 3651-3656 | private | `static synchronized String[] getSmaliInstructions(...)` |  |
| 3658-3676 | public | `static synchronized void ensureLanguageInitialized(...)` |  |
| 3678-3691 | private | `static String currentEditorThemeName(...)` |  |
| 3693-3699 | private | `static void initTMStatic(...)` |  |
| 3701-3706 | public | `static void dismissEditorWindow(...)` |  |
| 3708-3724 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 3727-3727 | package | `private final WeakReference<UnifiedEditorFragment> fragmentRef(...)` |  |
| 3728-3728 | package | `private final String target(...)` |  |
| 3729-3729 | package | `private final Content text(...)` |  |
| 3730-3730 | package | `private final Handler mainHandler(...)` |  |
| 3732-3736 | package | ` ExtractMethodFieldInfoTask(...)` |  |
| 3738-3743 | package | `void execute(...)` |  |
| 3745-3750 | package | `protected TextLocation doInBackground(...)` |  |
| 3752-3764 | package | `protected void onPostExecute(...)` |  |
| 3766-3780 | package | `private TextLocation findMethodLocation(...)` |  |
| 3782-3792 | package | `private TextLocation findFieldLocation(...)` |  |
| 3799-3876 | public | `static void performFindAndReplace(...)` | Static UI helper methods extracted from {@link UnifiedEditorFragment}. |
| 3878-3901 | public | `static void showCharsetDialog(...)` |  |
| 3903-3907 | public | `static void applyFontToListRows(...)` |  |
| 3909-3918 | public | `static void applyAppFontToTextViews(...)` |  |
| 3921-3921 | package | `final int lineNumber(...)` |  |
| 3922-3922 | package | `final int startColumn(...)` |  |
| 3923-3923 | package | `final int endColumn(...)` |  |
| 3924-3926 | package | ` TextLocation(...)` |  |
