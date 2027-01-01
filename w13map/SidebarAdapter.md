# SidebarAdapter — 1064L  (sha a1927d99132b)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SidebarAdapter.java` · 成员 112 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 63-69 | public | `record SidebarEntry(...)` |  |
| 71-74 | private | `record EntrySnapshot(...)` |  |
| 77-77 | package | `void onEntryClicked(...)` |  |
| 79-79 | package | `void onHeaderToggle(...)` |  |
| 81-81 | package | `default void onStorageHeaderLongPressed(...)` |  |
| 83-83 | package | `void onEntryStorageLongPressed(...)` |  |
| 85-85 | package | `void onEntryLongPressed(...)` |  |
| 87-87 | package | `void onEntryDragHandleTouched(...)` |  |
| 89-89 | package | `void onEntryHideRequested(...)` |  |
| 92-92 | private | `final Context context(...)` |  |
| 93-93 | private | `final Callbacks callbacks(...)` |  |
| 94-94 | private | `static final String BOOKMARK_GROUP_PREFIX(...)` |  |
| 96-96 | public | `static final String PACK_TOOL_PREFIX(...)` |  |
| 97-97 | private | `final List<SidebarEntry> entries(...)` |  |
| 98-98 | private | `List<EntrySnapshot> lastSnapshots(...)` |  |
| 99-99 | private | `final Map<String, Boolean> collapsed(...)` |  |
| 100-100 | private | `final List<String> sectionOrder(...)` |  |
| 101-101 | private | `final List<StorageUtil.StorageInfo> storage(...)` |  |
| 102-102 | private | `final List<File> defaultBookmarks(...)` |  |
| 103-103 | private | `final Map<String, List<File>> groups(...)` |  |
| 104-104 | private | `boolean showBookmarks(...)` |  |
| 105-105 | private | `boolean showGroups(...)` |  |
| 106-106 | private | `boolean showPlugins(...)` |  |
| 107-107 | private | `boolean organizeMode(...)` |  |
| 108-108 | private | `boolean hideSectionHeaders(...)` |  |
| 109-109 | private | `final List<String> toolOrder(...)` |  |
| 111-111 | private | `final Set<String> addedTools(...)` |  |
| 112-112 | private | `final Map<String, String> labels(...)` |  |
| 113-113 | private | `final Set<String> hiddenItems(...)` |  |
| 114-114 | private | `final List<SidebarEntry> pinned(...)` |  |
| 115-115 | private | `final List<SidebarEntry> builtinBookmarks(...)` |  |
| 116-116 | private | `String animateToggleSection(...)` |  |
| 117-117 | private | `boolean marqueeActive(...)` |  |
| 119-126 | package | `public SidebarAdapter(...)` |  |
| 128-144 | private | `List<EntrySnapshot> captureSnapshots(...)` |  |
| 146-169 | private | `void dispatchEntriesDiff(...)` |  |
| 171-208 | public | `void setData(...)` |  |
| 210-214 | public | `void refreshStorage(...)` |  |
| 222-226 | public | `void setPinned(...)` | Rows shown after the storage volumes: pinned provider locations and FTP |
| 233-236 | public | `void setBuiltinBookmarks(...)` | Built-in bookmark rows shown after the user bookmarks. They use |
| 238-241 | public | `void setOrganizeMode(...)` |  |
| 243-245 | public | `void setHideSectionHeaders(...)` |  |
| 247-250 | public | `void setHiddenItems(...)` |  |
| 252-254 | public | `Set<String> getHiddenItems(...)` |  |
| 257-260 | public | `void setAddedTools(...)` |  |
| 262-264 | public | `Set<String> getAddedTools(...)` |  |
| 266-270 | public | `void hideEntry(...)` |  |
| 272-276 | public | `void unhideEntry(...)` |  |
| 278-280 | public | `boolean isHidden(...)` |  |
| 282-284 | private | `String entryKey(...)` |  |
| 286-289 | public | `void setToolOrder(...)` |  |
| 291-297 | public | `List<String> getToolOrder(...)` |  |
| 299-301 | public | `void setCollapsedState(...)` |  |
| 303-344 | public | `void rebuild(...)` |  |
| 346-352 | private | `String sectionTitle(...)` |  |
| 354-365 | private | `void addBookmarks(...)` |  |
| 367-369 | public | `void setShowPlugins(...)` |  |
| 381-390 | private | `void addPluginsAndTools(...)` | Plugins/Tools section body: built-in extra tools first (dev/auxiliary |
| 392-394 | private | `static boolean isPluginsSectionTool(...)` |  |
| 402-408 | private | `boolean isRenderableRegistryTool(...)` | Registry tool rendered in a section: shipped default or explicitly |
| 416-448 | private | `void addPluginGroups(...)` | Pack tools part of the section: one row per installed pack tool. Gated |
| 456-482 | private | `void addCustomTools(...)` | Host-registered custom (non-pack, non-registry) plugin tools the user |
| 491-498 | private | `void addTools(...)` | Core file-manager tools; the main Tools section of the sidebar. |
| 500-506 | private | `void addRegisteredTool(...)` |  |
| 508-510 | private | `void addTool(...)` |  |
| 512-515 | private | `void addToolTo(...)` |  |
| 523-546 | private | `void addExternalPluginActions(...)` | External (out-of-process) plugin sidebar actions and in-process |
| 548-553 | private | `boolean presentAsTool(...)` |  |
| 555-560 | private | `void addToolEntry(...)` |  |
| 562-567 | private | `void addExternalTool(...)` |  |
| 569-573 | public | `void setCollapsed(...)` |  |
| 575-577 | public | `boolean isCollapsed(...)` |  |
| 580-582 | public | `int getItemCount(...)` |  |
| 584-586 | public | `int getCount(...)` |  |
| 588-590 | public | `SidebarEntry getEntry(...)` |  |
| 592-596 | public | `SidebarEntry findByPayload(...)` |  |
| 598-600 | public | `List<String> getSectionOrder(...)` |  |
| 602-610 | public | `void moveSection(...)` |  |
| 613-616 | private | `static boolean isBuiltinBookmark(...)` |  |
| 618-633 | public | `boolean moveEntry(...)` |  |
| 636-641 | public | `boolean canDragMove(...)` |  |
| 647-672 | public | `boolean dragMoveEntry(...)` | Smoothly reorders items or section blocks during {@code ItemTouchHelper} dragging via |
| 674-717 | private | `boolean dragMoveSectionBlock(...)` |  |
| 719-724 | private | `void moveSingleItemWithNotify(...)` |  |
| 726-736 | private | `void syncPinnedOrder(...)` |  |
| 738-744 | public | `List<String> getPinnedOrderIds(...)` |  |
| 746-750 | public | `List<File> getBookmarkListForGroup(...)` |  |
| 752-767 | private | `void syncBookmarkSources(...)` |  |
| 769-774 | private | `void syncToolOrder(...)` |  |
| 776-779 | private | `int indexOf(...)` |  |
| 782-788 | public | `int getItemViewType(...)` |  |
| 792-801 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 803-814 | public | `void setMarqueeActive(...)` |  |
| 816-820 | private | `static void applyMarquee(...)` |  |
| 823-834 | public | `void onViewAttachedToWindow(...)` |  |
| 837-840 | public | `void onViewDetachedFromWindow(...)` |  |
| 843-846 | public | `void onViewRecycled(...)` |  |
| 849-993 | public | `void onBindViewHolder(...)` |  |
| 997-1003 | public | `View getView(...)` |  |
| 1006-1006 | package | `final int viewType(...)` |  |
| 1007-1007 | package | `final TextView headerTitle(...)` |  |
| 1008-1008 | package | `final ImageView headerDragHandle(...)` |  |
| 1009-1009 | package | `final ImageView headerToggle(...)` |  |
| 1010-1010 | package | `final TextView storageName(...)` |  |
| 1011-1011 | package | `final TextView storageUsedPercent(...)` |  |
| 1012-1012 | package | `final TextView storageFreeSpace(...)` |  |
| 1013-1013 | package | `final ProgressBar storageProgress(...)` |  |
| 1014-1014 | package | `final ImageView optionIcon(...)` |  |
| 1015-1015 | package | `final TextView optionText(...)` |  |
| 1016-1016 | package | `final ImageView optionDragHandle(...)` |  |
| 1017-1017 | package | `final ImageButton optionHideButton(...)` |  |
| 1019-1062 | package | ` ViewHolder(...)` |  |
