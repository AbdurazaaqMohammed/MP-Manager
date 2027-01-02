# FtpController — 528L  (sha 02bd776286d5)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FtpController.java` · 成员 33 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 74-74 | private | `final MainActivity activity(...)` |  |
| 75-75 | private | `IEZFtpClient ftpClient(...)` |  |
| 76-76 | private | `MaterialAutoCompleteTextView profileSpinner(...)` |  |
| 77-77 | private | `ImageButton profileManageButton(...)` |  |
| 78-78 | private | `final ConcurrentHashMap<String, RemoteSpace.Report> spaceReports(...)` |  |
| 79-79 | private | `final ConcurrentHashMap<IEZFtpClient, FtpProfile> sessionProfiles(...)` |  |
| 80-80 | private | `final ConcurrentHashMap<IEZFtpClient, Long> spaceCheckTimes(...)` |  |
| 81-81 | private | `final Set<IEZFtpClient> clients(...)` |  |
| 82-82 | private | `volatile boolean closed(...)` |  |
| 84-84 | public | `static IEZFtpServer ftpServer(...)` |  |
| 86-88 | package | `public FtpController(...)` |  |
| 90-93 | private | `void feedback(...)` |  |
| 95-267 | public | `void showFtpServerDialog(...)` |  |
| 270-323 | private | `void startSftpFromDialog(...)` |  |
| 326-332 | private | `void startSftp(...)` |  |
| 334-336 | public | `void showFtpClientDialog(...)` |  |
| 338-343 | public | `List<FtpProfile> clientProfiles(...)` |  |
| 346-348 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 351-354 | public | `void evictSpaceReports(...)` |  |
| 356-365 | public | `void deleteClientProfile(...)` |  |
| 367-369 | private | `static String storageIdentity(...)` |  |
| 370-373 | public | `RemoteSpace spaceForProfile(...)` |  |
| 374-377 | public | `boolean hasCheckedSpace(...)` |  |
| 379-384 | public | `void connect(...)` |  |
| 390-406 | public | `void connectProfile(...)` | Connects a saved client profile by name and opens its root in the |
| 408-441 | private | `void connectReady(...)` |  |
| 443-459 | private | `void refreshSpace(...)` |  |
| 461-467 | public | `void fetchFtpDirAndLoad(...)` |  |
| 469-494 | private | `void fetchFtpDirAndLoad(...)` |  |
| 497-503 | public | `void ftpParent(...)` |  |
| 505-507 | public | `void loadFtpFolderInPane(...)` |  |
| 509-519 | public | `void loadFtpFolderInPane(...)` |  |
| 521-527 | public | `void close(...)` |  |
