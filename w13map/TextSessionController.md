# TextSessionController — 358L  (sha aba85eb90a91)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextSessionController.java` · 成员 20 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 43-44 | package | `private TextSessionController(...)` |  |
| 46-46 | private | `static final java.util.concurrent.ExecutorService SESSION_WRITER(...)` |  |
| 50-50 | package | `final Map<Long, EditorSession> sessions(...)` |  |
| 53-58 | package | `protected void onCleared(...)` |  |
| 61-66 | package | `TextSessionsHolder textSessions(...)` |  |
| 68-81 | package | `EditorSession sessionFor(...)` |  |
| 83-94 | package | `void alignSessionText(...)` |  |
| 96-102 | package | `EditorSession existingSessionFor(...)` |  |
| 104-109 | package | `void syncTabDirty(...)` |  |
| 111-113 | package | `void syncAllTabDirty(...)` |  |
| 115-121 | package | `String sessionSource(...)` |  |
| 123-126 | package | `String sessionSourceKey(...)` |  |
| 128-132 | package | `File sessionFile(...)` |  |
| 134-136 | package | `TextSessionRepository sessionStore(...)` |  |
| 138-206 | package | `void persistSession(...)` |  |
| 208-213 | package | `TextSessionRecord.Tab withContent(...)` |  |
| 215-227 | package | `void restoreSession(...)` |  |
| 229-267 | package | `TextSessionRecord readLegacySession(...)` |  |
| 269-312 | package | `void applySessionRecord(...)` |  |
| 319-357 | package | `void writeRecoveryCache(...)` | Failure-safe crash recovery: shut the session writer down, then stage the |
