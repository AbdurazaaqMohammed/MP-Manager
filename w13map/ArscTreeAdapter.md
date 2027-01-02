# ArscTreeAdapter — 407L  (sha e0e6a09d52a0)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ArscTreeAdapter.java` · 成员 47 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 136-141 | private | `void collectChecked(...)` |  |
| 144-148 | public | `List<ArscDataPort.Node> getCheckedNodes(...)` |  |
| 150-155 | private | `void collectCheckedNodes(...)` |  |
| 157-162 | private | `void collectCheckedDirs(...)` |  |
| 164-168 | public | `void refresh(...)` |  |
| 170-175 | private | `void flatten(...)` |  |
| 177-201 | public | `void toggle(...)` |  |
| 207-224 | public | `boolean collapseDeepestExpanded(...)` | Collapses all expanded directories at the deepest level below the root packages. |
| 226-233 | private | `static boolean isDescendant(...)` |  |
| 235-240 | private | `static void collectVisibleChildren(...)` |  |
| 242-247 | private | `void notifySelection(...)` |  |
| 249-256 | private | `int countChecked(...)` |  |
| 258-260 | public | `int getBatchSelected(...)` |  |
| 262-267 | private | `void toggleChecked(...)` |  |
| 271-312 | public | `Holder onCreateViewHolder(...)` |  |
| 315-382 | public | `void onBindViewHolder(...)` |  |
| 385-387 | public | `int getItemCount(...)` |  |
| 390-390 | package | `final LinearLayout row(...)` |  |
| 391-391 | package | `final ImageView arrow(...)` |  |
| 392-392 | package | `final CheckBox check(...)` |  |
| 393-393 | package | `final FrameLayout iconBg(...)` |  |
| 394-394 | package | `final ImageView icon(...)` |  |
| 395-395 | package | `final TextView name(...)` |  |
| 397-405 | package | ` Holder(...)` |  |
