# UnifiedEditorFragment — 2250L  (sha 590494d72a75)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java` · 成员 229 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 146-146 | public | `static final int TYPE_TEXT(...)` |  |
| 147-147 | public | `static final int TYPE_SMALI(...)` |  |
| 148-148 | public | `static final int TYPE_JAVA(...)` |  |
| 150-150 | private | `static final String[] LINEBREAKS(...)` |  |
| 153-153 | package | `final String KEY_EDITOR_SEARCH(...)` |  |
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
| 279-279 | package | `SyntaxApplyPolicy syntaxPolicy(...)` |  |
| 280-280 | package | `int type(...)` |  |
| 281-281 | package | `boolean isSmali(...)` |  |
| 282-282 | private | `String initialContentText(...)` |  |
| 286-286 | private | `boolean saved(...)` |  |
| 287-287 | package | `boolean axml(...)` |  |
| 289-289 | private | `boolean arscResourceSyntax(...)` |  |
| 291-291 | package | `boolean matchCase(...)` |  |
| 292-292 | package | `String lastSearchQuery(...)` |  |
| 293-293 | package | `Integer lastSearchType(...)` |  |
| 294-294 | package | `boolean lastIgnoreCase(...)` |  |
| 295-295 | package | `int pendingReplaceGeneration(...)` |  |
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
| 331-331 | package | `EditorCallback callback(...)` |  |
| 332-333 | private | `static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS(...)` |  |
| 335-339 | public | `static void deliverCompletedJsonTranslation(...)` |  |
| 341-341 | package | `java.io.File pendingJsonTranslationFile(...)` |  |
| 342-392 | package | `ActivityResultLauncher<Intent> jsonTranslationLauncher(...)` |  |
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
| 1446-1446 | package | `boolean largeFileMode(...)` |  |
| 1447-1447 | private | `boolean hasUltraLongLine(...)` |  |
| 1449-1449 | package | `Boolean sessionWordWrapOverride(...)` |  |
| 1451-1451 | package | `Boolean lastObservedPrefWordWrap(...)` |  |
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
| 1538-1540 | package | `void showInvalidRegexError(...)` |  |
| 1542-1544 | package | `void goToMatch(...)` |  |
| 1546-1548 | private | `void performSearch(...)` |  |
| 1550-1552 | private | `void performReplace(...)` |  |
| 1554-1556 | private | `void performReplaceAll(...)` |  |
| 1558-1566 | public | `void loadBottomBarFunctions(...)` |  |
| 1568-1572 | private | `void openSymbolDrawerScreen(...)` |  |
| 1575-1601 | public | `void onDestroyView(...)` |  |
| 1603-1605 | package | `boolean executeBottomBarCustomAction(...)` |  |
| 1607-1609 | public | `void showEditMenu(...)` |  |
| 1611-1613 | public | `void formatCurrentDocument(...)` |  |
| 1615-1617 | public | `void cleanControlFlow(...)` |  |
| 1619-1621 | public | `void compressCurrentDocument(...)` |  |
| 1624-1624 | package | `final String label(...)` |  |
| 1626-1626 | package | `final boolean custom(...)` |  |
| 1628-1632 | package | ` SyntaxEntry(...)` |  |
| 1636-1636 | package | `final RadioButton radio(...)` |  |
| 1637-1637 | package | `final ImageButton btnExport(...)` |  |
| 1638-1638 | package | `final ImageButton btnDelete(...)` |  |
| 1640-1644 | package | ` SyntaxRowHolder(...)` |  |
| 1647-1649 | public | `void showSyntaxDialog(...)` |  |
| 1651-1665 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 1667-1678 | package | `void showExportFormatDialog(...)` |  |
| 1680-1699 | private | `void launchSyntaxExport(...)` |  |
| 1701-1710 | package | `void confirmDeleteSyntax(...)` |  |
| 1712-1738 | private | `void performDeleteSyntax(...)` |  |
| 1741-1743 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 1746-1751 | package | `String currentEffectiveScope(...)` |  |
| 1753-1755 | package | `int indexOfSyntaxScope(...)` |  |
| 1762-1768 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 1770-1772 | package | `int dpToPx(...)` |  |
| 1774-1776 | package | `int resolveThemeResource(...)` |  |
| 1778-1780 | package | `int resolveThemeColor(...)` |  |
| 1783-1786 | public | `void setFileName(...)` |  |
| 1792-1795 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 1798-1808 | public | `void applyAutoSyntax(...)` |  |
| 1810-1816 | private | `void applyArscResourceSyntax(...)` |  |
| 1819-1838 | private | `String resolveAutoScope(...)` |  |
| 1843-1919 | public | `void applySyntax(...)` |  |
| 1924-1945 | private | `void setTextMateLanguage(...)` |  |
| 1948-1950 | private | `void ensureTextMateScheme(...)` |  |
| 1955-1964 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 1969-1999 | public | `void showJumpToLineDialog(...)` |  |
| 2001-2003 | package | `void showCharsetDialog(...)` |  |
| 2005-2015 | package | `void showLinebreakDialog(...)` |  |
| 2017-2027 | public | `void showStatistics(...)` |  |
| 2029-2031 | package | `void setClipboard(...)` |  |
| 2033-2035 | package | `CharSequence getClipboard(...)` |  |
| 2037-2037 | package | `public void navigateTo(...)` |  |
| 2039-2041 | public | `void navigateToLine(...)` |  |
| 2043-2045 | public | `void navigateTo(...)` |  |
| 2047-2049 | private | `void navigateTo(...)` |  |
| 2051-2053 | private | `void scrollSelectionIntoView(...)` |  |
| 2055-2057 | private | `void scrollSelectionIntoView(...)` |  |
| 2059-2061 | public | `void showMethodFieldList(...)` |  |
| 2063-2066 | public | `void extractMethodFieldInfo(...)` |  |
| 2069-2071 | public | `void _updateEditorLineNumber(...)` |  |
| 2073-2075 | public | `void smali2java(...)` |  |
| 2077-2079 | public | `void showInstructionsQuery(...)` |  |
| 2082-2082 | package | `private final String currentClassName(...)` |  |
| 2083-2083 | package | ` TextActionCallback(...)` |  |
| 2086-2094 | package | `public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 2097-2112 | package | `public void onClickGoTo(...)` |  |
| 2115-2119 | package | `private void notifyGoToDexOnly(...)` |  |
| 2121-2196 | package | `private void handleTraceStringClick(...)` |  |
| 2199-2220 | package | `public void onClickTranslate(...)` |  |
| 2223-2223 | package | `public void onLongClickTranslate(...)` |  |
| 2226-2228 | private | `static String extractProto(...)` |  |
| 2230-2232 | private | `void showLabelsCompletion(...)` |  |
| 2236-2236 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 2238-2240 | private | `void showAvailableTranslationDlg(...)` |  |
| 2242-2244 | public | `static void clearCache(...)` |  |
| 2246-2248 | public | `String getCurrentLineSmaliInstruction(...)` |  |
