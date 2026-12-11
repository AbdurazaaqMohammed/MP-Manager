# HTTP file server

The HTTP file server exposes one folder to a web browser on the same network.
It is read-only: visitors can list folders and download or stream files, and
cannot write, rename, or delete anything. The implementation uses the JDK's
own sockets and streams, so it adds no library, no native component, and no
Gradle dependency.

Open **Tools → HTTP file server** (it also ships in the **Tools** sidebar
section) and set:

- **Port** — default `8090`; any free port from 1024 to 65535.
- **Shared folder** — the folder that becomes `/` for visitors. The default is
  the app-specific `HttpShared` folder; point it at a real folder such as
  `/storage/emulated/0/Download` to share downloads.
- **PIN** — 4 to 12 digits. A random PIN is generated the first time the screen
  opens. Visitors must enter it before any listing or download is served.

Start the server with the button. It runs in a foreground service, shows a
notification with a **Stop** action, and survives the app being backgrounded.
When it is running, the screen shows the LAN address. Tap the address to copy
it, open it in a browser, and enter the PIN.

## Routes

| Request | Result |
| --- | --- |
| `GET /` | Login form, or the root listing when `?pin=` is valid |
| `GET /b?p=<path>&pin=<pin>` | Folder listing |
| `GET /f?p=<path>&pin=<pin>` | File download (inline MIME type) |
| `HEAD` on either route | Same headers, no body |
| `Range: bytes=...` on `/f` | Single-range `206 Partial Content` for media and resume |

Paths are relative to the configured root. A `/` prefix is accepted and
ignored, so `/f?p=/Download/file.txt` and `/f?p=Download/file.txt` mean the
same entry. Invalid paths return `404` rather than disclosing whether a file
outside the root exists.

## How access is controlled

- Every request must carry the configured PIN. The login form submits it as the
  `pin` query parameter; listing and download links carry it forward.
- The request path is resolved with `File.getCanonicalFile()` and must remain
  inside the canonical root. `..` segments, encoded traversal (`%2e%2e`), and
  symbolic links that point outside the root are rejected.
- Only `GET` and `HEAD` are implemented. Other methods get `405` with
  `Allow: GET, HEAD`; there is no upload or mutation route to reach.
- Request lines are capped at 8 KiB and the combined headers at 32 KiB.
  Socket reads time out after 15 seconds, and the worker pool is fixed at six
  threads, so a stalled or oversized request cannot consume the process.
- Listings are HTML-escaped and capped at 2000 entries. Formatted sizes and
  MIME types are generated locally.
- Responses set `X-Content-Type-Options: nosniff`, `Cache-Control: no-store`,
  and `Connection: close`.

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

The suite covers root and subfolder listings, HTML escaping, PIN form and
wrong-PIN rejection, exact download bytes, spaces and ampersands in names,
`HEAD`, traversal and symlink escape, method rejection, suffix and open-ended
ranges, unsatisfiable ranges, missing files, and configuration validation.

Emulator check with the server rooted at `/sdcard/Download/httpbench`:

```powershell
adb forward tcp:18090 tcp:8090
curl.exe -i "http://127.0.0.1:18090/"
curl.exe "http://127.0.0.1:18090/?pin=<pin>"
curl.exe -i -H "Range: bytes=0-4" "http://127.0.0.1:18090/f?p=hello.txt&pin=<pin>"
adb forward --remove tcp:18090
```

Observed on API 35: no-PIN request returned `401` with the form, listing and
download returned the expected files, `HEAD` returned correct length without a
body, `Range` returned `206`, wrong PIN `401`, traversal `404`, `POST` `405`,
an empty file downloaded with length `0`, and both the activity button and the
notification **Stop** action removed the listener and foreground service.

## Limits and follow-ups

This first slice is intentionally read-only and has no archive browsing. The
next useful additions, in order:

1. Upload/delete with the same canonical-path guard and explicit confirmation.
2. A session cookie so the PIN does not stay in the address bar.
3. Optional TLS with a generated self-signed certificate.
4. ZIP download of a selected folder.
5. WebDAV methods over the same routing layer for native file-manager mounts.

## Files

- `feature/httpserv/FileHttpServer.java` — listener, request parsing, auth,
  listing, download, ranges, MIME, escaping.
- `feature/httpserv/HttpServerConfig.java` — validated port, PIN, root.
- `feature/httpserv/HttpFileServerService.java` — foreground service and
  notification stop action.
- `feature/httpserv/HttpFileServerActivity.java` — configuration screen.
- `res/layout/activity_http_file_server.xml` — screen layout.
- `feature/httpserv/FileHttpServerTest.java` — 16 loopback tests.
