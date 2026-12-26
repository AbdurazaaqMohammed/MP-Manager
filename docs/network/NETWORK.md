# Network features

Remote-protocol registry, HTTP file server, LAN transfer and SFTP client/server.
Consolidates NETWORK_PROTOCOLS.md, HTTP_FILE_SERVER.md, LAN_TRANSFER.md and SFTP.md.

## Protocol registry

`NetworkProtocolRegistry` holds one `NetworkProtocol` per supported scheme.
`NetworkProfile` delegates validation, connection and address normalization to the
registered implementation. Registration order is display order.

| Id | Class | Notes |
| --- | --- | --- |
| `webdav` | `WebDavNetworkProtocol` | HTTP(S) collection URL, optional basic auth |
| `smb` | `SmbNetworkProtocol` | SMB2/3, `smb://host/share`, optional port and domain |
| `sftp` | `SftpNetworkProtocol` | SSH, password or private key, optional host-key pin |

`NetworkConnectionsDialog` prepends its FTP tab (FTP has its own profile store).
Then it renders one tab per registered protocol.
Labels, address hints and the help line come from the descriptor.
A new protocol needs no new string plumbing unless it adds custom fields.

```java
public interface NetworkProtocol {
    String id();
    int labelRes();
    int addressHintRes();
    default int helpRes() { return 0; }
    default boolean supportsHostKeyPin() { return false; }
    void validate(NetworkProfile profile);       // throws IllegalArgumentException
    RemoteClient connect(NetworkProfile profile) throws IOException;
    String canonicalAddress(NetworkProfile profile);
}
```

- `validate` must not mutate the profile; `NetworkProfile.validate` adds the
  default-name fill afterwards.
- Use `canonicalAddress` for pin identity and duplicate detection. Keep it stable
  across equivalent inputs: case, default port, trailing slash. SMB and SFTP
  normalize host case and default ports; WebDAV adds the trailing slash.
- Register before the connection editor opens:
  `NetworkProtocolRegistry.register(new MyProtocol())`. Use a non-empty, unique id;
  a duplicate throws instead of shadowing a built-in. A `null` registration throws.
- `ids()` and `all()` return snapshots, so iterating while a plugin registers is
  safe. The generic editor form supplies name, address, username and password. A
  protocol that needs extra inputs (bucket, region, tunnel target) still needs
  editor work. Validation, dispatch and storage already accept it.

Tests: `NetworkProtocolRegistryTest` (16) covers built-in order, labels/hints/help,
pin support flags, unknown ids, WebDAV credential rejection. It also covers SMB
share validation and port normalization, SFTP username/password/key rules plus
canonical host lowering. It also covers custom registration dispatch, duplicate
rejection, blank ids, and the unchanged unknown-protocol error.

Live SMB test: set `MP_TEST_SMB_HOST` to run `SmbClientIntegrationTest` against a
real share. Optional variables: `MP_TEST_SMB_PORT` (default `445`),
`MP_TEST_SMB_SHARE`, `MP_TEST_SMB_USER`. Also `MP_TEST_SMB_PASSWORD` and
`MP_TEST_SMB_DOMAIN`. Serve a disposable loopback share with
`python tools/test-network-smb.py` (requires impacket). Without a host, the live
test reports as skipped.

## HTTP file server

The HTTP file server exposes one folder to a web browser on the same network.
Visitors can list folders and download files. Upload, replacement, deletion and
folder creation require explicitly enabling **Allow uploads, replacements,
deletions and new folders** before starting. The implementation uses the JDK's
own sockets and streams. It adds no library, no native component and no Gradle
dependency.

Open **Tools Hub → HTTP file server** and set:

- **Port** — default `8090`; any free port from 1024 to 65535.
- **Shared folder** — the folder that becomes `/` for visitors. The default is the
  app-specific `HttpShared` folder. **Choose folder** opens the in-app picker for
  any readable folder, such as `/storage/emulated/0/Download`.
