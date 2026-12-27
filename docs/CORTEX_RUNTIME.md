# Cortex runtime: a real glibc/Ubuntu shell without root

Status: proof of concept on `feat/cortex-runtime`. The runtime is wired in and the rootfs install
path works end to end in code review terms; nothing here has been run on a device yet.

## What it adds

[Cortex](https://github.com/ssfuisu/cortex) runs a Debian/Ubuntu-style distribution on Android with
no root, no PRoot, no container and no VM. It ships `cortex-runtime-VERSION.zip` precisely so other
apps can embed it (`docs/embedding.md` upstream). The runtime is four small shared libraries that
take over the process: `libcortex-run.so` prepares the rootfs and *becomes* the program, so stdin,
stdout, signals and the exit code belong to the real program instead of a wrapper.

That matters for this app: a proot guest costs tens of milliseconds per syscall and cannot keep
`apt` working reliably, while a Cortex guest runs at native speed, so `apt`, `dpkg` and the real
`apktool` / `baksmali` / `zipalign` / `java -jar` toolchain behave the way they do on a desktop.

## What ships inside the APK

`app/src/main/jniLibs/<abi>/` gains four libraries per ARM ABI (from `cortex-runtime-1.40.2.zip`):

| library | arm64-v8a | armeabi-v7a |
| --- | --- | --- |
| `libcortex-run.so` | 24,744 B | 21,328 B |
| `libcortex-pty.so` | 115,288 B | 81,232 B |
| `libcortex-exec.so` | 39,928 B | 5,768 B |
| `libcortex-hook.so` | 457,936 B | 295,800 B |

Roughly 640 KiB per ABI, ~1.2 MiB for both. `packaging { jniLibs { useLegacyPackaging = true } }`
is already set in `app/build.gradle`, so the libraries are extracted into `nativeLibraryDir` where
Android will actually execute them. `x86`/`x86_64` get no libraries on purpose: there is no Cortex
build for them, and `CortexRuntime.isSupported()` then reports the feature as unavailable instead
of failing at run time.

## What does not ship: the rootfs

A usable Ubuntu 24.04 base is ~29 MB compressed and ~100 MB unpacked, which is five times what the
runtime itself costs. It is therefore fetched on first use, like the existing runtime-provisioned
libraries (`DatabaseRuntimeLibs`, `RiveRuntimeLibs`):

| item | value |
| --- | --- |
| URL | `https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz` |
| arm64-v8a size | 29,936,675 B |
| arm64-v8a SHA-256 | `a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2` |
| armeabi-v7a size | 27,120,839 B |
| armeabi-v7a SHA-256 | `4fcee4d278f1c5232e085a021a85e4c6cef3853557a88d98ff380b5e5d5841bb` |
| storage | `getFilesDir()/cortex-download` (archive), `getFilesDir()/rootfs` (installed tree) |

`/sdcard` is not an option: Cortex refuses a rootfs on shared storage, and an app cannot create the
symbolic links glibc needs there.

### Install pipeline

1. **Download** to `<name>.part` with redirect handling (the mirror chain redirects), progress by
   bytes, `Content-Length` used when the server sends one.
2. **Verify** the pinned SHA-256 before anything is unpacked; a mismatch deletes nothing but fails
   the install, so a truncated download is re-fetched on the next attempt.
3. **Gunzip** beside the archive (`rootfs.tar`, ~100 MB) with `GZIPInputStream`. The runtime's
   extractor takes a plain or Zstandard tar, not a gzip one, so this step stays in Java.
4. **Unpack** with `PtyNative.extractTar(tar, dest)` — the same code Cortex itself uses. It keeps
   symbolic links as links, turns hard links into links or copies (Android forbids `link(2)` for
   apps), rejects entries that would escape the destination, restores file modes and refuses
   absolute link targets. Re-implementing that in Java was the bug farm to avoid.
5. **Verify** `/etc/os-release`, `/bin/sh`, `/usr/bin/apt`, and restore the executable bit on
   `dash`, `apt`, `apt-get` and `dpkg` if an archive ever loses it.
6. **Swap in** the staging tree (`rootfs.staging` → `rootfs`) only after 5 passes, so a failed
   install never leaves a half rootfs behind.
7. **Prepare apt**: write `etc/apt/apt.conf.d/99sandbox` (`APT::Sandbox::User "root"`,
   `APT::Sandbox::Seccomp "false"`), replace `etc/resolv.conf` with `nameserver 1.1.1.1`, run
   `--prepare`, then `apt-mark hold libc6 libc-bin` — a newer libc replaces the files Cortex
   patched and the next program apt starts would be killed by Android.

Peak disk use during an install is about 250 MB (archive 30 MB + plain tar ~120 MB + rootfs
~100 MB); the plain tar is deleted as soon as the unpack returns. The archive is kept so a
reinstall does not download 29 MB again.

### Progress reporting

`CortexRootfsManager.Listener` receives a `Status` per phase: `DOWNLOADING` (bytes, total),
`VERIFYING`, `UNPACKING` (bytes written while gunzipping, then `untar`), `CONFIGURING`, `READY`,
`FAILED` with a message. `cancel()` stops the download and the gunzip between reads; an unpack
that is already running inside the native library is not interruptible, which is acceptable for a
one-off first run.

The manager is a process-wide singleton (`CortexRootfsManager.shared()`), because the install
outlives the screen that started it: a rotation, a resize or leaving the POC does not cancel it,
and `install()` called again replays the last status instead of failing with "already running".
A cancelled or failed download drops its `.part` file, and a failed swap of `rootfs.staging`
puts the previous rootfs back rather than leaving the device with none.

## Running a command

```java
// libcortex-run.so --rootfs <files>/rootfs -- /bin/sh -c "<command>"
Process p = CortexRuntime.start(context, "apt-get update", null);
int exit = p.waitFor();          // the exit code is the program's own
```

Exit codes 125 mean a bad argument or rootfs, 126/127 a program that could not start or was not
found. `CortexShellActivity` (in `ui/system/linux`) wraps that with an install button, a command
field, a bounded transcript (200k chars) and a stop button. It is reachable from the sidebar and
the Tools hub as the `cortex_shell` tool (`ToolRegistry` + `ToolLauncher`), which is also the id a
launcher shortcut passes through `ToolShortcutActivity`.

## Limits worth knowing

- No `--bind`: other paths of the device are not visible inside the rootfs. Copy files in or out.
- The user is a simulated root. No namespaces, no mounts, no real `sudo`; `systemctl` and Docker
  are out of scope. Cortex's own apt configuration helpers are not part of the runtime package.
- 32-bit static programs cannot see the rootfs path in their own `/proc/self/maps`; 64-bit ones can.
- The runtime is built for API 24+. The app still has `minSdk 23`, so `isSupported()` gates the
  feature at run time rather than raising the floor for everyone.
- Everything past the four libraries (desktop, terminal UI, package wrappers) is Cortex's own app,
  not this package.
- `stop` signals the process this activity started and escalates to `destroyForcibly()` after
  3 s on API 26+; nothing can reach grandchildren that were detached from the process group.
- The transcript is flushed to the `TextView` at most every 120 ms, so a flooding command no
  longer costs a full re-layout per 8 KB read, and output is decoded as characters rather than
  as fixed byte blocks, which used to split multi-byte UTF-8 at the boundary.

## Next steps

1. **P1** — done for the entry itself: the sidebar and hub row (`cortex_shell`) launches
   `CortexShellActivity`. Still open: inline install progress in the command shell, a
   "reinstall / delete rootfs" action, and an interactive session (a persistent `/bin/sh` over a
   pty instead of one `sh -c` per command).
2. **P2** — route the `mp_apk_*` tools that shell out (`apktool`, `baksmali`, `zipalign`,
   `apksigner` via `java -jar`) through the rootfs toolchain instead of the bundled jars.
3. Only then decide whether any rootfs packages should be preinstalled, which trades APK/download
   size for first-run time.

## Licence

Cortex is Apache-2.0; `libcortex-pty.so` bundles a Zstandard decoder under BSD. Both texts are kept
in `third_party/cortex/`, as the upstream embedding guide asks.