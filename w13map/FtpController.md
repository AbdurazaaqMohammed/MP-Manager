# FtpController — 547L  (sha 83570064d595)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FtpController.java` · 成员 34 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 73-73 | private | `final MainActivity activity(...)` |  |
| 74-74 | private | `IEZFtpClient ftpClient(...)` |  |
| 75-75 | private | `MaterialAutoCompleteTextView profileSpinner(...)` |  |
| 76-76 | private | `ImageButton profileManageButton(...)` |  |
| 77-77 | private | `final ConcurrentHashMap<String, RemoteSpace.Report> spaceReports(...)` |  |
| 78-78 | private | `final ConcurrentHashMap<IEZFtpClient, FtpProfile> sessionProfiles(...)` |  |
| 79-79 | private | `final ConcurrentHashMap<IEZFtpClient, Long> spaceCheckTimes(...)` |  |
| 80-80 | private | `final Set<IEZFtpClient> clients(...)` |  |
| 81-81 | private | `volatile boolean closed(...)` |  |
| 83-83 | public | `static IEZFtpServer ftpServer(...)` |  |
| 85-87 | package | `public FtpController(...)` |  |
| 89-92 | private | `void feedback(...)` |  |
| 94-266 | public | `void showFtpServerDialog(...)` |  |
| 269-322 | private | `void startSftpFromDialog(...)` |  |
| 325-331 | private | `void startSftp(...)` |  |
| 333-335 | public | `void showFtpClientDialog(...)` |  |
| 337-342 | public | `List<FtpProfile> clientProfiles(...)` |  |
| 344-363 | public | `void saveClientProfile(...)` |  |
| 365-367 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 370-373 | public | `void evictSpaceReports(...)` |  |
| 375-384 | public | `void deleteClientProfile(...)` |  |
| 386-388 | private | `static String storageIdentity(...)` |  |
| 389-392 | public | `RemoteSpace spaceForProfile(...)` |  |
| 393-396 | public | `boolean hasCheckedSpace(...)` |  |
| 398-403 | public | `void connect(...)` |  |
| 409-425 | public | `void connectProfile(...)` | Connects a saved client profile by name and opens its root in the |
| 427-460 | private | `void connectReady(...)` |  |
| 462-478 | private | `void refreshSpace(...)` |  |
| 480-486 | public | `void fetchFtpDirAndLoad(...)` |  |
| 488-513 | private | `void fetchFtpDirAndLoad(...)` |  |
| 516-522 | public | `void ftpParent(...)` |  |
| 524-526 | public | `void loadFtpFolderInPane(...)` |  |
| 528-538 | public | `void loadFtpFolderInPane(...)` |  |
| 540-546 | public | `void close(...)` |  |