- **PIN** — 4 to 12 digits, randomly generated on first open. Visitors must enter
  it before any listing or download is served. **Copy PIN** copies it; **New PIN**
  replaces it while the server is stopped, effective on the next start.
- **Allow uploads, replacements, deletions and new folders** — unchecked by default
  and not saved to preferences. The running mode appears in the app, notification
  and browser listing. Stop the server before changing its mode.

Start the server with the button. It runs in a foreground service with a
notification **Stop** action and survives the app being backgrounded. The screen
shows the LAN address; tap it to copy it, open it in a browser, and enter the PIN.

### Routes

| Request | Result |
| --- | --- |
| `GET /` | Login form, or the root listing when `?pin=` is valid |
| `GET /b?p=<path>&pin=<pin>` | Folder listing |
| `GET /f?p=<path>&pin=<pin>` | File download as an attachment |
| `HEAD` on either route | Same headers, no body |
| `Range: bytes=...` on `/f` | Single-range `206 Partial Content` for media and resume |
| `PUT /f?p=<path>&pin=<pin>` | Write the body to the file; `201 Created` or `204 No Content` |
| `DELETE /f?p=<path>&pin=<pin>` | Remove a file; `204 No Content` |
| `DELETE /b?p=<path>&pin=<pin>` | Remove an empty folder; `204 No Content` |
| `MKCOL /b?p=<path>&pin=<pin>` | Create one folder; `201 Created` |

Paths are relative to the configured root. A `/` prefix is accepted and ignored.
So `/f?p=/Download/file.txt` and `/f?p=Download/file.txt` mean the same entry.
Invalid paths return `404` rather than disclosing whether a file outside the root
exists.

Write rules:

- In the default read-only mode, the server rejects every authenticated write
  request with `403` before reading its body. It also sends `Allow: GET, HEAD`.
  The affected requests are `PUT`, `DELETE` and `MKCOL`.
- `PUT` requires `Content-Length`; chunked bodies get `411`. Bodies above 2 GiB get
  `413`. The parent folder must already exist (`409` otherwise).
- `PUT` exclusively creates a unique `.upload-*.tmp` sibling and hides active
  staging files from listings and file routes. Replace atomically only after every
  declared byte arrived, so a dropped transfer never truncates the existing file.
  Return `204` for a replace and `201` for a new file. Fail an unsupported atomic
  move without a delete/copy fallback, preserving the previous destination bytes.
- Stop closes the listener and all active/queued connections. Filesystem commits
  (`PUT`, `DELETE`, `MKCOL`) share the Stop lock; once Stop wins that lock, no later
  write can commit. Interrupted uploads remove only their own staging files.
- Refuse an upload with `507` when the volume lacks the body size plus 64 MiB of headroom.
- `DELETE` refuses the shared root (`400`) and non-empty folders (`409`).
- `MKCOL` creates exactly one level; a missing parent is `409`, an existing path is `405`.

### How access is controlled

- Every request must carry the configured PIN. The login form submits it as the
  `pin` query parameter; listing and download links carry it forward.
- Resolve the request path with `File.getCanonicalFile()` and require it to remain
  inside the canonical root. Reject `..` segments, encoded traversal (`%2e%2e`), and
  symbolic links that point outside the root. Run the same check for every write
  and delete target.
- Other methods get `405` with an `Allow` header reflecting the configured mode.
  The mode is `GET, HEAD` by default, or `GET, HEAD, PUT, DELETE, MKCOL` when
  writable.
- Writes re-check the target after resolving. The root itself cannot be replaced or
  deleted, and a folder cannot be overwritten by `PUT`.
- Cap request lines at 8 KiB and combined headers at 32 KiB. Time out socket reads
  after 15 seconds. Cap admission at six active plus six queued connections, with a
  bounded executor queue; close excess accepted sockets immediately.
