# HTTP file server

The HTTP file server exposes one folder to a web browser on the same network.
Visitors can list folders and download files. Upload, replacement, deletion
and folder creation require explicitly enabling **Allow uploads, replacements,
deletions and new folders** before starting. The implementation uses the JDK's
own sockets and streams, so it adds no library, no native component, and no
Gradle dependency.

Open **Tools → HTTP file server** (it also ships in the **Tools** sidebar
section) and set:

- **Port** — default `8090`; any free port from 1024 to 65535.
- **Shared folder** — the folder that becomes `/` for visitors. The default is
  the app-specific `HttpShared` folder; **Choose folder** opens the in-app
  picker to select any readable folder, such as `/storage/emulated/0/Download`,
  without typing the path.
- **PIN** — 4 to 12 digits. A random PIN is generated the first time the screen
  opens. Visitors must enter it before any listing or download is served.
  **Copy PIN** places the current PIN on the clipboard. While the server is
  stopped, **New PIN** generates a replacement that takes effect on the next
  start.
- **Allow uploads, replacements, deletions and new folders** — unchecked by
  default and not saved to preferences. The running mode appears in the app,
  notification and browser listing. Stop the server before changing its mode.

Start the server with the button. It runs in a foreground service, shows a
notification with a **Stop** action, and survives the app being backgrounded.
When it is running, the screen shows the LAN address. Tap the address to copy
it, open it in a browser, and enter the PIN.

## Routes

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

Paths are relative to the configured root. A `/` prefix is accepted and
ignored, so `/f?p=/Download/file.txt` and `/f?p=Download/file.txt` mean the
same entry. Invalid paths return `404` rather than disclosing whether a file
outside the root exists.

Write rules:

- In the default read-only mode every authenticated `PUT`, `DELETE` and `MKCOL`
  is rejected with `403` and `Allow: GET, HEAD`, before reading its body.
- `PUT` requires `Content-Length`; chunked bodies get `411`. Bodies above
  2 GiB get `413`. The parent folder must already exist (`409` otherwise).
- `PUT` exclusively creates a unique `.upload-*.tmp` sibling. Active staging
  files are hidden from listings and inaccessible through file routes. An
  atomic replacement occurs only after every declared byte arrived, so a dropped transfer never truncates the
  existing file. Replacing an existing file keeps the same path and returns
  `204`; a new file returns `201`. Unsupported atomic moves fail without a
  delete/copy fallback, preserving the previous destination bytes.
- Stop closes the listener and all active/queued connections. Filesystem commits
  (`PUT`, `DELETE`, `MKCOL`) share the Stop lock; once Stop wins that lock, no
  later write can commit. Interrupted uploads remove only their own staging files.
- An upload is refused with `507` when the volume does not have the body size
  plus 64 MiB of headroom.
- `DELETE` refuses the shared root (`400`) and non-empty folders (`409`).
- `MKCOL` creates exactly one level; a missing parent is `409`, an existing
  path is `405`.

## How access is controlled

- Every request must carry the configured PIN. The login form submits it as the
  `pin` query parameter; listing and download links carry it forward.
- The request path is resolved with `File.getCanonicalFile()` and must remain
  inside the canonical root. `..` segments, encoded traversal (`%2e%2e`), and
  symbolic links that point outside the root are rejected. The same check runs
  for every write and delete target.
- Other methods get `405` with an `Allow` header reflecting the configured mode:
  `GET, HEAD` by default, or `GET, HEAD, PUT, DELETE, MKCOL` when writable.
- Writes re-check the target after resolving: the root itself cannot be
  replaced or deleted, and a folder cannot be overwritten by `PUT`.
- Request lines are capped at 8 KiB and the combined headers at 32 KiB.
  Socket reads time out after 15 seconds. Admission is capped at six active plus
  six queued connections, with a bounded executor queue; excess accepted sockets
  are closed immediately. Every admitted socket is tracked before submission.
- Listings are HTML-escaped and capped at 2000 entries. Formatted sizes and
  MIME types are generated locally.
- Responses set `X-Content-Type-Options: nosniff`, `Cache-Control: no-store`,
  `Referrer-Policy: no-referrer`, and `Connection: close`.
- All shared files, including HTML/SVG and extensionless documents, use
  `Content-Disposition: attachment` with an encoded filename. GET, HEAD and
  range responses also set CSP `sandbox; default-src 'none'; base-uri 'none';
  form-action 'none'; frame-ancestors 'none'`. Only generated login/listing pages
  render in the privileged server origin.

The PIN is a shared secret, not an account system. It is stored in the app's
private preferences so the screen can show it again, and it appears in request
URLs. Run the server only on a trusted network and stop it when finished. The
transport is plain HTTP; there is no TLS listener and no per-user session.

## Verification

