# EditorTextMateOps — 303L  (sha 4e5ea64805b1)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/EditorTextMateOps.java` · 成员 19 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 136-137 | package | `private EditorTextMateOps(...)` |  |
| 139-139 | private | `static boolean tmRegistered(...)` |  |
| 140-140 | private | `static volatile String[] cachedInstructions(...)` |  |
| 141-141 | private | `static String cachedThemeName(...)` |  |
| 149-151 | package | `ThemeRegistry createEditorThemeRegistry(...)` | Per-editor TextMate registry when the pack ships syntax categories: |
| 153-176 | package | `ThemeRegistry createEditorThemeRegistry(...)` |  |
| 184-196 | package | `EditorColorScheme createEditorColorScheme(...)` | Fresh per-editor scheme from the given registry (global when null), so |
| 198-201 | package | `String detectScope(...)` |  |
| 205-205 | package | `final TextMateLanguage language(...)` |  |
| 206-206 | package | `final ThemeRegistry registry(...)` |  |
| 207-210 | package | ` LoadedSyntax(...)` |  |
| 213-229 | package | `synchronized LoadedSyntax loadSyntaxLanguage(...)` |  |
| 232-239 | package | `void destroyUnused(...)` |  |
| 241-244 | public | `static void clearCache(...)` |  |
| 246-251 | package | `synchronized String[] getSmaliInstructions(...)` |  |
| 253-271 | public | `static synchronized void ensureLanguageInitialized(...)` |  |
| 273-286 | private | `static String currentEditorThemeName(...)` |  |
| 288-294 | private | `static void initTMStatic(...)` |  |
| 296-301 | public | `static void dismissEditorWindow(...)` |  |