- Escape listings and cap them at 2000 entries. Generate formatted sizes and MIME
  types locally.
- Responses set `X-Content-Type-Options: nosniff`, `Cache-Control: no-store`,
  `Referrer-Policy: no-referrer`, and `Connection: close`.
- Serve all shared files, including HTML/SVG and extensionless documents, with
  `Content-Disposition: attachment` and an encoded filename. Also set CSP `sandbox;
  default-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`
  on GET, HEAD and range responses. Only generated login/listing pages render in
  the privileged origin.

The PIN is a shared secret, not an account system. It is stored in the app's
private preferences and appears in request URLs. Run the server only on a trusted
network and stop it when finished. The transport is plain HTTP; there is no TLS
listener and no per-user session.

### Verification

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.feature.httpserv.FileHttpServerTest" --console=plain
```

The focused host tests cover the whole request path against a real loopback
listener. The covered path includes listings, escaping, PIN rejection, exact
downloads, `HEAD`, traversal and symlink escape, method rejection, and ranges.
It also covers missing files, configuration validation, the write slice and its
refusals, concurrent staging, dropped uploads, and Stop-during-transfer races.
An optional host browser probe checks real
downloads, attachment and sandbox headers, and absence of script execution or
secret exfiltration. The probe is `FileHttpServerBrowserFixture` plus
`app/src/test/browser/http-file-server.cjs` under Playwright/Chromium.

Device probe with the server rooted at `/sdcard/httptest` and writes enabled:

```powershell
adb forward tcp:18099 tcp:8099
curl.exe -i -X PUT --data-binary "first-write" "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -i -X PUT --data-binary "second-write-longer" "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -X DELETE "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -i -X MKCOL "http://127.0.0.1:18099/b?p=/made-dir&pin=<pin>"
curl.exe -X DELETE "http://127.0.0.1:18099/b?p=/made-dir&pin=<pin>"
adb forward --remove tcp:18099
```

Expected results: PUT returns `201` for a new file and `204` for a replace. Wrong
PIN returns `401`. Traversal returns `404`. Missing parent returns `409`.
Non-empty folder delete returns `409`. Root delete returns `400`. MKCOL returns
`201`/`405`/`409`.

### Limits and follow-ups

The server speaks plain HTTP/1.1 with a shared PIN and no session cookie. Next
additions, in order: browser upload/delete UI, a session cookie, and optional
TLS with a self-signed certificate. Further additions: ZIP download of a folder,
and WebDAV methods over the same routing layer.

### Files

- `feature/httpserv/FileHttpServer.java` — listener, request parsing, auth,
  listing, download, ranges, MIME, escaping, PUT/DELETE/MKCOL.
- `feature/httpserv/HttpServerConfig.java` — validated port, PIN, root, writable opt-in.
- `feature/httpserv/HttpFileServerService.java` — foreground service, notification stop.
- `feature/httpserv/HttpFileServerActivity.java` — configuration screen.
- `feature/httpserv/FileHttpServerTest.java` — loopback request/socket regression fixtures.
- `feature/httpserv/FileHttpServerBrowserFixture.java` (test source) and
  `app/src/test/browser/http-file-server.cjs` — optional real-browser boundary probe.

## LAN transfer

`LanTransferFiles` serves both incoming uploads and client downloads. Each
operation creates its own exclusive random staging file in the destination
filesystem. Peer names such as `report.part` never identify another transfer's
staging file. Publish a complete payload with a hard link that fails if the
requested destination already exists. Collisions retry the existing `name (1).ext`
naming convention. There is no destination deletion or overwrite retry. The client
returns the actual committed file for the saved-path message.

On filesystems that prohibit hard links, publication falls back to a copy of the
completed staging file. This includes some emulated external storage. The copy
goes through an exclusive `CREATE_NEW` output stream. This still preserves every existing
destination and concurrent winner; remove the newly created destination on a copy
failure. Neither path promises power-loss durability. The NIO desugaring dependency
supplies APIs below 26.

Close and remove all staging files on normal failure, cancellation, and success.
Downloads check two sizes before publication: the HTTP content length (when
present) and the share listing's expected size. A missing HTTP length does not
disable the latter check. Truncated uploads never publish their staging file.

### Local network permission

Android enforces `ACCESS_LOCAL_NETWORK` starting with **Android 17 / API 37 for
target SDK 37 or later**. The app declares this permission and targets 37. Check
the actual `Build.VERSION.SDK_INT` and application target; request the permission
only when both meet that boundary. Do not substitute Android 16's deprecated
opt-in `NEARBY_WIFI_DEVICES` guidance for it.

Pass receive, discovery, peer queries, browsing, sending, and downloading through
the permission check. A grant resumes the pending user action once. Denial resets
receive controls, shows the shared feedback component, and starts no network work.
Recheck active receive/discovery sessions after settings changes and close them
when access is revoked.

### Receiver lifecycle and bounded admission

The activity owns a receiver before submitting its startup task. Destruction closes
that receiver even if startup is queued or the main-thread callback is later
dropped. Server close is terminal. A queued task cannot reopen a closed instance,
and stale startup callbacks cannot advertise a replacement receiver. Socket
admission and close share ownership synchronization so an accepted socket cannot
escape destruction's close pass.

The receiver uses four worker threads and an `ArrayBlockingQueue` with capacity
four. `ThreadPoolExecutor.AbortPolicy` rejects excess requests; the acceptor closes
those sockets immediately. At most eight connections are retained as active or
queued work. The other retained sockets are one transient acceptor socket and the
OS listen backlog. Time
spent queued consumes the initial 30-second read timeout; an expired queued
connection is closed before its request is processed.

Close first marks the receiver stopped and closes the listener. Then it removes
queued tasks with `shutdownNow()` before closing all tracked active and queued
sockets. Tasks that race shutdown check the stopped state before reading.
Incomplete uploads clean their exclusive staging files. Queued uploads do not
execute. Active downloads lose their socket so a blocked writer can exit. Close
never waits on a peer or joins workers on the UI thread. The terminal-close rule
also covers startup tasks which have not yet executed. An obsolete startup cannot
bind over or close a newer receiver belonging to the same screen.

### Discovery

Every discovery starts a three-second completion deadline, including when NSD
reports zero peers. Completion stops the registration and displays `No devices
found` for an empty result. Errors stop discovery and cancel its deadline. Each
discovery has a generation; callbacks from completed, failed, or replaced sessions
cannot mutate the current screen. Explicit cancellation clears its searching
status.

### Tests

LAN unit sources cover: `report.part` then `report` naming, simultaneous
incomplete requests with distinct payloads, and truncated uploads. The truncated
upload case preserves the prior base/part files. They also cover close before
queued startup and saturation/rejection/recovery. They also cover Stop closing active uploads
without publication and Stop interrupting a blocked download. They also cover
concurrent downloads retaining both originals, cancellation cleanup, and
exclusive-copy fallback collision behaviour. They also cover
truncated/unframed/listing-size-mismatched responses. A final area is
device/target permission boundaries 23/36/37/38.
Instrumentation covers denied receive/discover/browse/send, grant resuming
discovery and receive once, destroy before queued startup, and resume
revocation. It also covers zero peers with late results and synchronous
error/retry generation.
Receiver lifecycle tests bind real sockets and verify that the listening port is
released. They do not claim system permission-dialog or mDNS acceptance.

## SFTP

Open **Remote connections → SFTP**, and enter `sftp://server` (or
`sftp://server:2222` for a custom port). Then enter the username and choose the
authentication method: password or private key. Port 22 is the default. Browsing starts in the account's
home directory; the address does not accept a remote path.

