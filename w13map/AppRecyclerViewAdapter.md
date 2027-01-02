# AppRecyclerViewAdapter — 451L  (sha f70db11b6435)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/AppRecyclerViewAdapter.java` · 成员 31 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 53-53 | public | `final APKExtractorActivity apkExtractorActivity(...)` |  |
| 54-54 | public | `final List<PackageDetails> appInfoList(...)` |  |
| 55-55 | public | `final List<PackageDetails> filteredAppInfoList(...)` |  |
| 56-56 | private | `Map<String, List<ExtractedApksIndex.Entry>> extractedIndex(...)` |  |
| 58-58 | private | `Comparator<PackageDetails> currentComparator(...)` |  |
| 59-59 | private | `AppInfoFilter filter(...)` |  |
| 61-64 | public | `void setExtractedIndex(...)` |  |
| 66-70 | package | `public AppRecyclerViewAdapter(...)` |  |
| 72-74 | public | `void setComparator(...)` |  |
| 77-79 | public | `int getItemCount(...)` |  |
| 83-86 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 88-88 | public | `final HashSet<String> selectedItems(...)` |  |
| 90-97 | public | `void toggleSelection(...)` |  |
| 99-103 | public | `boolean isSelected(...)` |  |
| 105-113 | public | `List<Integer> selectedPositions(...)` |  |
| 115-119 | public | `void clearSelection(...)` |  |
| 121-125 | public | `void addItem(...)` |  |
| 127-131 | public | `void reset(...)` |  |
| 133-141 | public | `void setItems(...)` |  |
| 144-269 | public | `void onBindViewHolder(...)` |  |
| 272-275 | public | `Filter getFilter(...)` |  |
| 279-300 | package | `protected FilterResults performFiltering(...)` |  |
| 304-308 | package | `protected void publishResults(...)` |  |
| 312-312 | package | `final MaterialCardView cardView(...)` |  |
| 313-313 | package | `final TextView appName(...)` |  |
| 314-314 | package | `final TextView packageNameView(...)` |  |
| 315-315 | package | `final ImageView appIconView(...)` |  |
| 316-316 | package | `final View splitIconView(...)` |  |
| 317-317 | package | `final ImageView cornerBadgeView(...)` |  |
| 319-327 | package | ` ViewHolder(...)` |  |
| 331-450 | private | `void showVersionsPopup(...)` |  |
