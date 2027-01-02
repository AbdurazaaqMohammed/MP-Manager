# RightMenuAdapter — 586L  (sha 39db5735095b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/RightMenuAdapter.java` · 成员 70 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 50-53 | public | `record RightEntry(...)` |  |
| 54-57 | private | `record EntrySnapshot(...)` |  |
| 59-59 | package | `void onItemClicked(...)` |  |
| 60-60 | package | `void onCheckboxChanged(...)` |  |
| 61-61 | package | `void onMinimizedClicked(...)` |  |
| 62-62 | package | `void onMinimizedClosed(...)` |  |
| 63-63 | package | `void onHeaderToggle(...)` |  |
| 64-64 | package | `void onDragHandleTouched(...)` |  |
| 65-65 | package | `void onHideRequested(...)` |  |
| 67-67 | private | `final Context context(...)` |  |
| 68-68 | private | `final Callbacks callbacks(...)` |  |
| 69-69 | private | `final List<RightEntry> entries(...)` |  |
| 70-70 | private | `List<EntrySnapshot> lastSnapshots(...)` |  |
| 71-71 | private | `final List<String> sectionOrder(...)` |  |
| 72-72 | private | `final List<String> itemOrder(...)` |  |
| 73-73 | private | `final Set<String> hiddenIds(...)` |  |
| 74-74 | private | `final Map<String, Boolean> collapsed(...)` |  |
| 75-75 | private | `boolean organizeMode(...)` |  |
| 76-76 | private | `boolean marqueeActive(...)` |  |
| 77-77 | private | `boolean hideSectionHeaders(...)` |  |
| 78-78 | private | `String animateToggleSection(...)` |  |
| 79-79 | private | `boolean hasMedia(...)` |  |
| 80-80 | private | `String mediaTitle(...)` |  |
| 81-81 | private | `boolean hasSearchResults(...)` |  |
| 82-82 | private | `boolean inSearchMode(...)` |  |
| 83-83 | private | `boolean showMinimizedInRight(...)` |  |
| 84-84 | private | `boolean individualMinimized(...)` |  |
| 85-85 | private | `final List<MinimizedEditors.Item> minimizedItems(...)` |  |
| 86-86 | private | `boolean showSystemHidden(...)` |  |
| 87-90 | private | `boolean showManualHidden(...)` |  |
| 91-133 | public | `void setData(...)` |  |
| 134-138 | public | `void setOrganizeMode(...)` |  |
| 139-139 | public | `boolean isOrganizeMode(...)` |  |
| 140-155 | public | `void updateCheckboxValue(...)` |  |
| 156-161 | public | `void setCollapsed(...)` |  |
| 162-162 | public | `boolean isCollapsed(...)` |  |
| 163-169 | public | `Set<String> getCollapsedSections(...)` |  |
| 170-175 | public | `void toggleHidden(...)` |  |
| 176-180 | public | `boolean isHidden(...)` |  |
| 181-181 | public | `Set<String> getHiddenIds(...)` |  |
| 182-182 | public | `List<String> getSectionOrder(...)` |  |
| 183-183 | public | `List<String> getItemOrder(...)` |  |
| 184-184 | public | `RightEntry getEntry(...)` |  |
| 185-196 | public | `void setMarqueeActive(...)` |  |
| 197-226 | private | `static void applyMarquee(...)` |  |
| 228-281 | private | `List<RightEntry> buildSectionEntries(...)` |  |
| 283-294 | private | `List<EntrySnapshot> captureSnapshots(...)` |  |
| 296-302 | private | `void dispatchEntriesDiff(...)` |  |
| 304-311 | public | `boolean canDragMove(...)` |  |
| 313-342 | public | `boolean dragMoveEntry(...)` |  |
| 344-385 | private | `boolean dragMoveSectionBlock(...)` |  |
| 387-392 | private | `void moveSingleItemWithNotify(...)` |  |
| 395-397 | public | `int getItemCount(...)` |  |
| 400-403 | public | `int getItemViewType(...)` |  |
| 407-413 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 416-419 | public | `void onViewAttachedToWindow(...)` |  |
| 422-425 | public | `void onViewDetachedFromWindow(...)` |  |
| 428-431 | public | `void onViewRecycled(...)` |  |
| 434-545 | public | `void onBindViewHolder(...)` |  |
| 548-548 | package | `final int viewType(...)` |  |
| 549-549 | package | `final TextView headerTitle(...)` |  |
| 550-550 | package | `final ImageView headerDragHandle(...)` |  |
| 551-551 | package | `final ImageView headerToggle(...)` |  |
| 552-552 | package | `final ImageView optionIcon(...)` |  |
| 553-553 | package | `final TextView optionText(...)` |  |
| 554-554 | package | `final CompoundButton checkbox(...)` |  |
| 555-555 | package | `final ImageButton closeButton(...)` |  |
| 556-556 | package | `final ImageButton hideButton(...)` |  |
| 557-557 | package | `final ImageView dragHandle(...)` |  |
| 558-584 | package | ` ViewHolder(...)` |  |