For **private key** authentication, choose **Sign-in method → Private key** and tap
**Choose private key file**. Select a `.key` or extensionless OpenSSH/PEM key
through the system file picker. The display name comes from the file. An optional
passphrase unlocks encrypted keys. The key is deciphered locally and only the
public-key handshake is sent; this mode never falls back to password
authentication. Saved connections keep key contents in the same encrypted device
storage as passwords.

Browse, create folders, copy files to and from the server, rename entries, and
delete files or folders. Opening a file downloads a local copy; copy it back
explicitly to send edits. Refuse existing destinations when checked. Uploads use a
temporary sibling file and publish only after transfer. Servers with the OpenSSH
hard-link extension also refuse destinations created concurrently during
publication. On other servers, a client can win between the final check and rename.
Symbolic links are not supported. The connection's root cannot be renamed or
deleted.

Select **Save connection** to retain the connection in encrypted device storage,
and optionally pin it to the sidebar.

### Hosting an SFTP server

Open the sidebar **FTP Server** dialog. Choose **SFTP (SSH)** in the Security
dropdown. Set an available port, a username, and a password of at least 12
characters, and start the server. Like FTP and FTPS it shares device storage; the
first start warns before exposing all shared storage. The dialog's Stop button and
the server's own notification stop it. Tapping the notification opens a dedicated
screen with the `sftp://address:port`, live status and security notes.

