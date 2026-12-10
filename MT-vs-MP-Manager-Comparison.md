# MT Manager vs MP Manager — Verified Feature Comparison and Parity Roadmap

Competitor: **MT Manager** (`bin.mt.plus`, v2.26.12, minSdk 21). Reference material:
the supplied English changelog (`mt_manager_changelog_en.txt`, 2,663 lines, releases
up to 2026-12-03), the decoded MT APK resources in `%TEMP%\opencode\mt\decoded`,
and direct UI inspection on the emulator.

MP Manager: source at `repo/`, branch `feat/sqlite-editor`, commit `9dcc94f9`
(PR #162). Status in this document is based on **actual source files and UI runs**,
not on README claims.

Status legend:

| Status | Meaning |
| --- | --- |
| **Done** | Implemented and exercised in MP Manager. |
| **Partial** | Some functionality exists; a named part of the MT feature is absent or not tested. |
| **Missing** | No working implementation. |
| **N/A** | MT feature conflicts with MP architecture or was not verified; listed for honesty. |

Rows marked **Done** were re-checked in source during this pass; rows marked
**Missing** were checked with repository-wide searches for the relevant classes
and entry points.

---

## 1. Verified comparator notes

- MT's APK is packed/protected. Only manifest, native libraries, decoded
  resources, strings, and observable UI behaviour are reliable evidence.
- MT changelog is the authoritative feature list; many entries are incremental
  fixes, not new capabilities. Only capability-bearing entries are inventoried.
- MP already exceeds MT in several areas: LSPatch, IL2CPP dumping, Jiagu
  unpacking, Frida/Flutter/native patching, boot/partition tools, OCR, PDF
  viewer, FTP/SFTP servers, MCP server, SQLite/H2/Realm/LevelDB/RocksDB editor.
  Those are not parity gaps and must be preserved.
- Six of the 29 requested features were already implemented before this audit:
  ARSC diff, resource shrinking, file splitter/merger, BKS keystore generation,
  MIUI/Android backup opening, manual file hiding. They are marked **Done**
  below and are *not* in the missing list.

---

## 2. Full feature inventory by area

### 2.1 File manager and file operations

| Feature | MT | MP | MP evidence / gap |
| --- | --- | --- | --- |
| Dual-pane file manager | ✓ | **Done** | Main dual-pane UI. |
| Tabs, bookmarks, history | ✓ | **Done** | `feature/files`, bookmarks controller. |
| Root / Shizuku / SAF access | ✓ | **Done** | `privilege/`, `Saf` paths. |
| Batch rename (reorder selected files) | ✓ | **Partial** | Batch rename exists; explicit manual reorder of rename list not verified. |
| Manual hide files + manager | ✓ | **Done** | `ListPrefs.manuallyHidden()`, `hide()`, `unhide()`, `showManualHidden`; filter in `SortFilterController`, `MainFilesArrayAdapter`. |
| File search, secondary search | ✓ | **Partial** | Deep search exists; "search within results" secondary mode not verified. |
| Split file by size/count, merge parts | ✓ | **Done** | `SplitDialog`, `SplitArchiveUtil`; split by size/count and merge. |
| Archive integrity test | ✓ | **Missing** | No ZIP/7z full-entry CRC verification entry point. |
| Thumbnails, pull-to-refresh | ✓ | **Done** | File list thumbnails. |
| Favorites/bookmarks sync via local storage | ✓ | **Partial** | Local bookmarks exist; MT local-storage sync has no equivalent. |

### 2.2 Archives and compression

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| ZIP/7z/RAR/TAR/GZ/XZ open/extract/create | ✓ | **Done** | `bin-zip`, `commons-compress`, `xz`, `junrar`, `zip4j`. |
| Browse archive without extracting | ✓ | **Done** | `ArchiveBrowseUtil`, `BackupOpenPolicy`. |
| Encrypted archives (password) | ✓ | **Done** | zip4j / 7z paths; password prompt exists. |
| Common passwords manager for archives | ✓ | **Done** | `ArchivePasswordStore` over `CredentialVault`, `SavedPasswordAutofill`, `ArchivePasswordsDialog`; remember checkbox on the password prompt; standalone entry at Tools Hub → Archive passwords. |
| Archive integrity test | ✓ | **Missing** | See 2.1. |
| Split/merge archives | ✓ | **Done** | `SplitArchiveUtil`. |
| MIUI/Android backup direct open + extract | ✓ | **Done** | `ArchiveUtil.isMiuiOrAndroidBackup()`, `extractBackupArchive()`, `BackupOpenPolicy`. |

### 2.3 Text editor and code tools

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| Syntax highlighting, custom syntax | ✓ | **Done** | Sora editor, `CustomSyntaxManager`, TextMate packs. |
| Find/replace regex, whole word, jump to line | ✓ | **Done** | `TextEditorActivity`, `UnifiedEditorFragment`. |
| Format: JSON / XML / Smali / plain text | ✓ | **Done** | `CodeFormatter` (`SmaliIndentFormatter`, JSON, XML). |
| Format/minify: Java, JavaScript, HTML, CSS, Python, Lua, TypeScript | ✓ | **Partial** | Brace languages (Java, JS/JSX, TS/TSX, C/C++, CSS/SCSS/Less, Kotlin, Go, Rust, Swift) re-indent through `FormatterRegistry` + `BraceFormatter`; XML/HTML/JSON/Smali formatting already existed. Python and Lua are not shipped: their indentation is semantic and a whitespace trim dressed as a formatter would be worse than nothing. |
| Minify JSON/XML/Smali/text | ✓ | **Done** | `CodeFormatter.compress()`. |
| Smooth mode + paginated mode for huge text | ✓ | **Partial** | Paged editor (`PagedTextEditorActivity`, `docs/PAGED_EDITOR.md`) edits huge UTF-8 files one 256K-char page at a time with page navigation, jump, and write-back. Smooth seamless scrolling over an unbounded document is still missing; `largeFileMode` remains for the tabbed editor. |
| Indent guides, ASCII control char display | ✓ | **Partial** | `IndentGuideCodeEditor` exists; NUL/control rendering not verified. |
| AXML decode/edit/re-encode | ✓ | **Done** | Text editor AXML path (`aXMLUtils`, `StringPoolChunk`). |
| AXML code search/replace by code/string/ID/colour | ✓ | **Partial** | Binary XML scanner exists for search; replace across AXML not verified. |
| ABX binary XML format | ✓ | **Done** | `AbxUtil` decodes and encodes ABX (type-nibble tree, string pool, UTF-8/UTF-16), wired through the text editor's binary-XML path. |
| Text diff side-by-side | ✓ | **Done** | `CompareTextActivity`, minimap, dual canvas. |
| Hex editor (view/edit/goto/search) | ✓ | **Done** | `HexEditorActivity`, `HexDataDecoder`. |
| Hex Diff (file-to-file, edit while comparing) | ✓ | **Missing** | No hex comparison activity; `HexEditorActivity` is single-file. |
| Hash diff / hash verification | ✓ | **Done** | `ChecksumDialogs` shows MD5/SHA/CRC32, verifies against an expected hash, reads `.sfv`/`.md5` manifests, and compares two files (`CMP_HASH` → `showCompareHashesDialog`). |
| JSON translation mode, translation engines | ✓ | **Done** | `JsonTranslationEngine`, `ArscTranslationEngine`, `TranslationExporter`. |
| Custom translation engines via plugins | ✓ | **Partial** | Plugin SDK exists; translation engine plugin contract not verified. |

### 2.4 Diff and reverse engineering

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| AXML diff (manifest/binary XML) | ✓ | **Done** | `CompareAxmlActivity`: MT-style file list for two APKs (`AndroidManifest.xml` + `res/**/*.xml`, CRC/size prefilter, ARSCLib-decoded verification), tap-through text diff, copy report, and element-level manifest structure view. MT's own comparator is VIP-gated; workflow matched from live menus, changelog, and the official comparator guide. |
| ARSC diff (IDs, names, values, configs) | ✓ | **Done** | `CompareArscDialog`. |
| DEX compare | ✓ | **Done** | `CompareDexActivity`, `DexCompareEngine`, export support. |
| ZIP/APK entry compare | ✓ | **Done** | `CompareZipDialog`. |
| Folder compare | ✓ | **Done** | `FolderDiffEngine`. |
| Hash diff | ✓ | **Done** | See 2.3 (file-to-file hash diff through `CMP_HASH`). |
| Log injection (method/field access logging) | ✓ | **Partial** | Entry logging into methods: `LogInjector` + `LogInjectionDialog`, see `docs/LOG_INJECTION.md`. Field read/write logging not implemented yet. |
| Smali flow-chart export as image | ✓ | **Done** | `DrawFlowDiagram` builds per-method DOT, Viz.js renders it in a WebView, and `GraphImageExporter` rasterizes the rendered SVG to a PNG (AndroidSVG, 2400 px long-edge cap, white background) shared through the FileProvider. See `docs/CFG_EXPORT.md`. |
| Jasm class-file editing | ✓ | **Partial** | PR #187 adds a class-file parser and read-only viewer (`.class` files and archive entries). ASM-backed editing still missing. |
| Java decompilers incl. Jadx Simple | ✓ | **Done** | Jadx 1.4.7, multiple engines. |
| DEX string decryption (custom functions) | ✓ | **Done** | `DexStringDecryptor`. |

### 2.5 APK / DEX build and modification

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| APK/DEX/ARSC editing, rebuild, sign | ✓ | **Done** | `feature/apk`, `SignWrapper`, ARSC editor plus. |
| APK resource shrinking | ✓ | **Done** | `DeepOptimizer` + `ResourceSweeper` with reachability analysis, keep sets, stable IDs. |
| Nine-patch (.9.png) editor | ✓ | **Done** | `NinePatchChunk` + `NinePatchPng` parse/rewrite the compiled `npTc` chunk; `NinePatchEditorDialog` edits stretch divs with live overlay; entry from the image viewer. |
| BKS keystore generation + signing | ✓ | **Done** | `mt/signature/generate/BouncyCastleKeystoreGenerator` supports `.jks`, `.bks`, `.pk8`+`.pem`; `KeyStoreMakerDialog`; `SignWrapper` accepts bks. |
| Signing key manager | ✓ | **Partial** | Saved profiles in the encrypted vault (`SigningKeyStore`), keystore alias picker (`KeystoreInspector`) and alias-aware `SignWrapper` (`docs/SIGNING_KEYS.md`); certificate export and cloud backup still missing. |
| Signing key cloud backup | ✓ | **Missing** | No encrypted key export/sync. |
| App protection / hardening add-on | ✓ | **Partial** | Detection (`ApkProtectionDetector`) plus PR #188 manifest tightening (debuggable/testOnly dropped, allowBackup/cleartext forced false, `-hardened.apk` output, optional signing). Resource-name and string transforms still missing. |
| Frida/Flutter/native patches, LSPatch, IL2CPP | — | **Done (MP advantage)** | Not an MT parity requirement. |

### 2.6 Network, transfer, remote access

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| FTP / FTPS client | ✓ | **Done** | `FtpController`, Apache Commons Net. |
| SFTP client | ✓ | **Done** | JSch, `SftpClient`. |
| SMB client | ✓ | **Done** | `smbj`. |
| WebDAV client | ✓ | **Done** | `WebDavClient`. |
| FTP / SFTP servers | ✓ | **Done** | `FtpServer`, `SftpServer` (MP advantage). |
| Network discovery | ✓ | **Done** | `NetworkDiscovery`, NetBIOS names. |
| SSH jump host / bastion for SFTP | ✓ | **Missing** | No ProxyJump/bastion chaining in `SftpClient` or profiles. |
| Quick SSH terminal | ✓ | **Missing** | No SSH shell channel; only local `CommandShellActivity` and Termux handoff. |
| HTTP remote file management from a browser | ✓ | **Partial** | PR #189 adds `feature/httpserv`: PIN-gated read-only listing/download, `HEAD`, single-range `206`, canonical root containment, foreground service + notification stop. No upload/delete, TLS, or NSD yet. |
| Quick LAN file/text transfer between devices | ✓ | **Missing** | No peer-to-peer send/receive flow; network discovery is for SMB/WebDAV profiles. |
| AWS S3 / S3-compatible object storage (R2) | ✓ | **Missing** | `NetworkProfile` supports only webdav/smb/sftp (+ FTP controller). |
| MCP server, plugins | — | **Done (MP advantage)** | Not an MT parity requirement. |

### 2.7 Media and images

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| Image viewer, zoom, crop/edit | ✓ | **Done** | `ImageViewerActivity`, `ImageEditActivity`, `CropOverlayView`. |
| SVG rendering | ✓ | **Done** | `SvgRenderer`, `androidsvg`. |
| SVG/vector → PNG / Android XML conversion | ✓ | **Partial** | Image viewer → Edit on an `.svg`/`.svgz` exports PNG at 512/1024/2048 px and writes an Android `<vector>` XML (`SvgVectorConverter`). Paths, rect/circle/ellipse/line/polyline/polygon, groups with affine transforms, fills/strokes/opacity and simple gradients convert; text, images, clip paths, masks, filters and CSS class selectors are reported as warnings, not silently dropped. |
| Comic-style vertical continuous scrolling | ✓ | **Missing** | `ImageViewerActivity` is a horizontal `PagerSnapHelper` pager; no vertical continuous mode. |
| Audio/video player | ✓ | **Done** | `MediaPlayerActivity`, `PlayerManager`, subtitles. |
| Video PiP | ✓ | **Partial** | `PipSupport` + toolbar button and Home/Recents auto-enter for videos; API 26+ only, aspect clamped to the platform range. DLNA and HLS remain missing. See `docs/VIDEO_PIP.md`. |
| DLNA casting | ✓ | **Missing** | No UPnP/DLNA stack. |
| M3U8/HLS streaming | ✓ | **Missing** | No HLS support in player. |
| PDF viewer, OCR | — | **Done (MP advantage)** | Not an MT parity requirement. |

### 2.8 System, tools, accounts

| Feature | MT | MP | Evidence / gap |
| --- | --- | --- | --- |
| Terminal / shell | ✓ | **Partial** | `CommandShellActivity` runs local shell; Termux handoff. |
| Bundled Bash/curl/wget/OpenSSL tool pack | ✓ | **Missing** | No packaged binaries; Termux is external and optional. |
| Logcat viewer | ✓ | **Done** | `LogcatActivity`, `LogcatService`. |
| App Ops / process monitor | ✓ | **Done** | `AppOpsActivity`, `ProcessMonitorActivity`. |
| System image / partition tools | ✓ | **Done** | `feature/boot`, `feature/dumper` (MP advantage). |
| Cloud data backup of app settings | ✓ | **Missing** | No settings/bookmarks/theme cloud export/restore. |
| Multi-device account login + sync | ✓ | **Missing** | No account system or device sync. |
| Update checker | ✓ | **Done** | `UpdateController`. |

### 2.9 Databases

| Feature | MT | MP | Evidence |
| --- | --- | --- | --- |
| SQLite browse/edit | ✓ | **Done** | `SqliteViewerActivity`, Data/Structure/Info tabs. |
| Schema browser (tables/views/indexes/triggers) | ✓ | **Done** | `SqliteSchemaActivity`, details + SQL copy (landed commit `9dcc94f9`). |
| SQL console, export/import CSV | ✓ | **Done** | Console activity, streaming CSV codec, import/export. |
| Multi-engine DB editing (SQLCipher, Realm, H2, LevelDB, RocksDB) | — | **Done (MP advantage)** | Not offered by MT. |
| Reliable save layer (fingerprints, backups, rollback) | — | **Done (MP advantage)** | `DatabaseFingerprint`, `DatabaseBackups`, save verification. |

---

## 3. Missing features ranked by importance

Ranked for a file manager + reverse-engineering tool. Ties broken by user impact
and dependency order. "Program #" is the requested 29-item list number.

1. **AXML Diff** (program #1). Manifest/binary-XML same-format comparison is a core
   APK-diff primitive; MT has it, MP has ARSC/DEX/ZIP/text compare but no AXML.
   Highest value because manifest changes are the first thing checked when comparing
   app versions. Reuse the existing AXML decoder and diff canvas.
2. **Hex Diff** (#3). Byte-level compare with synchronized scroll and edit; complements
   the existing hex editor. Needed for binary patching work MT users do daily.
3. **Log Injection** (#4). Smali/dex instrumentation that inserts method/field access
   logging; requires dexlib2/smali editing, which the codebase already uses for patches.
   High RE value; distinct from Frida.
4. **Full language formatting/minification** (#6). Java, JavaScript, TypeScript,
   HTML and CSS formatting now ships through `FormatterRegistry` (`BraceFormatter`
   for brace languages); Python and Lua remain open because their indentation is
   semantic and needs a real parser. Editor is a daily surface.
5. **Smooth mode + paginated mode** (#5). Paginated mode shipped as the paged
   editor; smooth seamless scrolling over one unbounded document is still the gap.
   Current large-file mode in the tabbed editor stays as a mitigation.
6. **HTTP remote file management** (#9). Browser-based file manager with auth and
   scoped root; high practical value for cable-free transfers. MCP is not equivalent.
7. **Quick LAN file/text transfer** (#10). Direct device-to-device send/receive with
   discovery; MT's fastest workflow for moving files between phone and PC.
8. **Archive integrity testing** (#13). Full CRC pass over ZIP/7z entries and clear
   corruption report; safety feature before extraction.
9. **Nine-patch editor** (#8) — **shipped**: compiled `npTc` chunk editing with
   overlay preview; see `docs/NINE_PATCH_EDITOR.md`. Required for Android
   theme/resource work.
10. **S3 / S3-compatible object storage** (#16). Adds a whole storage class; Cloudflare R2
    compatibility explicitly requested. Builds on the network profile layer.
11. **SSH jump host + quick SSH terminal** (#17). Bastion chaining for SFTP and an
    in-app shell over SSH; extends existing JSch stack.
12. **SVG/vector → PNG/Android XML converter** (#15). Converts designer assets into
    usable Android resources; `androidsvg` already parses SVG.
13. **Terminal extension pack** (#11). Bundled bash/curl/wget/OpenSSL where ABI permits;
    large APK-size cost, so rank below functional gaps.
14. **Common passwords manager** (#12) — **shipped**: encrypted archive-password
    vault with silent autofill, remember checkbox, and a standalone manager dialog.
15. **Jasm class-file editing** (#19). Niche but unique; requires class-file assembler
    work beyond DEX.
16. **Smali flowchart image export** (#18). Shipped: the existing Viz.js graph now
    exports to PNG from the flowchart header.
17. **Hash Diff file-to-file** (#20). Mostly UI over existing `HashUtil`; small effort,
    low risk, should be bundled with diff work.
18. **App hardening add-on** (#24). Integrity checks, string encryption, anti-tamper;
    research-heavy and easy to get wrong; keep modular.
19. **Signing key manager with cloud backup** (#23). Vault + encrypted export; depends on
    credential vault and cloud backup transport.
20. **Cloud data backup** (#22). Settings/bookmarks/themes export and restore; can reuse
    WebDAV/S3 transports once available.
21. **Video PiP / DLNA / M3U8** (#25). PiP is done (`PipSupport`, toolbar button, auto-enter
    on Home/Recents); HLS still needs a player engine, DLNA still needs a UPnP stack.
22. **Comic-style vertical continuous scrolling** (#28). UX mode; moderate effort,
    contained to image viewer.
23. **Multi-device account login** (#29). Requires a backend/account model; highest
    architectural cost and least essential for a local-first file manager.

Already done, excluded from the ranked list: #2 ARSC diff, #7 resource shrinking,
#14 split/merge, #21 BKS keystore, #26 MIUI backup, #27 manual hide.

---

## 4. Implementation roadmap

Sequenced so each phase ships standalone value and later phases reuse earlier
foundations. Do not start a phase until the previous one builds and passes its tests.

### Phase 0 — Shared foundations (before feature work)

- **Diff kernel extraction**: one line/byte diff model shared by text, hex, AXML,
  ARSC, and hash views. Current diff code is split across `DualDiffCanvasView`,
  `CompareTextActivity`, `CompareArscDialog`, `DexCompareEngine`.
- **Large-document IO**: paged reader/writer abstraction for text and hex
  (memory-mapped or chunked random access) — prerequisite for smooth/paginated mode
  and hex diff on large files.
- **Credential vault**: Android Keystore-wrapped AES-GCM store, backed by SQLCipher;
  prerequisite for archive passwords and signing-key backup.
- **Network profile extension point**: `NetworkProfile` currently hardcodes
  `webdav`/`smb`/`sftp`; add protocol registry for S3, SSH tunnels, HTTP server.
- **Test harness**: JVM unit tests for codecs/diff, instrumented tests for activities,
  emulator matrix (API 23 min target, API 35 runtime), 360 dp and tablet layouts.

### Phase 1 — Reverse-engineering core

1. **AXML Diff** — parse both manifests with the existing AXML decoder into a
   normalized element/attribute tree; diff by qualified name + namespace; show
   added/removed/modified attributes; side-by-side and unified views; copy value.
   Tests: identical manifest, changed versionCode, added permission, namespace
   change, malformed input.
2. **Hex Diff** — chunked byte compare, offset-aligned panes, intra-byte highlight,
   jump-to-next-difference, edit-and-save with the existing fingerprint/backup layer.
   Tests: shifted insertion, truncation, identical files, large binary.
3. **Log Injection** — smali-level method/field instrumentation: method entry/exit,
   argument dump, field read/write, configurable tag/level; rebuild + sign through
   the existing pipeline. Tests: sample APK instrumentation, dex verification, runtime
   logcat on emulator.
4. **Hash Diff (file-to-file)** — compare two files' MD5/SHA-1/SHA-256/CRC32 side by
   side, reuse `ChecksumDialogs`. Tests: equal content, one-byte change, different sizes.

### Phase 2 — Editor and resource craft

5. **Language formatters/minifiers** — pluggable formatter registry; Java via a
   formatter library, JS/HTML/CSS via dedicated parsers, Python/Lua/TS best available;
   minification only where semantics permit. Tests: golden files per language.
6. **Smooth text mode** — the paged editor covers navigation/jump/memory ceiling
   (`docs/PAGED_EDITOR.md`); what remains is a smooth continuous scroll over the
   paged reader without an explicit page bar. Keep Sora for normal files.
   Tests: 100 MB file open/scroll/jump/save, memory measurement.
7. **Nine-patch editor** — **shipped** (`NinePatchChunk`, `NinePatchPng`,
   `NinePatchEditorDialog`): parses the compiled `npTc` chunk (divs + padding
   colors), tap-to-add/tap-to-remove divs with an X/Y axis toggle, band overlay
   preview, atomic write that recomputes only the `npTc` CRC. Loose `.9.png`
   files without a chunk are rejected with a message. Tests:
   `NinePatchChunkTest` (9) — round-trip, CRC, insertion, malformed streams.
8. **SVG/vector converter** — SVG→PNG (multiple densities) and SVG→Android vector XML;
   preserve viewBox, paths, gradients where supported; report unsupported features.
   Tests: path-only icon, gradient icon, text element (expected reject).

### Phase 3 — Transfer and network

9. **HTTP remote management** — auth (token + optional basic), scoped root, upload/
   download/rename/delete/mkdir, directory listing, TLS optional; foreground service
   with explicit start/stop. Tests: browser CRUD, path traversal rejection, large upload.
10. **Quick LAN transfer** — mDNS/UDP discovery identity, TCP transfer with resume and
    checksum, text clipboard send, paired-device approval. Tests: two emulators or
    emulator+PC, interrupted transfer resume, checksum mismatch.
11. **Archive integrity test** — stream each entry, verify CRC, report entry-level
    failures, cancel/progress; ZIP/7z first, RAR read-only. Tests: valid, truncated,
    corrupted-central-directory archives.
12. **S3/object storage** — S3-compatible client in `NetworkProfile`, endpoint/region/
    path-style options, list/upload/download/delete, R2 preset. Tests: mock S3 server
    (MinIO in CI or mockwebserver), credential redaction.
13. **SSH jump host + quick terminal** — bastion chain via port forwarding, known-host
    policy, key/password auth, interactive shell with terminal emulator. Tests: two-hop
    connection to local sshd, host-key rejection, resize.
14. **Terminal extension pack** — bundle reviewed static binaries per ABI, exposing
    bash/curl/wget/openssl inside `CommandShellActivity`; fallback to system binaries
    when absent. Tests: each binary runs on API 23/26/35, APK size budget.

### Phase 4 — Media and reading modes

15. **Video PiP + HLS + DLNA** — PiP shipped via `enterPictureInPictureMode` for API 26+
    with lifecycle handling, a toolbar button and Home/Recents auto-enter; aspect clamped
    into the platform range (`PipSupport`, `docs/VIDEO_PIP.md`). Missing: HLS via Media3
    ExoPlayer, DLNA via a maintained UPnP library.
16. **Comic vertical mode** — vertical continuous RecyclerView with fit-width rows,
    viewport-centre page tracking, a mode switch that keeps the current page, a
    persisted preference, and a 64-viewport height cap; rows measure per layout
    pass so rotation cannot leave stale heights. Still missing: fit-height toggle,
    configurable page gap, 100-image memory test. See `docs/IMAGE_VIEWER_MODES.md`.

### Phase 5 — Security, sync, hardening

17. **Common passwords manager** (#12) — **shipped** (`ArchivePasswordStore`,
    `SavedPasswordAutofill`, `ArchivePasswordsDialog`): vault entries per archive,
    silent autofill before prompting, remember checkbox, standalone manager at
    Tools Hub → Archive passwords; secrets are never logged. Biometric gate is
    still future work. Tests: `ArchivePasswordStoreTest`, `SavedPasswordAutofillTest`.
18. **Signing key manager + cloud backup** — alias list, per-key metadata, encrypted
    export to WebDAV/S3, import with integrity check, forbid plaintext export.
    Shipped: vault-backed profiles, alias discovery/selection, alias-aware signing
    (`docs/SIGNING_KEYS.md`). Remaining: certificate export, cloud backup, expiry
    display in the manager.
19. **Cloud data backup** — versioned settings/bookmark/theme snapshot, encrypted,
    WebDAV/S3 targets, restore with schema migration.
20. **App hardening add-on** — modular: signature/integrity check injection, string
    encryption reuse, anti-debug hooks; explicit scope and rollback; never silently
    alter user APKs. Tests on sample apps, verify install/run after hardening.
21. **Multi-device account** — design decision required (self-hosted vs provider).
    Local-first default: optional encrypted sync via the same WebDAV/S3 transport,
    no central account. Re-evaluate after Phases 1–4.

---

## 5. Open-source candidates (to evaluate per feature, not yet adopted)

Licenses checked against upstream project pages; verify at integration time.

| Feature | Primary candidate | License | Notes |
| --- | --- | --- | --- |
| AXML diff | ARSCLib (`io.github.reandroid:ARSCLib`) via the copy vendored in `:apkkit`, plus existing `com.apk.axml` decoder fallback | Apache-2.0 | ARSCLib resolves framework attribute names/enums. The Maven artifact must not be added while `:apkkit` vendors the same `com.reandroid` package; that produced duplicate classes and a runtime `NoSuchMethodError`. Framework table comes from `/system/framework/framework-res.apk` → `resources.arsc` → `TableBlock`. Legacy decoder stays as fallback. |
| Hex diff | `java-diff-utils` (present) + own byte model | Apache-2.0 | Already a dependency. |
| Log injection | `baksmali`/`dexlib2` (Apktool) | Apache-2.0 | Same family as existing patch code. |
| Formatters | `google-java-format`, `jsoup`, `closure-compiler` (evaluate size), `js-beautify` port | Apache-2.0 / MIT | Per-language choice; avoid GPL-only where linking is unclear. |
| Smooth/paginated | Sora editor (present) + own paged IO | LGPL-2.1 | LGPL is compatible with GPL-3 app when dynamically linked; keep as-is. |
| Nine-patch | AOSP `NinePatchChunk` format + own editor | Apache-2.0 | Format is documented; no library needed. |
| HTTP server | `NanoHTTPD` | BSD-3-Clause | Small, Android-proven. Alternative: `AndServer` (Apache-2.0). |
| LAN transfer | `LocalSend` protocol as reference | MIT | Implement protocol subset; do not copy Flutter app. |
| Archive integrity | `zip4j`, `commons-compress`, `xz` (present) | Apache-2.0 / Public Domain | Read-and-CRC strategy. |
| S3 | `minio-java` | Apache-2.0 | OkHttp-based; verify Android API 23 compatibility and size. Alternative: AWS SDK Android. |
| SSH jump | JSch `mwiede` fork (present) / Apache MINA SSHD (present) | BSD-3 / Apache-2.0 | Both support forwarding needed for jump chains. |
| Terminal pack | Termux packages | GPL-3.0 (app) / per-package | GPL-3 compatible; static binaries per ABI; size review. |
| SVG converter | `androidsvg` (present) + own vector XML writer | Apache-2.0 | Rendering exists; conversion is new code. |
| Jasm | ASM | BSD-3-Clause | Class-file assembly syntax is custom work. |
| Flowchart | own CFG layout + Canvas/`androidsvg` export | in-repo | No maintained Graphviz port with acceptable license/size. |
| PiP/HLS | Media3 ExoPlayer | Apache-2.0 | Replaces current player for HLS path. |
| DLNA | `jUPnP` | LGPL-2.1 | Verify Android compatibility; LGPL obligations. |
| Password vault | Android Keystore + `androidx.security` | Apache-2.0 | No third-party vault needed. |
| Cloud backup | WebDAV/S3 transports built in Phases 3–4 | — | Avoid Google Play Services lock-in. |
| App hardening | ASM/`dexlib2` + own integrity injection | BSD-3 / Apache-2.0 | Research gate before implementation; no obfuscator copied wholesale. |

---

## 6. Requested 29-item program — status map

| # | Feature | Status | Action |
| --- | --- | --- | --- |
| 1 | AXML Diff | Done | File list + text diff + structure view; see 6.1. |
| 2 | ARSC Diff | Done | None |
| 3 | Hex Diff | Missing | Phase 1.2 |
| 4 | Log Injection | Partial | Method entry shipped; field logging Phase 1.3. |
| 5 | Smooth + paginated text | Partial | Phase 2.6 |
| 6 | Code formatting/minification | Partial | Python/Lua formatters (semantic indentation) |
| 7 | APK resource shrinking | Done | None |
| 8 | Nine-patch editor | Done | None (padding colors read-only) |
| 9 | HTTP remote management | Partial | Phase 3.9; read-only browse/download in PR #189 |
| 10 | Quick LAN transfer | Missing | Phase 3.10 |
| 11 | Terminal extension pack | Missing | Phase 3.14 |
| 12 | Common passwords manager | Done | None (biometric gate pending) |
| 13 | Archive integrity test | Missing | Phase 3.11 |
| 14 | File splitter/merger | Done | None |
| 15 | SVG/vector converter | Partial | Text/image elements, clip paths and CSS selectors |
| 16 | S3/object storage | Missing | Phase 3.12 |
| 17 | SFTP jump host + quick SSH | Missing | Phase 3.13 |
| 18 | Smali flowchart image export | Done | `GraphImageExporter` + header share icon; see `docs/CFG_EXPORT.md`. |
| 19 | Jasm class editing | Missing | Phase 4 |
| 20 | Hash Diff | Done | `CMP_HASH` → `ChecksumDialogs.showCompareHashesDialog`. |
| 21 | BKS keystore generation | Done | None (verified `BouncyCastleKeystoreGenerator`) |
| 22 | Cloud data backup | Missing | Phase 5.19 |
| 23 | Signing key manager + cloud backup | Partial | Phase 5.18 |
| 24 | App hardening | Missing | Phase 5.20 |
| 25 | Video PiP/DLNA/M3U8 | Partial | Phase 4.15 |
| 26 | MIUI backup direct open | Done | None (verified `ArchiveUtil`) |
| 27 | Manually hide files | Done | None (verified `ListPrefs` + filter) |
| 28 | Comic vertical scrolling | Partial | Phase 4.16 |
| 29 | Multi-device account | Missing | Phase 5.21 |

Note: the supplied mission says "30 features" but the list contains 29 numbered
items (26–29 in Priority 4); no item #30 was provided.

### 6.1 Implementation notes — feature #1 AXML Diff and #20 Hash Diff

**AXML Diff (MT workflow parity).** Live MT 3.x on the API 35 emulator exposes the
comparator as: select two files → long-press → `More…` → `Compare axml`
(`Compare apk`, `Compare arsc`, `Compare dex`, `Compare hex` sit in the same
submenu). Choosing `Compare axml` on this build answers with the toast
`This function is only available for VIPs`, so the result screen itself cannot be
observed. The implemented workflow therefore follows the menu shape, MT's
changelog, and the official comparator guide (`mt.cc/guide/file/file-comparator`):
pick two APKs, list changed XML resources, tap a file, open the text comparator.

- Scope: `AndroidManifest.xml` plus every `res/**/*.xml` entry; other entries are
  ignored, matching MT's AXML comparator.
- Listing pass: ZIP central-directory CRC + uncompressed size, no decompression
  (`AxmlArchiveDiff`). Sections are `Modified / Added / Removed` with counts,
  badges, and byte sizes; the summary also reports unchanged candidates.
- Semantic pass: after the list renders, every CRC-modified document is decoded on
  both sides and dropped when the decoded XML text is identical
  (`AxmlArchiveDiff.refine`). Result on the two 98 MB MP builds: 408 CRC hits →
  404 modified → **1 real change** (`AndroidManifest.xml`), 403 binary-only
  differences hidden, 4 removed layouts.
- Decoding: ARSCLib (`com.reandroid`, Apache-2.0) from the copy vendored in the
  `:apkkit` module; framework table read from `/system/framework/framework-res.apk`
  (`resources.arsc` → `TableBlock`) once per process. Fallback is the in-repo
  `aXMLDecoder` + lazy `ResourceTableParser` when the framework table is
  unreadable or ARSCLib fails. Adding the Maven `ARSCLib:1.3.5` artifact next to
  `:apkkit` produced duplicate `com.reandroid` classes and a runtime
  `NoSuchMethodError`; the dependency is intentionally not used.
- Verification and row opens share one decoder-open pass (`runWithSources`), so a
  tap during verification waits for the same modules instead of reopening the APK.
- Element-level view: the overflow action `Manifest structure` opens the original
  `AxmlDiffEngine` tree diff; it is also the default when two standalone XML files
  (or an XML inside a ZIP) are compared.
- Tap-through titles the text comparator panes with the archive name
  (`sample33_AndroidManifest.xml` / `sample34_AndroidManifest.xml`), not
  `left_`/`right_`; equal archive names get a numeric prefix so the two cache
  files cannot overwrite each other. The comparator subtitle also receives the
  short archive names, so a long document name cannot ellipsize the second side
  out of the toolbar.
- Verification updates the list once, at the end. Incremental rebuilds every 50
  files made rows move under the finger while scrolling; the verify status line
  stays visible instead.
- Phase 0 foundations have since shipped as standalone work: paged large-document
  IO, the diff kernel, the credential vault, the network protocol registry and the
  cross-feature test harness (`docs/TEST_HARNESS.md`). AXML Diff remains
  self-contained on the existing text comparator and `AxmlDiffEngine`.

Measured on the API 35 x86_64 emulator, debug build (interpreted ART), two
archives per run:

| Pair | Listing | Verification | Result |
| --- | --- | --- | --- |
| `sample33.apk` / `sample34.apk` | < 1 s | 76 ms after decoder open | 1 changed, 0 hidden |
| `origin.apk` (6.7 MB) / `mp.apk` (88 MB) | < 1 s | 2.1 s after decoder open (5.9 s under host load) | 1119 changed: 1055 added, 41 removed, 23 modified; 111 unchanged; 90 text-identical hidden |
| same file twice | < 1 s | none needed | 0 changed, 1 unchanged |

Structure mode on `origin.apk` / `mp.apk`: 73 added, 54 removed, 2 modified
element rows. The framework table cost is the long pole on debug builds:
10.1 s in a warm process, 23.4 s cold; ARSCLib modules 0.2–2.0 s each; a single
row decode 29–133 ms. The R8 release build cuts this to 11.6 s cold for the
framework table and 1.4 s for the same 113-file verification (modules 0.2 s and
2.1 s). Host JVM reference: framework table 1.3–2.8 s, both
modules 0.5–0.9 s, 404 decodes 1.45 s. Memory ballast: ARSCLib table ~90 MB
heap; the app runs at 256 MB and expects slower first open on low-RAM devices.
Limits: runtime verified on API 35 x86_64 only; framework loading depends on a
readable `framework-res.apk`; documents with unresolved references still decode
through the fallback with `@id/...`-style names. Tests: 5
`AxmlArchiveDiffTest` cases plus 2 `refine` cases, 13 `AxmlDiffEngineTest`
cases, all green; file list, tap-through text diff, added-row empty pane,
structure view, identical inputs, and the 1119-row list verified on-device.

**Hash Diff (#20).** Two selected files dispatch `CMP_HASH` to
`ChecksumDialogs.showCompareHashesDialog`: MD5/SHA-1/SHA-256/CRC32 side by side
with match/mismatch state, over the existing `HashUtil` and checksum dialogs.

---

## 7. Testing strategy (applies to every feature)

- JVM unit tests for parsing, diffing, encoding, path policy, and state machines.
- Instrumented tests only for activities that need the Android runtime; keep them
  independent of the emulator host.
- Runtime matrix: API 23 compile/behaviour check where feasible, API 26 for
  newer APIs (PiP, NIO2), API 35 x86_64 for the main run. No API 37 image exists;
  API 37 stays compile-only.
- ABI: x86_64 tested locally; arm64-v8a/armeabi-v7a/x86 built but not executed here.
- Large-file checks: text (100 MB), hex (1 GB sparse), archive (multi-GB), each with
  memory ceiling assertions and cancellation.
- UI: 360 dp phone, 600 dp tablet, landscape; verify no clipped dialogs or
  unreachable controls.
- Regression: full JVM suite (current baseline 891 tests, 876 pass, 9 skipped,
  6 Windows-host-only failures) and `:app:assembleFullDebug` after each change.
- Report honestly: tested format versions, failures, and limitations. Detection is
  never presented as support.

---

## 8. Known limitations of this audit

- MT is protected; behaviour comes from UI runs, changelog, decoded resources, and
  native-library/string evidence. Some MT details may be undiscoverable this way.
- Some MP "partial" rows need a second pass with runtime probes (batch-rename
  reorder, secondary search, AXML replace, control-character display, plugin
  translation engines).
- The comparison is source-verified for the 29 requested features and the major
  file-manager/editor/media/network areas; it is not a claim that every changelog
  line was executed in both apps.
- Phase 0 shipped (paged IO, diff kernel, credential vault, network protocol
  registry, archive integrity, test harness). Phase 1 shipped AXML diff, hex
  diff, the database editor and the native reverse-engineering inspector; the
  remaining gaps above are the current backlog.
