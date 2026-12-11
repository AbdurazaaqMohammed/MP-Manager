# LAN transfer review fixes — PR #203

This local review branch integrates PR #203 (`7726be9e68214629ba55db994c5cbd6c3c58fa89`)
and repairs its explicit findings in the root checkout's `docs/PR_REVIEW_2026-12-11.md`.
It retains the existing transfer protocol, PIN, share picker, shared dialog/field/feedback
components, and screen layout.

## Storage

`LanTransferFiles` serves both incoming uploads and client downloads. Each operation
creates its own exclusive random staging file in the destination filesystem. Peer names
such as `report.part` never identify another transfer's staging file. A complete payload
is published with a hard link that fails if the requested destination already exists;
collisions retry the existing `name (1).ext` naming convention. There is no destination
deletion or overwrite retry. The client returns the actual committed file, which the
activity uses in its saved-path message.

On filesystems that prohibit hard links (including some emulated external storage),
publication falls back to an exclusive `CREATE_NEW` output stream and a copy of the
completed staging file. This still preserves every existing destination and concurrent
winner. Its newly created destination can be visible during that final copy; it is
removed on a copy failure. Neither this fallback nor the hard-link path promises
power-loss durability. The existing NIO desugaring dependency supplies APIs below 26;
older Android and external-storage behavior remain runtime validation items.

All staging files are closed and removed on normal failure, cancellation, and success.
Downloads check both the HTTP content length (when present) and the share listing's
expected size before publication. A missing HTTP length does not disable the latter
check. Truncated uploads never publish their staging file.

## Permission and ownership

The [current Android guidance](https://developer.android.com/privacy-and-security/local-network-permission),
consulted on 2026-12-11, enforces `ACCESS_LOCAL_NETWORK` starting with **Android 17 /
API 37 for target SDK 37 or later**. The app already declares this permission and
targets 37. The screen checks the actual `Build.VERSION.SDK_INT` and application target;
it requests this permission only when both meet that boundary. Android 16's deprecated
opt-in `NEARBY_WIFI_DEVICES` guidance is not substituted for it.

Receive, discovery, peer queries, browsing, sending, and downloading pass through the
permission check. A grant resumes the pending user action once. Denial resets receive
controls, shows the existing shared feedback component, and starts no network work.
Resume rechecks active receive/discovery sessions after settings changes and closes them
when access has been revoked. The system can also block an in-flight client request if
permission is revoked while it is running; that request reports through its existing
error path.

The activity owns a receiver before submitting its startup task. Destruction closes
that receiver even if startup is queued or the main-thread callback is later dropped.
Server close is terminal: a queued task cannot reopen a closed instance. Stale startup
callbacks cannot advertise a replacement receiver. Socket admission and close share
ownership synchronization so an accepted socket cannot escape destruction's close pass.

## Bounded admission and Stop

The receiver uses the existing four worker threads and an `ArrayBlockingQueue` with
capacity four. `ThreadPoolExecutor.AbortPolicy` rejects excess requests; the acceptor
closes those sockets immediately, without blocking on a queue slot or processing the
request itself. At most eight connections are retained as active or queued work, plus
one socket transiently handled by the single acceptor and the OS listen backlog.
Time spent queued consumes the initial 30-second read timeout; an expired queued
connection is closed before its request is processed.

Close first marks the receiver stopped and closes the listener, then removes queued
tasks with `shutdownNow()` before closing all tracked active and queued sockets. Tasks
that race shutdown check the stopped state before reading. Incomplete uploads clean
their exclusive staging files, queued uploads do not execute, and active downloads
lose their socket so a blocked writer can exit. Close does not wait on a peer or join
workers on the UI thread. The existing terminal-close rule also covers startup tasks
which have not yet executed; an obsolete startup cannot bind over or close a newer
receiver belonging to the same screen.

## Discovery

Every discovery starts a three-second completion deadline, including when NSD reports
zero peers. Completion stops the registration and displays `No devices found` for an
empty result. Errors stop discovery and cancel its deadline. Each discovery has a
generation; callbacks from completed, failed, or replaced sessions cannot mutate the
current screen. Explicit cancellation clears its searching status.

## Test sources and execution status

Added **17 unit tests**, bringing the LAN unit source inventory to **27**, and **9
instrumentation tests**. These are source inventories, not executed test counts.

| Test source | Coverage |
| --- | --- |
| `LanTransferServerTest` (17 total, 7 added) | `report.part` then `report`, simultaneous incomplete requests with the same name and distinct payloads, truncated upload preserving prior base/part files, close before queued startup, saturation/rejection/recovery, Stop closing active uploads plus complete queued uploads without publication, Stop interrupting a blocked download; retains 10 original protocol tests |
| `LanTransferClientTest` (6 added) | Sequential base/part names; concurrent downloads retaining both originals and exact distinct results; truncated, unframed, and listing-size-mismatched responses; cancellation cleanup |
| `LanTransferFilesTest` (2 added) | Exclusive-copy fallback retains its winner on collision and deletes only its newly created destination on failure |
| `LanTransferPermissionTest` (2 added) | Device/target boundaries 23, 36, 37, 38 and explicit target-37 grant/deny through the production permission decision function |
| `LanTransferActivityInstrumentedTest` (9 added) | Denied receive/discover/browse/send, grant resumes discovery and receive once, destroy before queued startup, destroy after socket startup before its posted UI callback, Stop before queued startup followed by a newer receiver, resume revocation, zero peers with late results, synchronous error and retry generation |

Instrumentation requires the isolated `.editorregression` package. Package-private
dependencies control permission decisions, receiver task scheduling, NSD callbacks,
and the discovery deadline; production defaults use the platform permission launcher,
shared IO executor, actual NSD, and the three-second deadline. Receiver lifecycle tests
bind real sockets and verify that the listening port is released. They do not claim
system permission-dialog or mDNS implementation acceptance.

The controlled permission tests assert the actual app target is 37, simulate device
API 37, and feed granted/denied state through the same `LanTransferPermission.hasAccess`
function that production uses with the actual device SDK and `checkSelfPermission`.
This makes target-37 screen behavior testable on older available hardware without
pretending that its OS enforces Android 17's permission. API-37 hardware evidence is
absent from this handoff; platform prompt/enforcement acceptance remains pending.

**Validation owner: parent orchestrator.** This subagent ran only source/static Git
checks. No Gradle task, JUnit suite, device command, push, or GitHub merge was run.
The parent must compile and execute these tests, exercise actual API-37 grant/deny and
revocation, and check actual NSD plus storage on supported Android versions. The
protocol's plain-HTTP transport is unchanged. The unique staging and conflict-safe
client/server publication fixes remain intact in this follow-up.
