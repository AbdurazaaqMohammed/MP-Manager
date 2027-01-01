# ArscTreeAdapter — 417L  (sha bf3660da4e6c)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ArscTreeAdapter.java` · 成员 49 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 42-42 | package | `void onNodeClick(...)` |  |
| 44-44 | package | `void onNodeLongClick(...)` |  |
| 47-47 | private | `final Context context(...)` |  |
| 48-48 | private | `final Listener listener(...)` |  |
| 49-49 | private | `List<ArscDataPort.Node> roots(...)` |  |
| 50-50 | private | `final List<ArscDataPort.Node> visible(...)` |  |
| 51-51 | private | `boolean batchMode(...)` |  |
| 52-52 | private | `int batchSelected(...)` |  |
| 53-53 | private | `Runnable selectionWatcher(...)` |  |
| 54-54 | private | `ArscDataPort.Node animatedNode(...)` |  |
| 55-55 | private | `GradientDrawable codeBg(...)` |  |
| 56-56 | private | `Drawable chevronDrawable(...)` |  |
| 57-57 | private | `Drawable codeDrawable(...)` |  |
| 59-66 | private | `static void setIconSize(...)` |  |
| 68-84 | private | `void ensureRowDrawables(...)` |  |
| 86-89 | package | `public ArscTreeAdapter(...)` |  |
| 91-95 | public | `void setRoots(...)` |  |
| 97-105 | public | `void setBatchMode(...)` |  |
| 107-109 | public | `boolean isBatchMode(...)` |  |
| 111-113 | public | `void setSelectionWatcher(...)` |  |
| 115-120 | private | `void clearChecks(...)` |  |
| 122-126 | public | `void selectAll(...)` |  |
| 128-133 | private | `void setAllChecked(...)` |  |
| 135-139 | public | `List<ArscDataPort.Node> getCheckedLeaves(...)` |  |
| 141-146 | private | `void collectChecked(...)` |  |
| 148-152 | public | `List<ArscDataPort.Node> getCheckedDirs(...)` |  |
| 154-158 | public | `List<ArscDataPort.Node> getCheckedNodes(...)` |  |
| 160-165 | private | `void collectCheckedNodes(...)` |  |
| 167-172 | private | `void collectCheckedDirs(...)` |  |
| 174-178 | public | `void refresh(...)` |  |
| 180-185 | private | `void flatten(...)` |  |
| 187-211 | public | `void toggle(...)` |  |
| 217-234 | public | `boolean collapseDeepestExpanded(...)` | Collapses all expanded directories at the deepest level below the root packages. |
| 236-243 | private | `static boolean isDescendant(...)` |  |
| 245-250 | private | `static void collectVisibleChildren(...)` |  |
| 252-257 | private | `void notifySelection(...)` |  |
| 259-266 | private | `int countChecked(...)` |  |
| 268-270 | public | `int getBatchSelected(...)` |  |
| 272-277 | private | `void toggleChecked(...)` |  |
| 281-322 | public | `Holder onCreateViewHolder(...)` |  |
| 325-392 | public | `void onBindViewHolder(...)` |  |
| 395-397 | public | `int getItemCount(...)` |  |
| 400-400 | package | `final LinearLayout row(...)` |  |
| 401-401 | package | `final ImageView arrow(...)` |  |
| 402-402 | package | `final CheckBox check(...)` |  |
| 403-403 | package | `final FrameLayout iconBg(...)` |  |
| 404-404 | package | `final ImageView icon(...)` |  |
| 405-405 | package | `final TextView name(...)` |  |
| 407-415 | package | ` Holder(...)` |  |
