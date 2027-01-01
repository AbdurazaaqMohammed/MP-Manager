# UnifiedEditorFragment — 1983L  (sha ec0737dc32dd)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java` · 成员 226 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 258-258 | package | `SymbolDrawerView symbolInputView(...)` |  |
| 259-259 | package | `SoraSymbolActionHost symbolActionHost(...)` |  |
| 260-260 | package | `TextInputLayout searchInputLayout(...)` |  |
| 261-261 | package | `EditText searchInput, replaceInput(...)` |  |
| 262-262 | package | `View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch(...)` |  |
| 263-263 | package | `MaterialButton btnReplaceAll(...)` |  |
| 265-265 | package | `ProgressBar loadingProgress(...)` |  |
| 266-266 | package | `TextView textviewLineNo, methodName, textviewLeft(...)` |  |
| 269-269 | package | `String className(...)` |  |
| 270-270 | package | `String title(...)` |  |
| 272-272 | package | `String fileName(...)` |  |
| 279-279 | package | `SyntaxApplyPolicy syntaxPolicy(...)` |  |
| 280-280 | package | `int type(...)` |  |
| 281-281 | package | `boolean isSmali(...)` |  |
| 282-282 | package | `String initialContentText(...)` |  |
| 286-286 | package | `boolean saved(...)` |  |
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
| 300-300 | package | `boolean isClosing(...)` |  |
| 301-301 | package | `EditorPositionManager positionManager(...)` |  |
| 302-302 | package | `UiStorePort.Store editorPrefs, sharedPreferences(...)` |  |
| 303-303 | package | `UiStorePort.Store.Editor preferencesEditor(...)` |  |
| 304-304 | package | `PackageManager packageManager(...)` |  |
| 305-305 | package | `String savedFont(...)` |  |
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
| 485-485 | package | `TextView statusCursorBtn(...)` |  |
| 486-486 | package | `TextView statusEolBtn(...)` |  |
| 487-487 | package | `TextView statusCharsetBtn(...)` |  |
| 489-491 | package | `void setupInteractiveStatusStrip(...)` |  |
| 493-495 | private | `static String eolLabel(...)` |  |
| 497-499 | package | `void updateInteractiveStatusStrip(...)` |  |
| 501-503 | package | `void toggleLineEndings(...)` |  |
| 510-512 | public | `void refreshStatusStrip(...)` | Refresh entry point used by TextEditorActivity after tab switches and |
| 514-543 | package | `void loadSmaliInBackground(...)` |  |
| 545-571 | package | `void updateSmaliCursorInfo(...)` |  |
| 573-581 | package | `void updateUndoRedoButtons(...)` |  |
| 583-619 | package | `void postInitialize(...)` |  |
| 622-626 | private | `void retryPendingNavigation(...)` |  |
| 638-662 | public | `boolean consumePendingNavigation(...)` | Consumes the tab's pending search-result navigation when the editor is |
| 670-677 | private | `void reloadActionWindowIfMenuOrderChanged(...)` | Rebuilds the floating text-action menu when the customize screen changed |
| 679-706 | public | `void loadEditorSettings(...)` |  |
| 708-765 | package | `void updateEditorUI(...)` |  |
| 767-769 | private | `boolean tryApplyFastSyntax(...)` |  |
| 771-773 | private | `void onCustomSyntaxesLoaded(...)` |  |
| 776-804 | private | `void applySchemePreference(...)` |  |
| 806-810 | private | `void applyPackEditorColors(...)` |  |
| 823-853 | public | `void applyThemeInPlace(...)` | Rebuilds ONLY the editor color scheme (and the TextMate theme when the |
| 859-866 | private | `boolean themeChangedSinceLastApply(...)` | True when the theme/pack state changed since this fragment last applied |
| 873-879 | public | `void maybeApplyThemeInPlace(...)` | onResume fallback: applies the theme in place when the epoch/theme |
| 882-888 | private | `void recordAppliedThemeSignature(...)` |  |
| 897-939 | public | `void applyPreferences(...)` | Per-editor TextMate registry when the pack ships syntax categories: |
| 941-951 | private | `static void syncLanguageTabSize(...)` |  |
| 954-957 | public | `static boolean resolveShowLineNumbers(...)` |  |
| 960-963 | private | `static boolean resolveWordWrapEnabled(...)` |  |
| 966-968 | private | `static void applyCommonEditorPreferences(...)` |  |
| 970-970 | public | `CodeEditor getEditor(...)` |  |
| 973-973 | package | `EditorSession businessSession(...)` |  |
| 974-974 | private | `SoraEditorBinding soraBinding(...)` |  |
| 980-993 | public | `void bindEditorSession(...)` | Binds one business session to this view. Binding the same session |
| 1000-1013 | public | `void attachSessionAndProject(...)` | Binds a business session for any text family and projects the given text |
| 1020-1026 | package | `void bindDexBusinessSession(...)` | Obtains the DEX business session for this tab and binds it. DEX smali |
| 1028-1030 | public | `EditorSession editorSession(...)` |  |
| 1036-1041 | public | `boolean undoFromBusiness(...)` | Undoes through the session, projects the result into the view, and |
| 1047-1052 | public | `boolean redoFromBusiness(...)` | Redoes through the session, projects the result into the view, and |
| 1054-1056 | public | `boolean canUndoFromBusiness(...)` |  |
| 1058-1060 | public | `boolean canRedoFromBusiness(...)` |  |
| 1062-1064 | public | `boolean isBusinessDirty(...)` |  |
| 1073-1088 | public | `void projectFromDocument(...)` | Projects the business snapshot into the view. After binding, the |
| 1091-1100 | private | `void refreshBusinessState(...)` |  |
| 1103-1108 | private | `void launchExternalEditor(...)` |  |
| 1109-1109 | public | `String getCode(...)` |  |
| 1110-1110 | public | `String getClassName(...)` |  |
| 1111-1111 | public | `int getType(...)` |  |
| 1112-1112 | public | `boolean isSmaliFile(...)` |  |
| 1113-1113 | public | `void setClosing(...)` |  |
| 1115-1136 | public | `void setText(...)` |  |
| 1142-1169 | public | `boolean replaceTextUndoable(...)` | Replaces the whole buffer as one undoable batch edit. Unlike setText this |
| 1171-1171 | package | `boolean largeFileMode(...)` |  |
| 1172-1172 | private | `boolean hasUltraLongLine(...)` |  |
| 1174-1174 | package | `Boolean sessionWordWrapOverride(...)` |  |
| 1176-1176 | package | `Boolean lastObservedPrefWordWrap(...)` |  |
| 1178-1182 | private | `boolean resolveEffectiveWordWrap(...)` |  |
| 1184-1186 | private | `void applyWordWrapPreference(...)` |  |
| 1188-1192 | private | `void applyWordWrapPreferenceFor(...)` |  |
| 1195-1197 | public | `void setLargeFileMode(...)` |  |
| 1200-1223 | public | `void setLargeFileMode(...)` |  |
| 1225-1225 | public | `void setAxml(...)` |  |
| 1227-1227 | public | `boolean isAxml(...)` |  |
| 1231-1231 | public | `void markSaved(...)` |  |
| 1234-1236 | private | `void recordPosition(...)` |  |
| 1238-1238 | public | `boolean canGoBack(...)` |  |
| 1239-1239 | public | `boolean canGoForward(...)` |  |
| 1242-1244 | public | `void navigateHistory(...)` |  |
| 1246-1246 | package | `public void showSearchPanel(...)` |  |
| 1249-1253 | public | `void jumpToStartOfLine(...)` |  |
| 1256-1260 | public | `void jumpToEndOfLine(...)` |  |
| 1263-1265 | package | `void showInvalidRegexError(...)` |  |
| 1267-1269 | package | `void goToMatch(...)` |  |
| 1271-1273 | private | `void performSearch(...)` |  |
| 1275-1277 | private | `void performReplace(...)` |  |
| 1279-1281 | private | `void performReplaceAll(...)` |  |
| 1283-1291 | public | `void loadBottomBarFunctions(...)` |  |
| 1293-1297 | package | `void openSymbolDrawerScreen(...)` |  |
| 1300-1326 | public | `void onDestroyView(...)` |  |
| 1328-1330 | package | `boolean executeBottomBarCustomAction(...)` |  |
| 1332-1334 | public | `void showEditMenu(...)` |  |
| 1336-1338 | public | `void formatCurrentDocument(...)` |  |
| 1340-1342 | public | `void cleanControlFlow(...)` |  |
| 1344-1346 | public | `void compressCurrentDocument(...)` |  |
| 1349-1349 | package | `final String label(...)` |  |
| 1351-1351 | package | `final boolean custom(...)` |  |
| 1353-1357 | package | ` SyntaxEntry(...)` |  |
| 1361-1361 | package | `final RadioButton radio(...)` |  |
| 1362-1362 | package | `final ImageButton btnExport(...)` |  |
| 1363-1363 | package | `final ImageButton btnDelete(...)` |  |
| 1365-1369 | package | ` SyntaxRowHolder(...)` |  |
| 1372-1374 | public | `void showSyntaxDialog(...)` |  |
| 1376-1390 | package | `ImageButton createSyntaxActionButton(...)` |  |
| 1392-1403 | package | `void showExportFormatDialog(...)` |  |
| 1405-1424 | private | `void launchSyntaxExport(...)` |  |
| 1426-1435 | package | `void confirmDeleteSyntax(...)` |  |
| 1437-1463 | private | `void performDeleteSyntax(...)` |  |
| 1466-1468 | package | `List<SyntaxEntry> buildVisibleSyntaxEntries(...)` |  |
| 1471-1476 | package | `String currentEffectiveScope(...)` |  |
| 1478-1480 | package | `int indexOfSyntaxScope(...)` |  |
| 1487-1493 | private | `String resolveFallbackScopeAfterDelete(...)` |  |
| 1495-1497 | package | `int dpToPx(...)` |  |
| 1499-1501 | package | `int resolveThemeResource(...)` |  |
| 1503-1505 | package | `int resolveThemeColor(...)` |  |
| 1508-1511 | public | `void setFileName(...)` |  |
| 1517-1520 | public | `void setArscResourceSyntax(...)` | Enables the dedicated highlighting for the ARSC resource editor. Only |
| 1523-1533 | public | `void applyAutoSyntax(...)` |  |
| 1535-1541 | private | `void applyArscResourceSyntax(...)` |  |
| 1544-1563 | private | `String resolveAutoScope(...)` |  |
| 1568-1644 | public | `void applySyntax(...)` |  |
| 1649-1670 | private | `void setTextMateLanguage(...)` |  |
| 1673-1675 | private | `void ensureTextMateScheme(...)` |  |
| 1680-1689 | private | `void ensureTextMateScheme(...)` | The scheme instance is always fresh and per-editor; pack colors are |
| 1694-1724 | public | `void showJumpToLineDialog(...)` |  |
| 1726-1728 | package | `void showCharsetDialog(...)` |  |
| 1730-1740 | package | `void showLinebreakDialog(...)` |  |
| 1742-1752 | public | `void showStatistics(...)` |  |
| 1754-1756 | package | `void setClipboard(...)` |  |
| 1758-1760 | package | `CharSequence getClipboard(...)` |  |
| 1762-1762 | package | `public void navigateTo(...)` |  |
| 1764-1766 | public | `void navigateToLine(...)` |  |
| 1768-1770 | public | `void navigateTo(...)` |  |
| 1772-1774 | private | `void navigateTo(...)` |  |
| 1776-1778 | private | `void scrollSelectionIntoView(...)` |  |
| 1780-1782 | private | `void scrollSelectionIntoView(...)` |  |
| 1784-1786 | public | `void showMethodFieldList(...)` |  |
| 1788-1791 | public | `void extractMethodFieldInfo(...)` |  |
| 1794-1796 | public | `void _updateEditorLineNumber(...)` |  |
| 1798-1800 | public | `void smali2java(...)` |  |
| 1802-1804 | public | `void showInstructionsQuery(...)` |  |
| 1807-1807 | package | `private final String currentClassName(...)` |  |
| 1808-1808 | package | ` TextActionCallback(...)` |  |
| 1811-1819 | package | `public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability(...)` |  |
| 1822-1837 | package | `public void onClickGoTo(...)` |  |
| 1840-1844 | package | `private void notifyGoToDexOnly(...)` |  |
| 1846-1921 | package | `private void handleTraceStringClick(...)` |  |
| 1924-1945 | package | `public void onClickTranslate(...)` |  |
| 1948-1948 | package | `public void onLongClickTranslate(...)` |  |
| 1951-1953 | private | `static String extractProto(...)` |  |
| 1955-1957 | private | `void showLabelsCompletion(...)` |  |
| 1961-1961 | package | `Supplier<List<ResolveInfo>> translationServicesOverrideForTest(...)` |  |
| 1963-1965 | private | `void showAvailableTranslationDlg(...)` |  |
| 1967-1969 | public | `static void clearCache(...)` |  |
| 1971-1973 | public | `String getCurrentLineSmaliInstruction(...)` |  |
| 1975-1977 | public | `void searchFor(...)` |  |
| 1979-1981 | public | `void showFileMenu(...)` |  |
