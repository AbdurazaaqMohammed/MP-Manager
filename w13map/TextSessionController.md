# TextSessionController — 360L  (sha 1fed6a034718)

来源: `mp-ui/src/main/java/io/github/abdu/ui/editor/text/TextSessionController.java` · 成员 21 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 43-44 | package | `private TextSessionController(...)` |  |
| 46-46 | private | `static final java.util.concurrent.ExecutorService SESSION_WRITER(...)` |  |
| 50-50 | package | `public TextSessionsHolder(...)` |  |
| 52-52 | package | `final Map<Long, EditorSession> sessions(...)` |  |
| 55-60 | package | `protected void onCleared(...)` |  |
| 63-68 | package | `TextSessionsHolder textSessions(...)` |  |
| 70-83 | package | `EditorSession sessionFor(...)` |  |
| 85-96 | package | `void alignSessionText(...)` |  |
| 98-104 | package | `EditorSession existingSessionFor(...)` |  |
| 106-111 | package | `void syncTabDirty(...)` |  |
| 113-115 | package | `void syncAllTabDirty(...)` |  |
| 117-123 | package | `String sessionSource(...)` |  |
| 125-128 | package | `String sessionSourceKey(...)` |  |
| 130-134 | package | `File sessionFile(...)` |  |
| 136-138 | package | `TextSessionRepository sessionStore(...)` |  |
| 140-208 | package | `void persistSession(...)` |  |
| 210-215 | package | `TextSessionRecord.Tab withContent(...)` |  |
| 217-229 | package | `void restoreSession(...)` |  |
| 231-269 | package | `TextSessionRecord readLegacySession(...)` |  |
| 271-314 | package | `void applySessionRecord(...)` |  |
| 321-359 | package | `void writeRecoveryCache(...)` | Failure-safe crash recovery: shut the session writer down, then stage the |
