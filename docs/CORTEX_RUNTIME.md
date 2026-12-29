# Cortex runtime: a real glibc/Ubuntu shell without root

Status: implementation complete on `feat/cortex-runtime`. Unit tests cover the pure JVM parts.
The native extractor and the PTY session still need a test on an ARM device.

## What it adds

[Cortex](https://github.com/ssfuisu/cortex) runs a Debian or Ubuntu system on Android.
It needs no root, no PRoot, no container, and no VM.
It ships `cortex-runtime-VERSION.zip` so other apps can embed it.
See `docs/embedding.md` in the upstream repository.
The runtime has four small shared libraries.
`libcortex-run.so` prepares the rootfs and becomes the program.
The program keeps its own stdin, stdout, signals, and exit code.

This app gains native speed for glibc programs.
A proot guest pays a large cost for each system call.
A Cortex guest runs `apt`, `dpkg`, and desktop command line tools at native speed.

## What ships inside the APK

`app/src/main/jniLibs/<abi>/` has four libraries for each ARM ABI.
They come from `cortex-runtime-1.40.2.zip`.

| library | arm64-v8a | armeabi-v7a |
| --- | --- | --- |
| `libcortex-run.so` | 24,744 B | 21,328 B |
| `libcortex-pty.so` | 115,288 B | 81,232 B |
| `libcortex-exec.so` | 39,928 B | 5,768 B |
| `libcortex-hook.so` | 457,936 B | 295,800 B |

The two ABIs cost about 1.2 MiB in total.
`packaging { jniLibs { useLegacyPackaging = true } }` is set in `app/build.gradle`.
Android therefore extracts the libraries into `nativeLibraryDir`.
Android can execute files only from that directory.

The build ships no libraries for `x86` or `x86_64`.
Cortex has no build for those ABIs.
`CortexRuntime.isSupported()` reports the feature as unavailable on those devices.

## What does not ship: the rootfs

A usable Ubuntu 24.04 base is about 29 MB compressed and about 100 MB unpacked.
The app fetches it on first use.
The app stores it in app-private storage.
Cortex refuses a rootfs on shared storage such as `/sdcard`.
An app cannot create the symbolic links that glibc needs on shared storage.

| item | value |
| --- | --- |
| URL | `https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz` |
| arm64-v8a size | 29,936,675 B |
| arm64-v8a SHA-256 | `a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2` |
| armeabi-v7a size | 27,120,839 B |
| armeabi-v7a SHA-256 | `4fcee4d278f1c5232e085a021a85e4c6cef3853557a88d98ff380b5e5d5841bb` |
| storage | `getFilesDir()/cortex-download` (archive), `getFilesDir()/rootfs` (installed tree) |

### Install pipeline

1. **Download** the archive to `<name>.part`.
   Follow redirects and report progress by bytes.
   Use `Content-Length` when the server sends it.
2. **Verify** the pinned SHA-256 before unpack.
   A mismatch fails the install and keeps the old files.
   The next attempt downloads the archive again.
3. **Gunzip** the archive to `rootfs.tar` beside it.
   The runtime extractor accepts a plain tar or a Zstandard tar.
   It does not accept a gzip stream.
4. **Unpack** with `PtyNative.extractTar(tar, dest)`.
   The extractor keeps symbolic links and restores file modes.
   It rejects entries that escape the destination directory.
   It refuses absolute link targets.
   The Java step rewrites absolute links to relative links first.
   The rewritten links still point inside the rootfs.
5. **Verify** `/etc/os-release`, `/bin/sh`, and `/usr/bin/apt`.
   Restore the executable bit on `dash`, `apt`, `apt-get`, and `dpkg` if needed.
6. **Swap in** the staging tree only after step 5 passes.
   Move the old tree aside and restore it if the rename fails.
   A failed install therefore leaves no half rootfs behind.
7. **Configure**: write `etc/apt/apt.conf.d/99sandbox` with root sandbox user and no seccomp.
   Write `etc/resolv.conf` with `nameserver 1.1.1.1`.
   Run `--prepare` and hold `libc6` and `libc-bin` with `apt-mark`.
   A newer libc replaces the files that Cortex patched.

The install retries step 7 when a rootfs exists but the apt stamp is missing.
The install needs about 250 MB of free space at peak.
The plain tar is deleted as soon as the unpack returns.
The archive stays on disk so a reinstall does not download it again.

### Progress reporting

`CortexRootfsManager.Listener` receives a `Status` for each phase.
The phases are `DOWNLOADING`, `VERIFYING`, `UNPACKING`, `CONFIGURING`, `READY`, and `FAILED`.
`DOWNLOADING` reports bytes and total size.
`UNPACKING` reports gunzip bytes and then an `untar` detail.
`cancel()` stops the download and the gunzip between reads.
The native unpack runs to its end.
The manager is a process-wide singleton (`CortexRootfsManager.shared()`).
An install outlives the screen that started it.
A rotation, a resize, or leaving the screen does not cancel it.
A recreated screen sets its listener with `install()` or `setListener()`.
The manager then replays the last status and sends the next updates.
A failed download drops its `.part` file.

## Running a command

```java
// libcortex-run.so --rootfs <files>/rootfs -- /bin/sh -c "<command>"
Process p = CortexRuntime.start(context, "apt-get update", null);
int exit = p.waitFor();          // the exit code is the program's own
```

Exit codes 125 mean a bad argument or rootfs.
Exit codes 126 and 127 mean a program that did not start or was not found.

`CortexShellActivity` (in `ui/system/linux`) shows an interactive shell.
`CortexPtySession` starts `/bin/sh -i` on a real PTY from `libcortex-pty.so`.
The shell keeps line editing, job control, and terminal size.
`CortexTerminalStore` owns the session and the transcript for the whole process,
and the activity is one view of it: it attaches in `onStart`, detaches in `onStop`.
A screen that is gone therefore draws nothing, and the output keeps folding into the
line model of the store until a screen attaches and draws it in one go.
The activity has an install button, a status line, and a transcript.
The transcript keeps 4000 lines in memory and shows the last 300 lines.
The activity has a command field and a row of terminal keys.
The keys are Ctrl-C, Tab, Esc, Ctrl-D, history up, history down, paste, and clear.
The activity is reachable from the sidebar and the Tools hub.
Its tool id is `cortex_shell` (`ToolRegistry` + `ToolLauncher`).
A launcher shortcut can pass the same id through `ToolShortcutActivity`.

## Limits worth knowing

- No `--bind`: the rootfs cannot see other device paths. Copy files in or out.
- The user is a simulated root. There are no namespaces, mounts, or real `sudo`.
- `systemctl` and Docker are out of scope.
- Full-screen programs such as `vim`, `top`, and `less` do not render correctly.
  A `TextView` has no cursor addressing. Line-oriented programs work.
- The runtime needs API 24 or newer. The app has `minSdk 23`.
  `isSupported()` gates the feature at run time.
- The shell survives the screen: `CortexTerminalStore` holds it for the process, so a rotation,
  leaving for another app, or coming back finds the same shell, scrollback, and typed line.
  Only the menu's new-session key, or the shell ending, closes it.
- Everything past the four libraries is Cortex's own app, not this package.
- The transcript updates at most every 60 ms, or every 180 ms during heavy output.
- Output is decoded as UTF-8 characters, not as fixed byte blocks.

## Next steps

1. Test the install and the PTY session on an ARM device.
2. Add a "reinstall / delete rootfs" action to the shell screen.
3. Route the `mp_apk_*` tools through the rootfs toolchain.
   These tools include `apktool`, `baksmali`, `zipalign`, and `apksigner`.
4. Decide whether to preinstall rootfs packages.
   Preinstalled packages trade APK size or download size for first-run time.

## Licence

Cortex is Apache-2.0.
`libcortex-pty.so` bundles a Zstandard decoder under BSD.
Both texts are in `third_party/cortex/`.
The upstream embedding guide asks for both texts.
