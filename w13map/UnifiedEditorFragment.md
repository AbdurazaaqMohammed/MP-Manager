# UnifiedEditorFragment — 3145L  (sha 694e247c2f88)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java` · 成员 284 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 146-146 | public | `static final int TYPE_TEXT(...)` |  |
| 147-147 | public | `static final int TYPE_SMALI(...)` |  |
| 148-148 | public | `static final int TYPE_JAVA(...)` |  |
| 150-150 | private | `static final String[] LINEBREAKS(...)` |  |
| 153-153 | private | `static final String KEY_EDITOR_SEARCH(...)` |  |
| 155-160 | public | `static final String[] SYMBOLS(...)` |  |
| 162-163 | public | `static final String[] SYMBOL_INSERT_TEXT(...)` |  |
| 169-169 | package | `CodeEditor editor(...)` |  |
| 170-170 | private | `TextActionWindow currentActionWindow(...)` |  |
| 171-171 | private | `String lastMenuOrderSnapshot(...)` |  |
| 172-181 | private | `final ActivityResultLauncher<Intent> externalEditorLauncher(...)` |  |
| 182-182 | private | `String pendingExportSyntaxScope(...)` |  |
| 183-183 | private | `String pendingExportSyntaxLabel(...)` |  |
| 184-184 | private | `boolean pendingExportSyntaxCustom(...)` |  |
| 185-185 | private | `boolean pendingExportAsMtsx(...)` |  |
| 186-217 | private | `final ActivityResultLauncher<Intent> syntaxExportLauncher(...)` |  |
| 219-219 | package | `Runnable pendingSyntaxImportRefresh(...)` |  |
| 220-256 | package | `ActivityResultLauncher<Intent> syntaxImportLauncher(...)` |  |
| 257-257 | private | `LinearLayout searchPanel, replacePanel, linearHeader(...)` |  |
| 258-258 | private | `SymbolDrawerView symbolInputView(...)` |  |
| 259-259 | private | `SoraSymbolActionHost symbolActionHost(...)` |  |
| 260-260 | private | `TextInputLayout searchInputLayout(...)` |  |
| 261-261 | private | `EditText searchInput, replaceInput(...)` |  |
| 262-262 | private | `View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch(...)` |  |
| 263-263 | private | `MaterialButton btnReplaceAll(...)` |  |
| 265-265 | private | `ProgressBar loadingProgress(...)` |  |
| 266-266 | private | `TextView textviewLineNo, methodName, textviewLeft(...)` |  |
| 269-269 | package | `String className(...)` |  |
| 270-270 | package | `String title(...)` |  |
| 272-272 | private | `String fileName(...)` |  |
| 279-279 | private | `final SyntaxApplyPolicy syntaxPolicy(...)` |  |
| 280-280 | package | `int type(...)` |  |
| 281-281 | package | `boolean isSmali(...)` |  |
| 282-282 | private | `String initialContentText(...)` |  |
| 286-286 | private | `boolean saved(...)` |  |
| 287-287 | private | `boolean axml(...)` |  |
| 289-289 | private | `boolean arscResourceSyntax(...)` |  |
| 291-291 | private | `boolean matchCase(...)` |  |
| 292-292 | private | `String lastSearchQuery(...)` |  |
| 293-293 | private | `Integer lastSearchType(...)` |  |
| 294-294 | private | `boolean lastIgnoreCase(...)` |  |
| 295-295 | private | `int pendingReplaceGeneration(...)` |  |
| 296-296 | private | `final List<int[]> navigationHistory(...)` |  |
| 297-297 | private | `int historyPointer(...)` |  |
| 298-298 | private | `boolean isNavigating(...)` |  |
| 300-300 | private | `boolean isClosing(...)` |  |
| 301-301 | private | `EditorPositionManager positionManager(...)` |  |
| 302-302 | package | `UiStorePort.Store editorPrefs, sharedPreferences(...)` |  |
| 303-303 | package | `UiStorePort.Store.Editor preferencesEditor(...)` |  |
| 304-304 | package | `PackageManager packageManager(...)` |  |
| 305-305 | private | `String savedFont(...)` |  |
| 306-306 | package | `SmaliCursorUtils.MethodInfo currentMethodInfo(...)` |  |
| 309-309 | private | `String appliedThemeSignature(...)` |  |
| 311-311 | private | `ThemeRegistry lastTextMateRegistry(...)` |  |
| 316-316 | package | `void onContentModified(...)` |  |
| 317-317 | package | `void onUndoRedoChanged(...)` |  |
| 318-318 | package | `void onReloadRequested(...)` |  |
| 319-319 | package | `default boolean supportsReload(...)` |  |
| 320-320 | package | `default void onReloadWithCharset(...)` |  |
| 321-321 | package | `default void onCharsetChanged(...)` |  |
| 322-322 | package | `default boolean supportsCharset(...)` |  |
| 323-323 | package | `default boolean supportsAxmlMode(...)` |  |
| 324-324 | package | `void onCloseRequested(...)` |  |
| 325-325 | package | `void onPreferencesRequested(...)` |  |
| 326-326 | package | `default boolean isAxmlMode(...)` |  |
| 327-327 | package | `default void onToggleAxmlMode(...)` |  |
| 328-328 | package | `default void onSaveAsPlainRequested(...)` |  |
| 329-329 | package | `default void onSaveAsAxmlRequested(...)` |  |
| 331-331 | private | `EditorCallback callback(...)` |  |
| 332-333 | private | `static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS(...)` |  |
| 335-339 | public | `static void deliverCompletedJsonTranslation(...)` |  |
| 341-341 | private | `java.io.File pendingJsonTranslationFile(...)` |  |
| 342-392 | private | `final ActivityResultLauncher<Intent> jsonTranslationLauncher(...)` |  |
| 394-403 | public | `static UnifiedEditorFragment newInstance(...)` |  |
| 405-407 | public | `void setCallback(...)` |  |
| 410-420 | public | `void updateClassInfo(...)` |  |
| 423-432 | public | `void onCreate(...)` |  |
| 436-443 | public | `View onCreateView(...)` |  |
| 446-449 | public | `void onViewCreated(...)` |  |
| 452-482 | public | `void onResume(...)` |  |
| 484-579 | private | `void initViews(...)` |  |
| 585-599 | private | `boolean routeHistoryCommand(...)` | Routes symbol-bar history commands. A bound business session owns |
| 601-647 | private | `void setupHeaderListeners(...)` |  |
| 649-691 | private | `void setupSearchListeners(...)` |  |
| 693-758 | private | `void initializeLogic(...)` |  |
| 760-760 | package | `TextView statusCursorBtn(...)` |  |
| 761-761 | package | `TextView statusEolBtn(...)` |  |
| 762-762 | package | `TextView statusCharsetBtn(...)` |  |
| 764-766 | private | `void setupInteractiveStatusStrip(...)` |  |
| 768-770 | private | `static String eolLabel(...)` |  |
| 772-774 | private | `void updateInteractiveStatusStrip(...)` |  |
| 776-778 | package | `void toggleLineEndings(...)` |  |
| 785-787 | public | `void refreshStatusStrip(...)` | Refresh entry point used by TextEditorActivity after tab switches and |
| 789-818 | private | `void loadSmaliInBackground(...)` |  |
| 820-846 | private | `void updateSmaliCursorInfo(...)` |  |
| 848-856 | private | `void updateUndoRedoButtons(...)` |  |
| 858-894 | private | `void postInitialize(...)` |  |
| 897-901 | private | `void retryPendingNavigation(...)` |  |
| 913-937 | public | `boolean consumePendingNavigation(...)` | Consumes the tab's pending search-result navigation when the editor is |
| 945-952 | private | `void reloadActionWindowIfMenuOrderChanged(...)` | Rebuilds the floating text-action menu when the customize screen changed |
| 954-981 | public | `void loadEditorSettings(...)` |  |
| 983-1040 | private | `void updateEditorUI(...)` |  |
| 1042-1044 | private | `boolean tryApplyFastSyntax(...)` |  |
| 1046-1048 | private | `void onCustomSyntaxesLoaded(...)` |  |
| 1051-1079 | private | `void applySchemePreference(...)` |  |
| 1081-1085 | private | `void applyPackEditorColors(...)` |  |
| 1098-1128 | public | `void applyThemeInPlace(...)` | Rebuilds ONLY the editor color scheme (and the TextMate theme when the |
| 1134-1141 | private | `boolean themeChangedSinceLastApply(...)` | True when the theme/pack state changed since this fragment last applied |
| 1148-1154 | public | `void maybeApplyThemeInPlace(...)` | onResume fallback: applies the theme in place when the epoch/theme |
| 1157-1163 | private | `void recordAppliedThemeSignature(...)` |  |
| 1172-1214 | public | `void applyPreferences(...)` | Per-editor TextMate registry when the pack ships syntax categories: |
| 1216-1226 | private | `static void syncLanguageTabSize(...)` |  |
| 1229-1232 | public | `static boolean resolveShowLineNumbers(...)` |  |
| 1235-1238 | private | `static boolean resolveWordWrapEnabled(...)` |  |
| 1241-1243 | private | `static void applyCommonEditorPreferences(...)` |  |
| 1245-1245 | public | `CodeEditor getEditor(...)` |  |
| 1248-1248 | private | `EditorSession businessSession(...)` |  |
| 1249-1249 | private | `SoraEditorBinding soraBinding(...)` |  |
| 1255-1268 | public | `void bindEditorSession(...)` | Binds one business session to this view. Binding the same session |
| 1275-1288 | public | `void attachSessionAndProject(...)` | Binds a business session for any text family and projects the given text |
| 1295-1301 | private | `void bindDexBusinessSession(...)` | Obtains the DEX business session for this tab and binds it. DEX smali |
| 1303-1305 | public | `EditorSession editorSession(...)` |  |
| 1311-1316 | public | `boolean undoFromBusiness(...)` | Undoes through the session, projects the result into the view, and |
| 1322-1327 | public | `boolean redoFromBusiness(...)` | Redoes through the session, projects the result into the view, and |
| 1329-1331 | public | `boolean canUndoFromBusiness(...)` |  |
| 1333-1335 | public | `boolean canRedoFromBusiness(...)` |  |
| 1337-1339 | public | `boolean isBusinessDirty(...)` |  |
| 1348-1363 | public | `void projectFromDocument(...)` | Projects the business snapshot into the view. After binding, the |
| 1366-1375 | private | `void refreshBusinessState(...)` |  |
| 1378-1383 | private | `void launchExternalEditor(...)` |  |
| 1384-1384 | public | `String getCode(...)` |  |
| 1385-1385 | public | `String getClassName(...)` |  |
| 1386-1386 | public | `int getType(...)` |  |
| 1387-1387 | public | `boolean isSmaliFile(...)` |  |
| 1388-1388 | public | `void setClosing(...)` |  |
| 1390-1411 | public | `void setText(...)` |  |
| 1417-1444 | public | `boolean replaceTextUndoable(...)` | Replaces the whole buffer as one undoable batch edit. Unlike setText this |
| 1446-1446 | private | `boolean largeFileMode(...)` |  |
| 1447-1447 | private | `boolean hasUltraLongLine(...)` |  |
| 1449-1449 | private | `Boolean sessionWordWrapOverride(...)` |  |
| 1451-1451 | private | `Boolean lastObservedPrefWordWrap(...)` |  |
| 1453-1457 | private | `boolean resolveEffectiveWordWrap(...)` |  |
| 1459-1461 | private | `void applyWordWrapPreference(...)` |  |
| 1463-1467 | private | `void applyWordWrapPreferenceFor(...)` |  |
| 1470-1472 | public | `void setLargeFileMode(...)` |  |
| 1475-1498 | public | `void setLargeFileMode(...)` |  |
| 1500-1500 | public | `void setAxml(...)` |  |
| 1502-1502 | public | `boolean isAxml(...)` |  |
| 1506-1506 | public | `void markSaved(...)` |  |
| 1508-1522 | package | `private void recordPosition(...)` |  |
| 1524-1524 | public | `boolean canGoBack(...)` |  |
| 1525-1525 | public | `boolean canGoForward(...)` |  |
| 1527-1539 | public | `void navigateHistory(...)` |  |
| 1541-1546 | private | `void jumpToRecordedPosition(...)` |  |
| 1548-1548 | package | `public void showSearchPanel(...)` |  |
| 1551-1555 | public | `void jumpToStartOfLine(...)` |  |
| 1558-1562 | public | `void jumpToEndOfLine(...)` |  |
| 1564-1580 | public | `void searchFor(...)` |  |
| 1582-1596 | private | `void performSearch(...)` |  |
| 1598-1622 | private | `void startSearch(...)` |  |
| 1625-1628 | private | `void showInvalidRegexError(...)` |  |
| 1634-1667 | private | `void goToMatch(...)` | Jumps to the next/previous match, (re)starting the search when the query |
| 1669-1677 | private | `void jumpWhenReady(...)` |  |
| 1679-1684 | private | `void performReplace(...)` |  |
| 1686-1691 | private | `void performReplaceAll(...)` |  |
| 1693-1754 | private | `void ensureSearchReadyAndRun(...)` |  |
| 1756-1764 | public | `void loadBottomBarFunctions(...)` |  |
| 1766-1770 | private | `void openSymbolDrawerScreen(...)` |  |
| 1773-1799 | public | `void onDestroyView(...)` |  |
| 1804-1804 | private | `static final int LEGACY_ACTION_SEARCH(...)` |  |
| 1805-1805 | private | `static final int LEGACY_ACTION_FIND_REPLACE(...)` |  |
| 1806-1806 | private | `static final int LEGACY_ACTION_REPLACE_LINE_CLIPBOARD(...)` |  |
| 1808-1855 | private | `boolean executeBottomBarCustomAction(...)` |  |
| 1857-1880 | public | `void showEditMenu(...)` |  |
| 1882-1882 | private | `static final int EDIT_ACTION_TOGGLE_COMMENT(...)` |  |
| 1883-1883 | private | `static final int EDIT_ACTION_COMPRESS_CODE(...)` |  |
| 1884-1884 | private | `static final int EDIT_ACTION_FORMAT_CODE(...)` |  |
| 1885-1885 | private | `static final int EDIT_ACTION_CUSTOMIZE(...)` |  |
| 1887-1960 | private | `void executeEditAction(...)` |  |
| 1962-1964 | public | `void formatCurrentDocument(...)` |  |
| 1967-1997 | public | `void cleanControlFlow(...)` |  |
| 1999-2001 | public | `void compressCurrentDocument(...)` |  |
| 2003-2061 | private | `void transformCurrentDocument(...)` |  |
| 2063-2096 | private | `void toggleComment(...)` |  |
| 2098-2102 | private | `void decreaseIndent(...)` |  |
| 2104-2104 | private | `static final int FILE_MENU_FILE(...)` |  |
| 2105-2105 | private | `static final int FILE_MENU_SEARCH(...)` |  |
| 2106-2106 | private | `static final int FILE_MENU_SYNTAX(...)` |  |
| 2107-2107 | private | `static final int FILE_MENU_TRANSLATE_JSON(...)` |  |
| 2108-2108 | private | `static final int FILE_MENU_PREV_POS(...)` |  |
| 2109-2109 | private | `static final int FILE_MENU_NEXT_POS(...)` |  |
| 2110-2110 | private | `static final int FILE_MENU_JUMP_LINE(...)` |  |
| 2111-2111 | private | `static final int FILE_MENU_LINE_START(...)` |  |
| 2112-2112 | private | `static final int FILE_MENU_LINE_END(...)` |  |
| 2113-2113 | private | `static final int FILE_MENU_WORD_WRAP(...)` |  |
| 2114-2114 | private | `static final int FILE_MENU_READ_ONLY(...)` |  |
| 2115-2115 | private | `static final int FILE_MENU_SMALI_JAVA(...)` |  |
| 2116-2116 | private | `static final int FILE_MENU_INSTRUCTIONS(...)` |  |
| 2117-2117 | private | `static final int FILE_MENU_METHODS(...)` |  |
| 2118-2118 | private | `static final int FILE_MENU_PREFS(...)` |  |
| 2119-2119 | private | `static final int FILE_MENU_CLOSE(...)` |  |
| 2120-2120 | private | `static final int FILE_MENU_PREVIEW_MARKDOWN(...)` |  |
| 2122-2242 | public | `void showFileMenu(...)` |  |
| 2244-2249 | private | `boolean isMarkdownEditorMode(...)` |  |
| 2251-2311 | private | `void openMarkdownPreview(...)` |  |
| 2313-2320 | private | `boolean isJsonEditorMode(...)` |  |
| 2322-2326 | private | `boolean isXmlEditorMode(...)` |  |
| 2328-2364 | private | `void openJsonTranslationMode(...)` |  |
| 2366-2375 | private | `static String readUtf8File(...)` |  |
| 2377-2425 | private | `void showSubFileMenu(...)` |  |
| 2428-2428 | package | `final String label(...)` |  |
| 2430-2430 | package | `final boolean custom(...)` |  |
| 2432-2436 | package | ` SyntaxEntry(...)` |  |
| 2440-2440 | package | `final RadioButton radio(...)` |  |
| 2441-2441 | package | `final ImageButton btnExport(...)` |  |
| 2442-2442 | package | `final ImageButton btnDelete(...)` |  |
| 2444-2448 | package | ` SyntaxRowHolder(...)` |  |
| 2451-2453 | public | `void showSyntaxDialog(...)` |  |
| 2455-2469 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 2471-2482 | package | `void showExportFormatDialog(...)` |  |
| 2484-2503 | private | `void launchSyntaxExport(...)` |  |
| 2505-2514 | package | `void confirmDeleteSyntax(...)` |  |
| 2516-2542 | private | `void performDeleteSyntax(...)` |  |
| 2545-2547 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 2550-2555 | package | `String currentEffectiveScope(...)` |  |
| 2557-2559 | package | `int indexOfSyntaxScope(...)` |  |
| 2566-2572 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 2574-2576 | package | `int dpToPx(...)` |  |
| 2578-2580 | package | `int resolveThemeResource(...)` |  |
| 2582-2584 | package | `int resolveThemeColor(...)` |  |
| 2587-2590 | public | `void setFileName(...)` |  |
| 2596-2599 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 2602-2612 | public | `void applyAutoSyntax(...)` |  |
| 2614-2620 | private | `void applyArscResourceSyntax(...)` |  |
| 2623-2642 | private | `String resolveAutoScope(...)` |  |
| 2647-2723 | public | `void applySyntax(...)` |  |
| 2728-2749 | private | `void setTextMateLanguage(...)` |  |
| 2752-2754 | private | `void ensureTextMateScheme(...)` |  |
| 2759-2768 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 2773-2803 | public | `void showJumpToLineDialog(...)` |  |
| 2805-2807 | package | `void showCharsetDialog(...)` |  |
| 2809-2819 | private | `void showLinebreakDialog(...)` |  |
| 2821-2831 | public | `void showStatistics(...)` |  |
| 2833-2835 | private | `void setClipboard(...)` |  |
| 2837-2839 | private | `CharSequence getClipboard(...)` |  |
| 2841-2841 | package | `public void navigateTo(...)` |  |
| 2843-2845 | public | `void navigateToLine(...)` |  |
| 2847-2849 | public | `void navigateTo(...)` |  |
| 2851-2853 | private | `void navigateTo(...)` |  |
| 2855-2857 | private | `void scrollSelectionIntoView(...)` |  |
| 2859-2861 | private | `void scrollSelectionIntoView(...)` |  |
| 2863-2865 | public | `void showMethodFieldList(...)` |  |
| 2867-2870 | public | `void extractMethodFieldInfo(...)` |  |
| 2873-2875 | public | `void _updateEditorLineNumber(...)` |  |
| 2877-2879 | public | `void smali2java(...)` |  |
| 2881-2883 | public | `void showInstructionsQuery(...)` |  |
| 2886-2886 | package | `private final String currentClassName(...)` |  |
| 2887-2887 | package | ` TextActionCallback(...)` |  |
| 2890-2898 | package | `public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 2901-2916 | package | `public void onClickGoTo(...)` |  |
| 2919-2923 | package | `private void notifyGoToDexOnly(...)` |  |
| 2925-3000 | package | `private void handleTraceStringClick(...)` |  |
| 3003-3024 | package | `public void onClickTranslate(...)` |  |
| 3027-3027 | package | `public void onLongClickTranslate(...)` |  |
| 3030-3032 | private | `static String extractProto(...)` |  |
| 3034-3036 | private | `void showLabelsCompletion(...)` |  |
| 3040-3040 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 3042-3044 | private | `void showAvailableTranslationDlg(...)` |  |
| 3046-3048 | public | `static void clearCache(...)` |  |
| 3050-3066 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 3069-3069 | package | `private final WeakReference<UnifiedEditorFragment> fragmentRef(...)` |  |
| 3070-3070 | package | `private final String target(...)` |  |
| 3071-3071 | package | `private final Content text(...)` |  |
| 3072-3072 | package | `private final Handler mainHandler(...)` |  |
| 3074-3078 | package | ` ExtractMethodFieldInfoTask(...)` |  |
| 3080-3085 | package | `void execute(...)` |  |
| 3087-3092 | package | `protected TextLocation doInBackground(...)` |  |
| 3094-3106 | package | `protected void onPostExecute(...)` |  |
| 3108-3122 | package | `private TextLocation findMethodLocation(...)` |  |
| 3124-3134 | package | `private TextLocation findFieldLocation(...)` |  |
| 3138-3138 | package | `final int lineNumber(...)` |  |
| 3139-3139 | package | `final int startColumn(...)` |  |
| 3140-3140 | package | `final int endColumn(...)` |  |
| 3141-3143 | package | ` TextLocation(...)` |  |
