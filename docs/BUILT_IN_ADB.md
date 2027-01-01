# Built-in ADB

MP Manager connects to the ADB daemon of the same device. You do not need a second app or root.

## Set up

1. Use Android 11 or a later version.
2. Open Settings in MP Manager and select the ADB entry.
3. Open the developer options and turn on Wireless debugging.
4. Select pairing with a code in the system screen.
5. Give the code to MP Manager from the notification.

The app finds the port with mDNS. It does not scan ports.

## Parts

- `AdbAccess` is the entry point for other code.
- `AdbLink` holds the connection state.
- `LibAdbClient` uses the libadb-android library.
- `AdbShellProcess` runs one command over the shell protocol.
- `ShellTransports` selects ADB or Shizuku.

## Limits

The ADB shell is not root. Android and SELinux still refuse private app data in `/data/data`.
Some system versions restrict more folders.

The app stores two flags and one encrypted key. It does not store the pairing code or an address.

## Writes

The app writes to a temporary file beside the target first. It replaces the target only after the size matches.

## Not verified

No test has run on a real device yet.
