# SFTP connections

Open **Network connections → SFTP**, enter `sftp://server` (or
`sftp://server:2222` for a custom port), then enter the account's username and
choose the authentication method: a password, or a private key. Port 22 is the
default. Browsing starts in the account's home directory; the address does not
accept a remote path.

For **private key** authentication, open **Sign-in method → Private key** and
tap **Choose private key file** to select a `.key` or extensionless OpenSSH/PEM
private key through the system file picker. The key's display name is inferred
from the chosen file; there is no manual paste or label field. An optional
passphrase can be supplied for an encrypted key. The key is deciphered locally;
only the public-key handshake is sent to the server, and this mode does not fall
back to password authentication. Saved connections keep the key contents in the
same encrypted device storage as passwords.

You can browse, create folders, copy files to and from the server, rename entries,
and delete files or folders. Opening a file downloads a local copy; copy it back
explicitly to send edits to the server. Existing destinations are refused when
checked. Uploads use a temporary sibling file and publish only after transfer.
Servers with the OpenSSH hard-link extension also refuse destinations created
concurrently during publication. On other servers, another client creating the
same destination between the final check and rename can still be overwritten.
Renaming an existing entry has the same check-before-rename limitation.
Symbolic links are not supported. The connection's root cannot be renamed or
deleted.

Select **Save connection** to retain the connection in encrypted device storage,
and optionally pin it to the sidebar.

## Hosting an SFTP server

Open the sidebar **FTP Server** dialog and choose **SFTP (SSH)** in the Security
dropdown, then set an available port, a username, and a password of at least 12
characters, and start the server. Like the FTP and FTPS options, it shares
device storage; the first start warns before exposing all shared storage. While
it runs, the dialog's Stop button and the server's own notification stop it, and
tapping the notification opens a dedicated screen with the `sftp://address:port`,
the live status, and the security notes.

The shared folder is the remote root; clients cannot browse above it. Symbolic
links are not followed or created. The host key is kept in app-private storage
so it remains stable between starts.

The server stays running in a foreground service until stopped in the app or
from its notification. Passwords are not saved in preferences. Anyone who can
reach the phone and knows the credentials can read and change files below the
selected folder, so use a strong password and enable it only on a trusted
network. The server accepts password authentication only, provides no shell or
port forwarding, and limits failed authentication requests.

## Server identity

The optional host-key field accepts an OpenSSH `SHA256:…` fingerprint or an
`MD5:aa:bb:…` fingerprint. Get the fingerprint from the server administrator
through a trusted channel to verify the server on the first connection.

If the field is empty, the first successful connection trusts the presented key
and records its SHA-256 fingerprint. Saved connections retain the learned key;
subsequent connections refuse a changed key. Unsaved connections retain the key
only for that connection. To reset a saved key after verifying a legitimate
server key change, load the saved profile, clear or replace the host-key field,
and save it. Editing the server or account clears the old key unless you
explicitly supply a new fingerprint.

## Verification

Run the focused network tests from PowerShell:

```powershell
.\gradlew.bat :app:testLiteDebugUnitTest --tests 'io.github.abdurazaaqmohammed.feature.files.network.*' --console=plain
```

The live SFTP test is optional and requires a disposable test account with a
writable home directory. It creates a unique `mp-sftp-test-…` directory, checks
transfers, listing, rename, conflict refusal, recursive deletion, pinned reconnect,
and rejection of an incorrect host key. It removes its directory on completion.
It never intentionally modifies existing server files.

Set `MP_TEST_SFTP_HOST`, `MP_TEST_SFTP_USER`, and `MP_TEST_SFTP_PASSWORD` in the
environment before running the command. Optional variables are
`MP_TEST_SFTP_PORT` (default `22`) and `MP_TEST_SFTP_FINGERPRINT` (empty uses
trust on first use). Without a host, the live test is reported as skipped; unit
tests do not establish interoperability with a real server.

The embedded server also has Android instrumentation tests for its actual crypto,
filesystem providers, and foreground-service lifecycle. With an emulator connected,
run the focused server checks in an isolated test package:

```powershell
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.package=io.github.abdurazaaqmohammed.feature.files.network' --console=plain
```

For a host-to-emulator transfer check, start the server from **Tools → SFTP server**,
forward its port with `adb forward tcp:22222 tcp:2222`, and run the optional live
test above with `MP_TEST_SFTP_HOST=127.0.0.1`, `MP_TEST_SFTP_PORT=22222`, and the
credentials entered in the app. Stop the server and remove the forward with
`adb forward --remove tcp:22222` after testing.
