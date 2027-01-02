# UsageSearchTask — 561L  (sha 5760d8a1e1f1)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/UsageSearchTask.java` · 成员 44 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 49-49 | package | `private DexEditorActivity editorActivity(...)` |  |
| 50-50 | package | `static final int KIND_METHOD(...)` |  |
| 51-51 | package | `static final int KIND_FIELD(...)` |  |
| 52-52 | package | `static final int KIND_CLASS(...)` |  |
| 53-53 | package | `static final int KIND_SUBCLASS(...)` |  |
| 54-54 | package | `static final int KIND_OVERRIDE(...)` |  |
| 56-56 | package | `private final WeakReference<SearchFragment> fragmentRef(...)` |  |
| 57-57 | package | `private final int kind(...)` |  |
| 58-58 | package | `private final List<String> needles(...)` |  |
| 59-59 | package | `private final int fieldMode(...)` |  |
| 60-60 | package | `private final String displayQuery(...)` |  |
| 61-61 | package | `private final String highlightQuery(...)` |  |
| 62-62 | package | `private final String targetSlash(...)` |  |
| 63-63 | package | `private final String targetName(...)` |  |
| 64-64 | package | `private final String targetProto(...)` |  |
| 65-65 | package | `private final Set<String> definingTypes(...)` |  |
| 66-66 | package | `private final AtomicInteger foundCount(...)` |  |
| 67-67 | package | `private final AtomicInteger processedCount(...)` |  |
| 68-68 | package | `private final Handler mainHandler(...)` |  |
| 69-69 | package | `private final Map<String, String> openEditorsContent(...)` |  |
| 70-70 | package | `private final Set<String> pendingSmaliClasses(...)` |  |
| 71-71 | package | `private ProgressManager progressDialog(...)` |  |
| 72-72 | package | `private volatile boolean isStopped(...)` |  |
| 73-73 | package | `private final AtomicBoolean isFinalized(...)` |  |
| 75-75 | package | `private final AtomicLong lastProgressUpdateTime(...)` |  |
| 76-76 | package | `private volatile ExecutorService executor(...)` |  |
| 78-89 | package | ` UsageSearchTask(...)` |  |
| 91-194 | package | `void start(...)` |  |
| 196-262 | package | `private void runHierarchy(...)` |  |
| 264-289 | package | `private List<TreeNode> snippetsFromSmali(...)` |  |
| 291-300 | package | `private boolean fastReject(...)` |  |
| 302-321 | package | `private boolean hasMethodRef(...)` |  |
| 323-332 | package | `private boolean refProtoEquals(...)` |  |
| 334-354 | package | `private boolean hasFieldRef(...)` |  |
| 356-369 | package | `private boolean opcodeMatchesFieldMode(...)` |  |
| 371-408 | package | `private boolean usesClass(...)` |  |
| 410-422 | package | `private boolean annotationsUseClass(...)` |  |
| 424-460 | package | `private boolean encodedValueUsesClass(...)` |  |
| 462-481 | package | `private boolean lineMatches(...)` |  |
| 483-489 | package | `private String generateSmaliSafe(...)` |  |
| 491-503 | package | `private int findMethodLine(...)` |  |
| 505-519 | package | `private void updateProgress(...)` |  |
| 521-535 | package | `private void finalizeResults(...)` |  |
| 537-560 | package | `private void onPostExecute(...)` |  |
