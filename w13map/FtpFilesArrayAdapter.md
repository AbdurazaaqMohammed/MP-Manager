# FtpFilesArrayAdapter — 361L  (sha 8dc6642dac43)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FtpFilesArrayAdapter.java` · 成员 30 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 68-68 | private | `FileOpener opener(...)` |  |
| 70-78 | private | `synchronized FileOpener opener(...)` |  |
| 80-80 | private | `final MainActivity context(...)` |  |
| 81-81 | private | `final FTPFileWrapper[] values(...)` |  |
| 82-82 | private | `final boolean pane1(...)` |  |
| 83-83 | private | `final IEZFtpClient ftpClient(...)` |  |
| 84-84 | private | `final FileRowStyle rowStyle(...)` |  |
| 85-85 | private | `final FileIconLoader icons(...)` |  |
| 86-86 | private | `final DialogUtil dialogUtil(...)` |  |
| 88-96 | package | `public FtpFilesArrayAdapter(...)` |  |
| 98-101 | private | `void feedback(...)` |  |
| 103-105 | private | `void feedback(...)` |  |
| 107-111 | public | `void reloadDisplayPrefs(...)` |  |
| 113-113 | public | `FTPFileWrapper getItem(...)` |  |
| 120-125 | private | `static final int VIEW_TYPE(...)` | Same reasoning as the SAF adapter: the recycled-holder pool is keyed by |
| 128-128 | public | `int getItemCount(...)` |  |
| 131-131 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 132-132 | package | `final ImageView fileIconView, badge(...)` |  |
| 133-139 | package | ` ViewHolder(...)` |  |
| 144-146 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 149-172 | public | `void onBindViewHolder(...)` |  |
| 174-189 | private | `void showContextMenu(...)` |  |
| 191-197 | private | `boolean hasLocalDestination(...)` |  |
| 199-234 | private | `void showRenameDialog(...)` |  |
| 236-262 | private | `void showDeleteDialog(...)` |  |
| 264-275 | private | `void showPropertiesDialog(...)` |  |
| 278-288 | private | `void downloadAndOpen(...)` |  |
| 290-314 | private | `void copyToLocal(...)` |  |
| 316-335 | private | `void download(...)` |  |
| 337-360 | public | `void uploadFiles(...)` |  |
