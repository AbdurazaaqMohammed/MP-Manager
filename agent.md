# MP Manager — Reverse-Engineering & APK-Analysis Roadmap

Status date: 2026-12-10, refreshed the same day after PRs #175–#181 and #183–#188 merged
(this document, PR #182, merged with the refresh). This document is the working plan for
turning MP Manager into a reverse-engineering and APK-modification tool first, and a file
manager second. It was originally produced by reading the source tree at `origin/main`
@ `0b234ba7` plus the then-open PRs, not from the feature wish-list alone; statuses below
describe `main` as of this refresh (rebased on `5d345429`). UI/theme work is governed
separately by `docs/UI_THEME_CONSISTENCY_PLAN.md`: proposals in §3/§4 that add screens
enter that plan's §8 inventory only when implemented.

Method: every item in the operator's 30-feature list was checked against real classes and
entry points. Status vocabulary is the same as `MT-vs-MP-Manager-Comparison.md`:
**Done** (implemented and exercised), **Partial** (some part exists, a named part does not),
**Missing** (no working implementation).

---

## 1. Current implementation status

### 1.1 Recently merged feature PRs

| PR | Branch | Feature |
| --- | --- | --- |
| #175 | `feat/archive-password-manager` | Saved archive-password vault, silent autofill, manager screen |
| #176 | `feat/nine-patch-editor` | Nine-patch chunk editor (stretch regions of compiled `.9.png`) |
| #177 | `feat/formatter-registry` | `FormatterRegistry` + brace-language re-indenting |
| #178 | `feat/svg-vector-export` | SVG → PNG (512/1024/2048) or Android vector XML |
| #179 | `tanvir` | Atomic APK icon cache, Open With RecyclerView grid, persisted MIME toggle |
| #180 | `feat/comic-vertical-scroll` | Continuous comic reading mode |
| #181 | `feat/video-pip` | Picture-in-picture for video (API 26+) |
| #182 | `docs/agent-plan` | This audit and roadmap |
| #183 | `feat/log-injection` | Method-entry logging via Smali instrumentation |
| #184 | `feat/smali-cfg-export` | PNG export of the Smali flowchart |
| #185 | `feat/paged-text-editing` | Paginated editor for very large text files |
| #186 | `feat/signing-key-vault` | Vault-backed signing profiles + keystore alias picker |
| #187 | `feat/jasm-class-browser` | Read-only class-file viewer (Jasm part 1) |
| #188 | `feat/apk-hardening` | Manifest tightening + hardened APK output (hardening slice 1) |
| #189 | `feat/http-file-manager` | Read-only HTTP file server (browse/download slice) |

Merged this cycle: database editor (#162), AXML diff (#163), hex diff (#164), native RE
(#165), paged IO (#166), diff kernel (#170), credential vault (#171), archive integrity
(#172), network protocol registry (#173), cross-feature test harness (#174), the
#175–#181/#183–#188 feature PRs above, and database runtime libraries
(`DatabaseRuntimeLibs` downloads Realm/RocksDB/H2 at runtime with SHA-256 verification
instead of packaging them).

### 1.2 The 30-feature audit

| # | Feature | Status | Evidence / gap |
| --- | --- | --- | --- |
| 1 | SQLite editor with save | **Done** | `feature/sqlite/`: `SqliteEditor`, `SqliteSave`, `SqliteViewerActivity`, `SqliteQueryActivity`, `SqliteSchemaActivity`, `CipherSqliteSession` (SQLCipher 4.21), H2/Realm/LevelDB/RocksDB viewers in `feature/database/` (Realm/RocksDB/H2 libraries are downloaded at runtime by `DatabaseRuntimeLibs` with SHA-256 verification, not packaged). |
| 2 | AXML diff | **Done** | `ui/editor/CompareAxmlActivity`, `feature/diff/AxmlDiffEngine`, ARSCLib-decoded `ArscLibAxmlTextSource`; manifest + `res/**/*.xml`, CRC/size prefilter. |
| 3 | ARSC diff | **Done** | `ui/editor/CompareArscDialog` + `feature/apk/ArscData`. |
| 4 | Hex diff | **Done** | `ui/editor/CompareHexActivity`, `feature/diff/HexDiffEngine`, `util/diff/ByteRangeDiffer`, `util/misc/HexPageCache`, paged sources. |
| 5 | Log injection | **Partial** | PR #183: `feature/apk/loginjection/LogInjector` + `LogInjectionDialog`, `ApkMoreMenuOrder.LOG_INJECT`; entry logging with constructor-after-super, library skip, `.registers` skip, bundled `Lmpmanager/inject/AutoLog`. Field read/write logging still missing. |
| 6 | Smooth + paginated editing | **Partial** | Paged text editor shipped (PR #185): `PagedTextEditorActivity` + `PagedTextFile` split huge UTF-8 files into line-aligned 256K-char pages under cache, edit one page at a time, jump/reload, save via staged write-back; `docs/PAGED_EDITOR.md`. Smooth continuous scrolling over one unbounded document and cross-page search still missing; tabbed editor keeps `setLargeFileMode()` for normal files. |
| 7 | Formatting + minification | **Partial** | `ui/editor/CodeFormatter` handles JSON, XML, Smali, plain text, both directions. PR #177 (merged) adds brace languages via `FormatterRegistry` + `BraceFormatter` (Java, JS/TS, CSS, C/C++, Kotlin, Go, Rust, Swift). Python and Lua remain open (semantic indentation needs a real tokenizer). |
| 8 | APK resource shrinking | **Done** | `feature/apk/deepopt/`: `ApkDeepOptimizer`, `ResourceSweeper`, `ResourceRootScanner`, `ResourceTableIndex` (reachability, keep sets, stable IDs). |
| 9 | Nine-patch editor | **Done** | `util/ninepatch/NinePatchChunk`, `NinePatchEditorDialog` (PR #176, merged); edits only `npTc`, preserves padding/colours. |
| 10 | HTTP remote file management | **Partial** | PR #189 adds `feature/httpserv`: PIN-gated read-only browser listing/download, `HEAD`, single-range `206`, canonical root containment, foreground service + notification stop, **Tools → HTTP file server** entry. Upload/delete, TLS, NSD, and LAN transfer remain. |
| 11 | Quick LAN file/text transfer | **Missing** | No device-to-device send/receive. `NetworkDiscovery`/`NetBiosNames` only feed SMB/WebDAV profiles. |
| 12 | Terminal extension pack | **Missing** | `feature/system/shell/CommandShellActivity` runs the device shell and hands off to Termux. No bundled Bash/curl/wget/OpenSSL. |
| 13 | Archive password manager | **Done** | `ArchivePasswordStore` (PR #175, merged) over `CredentialVault` (#171): saved passwords with silent autofill, remember-on-success prompt, and a standalone manager dialog. |
| 14 | Archive integrity test | **Done** | `util/archive/ArchiveIntegrityChecker`, `ui/main/ArchiveIntegrityDialog` (#172): per-entry CRC + size, cancellation, capped rows. |
| 15 | Splitter + merger | **Done** | `feature/files/SplitDialog`, `util/archive/SplitArchiveUtil` (by size/count, merge, CRC check). |
| 16 | SVG → PNG / Android XML | **Done** | `SvgVectorConverter` (PR #178, merged) converts SVG/SVGZ to PNG (512/1024/2048) or Android vector XML; `ui/viewer/SvgRenderer` renders. |
| 17 | S3 / R2 object storage | **Missing** | `NetworkProfile` supports webdav/smb/sftp; FTP is separate. No S3. |
| 18 | SFTP jump host + quick SSH | **Missing** | `Jsch` SFTP client exists; no ProxyJump/bastion chaining and no SSH shell channel. |
| 19 | Smali flow-chart export | **Done** | PR #184: existing `DrawFlowDiagram` DOT + Viz.js WebView, new `GraphDot/GraphImageExporter` rasterizes the rendered SVG (AndroidSVG, 2400 px cap) and shares the PNG via FileProvider. See `docs/CFG_EXPORT.md`. |
| 20 | Jasm class-file editing | **Partial** | PR #187 adds the dependency-free class-file browser (`feature/jasm/ClassFileParser`, `ClassFileViewerActivity`) for `.class` files and archive entries. ASM-backed editing is the next PR. |
| 21 | Hash diff | **Done** | `ui/main/ChecksumDialogs`: MD5/SHA/CRC32, expected-hash verify, `.sfv`/`.md5` manifests, two-file compare. |
| 22 | BKS keystore generation | **Done** | `BouncyCastleKeystoreGenerator` (`.jks`, `.bks`, `.pk8`+`.pem`), `KeyStoreMakerDialog`, `SignWrapper`. |
| 23 | Cloud data backup | **Missing** | No settings/bookmarks/themes export+restore. |
| 24 | Signing key manager + cloud backup | **Partial** | PR #186 adds vault-backed profiles (`SigningKeyStore`), keystore alias picker (`KeystoreInspector`) and alias-aware `SignWrapper`; certificate export/import and cloud backup still missing. |
| 25 | App protection / hardening | **Partial** | Detection only (`ApkProtectionDetector`); PR #188 adds the first pipeline slice: manifest tightening (debuggable/testOnly/allowBackup/cleartext) with `-hardened.apk` output and optional signing. Resource/string transforms still missing. |
| 26 | Video PiP / DLNA / HLS | **Partial** | PiP shipped (PR #181, merged; `PipSupport`, toolbar button, auto-enter, configChanges fix). DLNA and HLS missing — deprioritised per operator direction. |
| 27 | MIUI backup direct open | **Done** | `ArchiveUtil.isMiuiOrAndroidBackup()`, `extractBackupArchive()`, `BackupOpenPolicy`. |
| 28 | Manually hide files | **Done** | `ListPrefs.manuallyHidden()`, `hide()`, `unhide()`, `showManualHidden`; filters in `SortFilterController`, `MainFilesArrayAdapter`. |
| 29 | Continuous vertical scrolling | **Partial** | Comic mode shipped (PR #180, merged; `ComicLayoutPlanner`, `ImageViewerActivity`). Fit-height toggle, configurable page gap and the 100-image memory test are still missing. |
| 30 | Multi-device account login | **Missing** | No account system or sync backend. Out of scope until everything else ships. |

### 1.3 Reverse-engineering assets already in the tree

- **DEX**: `feature/dex/` — `DexAnalyzer`, `DexBrowserActivity`, `DexCompareEngine`,
  `DexStringDecryptor`, `DexAntiConfuse`, `DexDebugStripper`, `DexRepairEngine`,
  `FastDexPatch`, `JadxLoader` (Jadx 1.4.7), dex2jar 2.4.28.
- **Native**: `feature/re/` (ELF analysis, Capstone disassembly, pseudocode),
  `feature/arm64/` (ARM32/ARM64 decoders, ELF32 support), `feature/apk/Il2CppDumperUtil`.
- **APK**: `feature/apk/` — 100+ classes covering AAPT2 optimization, ARSC editing,
  signature preservation, overlay injection, framework extraction, jiagu unpacking,
  coexistence cloning, permission analysis, protection detection.
- **AXML/ARSC**: `com.apk.axml.*`, `apkkit` (ARSCLib + smali/baksmali + dexlib2 sources).
- **Editors**: hex, text (Sora), diff (text/AXML/ARSC/DEX/ZIP/folder/hash), nine-patch.

The RE foundation is strong. The gap is not parsers — it is workflows that turn parsers
into MT-style actions (instrumentation, graphics, remote transports, vault/backup).

---

## 2. Missing features compared with MT Manager

Grouped by what blocks the "RE tool" goal, not by the original list order.

### 2.1 Blocks core modding workflows

1. **Log injection** — method entry logging shipped in PR #183 (`LogInjector`,
   `LogInjectionDialog`). Remaining: field-access logging and method-exit logging in the
   same patch pipeline.
2. **Jasm class-file editing** — round-trip editing of `.class` files. Needed for Java
   (non-Android) jars and for people who prefer JVM bytecode over Smali.
3. **Smali control-flow diagrams** — shipped in PR #184: the per-method DOT graph
   rendered by Viz.js now exports to PNG from the flowchart header. Remaining
   nicety: block-level graph builder for jadx-style raw CFGs.
4. **Smooth/paginated editing of huge Smali/text** — MT opens 50 MB Smali smoothly.
   The paged editor (PR #185) covers huge UTF-8 text one page at a time; smooth seamless
   scrolling and cross-page search over one unbounded document are still missing, and the
   tabbed editor still loads whole documents for normal files.
5. **Full language formatters** — Java/JS/HTML/CSS/TS/Lua/Python. PR #177 covers brace
   languages; Python/Lua need indentation-aware tokenizers.

### 2.2 Blocks APK-analysis infra

6. **Signing-key manager + encrypted cloud backup** — one vault for JKS/BKS/PK8, alias
   listing, export/import, optional WebDAV/S3 sync.
7. **App hardening pipeline** — manifest tightening, resource name obfuscation, string
   encryption, log stripping, re-sign, verify. We have the parts, not the assembly.
8. **Cloud settings backup** — export/restore preferences, bookmarks, themes, signing
   profiles. Prerequisite for any multi-device story.

### 2.3 Transport / remote workflows

9. **HTTP browser file manager** — serve a pane over HTTP with upload/download/delete and
   a PIN, discoverable on LAN.
10. **Quick LAN file/text transfer** — NSD + HTTP peer transfer between two MP Manager
    installs, with clipboard text transfer.
11. **S3/R2 object storage** — list/get/put/delete with SigV4, presigned URLs.
12. **SFTP jump host (ProxyJump)** — bastion chaining for the existing JSch client.
13. **Quick SSH terminal** — PTY shell over JSch with a minimal VT100 renderer.

### 2.4 Lower-priority parity items

14. **Terminal tool pack** — bundled curl/wget/OpenSSL/Bash-class binaries. Licensing and
    16 KB page alignment make this the riskiest packaging item.
15. **DLNA casting + M3U8/HLS** — media features, explicitly deprioritised by operator.
16. **Multi-device login/sync** — requires a backend; deferred.

### 2.5 Already at parity or ahead (do not rebuild)

SQLite/H2/Realm/LevelDB/RocksDB viewers, AXML/ARSC/hex/DEX/ZIP/folder/hash diffs,
APK shrinking, BKS signing, split/merge, archive integrity, MIUI backup open, manual hide,
PiP, native ELF RE, Jadx, Frida/jiagu tooling, MCP server, boot/partition tools, OCR/PDF.

---

## 3. Prioritized implementation roadmap

Guiding rule: every new feature must either (a) make a modding action faster inside MP
Manager, or (b) extend analysis coverage. Multimedia convenience work is frozen except
bug fixes.

### Phase R1 — Core RE workflow (next, in order)

| Order | Feature | Why first | Effort | Depends on |
| --- | --- | --- | --- | --- |
| 1 | Log injection | Shipped in PR #183 (method entry). Remaining: field read/write logging, exit logging | M | apkkit dexlib2, `SignWrapper` |
| 2 | Smali CFG export | Shipped in PR #184 (PNG export of the existing Viz.js graph) | S | AndroidSVG (present) |
| 3 | Paged/smooth text editing | Unblocks 50 MB+ Smali/text; `PagedSource` already exists | M | Sora editor, `PagedLineReader` |
| 4 | Formatter completion (Python/Lua/HTML) | Completes PR #177 scope | S | PR #177 registry |
| 5 | Jasm editing | Completes DEX + class-file coverage | M–L | ASM 9.x (new) |

### Phase R2 — Signing & hardening

| Order | Feature | Why | Effort | Depends on |
| --- | --- | --- | --- | --- |
| 6 | Signing-key vault | Central place for JKS/BKS/PK8, aliases, export | M | `CredentialVault`/`AesGcmSecretCodec` |
| 7 | Hardening pipeline | Turns existing obfuscators into one action | M | ResGuard, DexAntiConfuse, SignWrapper |
| 8 | Cloud settings/key backup | Export/restore; reuses WebDAV now, S3 later | S–M | WebDAV client, vault |

### Phase R3 — Remote analysis transports

| Order | Feature | Why | Effort | Depends on |
| --- | --- | --- | --- | --- |
| 9 | HTTP file manager | Fastest way to move APKs/logs between PC and device; read-only browse/download slice is PR #189 | M | `SftpServer` patterns, NSD |
| 10 | Quick LAN transfer | Peer text/file between devices | M | HTTP server module |
| 11 | S3/R2 client | Standard object storage for builds/backups | M | OkHttp, `NetworkProtocolRegistry` |
| 12 | SFTP jump host + quick SSH | Enterprise/remote targets via bastion | M | JSch (already present) |
| 13 | Terminal tool pack | Nice-to-have; packaging/licensing risk | L | ABI binaries, 16 KB alignment |

### Phase R4 — Deferred media / parity

14. HLS via Media3 (only if media work resumes); DLNA via jUPnP; multi-device login
    (backend-dependent). Not scheduled.

### Explicitly out of scope now

New photo/video editors, DLNA/HLS until R1–R3 are done, account systems, cloud sync
beyond file-based backup.

---

## 4. Technical implementation plans

### 4.1 Log injection (DEX)

**Status**: method entry logging shipped in PR #183 (`docs/LOG_INJECTION.md`). Field
read/write logging remains.

**Goal**: select classes/methods (or all) in an APK, inject entry logging plus optional
field read/write logging, rebuild and sign without breaking verification.

**Shipped approach**
1. Enumerate `classes*.dex` with zip4j; load each with apkkit dexlib2.
2. Disassemble only affected classes through `FastDexPatch.disassembleClasses`.
3. Append two locals per method (`.locals N` → `N+2`); emit `const-string/jumbo` tag +
   message and `invoke-static/range {vX .. vY}, Lmpmanager/inject/AutoLog;->d` at entry.
   Constructors inject after the `invoke-direct {p0}` super/this call; `.registers`
   methods are skipped so parameter mapping never shifts.
4. Assemble a mini DEX from the patched Smali (helper class added once), merge with
   `FastDexPatch.mergeDex`, repack via `ApkZipAlignUtil.rebuildApk`, autosign through
   `SignWrapper.requireAuth`.
5. Idempotency marker: helper type presence in the Smali text refuses re-injection.

**Remaining (field logging)**: inject at the start of existing getters/setters; if none
exist, skip rather than generate accessors. Entry-only methods stay unchanged.

**Edge cases handled**: try/catch ranges start after the injected code (anchor stays before
labels); `.registers` methods skipped; multi-dex dispatch; helper emitted into the first
patched DEX only.

**Tests**: `LogInjectorTest` fixture DEX asserts scan counts, instruction order,
constructor-after-super, try/catch preservation, second-run refusal; emulator smoke verifies
logcat tags on a signed sample APK.

### 4.2 Smali CFG export

**Status**: shipped in PR #184 (`docs/CFG_EXPORT.md`).

**Goal**: per-method flowchart as PNG, shareable.

**Shipped approach**: the repo already had the graph: `DrawFlowDiagram` emits DOT from
the Smali method and Viz.js renders it in a WebView. Export pulls the serialized `<svg>`
element via `evaluateJavascript`, unescapes the JSON literal, rasterizes with AndroidSVG
(present dependency) at a 2400 px long-edge cap on a white background, writes
`cache/flowcharts/<class>_<method>.png`, and shares through the FileProvider. Rendering
runs on the IO executor with liveness-checked UI callbacks.

**Tests**: `GraphImageExporterTest` covers target-size math, JSON unescaping, filename
sanitizing; emulator export produced a 2400×1860 PNG and opened the share sheet.

### 4.3 Paged / smooth text editing

**Status**: paged half shipped (PR #185, `docs/PAGED_EDITOR.md`).

**Approach (shipped)**: `PagedTextFile` splits the file once into line-aligned page
files under the app cache (256K chars/page, strict UTF-8, BOM restore, per-page line
counts, fresh-session stamp on path/size/mtime). `PagedTextEditorActivity` hosts
`UnifiedEditorFragment` over one page, commits the page on switch/rotation, and saves by
concatenating pages into a temp file then swapping; privileged sources stream back through
`PrivilegeManager.Staging.writeBack`. Page loads and Sora `Content` construction run on
`AppExecutors.io()` — building `Content` on the UI thread was the ANR cause found in
emulator testing.

**Remaining (next PR)**: smooth continuous scroll over the paged reader (no page bar),
cross-page search over the page index, incremental split with a foreground service for
multi-GB files.
**Tests (shipped)**: model unit tests (BOM, surrogate safety, line boundaries, invalid
UTF-8 rejection, edit+reopen, save round-trip), emulator 4.2 MB / 60k lines open → edit →
page switch → save → jump → discard with no ANR. **Remaining test**: 30 MB Smali open time.

### 4.4 Formatter completion

Finish PR #177: `FormatterRegistry` scope→operator. Add:
- HTML: tag-stack indenter preserving `<pre>`, inline text.
- Python: indentation tokenizer (strings, comments, brackets across lines), no AST.
- Lua: keyword/`end` block tracker with long-bracket strings.
- Java/JS/TS/CSS already covered by brace formatter; add comment/string-aware minifier
  (strip line/block comments, collapse whitespace outside literals, keep `++`/`--` safe).
Not shipped: full semantic parsers (no ANTLR grammar maintenance).
**Tests**: per-language before/after fixtures, idempotence, string-literal preservation.

### 4.5 Jasm (class-file) editing

**Status**: part 1 shipped in PR #187 — dependency-free class-file browser
(`feature/jasm/ClassFileParser` + `ClassFileInfo`, `ClassFileViewerActivity`) reachable from
file lists, archive entries and the open-with grid; malformed files show a parser error.
Part 2 is the ASM text model and round trip below, which adds `asm`/`asm-util`.

**Goal**: open `.class`/`.jar` entries as textual JVM bytecode, edit, recompile.

**Approach**: add `org.ow2.asm:asm:9.7.1` + `asm-util` (BSD-3). Decode with `ClassReader`
into a custom text model: constant pool + fields + methods with instruction mnemonics
(ASM `Textifier` output as baseline). Parse edits, emit with `ClassWriter` (COMPUTE_FRAMES
where safe, COMPUTE_MAXS otherwise). For the first release restrict edits to constants,
method bodies, and annotations; structural edits (new methods/fields) later.
**Tests**: round-trip a set of javac classes, run `CheckClassAdapter`, load with a URL
classloader in JVM tests.

### 4.6 HTTP file server + LAN transfer

**Shipped read-only slice (PR #189)** in `feature/httpserv/`:
- `FileHttpServer`: dependency-free `ServerSocket` loop with a six-worker pool, 15 s
  socket timeouts, 8 KiB request-line / 32 KiB combined-header caps. Routes
  `GET|HEAD /` (login form or root listing), `/b?p=&pin=` (listing), and
  `/f?p=&pin=` (download) with exact `Content-Length`, local MIME map, and single-range
  `206`. Canonical root containment rejects `..` and symlinks that escape the root.
- `HttpFileServerActivity` + foreground `HttpFileServerService`: port (default 8090),
  folder, 4–12 digit PIN, live address, notification **Stop**. Registered in
  `ToolRegistry`/`ToolLauncher` as **Tools → HTTP file server**.
- Tests: `FileHttpServerTest` (16 loopback cases). Docs: `docs/HTTP_FILE_SERVER.md`.

**Remaining for full browser management** in `feature/files/http/`:
- `PUT /f?path=` upload, `DELETE`, `POST /text`; session PIN cookie; optional TLS.
- `LanTransferService` (foreground): NSD register `_mpman._tcp` + QR payload
  `ip:port:pin`; receiver scans QR or NSD list, uploads via PUT.
**Tests**: JVM protocol tests over a temp dir (listing, range, traversal rejection);
emulator smoke with desktop browser; two-emulator transfer if available.

### 4.7 S3 / R2

`feature/files/network/S3Client` over OkHttp 5:
- SigV4: canonical request → HMAC-SHA256 chain; support session tokens.
- Operations: ListObjectsV2 (XML parse via kxml2), GetObject (stream), PutObject (stream,
  `UNSIGNED-PAYLOAD` or hashed), DeleteObject, presigned GET.
- `NetworkProfile` gains protocol `s3` (endpoint, region, bucket, path-style flag); secret
  key stored via `CredentialVault`.
**Tests**: AWS SigV4 known vectors; MockWebServer for listing/put; live test optional with
env credentials (skipped by default).

### 4.8 SFTP jump host + quick SSH terminal

**Jump**: JSch cannot chain natively. Connect bastion session, open
`session.openChannel("direct-tcpip")`, then create target session with a `SocketFactory`
whose socket reads/writes the channel streams (implement `Socket` adapter). Store hop list
in `NetworkProfile`; pin both host keys.
**Terminal**: `ChannelShell` with `setPty(true)`, xterm-256 TERM. Minimal screen model:
80×24 char grid + scrollback, ANSI CSI subset (SGR, cursor, erase, scroll), hardware key row
(Ctrl/Esc/Tab/arrows). Reuse editor font size/theme prefs. No dependency.
**Tests**: JVM Apache MINA sshd server (already a dependency for SFTP server) with a bastion
fixture; assert direct-tcpip chaining and shell echo/ANSI handling.

### 4.9 Signing-key vault + cloud backup

**Status**: management half shipped in PR #186 (`SigningKeyStore`, `KeystoreInspector`,
alias-aware `SignWrapper`, `docs/SIGNING_KEYS.md`). Profiles (name, key path, alias,
passphrase) live in the credential vault; the alias picker reads JKS/BKS/PKCS12 stores.
Export/import and cloud backup remain.

`feature/apk/KeyVault`: encrypted store under `filesDir/keys` using
`AesGcmSecretCodec`/Keystore master key. Metadata: alias, type (JKS/BKS/PK8), created,
SHA-256 of cert. Export `.mpkey` = header + PBKDF2 salt/iterations + AES-GCM payload.
Import validates password and key type before storing. `SignWrapper` resolves keys by alias.
Cloud backup: WebDAV upload/download of `.mpkey`; S3 later via 4.7.
**Tests**: create/unlock/export/import, wrong password, tampered payload, alias collision.

### 4.10 App hardening pipeline

**Status**: slice 1 shipped in PR #188 (`ManifestHardening`, `ApkHardener`,
`HardeningDialog`, `docs/HARDENING.md`). Manifest tightening only; the ordered pipeline
below is the target.

`feature/apk/hardening/HardeningPipeline` with ordered, individually toggleable steps:
1. Manifest: `debuggable=false`, `allowBackup=false` (optional), `usesCleartextTraffic=false`,
   strip test-only providers.
2. Resource names: existing `ResGuardObfuscator` mapping; keep resource IDs stable.
3. Strings: `DexAntiConfuse`-style string encryption with generated key, exclude framework
   strings and reflection-sensitive names.
4. Log stripping: remove `Log.*` invokes, keep `Log.e` optionally.
5. Sign + zipalign + verify; report size delta and changed entries.
**Risks**: reflection by name, ContentProvider authority changes, signature verification
inside apps. Keep transforms conservative and show a diff report; never claim tamper-proofing.
**Tests**: fixture app installs and launches after pipeline; resource IDs unchanged; signature
verifies; unit tests for manifest transforms.

### 4.11 Settings/bookmark/theme cloud backup

Snapshot object (Gson): prefs allow-list, bookmarks, sidebar pins, themes (JSON), signing
key metadata (not secrets). Zip + AES-GCM with user passphrase, schema version, timestamp.
Upload via WebDAV (S3 later). Restore validates version and shows a preview before writing.
**Tests**: JVM round trip, version mismatch rejection, partial restore behaviour.

### 4.12 Deferred: HLS / DLNA

- HLS: Media3 `exoplayer-hls` behind a feature flag; route only `.m3u8` URIs; reuse
  `PipSupport`; keep `MediaPlayer` path for local files. Adds ~1.5 MB and a second player
  lifecycle — schedule only after R1–R3.
- DLNA: jUPnP core/support + SSDP; cast local files by URL; mock SSDP tests.
- Multi-device login: requires backend; not planned in this repository phase.

---

## 5. Dependencies and compatibility

### 5.1 Existing dependencies used by this roadmap

| Library | Version | License | Used for |
| --- | --- | --- | --- |
| apkkit (in-repo) | — | Apache-2.0 (+ upstream notices) | ARSCLib, smali/baksmali, dexlib2 |
| jadx-core | 1.4.7 | Apache-2.0 | Java decompilation |
| dex2jar | 2.4.28 | Apache-2.0 | DEX → JAR |
| zip4j | 2.11.6 | Apache-2.0 | Encrypted ZIP |
| commons-compress | 1.27.1 | Apache-2.0 | TAR/XZ/7z-class formats |
| junrar | 8.1.2 | UnRAR | RAR |
| jsch (mwiede) | 2.28.8 | BSD-3 | SFTP/SSH |
| sshd-core/sftp/mina | 2.20.1 | Apache-2.0 | SFTP server, test fixtures |
| smbj | 0.14.0 | Apache-2.0 | SMB |
| commons-net | 3.11.1 | Apache-2.0 | FTP/FTPS |
| okhttp | 5.5.0 | Apache-2.0 | HTTP transports, S3, MCP |
| BouncyCastle | 1.86 | MIT-style | BKS, crypto |
| androidsvg | 1.4 | Apache-2.0 | SVG rendering |
| sqlcipher-android | 4.21.0 | BSD-style | Encrypted SQLite |
| h2 / realm / leveldb / rocksdb | pinned by `DatabaseRuntimeLibs` | MPL/EPL/Apache | Non-SQLite DB viewers; Realm/RocksDB/H2 Java APIs ship in the APK but their native libraries are downloaded at runtime and SHA-256-verified (LevelDB stays fully packaged) |
| Sora editor | 0.23.6 | Apache-2.0 | Text editing |

### 5.2 Planned additions (pin + license check before merge)

| Library | Version | License | Feature | Note |
| --- | --- | --- | --- | --- |
| org.ow2.asm:asm + asm-util | 9.7.1 | BSD-3 | Jasm (4.5) | Verify Android compatibility (plain Java bytecode, no android.*) |
| Media3 exoplayer-hls | latest stable at implementation | Apache-2.0 | HLS (deferred) | Adds player lifecycle; behind flag |
| jUPnP core/support | 3.0.x | Apache-2.0 | DLNA (deferred) | Check Android desugaring needs |

No new dependency for: log injection (apkkit dexlib2), CFG export (AndroidSVG, present), paged editor
(Sora + existing IO), HTTP server (JDK sockets), LAN transfer (NSD), S3 (OkHttp + JCA),
jump host/terminal (JSch), vault/backup (BouncyCastle + existing crypto), hardening
(existing obfuscators).

### 5.3 Platform compatibility

- **minSdk 23 / target 37**. API gates: PiP 26+, NSD 16+, `PipSupport` already gates 26+.
  Keystore AES-GCM requires API 23 — exactly minSdk, no fallback needed.
- **Storage**: SAF + Shizuku paths already abstract IO; new features must accept
  `ContentResolver` streams, not raw `File`, where the app already does.
- **Signature schemes**: v1 for API 23, v2/v3 default via `SignWrapper`; never silently drop
  existing signatures when repacking.
- **Native binaries** (terminal pack): must be PIE, 16 KB page aligned, shipped per ABI
  (arm64-v8a, armeabi-v7a, x86_64), with license texts. This is why it is last in R3.
- **No GMS dependency**; avoid Play Services APIs. WorkManager/Firebase not present.
- **Memory**: 50 MB text windows, CFG bitmaps capped (e.g. 4096 px), uploads streamed.

---

## 6. Testing and verification strategy

### 6.1 Test layers

1. **JVM unit tests** (`app/src/test`): parsers, formatters, diff engines, SigV4 vectors,
   vault crypto, paged model, CFG builder, HTTP routes (MockWebServer/sockets).
2. **Fixture integration**: small fixture APK/DEX/class checked into test resources or
   generated by a script; assert structural outcomes (injected invoke count, rewritten
   manifest, signature verify).
3. **Cross-feature harness** (#174): golden flow that opens, edits, saves, diffs and
   re-signs an APK through real controllers.
4. **Emulator smoke** (API 35, 1080×2340): install debug APK, exercise the UI path, capture
   logcat, screenshots; verify disk artifacts.
5. **Regression gate**: full `:app:testFullDebugUnitTest` must show only the six known
   host-only failures (see 6.4). Anything else blocks the PR.

### 6.2 Per-feature acceptance criteria (examples)

| Feature | Accept when |
| --- | --- |
| Log injection | Fixture APK injects N methods, installs, logcat shows entry lines; uninjected methods unchanged byte-for-byte after re-dex where possible |
| CFG export | Loop/try/switch fixtures produce expected block/edge counts; PNG opens |
| Paged editor | 30 MB Smali opens < 2 s, page navigation smooth, save round-trips byte-equal — first pass shipped on 4.2 MB fixture (16 pages, save byte-delta exact); 30 MB open-time check pending |
| S3 | SigV4 known-answer tests pass; MockWebServer list/put/get succeed; streamed 100 MB upload has flat heap |
| Jump host | JVM bastion fixture chains to target; SFTP listing works through hop |
| Vault | Export/import round trip; wrong password and tamper rejected; no plaintext key on disk |
| Hardening | Fixture app installs, launches, resources resolve; signature verifies; report lists every transform |

### 6.3 Performance budgets

- Open 30 MB text: < 2 s to first page; page turn < 100 ms.
- Log injection: 5 MB dex < 10 s on emulator; memory < 256 MB.
- CFG render: 1,000-block method < 2 s, bitmap capped.
- HTTP server: 50 MB download > 20 MB/s on local Wi-Fi (emulator measurement advisory).
- S3 upload: 1 MB buffer, no full-file allocation.

### 6.4 Known baseline (do not treat as regressions)

Baseline at `0b234ba7` was 1208 tests with 6 host-only failures. `main` has grown since
(database runtime-library tests, the #175–#188 feature tests); re-run the full suite
before quoting counts. Known host-only failures at that baseline (verify before treating
as current baseline): `DirSizeCacheTest`, `SftpServerIntegrationTest`,
`MpioServeProtocolTest`, `ShizukuDirStatParseTest`, `ShizukuListingCacheTest`,
`ParallelDeleteTreeTest`.
Gradle sometimes exits 1 while printing `BUILD SUCCESSFUL` — check the marker line, not the
exit code.

### 6.5 PR discipline

- One feature per PR, rebased on current `origin/main`; diff contains only that feature
  (docs for the feature included).
- Never touch `CONTRIBUTORS_CHANGELOG.txt` or `docs/screenshots/` from feature branches.
  Database androidTests under `app/src/androidTest/.../database/` may be touched only by
  database-runtime work (`DatabaseRuntimeLibs` changed their provisioning); feature PRs
  must not alter them.
- UI/theme changes follow `docs/UI_THEME_CONSISTENCY_PLAN.md`: new screens/dialogs enter
  its §8 inventory in the same PR that adds them, using shared `MpFields` / builder-context
  construction where applicable.
- Every PR body lists: what changed, tests run (with counts), emulator evidence, and
  dependency/license notes when a library is added.
- Update `MT-vs-MP-Manager-Comparison.md` status rows in the same PR that changes status.

---

## Appendix A — Suggested commit/PR sequence

1. `feat/log-injection` — DEX instrumentation + helper dex + tests + docs.
2. `feat/smali-cfg-export` — SVG→PNG export of the existing Viz.js flowchart (PR #184).
3. `feat/paged-text-editing` — model + editor switch + save journal + tests.
4. `feat/formatters-complete` — HTML/Python/Lua + minifiers (on top of #177).
5. `feat/jasm-editor` — part 1 (class-file browser) is PR #187; part 2 adds the ASM-based text model + round trip.
6. `feat/signing-key-vault` — management half in PR #186; export/import + cloud backup next.
7. `feat/hardening-pipeline` — slice 1 (manifest tightening) is PR #188; remaining ordered transforms + report follow.
8. `feat/http-file-server` — read-only routes + PIN + UI in PR #189; upload/delete, TLS, NSD and LAN transfer next.
9. `feat/lan-transfer` — peer send/receive + text.
10. `feat/s3-client` — SigV4 + protocol registry entry.
11. `feat/ssh-jump-terminal` — direct-tcpip hop + PTY terminal.
12. `feat/cloud-backup` — encrypted settings export/restore.
13. `feat/terminal-pack` — ABI binaries + licensing (last).

## Appendix B — Non-goals for this phase

- No new multimedia editors or players beyond bug fixes.
- No account/backend, no telemetry.
- No rewrite of the existing architecture: new features attach to
  `feature/*`, `NetworkProtocolRegistry`, `CredentialVault`, `SignWrapper`, and the
  existing editor/controller seams.
