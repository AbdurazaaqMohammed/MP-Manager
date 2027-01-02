# InstallPackageAdapter — 318L  (sha 54588ddc745a)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/InstallPackageAdapter.java` · 成员 31 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 44-44 | private | `static final ExecutorService IO(...)` |  |
| 45-45 | private | `static final Handler MAIN(...)` |  |
| 46-46 | private | `static final int ICON_CACHE_MAX(...)` |  |
| 48-48 | private | `final Context context(...)` |  |
| 49-49 | private | `final List<InstallPackage> all(...)` |  |
| 50-50 | private | `final List<InstallPackage> filtered(...)` |  |
| 51-51 | private | `final PackageFilter filter(...)` |  |
| 52-52 | private | `final LruCache<String, Drawable> iconCache(...)` |  |
| 53-53 | private | `final LruCache<String, String> labelCache(...)` |  |
| 54-54 | private | `OnPackageClickListener clickListener(...)` |  |
| 56-58 | package | `public InstallPackageAdapter(...)` |  |
| 62-62 | package | `void onPackageClick(...)` |  |
| 65-67 | public | `void setOnPackageClickListener(...)` |  |
| 70-74 | public | `void setItems(...)` |  |
| 77-79 | public | `int getItemCount(...)` |  |
| 83-85 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 88-90 | public | `void onBindViewHolder(...)` |  |
| 93-95 | public | `Filter getFilter(...)` |  |
| 97-188 | private | `View createRow(...)` |  |
| 191-191 | package | `final ImageView icon(...)` |  |
| 192-192 | package | `final TextView name(...)` |  |
| 193-193 | package | `final TextView path(...)` |  |
| 194-194 | package | `final TextView format(...)` |  |
| 196-201 | package | ` RowViews(...)` |  |
| 205-207 | package | ` ViewHolder(...)` |  |
| 209-229 | package | `void bind(...)` |  |
| 232-237 | private | `static void applySubtitle(...)` |  |
| 239-261 | private | `void loadIconAsync(...)` |  |
| 263-287 | private | `void loadLabelAsync(...)` |  |
| 291-308 | package | `protected FilterResults performFiltering(...)` |  |
| 312-316 | package | `protected void publishResults(...)` |  |
