# SidebarAdapter — 497L  (sha a906f136388b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SidebarAdapter.java` · 成员 90 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 40-46 | public | `record SidebarEntry(...)` |  |
| 48-51 | private | `record EntrySnapshot(...)` |  |
| 54-54 | package | `void onEntryClicked(...)` |  |
| 56-56 | package | `void onHeaderToggle(...)` |  |
| 58-58 | package | `default void onStorageHeaderLongPressed(...)` |  |
| 60-60 | package | `void onEntryStorageLongPressed(...)` |  |
| 62-62 | package | `void onEntryLongPressed(...)` |  |
| 64-64 | package | `void onEntryDragHandleTouched(...)` |  |
| 66-66 | package | `void onEntryHideRequested(...)` |  |
| 69-69 | package | `Context context(...)` |  |
| 70-70 | package | `Callbacks callbacks(...)` |  |
| 71-71 | package | `final String BOOKMARK_GROUP_PREFIX(...)` |  |
| 73-73 | public | `static final String PACK_TOOL_PREFIX(...)` |  |
| 74-74 | package | `List<SidebarEntry> entries(...)` |  |
| 75-75 | package | `List<EntrySnapshot> lastSnapshots(...)` |  |
| 76-76 | package | `Map<String, Boolean> collapsed(...)` |  |
| 77-77 | package | `List<String> sectionOrder(...)` |  |
| 78-78 | package | `List<StorageUtil.StorageInfo> storage(...)` |  |
| 79-79 | package | `List<File> defaultBookmarks(...)` |  |
| 80-80 | package | `Map<String, List<File>> groups(...)` |  |
| 81-81 | package | `boolean showBookmarks(...)` |  |
| 82-82 | package | `boolean showGroups(...)` |  |
| 83-83 | package | `boolean showPlugins(...)` |  |
| 84-84 | package | `boolean organizeMode(...)` |  |
| 85-85 | package | `boolean hideSectionHeaders(...)` |  |
| 86-86 | package | `List<String> toolOrder(...)` |  |
| 88-88 | package | `Set<String> addedTools(...)` |  |
| 89-89 | package | `Map<String, String> labels(...)` |  |
| 90-90 | package | `Set<String> hiddenItems(...)` |  |
| 91-91 | package | `List<SidebarEntry> pinned(...)` |  |
| 92-92 | package | `List<SidebarEntry> builtinBookmarks(...)` |  |
| 93-93 | package | `String animateToggleSection(...)` |  |
| 94-94 | package | `boolean marqueeActive(...)` |  |
| 96-103 | package | `public SidebarAdapter(...)` |  |
| 105-121 | package | `List<EntrySnapshot> captureSnapshots(...)` |  |
| 123-129 | package | `void dispatchEntriesDiff(...)` |  |
| 131-150 | package | `<T> void dispatchDiff(...)` |  |
| 152-189 | public | `void setData(...)` |  |
| 191-195 | public | `void refreshStorage(...)` |  |
| 203-207 | public | `void setPinned(...)` | Rows shown after the storage volumes: pinned provider locations and FTP |
| 214-217 | public | `void setBuiltinBookmarks(...)` | Built-in bookmark rows shown after the user bookmarks. They use |
| 219-222 | public | `void setOrganizeMode(...)` |  |
| 224-226 | public | `void setHideSectionHeaders(...)` |  |
| 228-231 | public | `void setHiddenItems(...)` |  |
| 233-235 | public | `Set<String> getHiddenItems(...)` |  |
| 238-241 | public | `void setAddedTools(...)` |  |
| 243-245 | public | `Set<String> getAddedTools(...)` |  |
| 247-251 | public | `void hideEntry(...)` |  |
| 253-257 | public | `void unhideEntry(...)` |  |
| 259-261 | public | `boolean isHidden(...)` |  |
| 263-265 | package | `String entryKey(...)` |  |
| 267-270 | public | `void setToolOrder(...)` |  |
| 272-278 | public | `List<String> getToolOrder(...)` |  |
| 280-282 | public | `void setCollapsedState(...)` |  |
| 284-286 | public | `void rebuild(...)` |  |
| 288-290 | public | `void setShowPlugins(...)` |  |
| 292-296 | public | `void setCollapsed(...)` |  |
| 298-300 | public | `boolean isCollapsed(...)` |  |
| 303-305 | public | `int getItemCount(...)` |  |
| 307-309 | public | `int getCount(...)` |  |
| 311-313 | public | `SidebarEntry getEntry(...)` |  |
| 315-317 | public | `List<String> getSectionOrder(...)` |  |
| 320-322 | public | `boolean canDragMove(...)` |  |
| 328-330 | public | `boolean dragMoveEntry(...)` | Smoothly reorders items or section blocks during {@code ItemTouchHelper} dragging via |
| 332-338 | public | `List<String> getPinnedOrderIds(...)` |  |
| 340-344 | public | `List<File> getBookmarkListForGroup(...)` |  |
| 346-349 | private | `int indexOf(...)` |  |
| 352-358 | public | `int getItemViewType(...)` |  |
| 362-371 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 373-384 | public | `void setMarqueeActive(...)` |  |
| 386-390 | private | `static void applyMarquee(...)` |  |
| 393-396 | public | `void onViewAttachedToWindow(...)` |  |
| 398-409 | package | `<VH extends RecyclerView.ViewHolder> void postAttachMarquee(...)` |  |
| 412-415 | public | `void onViewDetachedFromWindow(...)` |  |
| 418-421 | public | `void onViewRecycled(...)` |  |
| 424-426 | public | `void onBindViewHolder(...)` |  |
| 430-436 | public | `View getView(...)` |  |
| 439-439 | package | `final int viewType(...)` |  |
| 440-440 | package | `final TextView headerTitle(...)` |  |
| 441-441 | package | `final ImageView headerDragHandle(...)` |  |
| 442-442 | package | `final ImageView headerToggle(...)` |  |
| 443-443 | package | `final TextView storageName(...)` |  |
| 444-444 | package | `final TextView storageUsedPercent(...)` |  |
| 445-445 | package | `final TextView storageFreeSpace(...)` |  |
| 446-446 | package | `final ProgressBar storageProgress(...)` |  |
| 447-447 | package | `final ImageView optionIcon(...)` |  |
| 448-448 | package | `final TextView optionText(...)` |  |
| 449-449 | package | `final ImageView optionDragHandle(...)` |  |
| 450-450 | package | `final ImageButton optionHideButton(...)` |  |
| 452-495 | package | ` ViewHolder(...)` |  |
