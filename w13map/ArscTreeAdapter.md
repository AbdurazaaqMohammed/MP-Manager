# ArscTreeAdapter — 395L  (sha 9ea1481dc233)

来源: `mp-ui/src/main/java/io/github/abdu/ui/apk/ArscTreeAdapter.java` · 成员 45 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 138-142 | public | `List<ArscDataPort.Node> getCheckedNodes(...)` |  |
| 144-149 | private | `void collectCheckedNodes(...)` |  |
| 152-156 | public | `void refresh(...)` |  |
| 158-163 | private | `void flatten(...)` |  |
| 165-189 | public | `void toggle(...)` |  |
| 195-212 | public | `boolean collapseDeepestExpanded(...)` | Collapses all expanded directories at the deepest level below the root packages. |
| 214-221 | private | `static boolean isDescendant(...)` |  |
| 223-228 | private | `static void collectVisibleChildren(...)` |  |
| 230-235 | private | `void notifySelection(...)` |  |
| 237-244 | private | `int countChecked(...)` |  |
| 246-248 | public | `int getBatchSelected(...)` |  |
| 250-255 | private | `void toggleChecked(...)` |  |
| 259-300 | public | `Holder onCreateViewHolder(...)` |  |
| 303-370 | public | `void onBindViewHolder(...)` |  |
| 373-375 | public | `int getItemCount(...)` |  |
| 378-378 | package | `final LinearLayout row(...)` |  |
| 379-379 | package | `final ImageView arrow(...)` |  |
| 380-380 | package | `final CheckBox check(...)` |  |
| 381-381 | package | `final FrameLayout iconBg(...)` |  |
| 382-382 | package | `final ImageView icon(...)` |  |
| 383-383 | package | `final TextView name(...)` |  |
| 385-393 | package | ` Holder(...)` |  |