The shared folder is the remote root; clients cannot browse above it. Symbolic
links are not followed or created. The host key is kept in app-private storage so
it remains stable between starts.

The server stays running in a foreground service until stopped in the app or from
its notification. Passwords are not saved in preferences. Anyone who can reach the
phone and knows the credentials can read and change files below the selected
folder. Use a strong password and enable it only on a trusted network. The server
accepts password authentication only, provides no shell or port forwarding, and
limits failed authentication requests.

### Server identity

The optional host-key field accepts an OpenSSH `SHA256:…` fingerprint or an
`MD5:aa:bb:…` fingerprint. Get the fingerprint from the server administrator
through a trusted channel to verify the server on the first connection. If the
field is empty, the first successful connection trusts the presented key and
records its SHA-256 fingerprint. Saved connections retain the learned key and
refuse a changed key; unsaved connections retain it only for that connection. To
reset a saved key after a legitimate server key change, load the saved profile.
Then clear or replace the host-key field, and save it. Editing the server or account
clears the old key unless you explicitly supply a new fingerprint.

### Verification

```powershell
.\gradlew.bat :app:testLiteDebugUnitTest --tests 'io.github.abdurazaaqmohammed.feature.files.network.*' --console=plain
```

The live SFTP test is optional and requires a disposable test account with a
writable home directory. It creates a unique `mp-sftp-test-…` directory, checks
transfers, listing, rename, conflict refusal, and recursive deletion. It also
checks pinned reconnect and rejection of an incorrect host key. Then it removes
its directory. It never
intentionally modifies existing server files. Set `MP_TEST_SFTP_HOST`,
`MP_TEST_SFTP_USER`, and `MP_TEST_SFTP_PASSWORD` before running. Optional variables
are `MP_TEST_SFTP_PORT` (default `22`) and `MP_TEST_SFTP_FINGERPRINT` (empty uses
trust on first use). Without a host, the live test reports as skipped.

The embedded server also has Android instrumentation tests for its actual crypto,
filesystem providers, and foreground-service lifecycle:

```powershell
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.package=io.github.abdurazaaqmohammed.feature.files.network' --console=plain
```

For a host-to-emulator transfer check, start the server from **Tools → SFTP
server**. Forward its port with `adb forward tcp:22222 tcp:2222`. Then run the
optional live test above with these settings. Set `MP_TEST_SFTP_HOST=127.0.0.1`
and `MP_TEST_SFTP_PORT=22222`. Enter the credentials in the app. Stop the server
and remove the forward with `adb forward --remove tcp:22222` after testing.
