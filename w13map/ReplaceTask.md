# ReplaceTask — 522L  (sha 934794f52ff6)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/ReplaceTask.java` · 成员 35 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 122-122 | package | `private DexEditorActivity editorActivity(...)` |  |
| 123-123 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 124-124 | package | `private final String findQuery(...)` |  |
| 125-125 | package | `private final String replaceWith(...)` |  |
| 126-126 | package | `private final String type(...)` |  |
| 127-127 | package | `private final boolean matchCase(...)` |  |
| 128-128 | package | `private final boolean isRegex(...)` |  |
| 129-129 | package | `private final boolean exactlyMatch(...)` |  |
| 130-130 | package | `private final List<String> scopeClasses(...)` |  |
| 131-131 | package | `private final Pattern compiledPattern(...)` |  |
| 132-132 | package | `private final Pattern stringPattern(...)` |  |
| 133-133 | package | `private final Pattern unescapedStringPattern(...)` |  |
| 134-134 | package | `private final List<String> errorClasses(...)` |  |
| 135-135 | package | `private final AtomicInteger replacedCount(...)` |  |
| 136-136 | package | `private final AtomicInteger affectedClasses(...)` |  |
| 137-137 | package | `private final AtomicInteger processedCount(...)` |  |
| 138-138 | package | `private final Map<String, String> openTabsContent(...)` |  |
| 139-139 | package | `private final Map<String, String> replacedTabsContent(...)` |  |
| 140-140 | package | `private final Handler mainHandler(...)` |  |
| 141-141 | package | `private String firstErrorClass(...)` |  |
| 142-142 | package | `private int firstErrorLine(...)` |  |
| 143-143 | package | `private int firstErrorColumn(...)` |  |
| 144-144 | package | `private volatile boolean isStopped(...)` |  |
| 145-145 | package | `private ProgressManager progressDialog(...)` |  |
| 147-181 | package | ` ReplaceTask(...)` |  |
| 188-342 | package | `void start(...)` | class ReplaceTask { |
| 345-345 | package | `final String text(...)` |  |
| 346-346 | package | `final int count(...)` |  |
| 348-351 | package | ` TextChange(...)` |  |
| 354-419 | package | `private TextChange computeReplacement(...)` |  |
| 421-430 | package | `private int countOccurrences(...)` |  |
| 432-439 | package | `private static boolean containsIgnoreCaseStatic(...)` |  |
| 441-444 | package | `private String generateSmali(...)` |  |
| 447-492 | package | `private void onPostExecute(...)` |  |
| 495-521 | package | `private void showErrorDialog(...)` |  |
