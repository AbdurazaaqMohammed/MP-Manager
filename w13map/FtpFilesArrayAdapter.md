# FtpFilesArrayAdapter — 360L  (sha 75981f290075)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FtpFilesArrayAdapter.java` · 成员 30 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 67-67 | private | `FileOpener opener(...)` |  |
| 69-77 | private | `synchronized FileOpener opener(...)` |  |
| 79-79 | private | `final MainActivity context(...)` |  |
| 80-80 | private | `final FTPFileWrapper[] values(...)` |  |
| 81-81 | private | `final boolean pane1(...)` |  |
| 82-82 | private | `final IEZFtpClient ftpClient(...)` |  |
| 83-83 | private | `final FileRowStyle rowStyle(...)` |  |
| 84-84 | private | `final FileIconLoader icons(...)` |  |
| 85-85 | private | `final DialogUtil dialogUtil(...)` |  |
| 87-95 | package | `public FtpFilesArrayAdapter(...)` |  |
| 97-100 | private | `void feedback(...)` |  |
| 102-104 | private | `void feedback(...)` |  |
| 106-110 | public | `void reloadDisplayPrefs(...)` |  |
| 112-112 | public | `FTPFileWrapper getItem(...)` |  |
| 119-124 | private | `static final int VIEW_TYPE(...)` | Same reasoning as the SAF adapter: the recycled-holder pool is keyed by |
| 127-127 | public | `int getItemCount(...)` |  |
| 130-130 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 131-131 | package | `final ImageView fileIconView, badge(...)` |  |
| 132-138 | package | ` ViewHolder(...)` |  |
| 143-145 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 148-171 | public | `void onBindViewHolder(...)` |  |
| 173-188 | private | `void showContextMenu(...)` |  |
| 190-196 | private | `boolean hasLocalDestination(...)` |  |
| 198-233 | private | `void showRenameDialog(...)` |  |
| 235-261 | private | `void showDeleteDialog(...)` |  |
| 263-274 | private | `void showPropertiesDialog(...)` |  |
| 277-287 | private | `void downloadAndOpen(...)` |  |
| 289-313 | private | `void copyToLocal(...)` |  |
| 315-334 | private | `void download(...)` |  |
| 336-359 | public | `void uploadFiles(...)` |  |
