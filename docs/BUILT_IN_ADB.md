# Built-in ADB

MP Manager connects to the ADB daemon of the same device. You do not need a second app or root.

## Set up

1. Use Android 11 or a later version.
2. Open Settings in MP Manager and select the ADB entry.
3. Open the developer options and turn on Wireless debugging.
4. Select pairing with a code in the system screen.
5. Give the code to MP Manager from the notification.

The app finds the port with mDNS. It does not scan ports.

## No Shizuku app

On Android 11 or later, the app never calls the Shizuku app. Every shell feature uses the built-in connection.
Older versions have no Wireless debugging, so they keep the Shizuku option.

## Keep it on

After you connect, you can select the option to keep Wireless debugging on. MP Manager then grants itself
`WRITE_SECURE_SETTINGS` through your connection. It turns the switch on when you open the app.
It needs Wi-Fi. It does not run a background service.

Android asks a question for each new network. Tick "Always allow on this network" before you allow it.
If you do not, Android can set the switch to off again.

## Parts

- `AdbAccess` is the entry point for other code.
- `AdbLink` holds the connection state.
- `LibAdbClient` uses the libadb-android library.
- `AdbShellProcess` runs one command over the shell protocol.
- `ShellTransports` selects ADB on Android 11 or later.

## Limits

The ADB shell is not root. Android and SELinux still refuse private app data in `/data/data`.
Some system versions restrict more folders.

The app stores two flags and one encrypted key. It does not store the pairing code or an address.

## Failed reads

A failed read is not an empty folder. An empty answer from the native helper is checked again with `ls`.
If `ls` fails, the ADB window shows the error. Tap Retry to connect again.

## Report

The ADB window can check folder access. It shows the connection state and the result of `ls`.

## Reconnect

The app stores the last port that worked and tries it first.
Discovery finds a new port when that one fails. The app stores no code and no address.

## Writes

The app writes to a temporary file beside the target first. It replaces the target only after the size matches.

## Tests

An emulator test pairs, opens `data` and `obb`, starts the app again, and changes the switch.
It also makes sure that the option to keep Wireless debugging on works. It runs on Android 13 to 16.

## Not verified

The Android 11 emulator image did not let the ADB shell read `Android/data`. Android 11 and 12 have no result.
One person opened the folders on a real phone. The option to keep Wireless debugging on has no real phone test.
