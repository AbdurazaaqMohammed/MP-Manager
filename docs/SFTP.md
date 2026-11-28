# SFTP connections

Open **Network connections → SFTP**, enter `sftp://server` (or
`sftp://server:2222` for a custom port), then enter the account's username and
password. Port 22 is the default. Browsing starts in the account's home directory;
the address does not accept a remote path. Private-key authentication is not
supported.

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
