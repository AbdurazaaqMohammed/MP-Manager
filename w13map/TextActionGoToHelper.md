# TextActionGoToHelper — 155L  (sha c01397b358d6)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/TextActionGoToHelper.java` · 成员 11 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 18-18 | public | `static final int MAX_DESCRIPTOR_SCAN(...)` |  |
| 20-21 | private | `static final Pattern TYPE_DESCRIPTOR(...)` |  |
| 22-23 | private | `static final Pattern INVOKE_SIGNATURE(...)` |  |
| 24-24 | private | `static final Pattern LABEL_DECLARATION(...)` |  |
| 25-25 | private | `static final Pattern GETTER_OR_SETTER(...)` |  |
| 26-26 | private | `static final Pattern INVOKE_LINE(...)` |  |
| 28-29 | package | `private TextActionGoToHelper(...)` |  |
| 35-67 | public | `static String resolveGoToTarget(...)` | Resolves the jump / trace target for the active cursor or selection according to {@code capability}. |
| 69-91 | public | `static String extractSmaliDescriptorOrMember(...)` |  |
| 93-117 | public | `static String extractStringLiteral(...)` |  |
| 119-154 | public | `static String extractSmaliLabel(...)` |  |