Focused host tests cover the whole request path against a real loopback
listener:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.feature.httpserv.FileHttpServerTest" --console=plain
```

The source fixtures cover root and subfolder listings, HTML escaping, PIN form and
wrong-PIN rejection, exact download bytes, spaces and ampersands in names,
`HEAD`, traversal and symlink escape, method rejection, suffix and open-ended
ranges, unsatisfiable ranges, missing files, configuration validation, and the
write slice: PUT create/replace, traversal, missing parent, missing or chunked
length, oversize body, root refusal, PIN refusal, DELETE file/folder/empty/
non-empty/root/missing, and MKCOL create/exists/missing-parent/wrong-route.
Added regression fixtures cover read-only method/Allow/listing behavior, unique
concurrent staging, dropped/truncated uploads preserving prior and sibling files,
active document GET/HEAD/range headers, saturation, Stop during upload/download,
queued writes at Stop, and a completed-body race where Stop wins before commit.
Execution of this repair's tests and browser probe belongs to the parent
validation owner; their presence does not claim a passing run.

### Host browser fixture (no Android or Gradle dependency)

Compile only the dependency-free server/config and the synthetic test fixture
to a temporary directory, then run it in one terminal:

```powershell
$httpFixtureClasses = Join-Path $env:TEMP 'opencode\http-server-browser-classes'
New-Item -ItemType Directory -Force -Path $httpFixtureClasses | Out-Null
$httpServerSources = 'app/src/main/java/io/github/abdurazaaqmohammed/feature/httpserv'
$httpServerTests = 'app/src/test/java/io/github/abdurazaaqmohammed/feature/httpserv'
javac -d "$httpFixtureClasses" "$httpServerSources/HttpServerConfig.java" "$httpServerSources/FileHttpServer.java" "$httpServerTests/FileHttpServerBrowserFixture.java"
java -cp "$httpFixtureClasses" io.github.abdurazaaqmohammed.feature.httpserv.FileHttpServerBrowserFixture
```

The fixture prints `BASE_URL=http://127.0.0.1:<port>` and serves only generated
malicious HTML/SVG plus a synthetic secret, in read-only mode. Stop it with
Ctrl+C to close sockets and delete its temporary files. It is test source and
introduces no production endpoint.

In a second terminal, use the installed Playwright/Chromium paths and printed
BASE_URL. The available Playwright package in this workspace is:

```powershell
$env:PLAYWRIGHT_CORE_PATH = 'C:/Users/zaqas/AppData/Local/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright-core'
# Set CHROMIUM_EXECUTABLE_PATH only if Playwright does not find installed Chromium.
node app/src/test/browser/http-file-server.cjs 'http://127.0.0.1:<port>'
```

The probe checks actual downloads of both malicious documents, their suggested
filenames, GET/HEAD/range attachment and sandbox headers, and absence of script
execution or browser requests for the synthetic secret/exfiltration route.

Optional emulator check with the server rooted at `/sdcard/httptest` and
**Allow uploads, replacements, deletions and new folders** explicitly enabled:

```powershell
adb forward tcp:18099 tcp:8099
curl.exe -i -X PUT --data-binary "first-write" "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -i -X PUT --data-binary "second-write-longer" "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -X DELETE "http://127.0.0.1:18099/f?p=/up1.txt&pin=<pin>"
curl.exe -i -X MKCOL "http://127.0.0.1:18099/b?p=/made-dir&pin=<pin>"
curl.exe -X DELETE "http://127.0.0.1:18099/b?p=/made-dir&pin=<pin>"
adb forward --remove tcp:18099
```

The upstream PR reported on API 35: PUT returned `201` for a new file and `204` for a replace,
and the device file held the second body; wrong PIN `401`, traversal `404`,
missing parent `409`, non-empty folder delete `409`, root delete `400`, and
MKCOL `201`/`405`/`409` for create/existing/missing-parent. Listing the root
after cleanup returned `200` with an empty directory. That evidence predates this
repair; no repaired-branch device acceptance is claimed here.

## Limits and follow-ups

The server speaks plain HTTP/1.1 with a shared PIN and no session cookie, and
the browser UI still only browses and downloads. The next useful additions, in
order:

1. A browser upload/delete UI on top of the existing routes, with confirmation.
2. A session cookie so the PIN does not stay in the address bar.
3. Optional TLS with a generated self-signed certificate.
4. ZIP download of a selected folder.
5. WebDAV methods over the same routing layer for native file-manager mounts.

## Files

- `feature/httpserv/FileHttpServer.java` — listener, request parsing, auth,
  listing, download, ranges, MIME, escaping, PUT/DELETE/MKCOL.
- `feature/httpserv/HttpServerConfig.java` — validated port, PIN, root and writable opt-in.
- `feature/httpserv/HttpFileServerService.java` — foreground service and
  notification stop action.
- `feature/httpserv/HttpFileServerActivity.java` — configuration screen.
- `res/layout/activity_http_file_server.xml` — screen layout.
- `feature/httpserv/FileHttpServerTest.java` — focused loopback request/socket regression fixtures.
- `feature/httpserv/FileHttpServerBrowserFixture.java` (test source) and
  `app/src/test/browser/http-file-server.cjs` — optional real-browser boundary probe.
