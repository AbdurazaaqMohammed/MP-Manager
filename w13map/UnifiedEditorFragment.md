# UnifiedEditorFragment — 2744L  (sha d4cc4935caa9)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java` · 成员 258 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 257-257 | package | `LinearLayout searchPanel, replacePanel, linearHeader(...)` |  |
| 258-258 | private | `SymbolDrawerView symbolInputView(...)` |  |
| 259-259 | private | `SoraSymbolActionHost symbolActionHost(...)` |  |
| 260-260 | private | `TextInputLayout searchInputLayout(...)` |  |
| 261-261 | package | `EditText searchInput, replaceInput(...)` |  |
| 262-262 | private | `View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch(...)` |  |
| 263-263 | private | `MaterialButton btnReplaceAll(...)` |  |
| 265-265 | package | `ProgressBar loadingProgress(...)` |  |
| 266-266 | private | `TextView textviewLineNo, methodName, textviewLeft(...)` |  |
| 269-269 | package | `String className(...)` |  |
| 270-270 | package | `String title(...)` |  |
| 272-272 | package | `String fileName(...)` |  |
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
| 296-296 | package | `List<int[]> navigationHistory(...)` |  |
| 297-297 | package | `int historyPointer(...)` |  |
| 298-298 | package | `boolean isNavigating(...)` |  |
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
| 1509-1511 | private | `void recordPosition(...)` |  |
| 1513-1513 | public | `boolean canGoBack(...)` |  |
| 1514-1514 | public | `boolean canGoForward(...)` |  |
| 1517-1519 | public | `void navigateHistory(...)` |  |
| 1521-1521 | package | `public void showSearchPanel(...)` |  |
| 1524-1528 | public | `void jumpToStartOfLine(...)` |  |
| 1531-1535 | public | `void jumpToEndOfLine(...)` |  |
| 1537-1553 | public | `void searchFor(...)` |  |
| 1555-1569 | private | `void performSearch(...)` |  |
| 1571-1595 | private | `void startSearch(...)` |  |
| 1598-1601 | package | `void showInvalidRegexError(...)` |  |
| 1607-1640 | package | `void goToMatch(...)` | Jumps to the next/previous match, (re)starting the search when the query |
| 1642-1650 | private | `void jumpWhenReady(...)` |  |
| 1652-1657 | private | `void performReplace(...)` |  |
| 1659-1664 | private | `void performReplaceAll(...)` |  |
| 1666-1727 | private | `void ensureSearchReadyAndRun(...)` |  |
| 1729-1737 | public | `void loadBottomBarFunctions(...)` |  |
| 1739-1743 | private | `void openSymbolDrawerScreen(...)` |  |
| 1746-1772 | public | `void onDestroyView(...)` |  |
| 1774-1776 | package | `boolean executeBottomBarCustomAction(...)` |  |
| 1778-1780 | public | `void showEditMenu(...)` |  |
| 1782-1784 | public | `void formatCurrentDocument(...)` |  |
| 1786-1788 | public | `void cleanControlFlow(...)` |  |
| 1790-1792 | public | `void compressCurrentDocument(...)` |  |
| 1794-1794 | private | `static final int FILE_MENU_FILE(...)` |  |
| 1795-1795 | private | `static final int FILE_MENU_SEARCH(...)` |  |
| 1796-1796 | private | `static final int FILE_MENU_SYNTAX(...)` |  |
| 1797-1797 | private | `static final int FILE_MENU_TRANSLATE_JSON(...)` |  |
| 1798-1798 | private | `static final int FILE_MENU_PREV_POS(...)` |  |
| 1799-1799 | private | `static final int FILE_MENU_NEXT_POS(...)` |  |
| 1800-1800 | private | `static final int FILE_MENU_JUMP_LINE(...)` |  |
| 1801-1801 | private | `static final int FILE_MENU_LINE_START(...)` |  |
| 1802-1802 | private | `static final int FILE_MENU_LINE_END(...)` |  |
| 1803-1803 | private | `static final int FILE_MENU_WORD_WRAP(...)` |  |
| 1804-1804 | private | `static final int FILE_MENU_READ_ONLY(...)` |  |
| 1805-1805 | private | `static final int FILE_MENU_SMALI_JAVA(...)` |  |
| 1806-1806 | private | `static final int FILE_MENU_INSTRUCTIONS(...)` |  |
| 1807-1807 | private | `static final int FILE_MENU_METHODS(...)` |  |
| 1808-1808 | private | `static final int FILE_MENU_PREFS(...)` |  |
| 1809-1809 | private | `static final int FILE_MENU_CLOSE(...)` |  |
| 1810-1810 | private | `static final int FILE_MENU_PREVIEW_MARKDOWN(...)` |  |
| 1812-1932 | public | `void showFileMenu(...)` |  |
| 1934-1939 | private | `boolean isMarkdownEditorMode(...)` |  |
| 1941-2001 | private | `void openMarkdownPreview(...)` |  |
| 2003-2010 | private | `boolean isJsonEditorMode(...)` |  |
| 2012-2016 | private | `boolean isXmlEditorMode(...)` |  |
| 2018-2054 | private | `void openJsonTranslationMode(...)` |  |
| 2056-2065 | private | `static String readUtf8File(...)` |  |
| 2067-2115 | private | `void showSubFileMenu(...)` |  |
| 2118-2118 | package | `final String label(...)` |  |
| 2120-2120 | package | `final boolean custom(...)` |  |
| 2122-2126 | package | ` SyntaxEntry(...)` |  |
| 2130-2130 | package | `final RadioButton radio(...)` |  |
| 2131-2131 | package | `final ImageButton btnExport(...)` |  |
| 2132-2132 | package | `final ImageButton btnDelete(...)` |  |
| 2134-2138 | package | ` SyntaxRowHolder(...)` |  |
| 2141-2143 | public | `void showSyntaxDialog(...)` |  |
| 2145-2159 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 2161-2172 | package | `void showExportFormatDialog(...)` |  |
| 2174-2193 | private | `void launchSyntaxExport(...)` |  |
| 2195-2204 | package | `void confirmDeleteSyntax(...)` |  |
| 2206-2232 | private | `void performDeleteSyntax(...)` |  |
| 2235-2237 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 2240-2245 | package | `String currentEffectiveScope(...)` |  |
| 2247-2249 | package | `int indexOfSyntaxScope(...)` |  |
| 2256-2262 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 2264-2266 | package | `int dpToPx(...)` |  |
| 2268-2270 | package | `int resolveThemeResource(...)` |  |
| 2272-2274 | package | `int resolveThemeColor(...)` |  |
| 2277-2280 | public | `void setFileName(...)` |  |
| 2286-2289 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 2292-2302 | public | `void applyAutoSyntax(...)` |  |
| 2304-2310 | private | `void applyArscResourceSyntax(...)` |  |
| 2313-2332 | private | `String resolveAutoScope(...)` |  |
| 2337-2413 | public | `void applySyntax(...)` |  |
| 2418-2439 | private | `void setTextMateLanguage(...)` |  |
| 2442-2444 | private | `void ensureTextMateScheme(...)` |  |
| 2449-2458 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 2463-2493 | public | `void showJumpToLineDialog(...)` |  |
| 2495-2497 | package | `void showCharsetDialog(...)` |  |
| 2499-2509 | private | `void showLinebreakDialog(...)` |  |
| 2511-2521 | public | `void showStatistics(...)` |  |
| 2523-2525 | package | `void setClipboard(...)` |  |
| 2527-2529 | package | `CharSequence getClipboard(...)` |  |
| 2531-2531 | package | `public void navigateTo(...)` |  |
| 2533-2535 | public | `void navigateToLine(...)` |  |
| 2537-2539 | public | `void navigateTo(...)` |  |
| 2541-2543 | private | `void navigateTo(...)` |  |
| 2545-2547 | private | `void scrollSelectionIntoView(...)` |  |
| 2549-2551 | private | `void scrollSelectionIntoView(...)` |  |
| 2553-2555 | public | `void showMethodFieldList(...)` |  |
| 2557-2560 | public | `void extractMethodFieldInfo(...)` |  |
| 2563-2565 | public | `void _updateEditorLineNumber(...)` |  |
| 2567-2569 | public | `void smali2java(...)` |  |
| 2571-2573 | public | `void showInstructionsQuery(...)` |  |
| 2576-2576 | package | `private final String currentClassName(...)` |  |
| 2577-2577 | package | ` TextActionCallback(...)` |  |
| 2580-2588 | package | `public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 2591-2606 | package | `public void onClickGoTo(...)` |  |
| 2609-2613 | package | `private void notifyGoToDexOnly(...)` |  |
| 2615-2690 | package | `private void handleTraceStringClick(...)` |  |
| 2693-2714 | package | `public void onClickTranslate(...)` |  |
| 2717-2717 | package | `public void onLongClickTranslate(...)` |  |
| 2720-2722 | private | `static String extractProto(...)` |  |
| 2724-2726 | private | `void showLabelsCompletion(...)` |  |
| 2730-2730 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 2732-2734 | private | `void showAvailableTranslationDlg(...)` |  |
| 2736-2738 | public | `static void clearCache(...)` |  |
| 2740-2742 | public | `String getCurrentLineSmaliInstruction(...)` |  |
