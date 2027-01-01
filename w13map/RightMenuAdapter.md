# RightMenuAdapter — 662L  (sha 6c456276a23d)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/RightMenuAdapter.java` · 成员 72 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 54-57 | public | `record RightEntry(...)` |  |
| 59-62 | private | `record EntrySnapshot(...)` |  |
| 65-65 | package | `void onItemClicked(...)` |  |
| 67-67 | package | `void onCheckboxChanged(...)` |  |
| 69-69 | package | `void onMinimizedClicked(...)` |  |
| 71-71 | package | `void onMinimizedClosed(...)` |  |
| 73-73 | package | `void onHeaderToggle(...)` |  |
| 75-75 | package | `void onDragHandleTouched(...)` |  |
| 77-77 | package | `void onHideRequested(...)` |  |
| 80-80 | private | `final Context context(...)` |  |
| 81-81 | private | `final Callbacks callbacks(...)` |  |
| 83-83 | private | `final List<RightEntry> entries(...)` |  |
| 84-84 | private | `List<EntrySnapshot> lastSnapshots(...)` |  |
| 85-85 | private | `final List<String> sectionOrder(...)` |  |
| 86-86 | private | `final List<String> itemOrder(...)` |  |
| 87-87 | private | `final Set<String> hiddenIds(...)` |  |
| 88-88 | private | `final Map<String, Boolean> collapsed(...)` |  |
| 90-90 | private | `boolean organizeMode(...)` |  |
| 91-91 | private | `boolean marqueeActive(...)` |  |
| 92-92 | private | `boolean hideSectionHeaders(...)` |  |
| 93-93 | private | `String animateToggleSection(...)` |  |
| 95-95 | private | `boolean hasMedia(...)` |  |
| 96-96 | private | `String mediaTitle(...)` |  |
| 97-97 | private | `boolean hasSearchResults(...)` |  |
| 98-98 | private | `boolean inSearchMode(...)` |  |
| 99-99 | private | `boolean showMinimizedInRight(...)` |  |
| 100-100 | private | `boolean individualMinimized(...)` |  |
| 101-101 | private | `final List<MinimizedEditors.Item> minimizedItems(...)` |  |
| 102-102 | private | `boolean showSystemHidden(...)` |  |
| 103-103 | private | `boolean showManualHidden(...)` |  |
| 105-108 | package | `public RightMenuAdapter(...)` |  |
| 110-152 | public | `void setData(...)` |  |
| 154-158 | public | `void setOrganizeMode(...)` |  |
| 160-162 | public | `boolean isOrganizeMode(...)` |  |
| 164-179 | public | `void updateCheckboxValue(...)` |  |
| 181-186 | public | `void setCollapsed(...)` |  |
| 188-190 | public | `boolean isCollapsed(...)` |  |
| 192-198 | public | `Set<String> getCollapsedSections(...)` |  |
| 200-205 | public | `void toggleHidden(...)` |  |
| 207-211 | public | `boolean isHidden(...)` |  |
| 213-215 | public | `Set<String> getHiddenIds(...)` |  |
| 217-219 | public | `List<String> getSectionOrder(...)` |  |
| 221-223 | public | `List<String> getItemOrder(...)` |  |
| 225-227 | public | `RightEntry getEntry(...)` |  |
| 229-240 | public | `void setMarqueeActive(...)` |  |
| 242-245 | private | `static void applyMarquee(...)` |  |
| 247-273 | private | `void rebuild(...)` |  |
| 275-328 | private | `List<RightEntry> buildSectionEntries(...)` |  |
| 330-341 | private | `List<EntrySnapshot> captureSnapshots(...)` |  |
| 343-370 | private | `void dispatchEntriesDiff(...)` |  |
| 372-379 | public | `boolean canDragMove(...)` |  |
| 381-410 | public | `boolean dragMoveEntry(...)` |  |
| 412-453 | private | `boolean dragMoveSectionBlock(...)` |  |
| 455-460 | private | `void moveSingleItemWithNotify(...)` |  |
| 463-465 | public | `int getItemCount(...)` |  |
| 468-471 | public | `int getItemViewType(...)` |  |
| 475-481 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 484-495 | public | `void onViewAttachedToWindow(...)` |  |
| 498-501 | public | `void onViewDetachedFromWindow(...)` |  |
| 504-507 | public | `void onViewRecycled(...)` |  |
| 510-621 | public | `void onBindViewHolder(...)` |  |
| 624-624 | package | `final int viewType(...)` |  |
| 625-625 | package | `final TextView headerTitle(...)` |  |
| 626-626 | package | `final ImageView headerDragHandle(...)` |  |
| 627-627 | package | `final ImageView headerToggle(...)` |  |
| 628-628 | package | `final ImageView optionIcon(...)` |  |
| 629-629 | package | `final TextView optionText(...)` |  |
| 630-630 | package | `final CompoundButton checkbox(...)` |  |
| 631-631 | package | `final ImageButton closeButton(...)` |  |
| 632-632 | package | `final ImageButton hideButton(...)` |  |
| 633-633 | package | `final ImageView dragHandle(...)` |  |
| 634-660 | package | ` ViewHolder(...)` |  |
