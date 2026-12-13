# AGENT.md — MP Manager vs MT Manager: Audit, Priorities, Research, Roadmap

Audit date: **2026-12-10**; PR disposition refreshed **2026-12-11**. Comparator: **MT Manager 2.26.12** (`bin.mt.plus`), the
capability list verified against the English changelog (releases through 2026-12-03),
decoded MT resources, and live UI on the API 35 emulator. MP side: `origin/main`
@ `13d8fa16` plus the open PRs listed in §1.2. Status in this document describes
**actual source files and emulator runs**, never README claims.

This is the feature roadmap. Lowercase `agent.md` in git is the same file; it
fulfils the "AGENT.md" deliverable. `MT-vs-MP-Manager-Comparison.md` keeps the
historical parity audit. UI/theme implementation is governed separately by
[`docs/UI_THEME_CONSISTENCY_PLAN.md`](docs/UI_THEME_CONSISTENCY_PLAN.md);
Historical §8 evidence stays in the active plan until its separate compaction
change moves it to `docs/UI_THEME_CONSISTENCY_HISTORY.md`; preserve that archive
and its references when present.
New screens and dialogs enter the active plan's adoption inventory in the same
change that implements them. A feature merge does not establish theme migration.

The implementation sketches and original author test counts below describe branch
proposals at the audit date. They are not merge or acceptance evidence. Current
review findings, independently executed checks and merge SHAs are recorded in
[`docs/PR_REVIEW_2026-12-11.md`](docs/PR_REVIEW_2026-12-11.md).

Status legend: **Done** = implemented and exercised; **Partial** = some part ships,
a named gap remains; **Missing** = no working implementation; **N/A** = out of
scope by operator decision or architecture.

---

## 0. Operating rules for every feature

1. **Research gate first.** Before writing code for a feature, verify the strongest
   open-source candidates on GitHub (stars, license, last push, archived flag),
   record the verdict in §4, and state why we reuse or rebuild.
2. **One feature = one PR** rebased on current `origin/main`; the diff contains only
   that feature (plus its tests and docs).
3. **Priority order guides new feature work.** Explicit operator direction, active
   UI work and repair/merge work take precedence over the proposed P0/P1 sequence.
4. **No fake commits.** Real code, real tests, real emulator evidence. No empty
   commits, no “trigger build” noise.
5. **Preserve working features.** Every change runs at least the touched feature's
   unit tests plus a build. Never reformat or refactor unrelated areas in a feature PR.
6. **Pin and license-check.** Every new dependency is pinned, listed in §6, and its
   license is recorded. GPL-3.0 (this app) accepts Apache-2.0, MIT, BSD, LGPL-2.1
   (dynamic), GPL-3.0. GPL-2.0-only is **not** linkable; AGPL is avoided.
7. **Performance budgets are enforced** (§7.3), not aspirational.
8. **Test on the emulator** for every user-visible flow, not just JVM tests.
9. Keep `CONTRIBUTORS_CHANGELOG.txt` and `docs/screenshots/` untouched in feature
   branches. Database androidTests may change for database-runtime work; preserve
   unrelated coverage.
10. **Same-change UI intake.** Preserve the active UI plan's authority, shared
    `MpFields`, builder-context construction and adoption/restoration gates.
11. **Reuse in-repo foundations before writing new code.** Search for an existing
    helper, shared control or utility first (`ui/common`, `util/`, `data/prefs`,
    feature-level shared components) and extend it instead of duplicating logic;
    a second implementation of the same behavior is a defect even when it works.
    When nothing fits, build the new piece as a reusable shared component rather
    than a one-off, so the next feature reuses it.
12. **UI freeze during domain restructuring.** While the maintainer is actively
    closing the UI plan's waves, domain moves (the `re/` boundary work) relocate
    screens verbatim: no shared-component re-splicing, no layout edits, no dialog
    restyling in move changes. Moved surfaces keep their open wave gates exactly
    as they were; rebuilding them against `MpFields` / `UiButtons` / `BaseDialog`
    happens in later slices coordinated with the owning wave's closure, one
    surface at a time. Move changes may touch imports, package paths, manifest
    entries and facade call-sites — never rendering or interaction code.
13. **Domain gate is load-bearing.** `re/` is a vertical-slice domain: its
    engines and screens live together, and code outside it may only import
    `re.api.*` (the composition root `App.java` binds the impl). The JVM gate
    (`ArchRulesTest`) enforces this; its allow-lists are a ratchet — they
    shrink, never grow: new violations fail CI, and every entry names the
    batch that resolves it and dies in that batch's commits. Moving files
    into `re/` (or any future domain) is a pure move in the rule-12 sense:
    package declarations, imports, manifest entries, facade call-sites and
    minimal visibility widenings only — update import lines rather than
    FQN-ifying call-sites, keep body text as it read before, and let
    refactors land as their own commits. Extending the domain, spinning up a
    second one, and the anti-patterns are documented in
    `docs/DOMAIN_BOUNDARIES_PLAN.md` (§ "Extending the domain").

---

## 1. Complete feature inventory

### 1.1 Shipped and merged on `main`

| Area | Features | Evidence |
| --- | --- | --- |
| File manager | Dual pane, tabs, bookmarks, history, root/Shizuku/Dhizuku/SAF, batch rename, manual hide, split/merge, search incl. archives, thumbnails, checksums, recycle bin | `ui/main`, `feature/files`, `util/archive/SplitArchiveUtil`, `ListPrefs` |
| Archives | ZIP/7z/RAR/TAR/GZ/XZ open/extract/create, browse-in-place, encrypted archives, MIUI/Android backup open, integrity CRC test (#172), split/merge | `bin-zip`, `commons-compress`, `xz`, `junrar`, `zip4j`, `ArchiveIntegrityChecker` |
| Editors | Sora code editor, AXML decode/edit, ABX, hex editor, text/hex/ARSC/AXML/DEX/ZIP/folder diff, hash diff, JSON translation, custom syntax, formatter registry (#177) | `ui/editor`, `feature/diff`, `FormatterRegistry` |
| Paged IO | 256K-char page files, IO-thread content, jump/save (#185) | `PagedTextEditorActivity`, `PagedTextFile` |
| APK build | Decompile/rebuild, JADX, multi-DEX, dex/ARSC editors, manifest quick edit, AAPT2 optimize, signing, BKS/JKS generation, signing profiles (#186), resource shrinking, nine-patch editor (#176), SVG/vector conversion (#178), hardening slice 1 manifest rules (#188), log injection entry (#183) | `feature/apk`, `SignWrapper`, `NinePatchEditorDialog`, `SvgVectorConverter`, `ManifestHardening`, `LogInjector` |
| RE | Native RE (#165), DEX compare, string decryption, Smali CFG + PNG export (#184), class-file viewer (#187), protection detection, LSPatch, IL2CPP dumper, Jiagu unpacker, Frida/Flutter/native patches | `feature/re`, `feature/jasm`, `feature/payload`, `ui/viewer` |
| Databases | SQLite browse/edit/schema/console/CSV/import/export, SQLCipher, H2/Realm/LevelDB/RocksDB viewers with runtime-downloaded libs (SHA-256 verified) | `feature/sqlite`, `feature/database`, `DatabaseRuntimeLibs` |
| Network | FTP/FTPS/SFTP clients, SMB, WebDAV, FTP/SFTP servers, discovery, encrypted profiles, ordered protocol registry (#173), archive password vault (#175) | `feature/network`, `CredentialVault` |
| Media | Audio/video player + mini player, subtitles, PiP (#181), image viewer/editor, EXIF, PDF, SVG, Lottie, comic mode (#180) | `ui/viewer`, `PipSupport`, `ComicLayoutPlanner` |
| System/AI | Command shell, logcat, App Ops, process monitor, partition/boot tools, OCR, MCP server, plugins, update checker | `feature/system`, `mcp`, `sdk` |
| Docs/tests | `docs/*.md` per feature, JVM tests, cross-feature harness (#174) | `docs/TEST_HARNESS.md` |

MP advantages over MT (preserve, do not rebuild): LSPatch, IL2CPP dumping, Jiagu
unpacking, Frida/Flutter/native patching, boot/partition tools, OCR, PDF viewer,
FTP/SFTP servers, MCP server, SQLite/H2/Realm/LevelDB/RocksDB editor, plugin SDK.

### 1.2 Newly added in this cycle (what changed recently)

Merged PRs:

| PR | Feature | Notes |
| --- | --- | --- |
| #162 | Database editor suite | SQLite schema/console/CSV + other DB engines |
| #163 | AXML diff | Manifest/resource text compare with ARSCLib decode + semantic refine |
| #164 | Hex diff | File-to-file byte compare with edit |
| #165 | Native RE | ELF/native inspection |
| #166 | Paged IO | Large-document page layer |
| #170 | Diff kernel | Shared diff model |
| #171 | Credential vault | Keystore-wrapped AES-GCM store |
| #172 | Archive integrity | Per-entry CRC + size verification |
| #173 | Network protocol registry | Ordered `NetworkProtocol` implementations |
| #174 | Cross-feature harness | Test scaffolding |
| #175 | Archive passwords | Vault kind `archive`, silent autofill, manager screen |
| #176 | Nine-patch editor | Compiled `npTc` stretch regions, atomic write |
| #177 | Formatter registry | `FormatterRegistry` + `BraceFormatter` (Java, JS/TS, CSS, C/C++, Kotlin, Go, Rust, Swift) |
| #178 | SVG conversion | PNG 512/1024/2048 + Android vector XML |
| #179 | Tanvir UI | Icon cache, Open With grid, persisted MIME toggle |
| #180 | Comic mode | Continuous vertical reading |
| #181 | Video PiP | Toolbar + auto-enter, API 26+ |
| #183 | Log injection (entry) | Smali instrumentation, constructor-after-super, library skip |
| #184 | CFG PNG export | Viz.js SVG → AndroidSVG → PNG |
| #185 | Paged editor | 256K-char pages, jump/reload/save |
| #186 | Signing profiles | `Credential.KIND_SIGNING`, alias picker |
| #187 | Jasm part 1 | Dependency-free `.class` parser + viewer |
| #188 | Hardening slice 1 | Manifest tightening, `-hardened.apk`, optional signing |

Repair/merge snapshot, 2026-12-11 after #205 (refresh when this queue settles):

| PR | Feature | State |
| --- | --- | --- |
| #189/#196 | HTTP server and writes | OPEN — bounded clients, Stop, active documents and read-only defaults under verification |
| #191/#194/#213 | Log exits/fields/options | OPEN — register and branch encoding plus bounded dialog under verification |
| #192 | Docs audit | OPEN — restore UI-plan authority and refresh reviewed status |
| #193/#195 | Jasm listing/editor | OPEN — model/IPC bounds, frame preservation, literal parsing and drafts under verification |
| #198 | DEX string encryption | OPEN — literal identity, UTF-16 and branch encoding under verification |
| #199 | Signing material export/import | MERGED after protected-export repair; independent PEM import preserved |
| #200 | Python/Lua formatters | MERGED after semantic/literal/continuation repair |
| #201/#202 | Paged editor cache/search | MERGED after Save/revisit and search/Discard repair |
| #203 | LAN transfer | OPEN — staging, lifecycle, permission and Stop/publication under verification |
| #204/#208 | S3/R2 and archive creation | OPEN — no-clobber folders, region and encrypted nested write-back under verification |
| #205 | Theme color/syntax editor | MERGED after imported/provider scrim Save/reopen/Reset repair |
| #210/#212 | Web detection / SQLite metadata | MERGED after dependency-role and PRAGMA fallback repairs |
| #211 | Native RE | OPEN — UI thread, source/write-back and save recreation under verification |
| #216 | EPUB reader | OPEN — bounded reads, paths, resource boundary and lifecycle under verification; theme adoption pending |
| #217 | PDF reader settings | OPEN — contrast/zoom, fit and shared control repairs under verification |
| #218 | Batch rename order | OPEN — nonadjacent moves, accessible actions and destination protection under verification |
| #219 | Simplified Chinese translation | OPEN — duplicate resource and filtered-count repair under verification |

#197/#206/#207/#209/#214/#215 are also merged. Review findings and exact independent
evidence belong in `docs/PR_REVIEW_2026-12-11.md`; rows marked under verification are
not acceptance claims. Later branch implementation sketches retain historical context.

### 1.3 Partial features — exact gap

| Feature | Ships today | Missing part |
| --- | --- | --- |
| Log injection | Method entry (#183); exits (#191 open); field reads/writes (#194 open) | Argument/return-value dump; configurable level |
| Jasm | Class summary (#187); bytecode listing (#193 open); method-body editing (#195 open) | Method/field creation; header edits; switch/`invokedynamic` text forms; archive write-back |
| Formatting | JSON/XML/Smali + brace languages; repaired Python/Lua (#200) | Minification only where safe |
| Smooth editing | Paged editor, large-file mode; repaired cache/search (#201/#202) | Broader continuous-scroll/restoration acceptance |
| Signing manager | Encrypted profiles, alias picker; protected P12/public certificate export and keystore/PEM import (#199) | Cloud backup stays scrapped |
| Hardening | Manifest tightening (#188); string encryption (#198 open) | Control-flow/anti-tamper transforms, resource rename |
| HTTP file manager | Browse/download (#189 open); write/delete/mkdir routes (#196 open) | Browser write UI, session cookie, rename, progress, ZIP download |
| Nine-patch | Stretch regions, padding/colors preserved | Editable padding/color values (read-only today) |
| Comic | Continuous vertical | Fit-height toggle, page gap setting, 100-image memory test |
| AXML | Decode/edit/save, code search | Replace by code/string/ID/colour across AXML |
| Batch rename | Rename + numbering | Manual reorder of the rename list |
| File search | Deep search, archive search | Secondary “search within results” mode |

### 1.4 Missing vs MT Manager

Critical workflow gaps (feed §3 P0/P1):

1. **Field access logging** — half of MT's log injection; developers inspect fields constantly.
2. **Jasm editing** — MT edits class files; MP only reads metadata and bytecode.
3. **HTTP write operations** — read-only view is shipped as a PR; upload/delete/mkdir/rename complete the browser workflow.
4. **Hardening transforms** — PR #198 proposes string encryption; control-flow and anti-tamper transforms remain separate gaps.
5. **Signing key export/import** — profiles exist in the vault; PR #199 adds protected PKCS#12 and public certificate export plus keystore/PEM import.
6. **Python/Lua formatting** — repaired scanner formatters merged in #200; broader language formatting remains incremental.
7. **Smooth continuous editing** — cache/search repairs merged in #201/#202; broader ergonomics remain incremental.
8. **Quick LAN transfer** — no phone↔PC/phone peer flow without a configured server.
9. **S3/R2 storage** — requested explicitly; blocked on nothing technical now that the network registry exists.
10. **SSH jump host + SSH shell** — SFTP exists; bastion chaining and an in-app SSH terminal do not.

Lower-priority / deferrable:

11. Terminal extension pack (bundled bash/curl/wget/openssl) — large APK cost, Termux handoff exists.
12. HLS streaming (Media3) and DLNA casting (jUPnP).
13. Comic viewer settings; batch-rename reorder; secondary search; AXML replace.
14. Nine-patch padding/color editing.

Out of scope / operator decisions:

- **Cloud settings backup** — built once, explicitly scrapped by the operator. Do not reintroduce.
- **Multi-device account login + sync** — no backend, no account model; N/A until re-requested.
- Bundling Google Play Services for LAN transfer — rejected (lock-in).

---

## 2. MT Manager parity analysis

MT's capability-bearing changelog entries (2.14–2.26) map to MP as follows: file
manager, archives, editor core, resource/DEX editing, signing, databases, media and
network clients are at parity or ahead; the live gaps are the ten items in §1.4.
MT features MP must **not** copy as-is: its account/VIP gating, cloud lock-in, and
bundled proprietary tool packs.

Where MT is structurally ahead:

- **Class-file workflow**: MT opens `.class` inside APKs, shows Jasm text, edits it,
  reassembles and writes back into the archive in one flow. MP stops after viewing.
- **Instrumentation breadth**: MT logs method entry/exit, field reads/writes and
  arguments in one pass. MP has entry/exit (exit PR open) only.
- **Protection pipeline**: MT offers string encryption/control-flow as a one-tap
  add-on. MP now encrypts string literals (#198 open) but has no control-flow
  transform.
- **Browser file manager**: MT serves a writable HTTP view. MP's PR #189 is read-only.
- **Portable signing keys**: MT exports/imports signing material; MP now does too
  (#199 open) but has no cloud sync.

Where MT is behind MP: plugin SDK/MCP, FTP/SFTP servers, database engines, Jiagu/
IL2CPP/Frida tooling, boot/partition tools, PDF/OCR. No work needed there.

---

## 3. Priority analysis (P0 > P1 > P2 > P3)

Ranking rule: unblock the flagship RE workflow first, then daily file/transfer work,
then protection and long-tail parity. Effort is the deciding tiebreaker inside a
priority band. Active operator-directed repair and UI work takes precedence.

### P0 — finish the flagship RE workflow (all three slices on PR branches)

| Order | Feature | Why P0 | State |
| --- | --- | --- | --- |
| **P0.1** | Field read/write logging (log injection slice 3) | Completes the only partial flagship feature; every RE session uses fields; no new dependency (dexlib2/smali already present) | PR #194, stacked on #191 |
| **P0.2** | Jasm edit → assemble → save (part 3) | MT's signature class-editing capability; ASM 9.8 already added; closes the last read-only RE surface | PR #195 |
| **P0.3** | HTTP file manager write slice | Read-only server is already written and tested; upload/delete/mkdir turn it into MT's browser workflow; daily cable-free transfer | PR #196, stacked on #189 |

### P1 — high-value parity (in order)

| Order | Feature | Why P1 | Effort |
| --- | --- | --- | --- |
| **P1.1** | Hardening slice 2: string encryption, then anti-tamper/control-flow | PR #198 under repair; anti-tamper/CFO remain separate work | L |
| **P1.2** | Signing certificate/key export + import (PEM, PKCS#12, BKS) | PR #199 merged after repair; protected P12 + public certificate export, keystore/PEM import | S–M |
| **P1.3** | Python/Lua formatters | PR #200 merged after literal/continuation/clause repair and semantic checks | M |
| **P1.4** | Smooth continuous scroll + cross-page search for paged editor | Daily editor ergonomics; reuses `PagedTextFile`, no new dep | M |
| **P1.5** | Quick LAN transfer (LocalSend protocol subset) | High daily value; NSD + existing sockets; Apache-2.0 reference | M–L |
| **P1.6** | S3 / R2 network profile (minio-java) | Explicitly requested storage class; fits `NetworkProtocolRegistry` | M |

### P2 — parity polish

| Order | Feature | Notes |
| --- | --- | --- |
| P2.1 | AXML in-editor replace by code/string/ID/colour | Extends existing binary-XML scanner |
| P2.2 | Secondary search in results; batch-rename reorder | Small UI work over existing models |
| P2.3 | Comic settings (fit-height, page gap) + 100-image memory test | Contained to image viewer |
| P2.4 | Nine-patch padding/color editing | Extend `NinePatchChunk` encode path |
| P2.5 | HLS playback via AndroidX Media3 | Player swap for the HLS path only; PiP already works |
| P2.6 | SSH jump host + SSH shell (sshj/MINA) | Extends SFTP profiles; separate from P1.6 |
| P2.7 | DLNA casting (jUPnP) | Verify license/Android compatibility first |

### P3 — low frequency / high cost

| Order | Feature | Notes |
| --- | --- | --- |
| P3.1 | Terminal extension pack (bundled bash/curl/wget/openssl) | Per-ABI binaries, APK size, per-package licenses |
| P3.2 | Multi-device account login + sync | Requires backend; N/A unless requested |
| P3.3 | Cloud settings backup | **Do not build** — scrapped by operator |

---

## 4. Open-source research (verified 2026-12-10)

Metrics pulled from the GitHub REST API on 2026-12-10 (stars, SPDX license, last
push). A candidate is only adopted after a second check at integration time; the
verdict column is the research gate required by §0.

| Feature | Candidate(s) | License | Stars / last push | Verdict |
| --- | --- | --- | --- | --- |
| Log injection (fields) | `google/smali` (dexlib2, baksmali) | BSD-3 (repo "Other" text) | 411 / 2026-08 | **Reuse**: already the patch engine; extend `LogInjector`, no new dep |
| Jasm editing | `org.ow2.asm:asm` 9.8; `Storyyeller/Krakatau` | BSD-3; Apache-2.0 | ASM pinned; Krakatau 2,264 / 2026-12 | **Reuse ASM** for assembling; Krakatau is Python, use as syntax/semantics reference only. No mature embeddable Java Jasmin assembler found |
| HTTP server write | `NanoHttpd/nanohttpd`; `yanzhenjie/AndServer` | BSD-3; Apache-2.0 | 7,238 / 2023-07; 3,859 / 2023-06 | **Extend in-house** raw-socket server (already tested, zero deps); NanoHTTPD as fallback if WebDAV is added. Both candidates are stale |
| LAN transfer | `localsend/localsend` | Apache-2.0 | 103,188 / 2026-12 | **Reuse protocol, not code** (Dart app): NSD discovery + HTTP endpoints subset, pinned protocol revision |
| S3/R2 | `minio/minio-java` | Apache-2.0 | 1,309 / 2026-10 | **Adopt** client SDK (OkHttp-based), verify API 23 + size; R2 compatible |
| SSH jump + shell | `hierynomus/sshj`; `apache/mina-sshd`; JSch fork (present) | Apache-2.0; Apache-2.0; BSD-3 | 2,680 / 2026-12; 1,102 / 2026-11 | **Adopt sshj** for jump/host-key handling or extend JSch forwarding; benchmark both on Android before choosing |
| Python/Lua formatting | `antlr/grammars-v4` (Python3, Lua grammars) | MIT | 11,068 / 2026-12 | **Reuse grammars** + ANTLR4 runtime (BSD-3); build token-stream indenter with golden tests |
| Hardening | `MegatronKing/StringFog`; `CodingGay/BlackObfuscator`; `w296488320/DexCfgObfuscator`; `ClaudiuGeorgiu/Obfuscapk` | Apache-2.0; Apache-2.0; Apache-2.0; MIT (archived) | 2,021 / 2024-07; 1,133 / 2025-05; 41 / 2026-10; 1,274 / archived | **Reuse concepts/algorithms**, implement dexlib2-native transforms. Obfuscapk is an archived Python pipeline; no wholesale copy |
| Protection detection | `rednaga/APKiD` | GPL-3-compatible ("Other") | 2,655 / 2026-12 | **Optional**: signature rules over existing detector; do not add the Python runtime |
| Signing export | BouncyCastle (present), own PEM writer | MIT | — | **Build**, no library gap |
| Smooth editor | `Rosemoe/sora-editor` (present) | LGPL-2.1 (dynamic) | 1,477 / 2026-12 | **Keep**; paged layer stays in-house |
| HLS | `androidx/media` (Media3) | Apache-2.0 | 3,117 / 2026-12 | **Adopt later**; HLS-only path |
| DLNA | `jupnp/jupnp` | "Other" (verify) | 205 / 2026-12 | **Defer**; license/Android check before any work |
| Terminal pack | `termux/termux-app` | GPL-3 (app), per-package | 66,705 / 2026-12 | **Defer**; bundle only if size/license review passes |

Rejected up front: ProGuard (GPL-2.0-only, not linkable with GPL-3.0), Google Play
Services Nearby (lock-in), any AGPL SDK, `Obfuscapk` as a dependency (archived,
Python CLI).

---

## 5. Step-by-step development roadmap

Every step ends with: tests → build → emulator run → one PR → docs update → status
refresh in this file. No step starts before the previous step's PR is opened with
green tests.

### Phase P0.1 — Field read/write logging (done on `feat/log-injection-fields-io`, PR #194)

1. `LogInjector.Options` gained `logFieldReads` and `logFieldWrites` (default
   off; dialog switches persisted as `log_inject_field_reads` / `..._writes`).
2. Only instructions present in the patched DEX are instrumented, matching MT's
   static behaviour.
3. Typed helpers in `Lmpmanager/inject/AutoLog;`: `d(String,String)`,
   `i(String,String,I)`, `j(String,String,J)`, `f(String,String,F)`,
   `x(String,String,D)`, `l(String,String,Object)`; message format
   `field Owner.name:type = <value>`.
4. Reads (`iget*`, `sget*`): after the instruction, copy the destination register
   to fresh high locals and invoke the typed helper. Writes (`iput*`, `sput*`):
   before the instruction, copy the value register and log; the store then runs
   normally.
5. Register budget: grow `.locals` by 4 when a method has active field sites,
   on top of the 2+2 for entry/exit; `.registers` methods skipped; insertions
   applied bottom-up; `move-exception` handlers never displaced; try/catch ranges
   keep the inserted block on the same side as the original instruction.
6. Arrays log their identity string, not contents; primitives are never boxed.
7. Tests: `LogInjectorTest` 14/14 (int/long/object reads and writes, static wide,
   combined entry+field register separation, constructor, handlers, idempotence).
8. Emulator: patched two-class fixture ran through `app_process`; logcat showed
   entry, constructor write, read, write, static write, static read, exit.

### Phase P0.2 — Jasm edit → assemble → save (done on `feat/jasm-edit-assemble`, PR #195)

1. Class header and all non-code attributes stay untouched; only one method body
   is replaced.
2. `JasmMethodWriter`: restricted text format (`.method name desc`, `.locals`,
   `.stack`, labels, `.catch`, javap-shaped operands). Authoring format is
   lowercase mnemonics; parsing is case-insensitive.
3. `JasmMethodParser`: rebuilds an ASM `MethodNode` body; line-numbered errors
   for unknown mnemonics, bad labels, header renames. Switches and
   `invokedynamic` are refused, and those methods are listed read-only.
4. `ClassAssembler`: swaps the body, `ClassWriter(COMPUTE_FRAMES | COMPUTE_MAXS)`,
   re-reads and counts instructions before writing, temp file + atomic replace,
   `.bak` on first save. Interface call flags carried from the original body.
5. UI: class viewer gains **Edit method body**; `ClassMethodEditActivity` has a
   method spinner, monospace editor and save action. Syntax errors show in a
   dialog with the line number. (No Sora highlighting component in this slice.)
6. Tests: `ClassAssemblerTest` 10/10 — constructor, branch labels, try/catch,
   `invokeinterface` dispatch, edited body executed in a `URLClassLoader`,
   bad mnemonic/label/header rejection, `invokedynamic` read-only.

### Phase P0.3 — HTTP file manager write slice (done on `feat/http-file-manager-write`, PR #196)

1. Endpoints shipped: `PUT /f?p=path` (raw body, `Content-Length` required),
   `DELETE /f?p=path`, `DELETE /b?p=path` (empty folder only), `MKCOL /b?p=path`
   (one level). All reuse the `/f` and `/b` routes and the `pin` query gate;
   no new route shape.
2. `PUT` streams to a `.upload-*.tmp` sibling and moves into place only after
   every declared byte arrived, so a dropped transfer leaves the old file
   intact. `201` for a new file, `204` for a replace.
3. Limits: 2 GiB body cap (`413`), chunked bodies refused (`411`), parent must
   exist (`409`), 64 MiB free-space margin (`507`), shared root refused (`400`),
   non-empty folder delete refused (`409`), `MKCOL` on an existing path `405`.
4. `ALLOWED_METHODS` / `Allow: GET, HEAD, PUT, DELETE, MKCOL` replaces the
   `GET`/`HEAD` filter. Status reasons added: `201`, `204`, `409`, `411`,
   `413`, `507`.
5. Tests: `FileHttpServerTest` grew to 36 loopback tests (0 failures, 1 symlink
   skip). Covers create/replace, traversal, missing parent, missing/chunked
   length, oversize, root refusal, wrong PIN, wrong route, delete file/empty/
   non-empty/root/missing, mkcol create/exists/missing-parent/wrong route.
6. Emulator (API 35): PUT `201` then `204` with the device file holding the
   second body, MKCOL `201`/`405`/`409`, DELETE `204`/`409`/`400`, wrong PIN
   `401`, traversal `404`.
7. Follow-ups: browser upload/delete UI, session cookie (so the PIN leaves the
   address bar), multipart `POST`, `MOVE`/rename, progress/cancel, TLS, ZIP,
   WebDAV.

### Phase P1.1 — Hardening slice 2: string encryption (branch proposal, PR #198)

1. `StringEncryptor` rewrites every `const-string`/`const-string/jumbo` literal in
   the APK's `classes*.dex` to `const-string/jumbo` payload + `invoke-static
   Lmpmanager/inject/AutoCrypt;->d` + `move-result-object` into the same register.
   Payload is two hex key digits followed by the XOR of the UTF-8 bytes.
2. Helper class assembled from vendored smali, injected into the first rewritten
   DEX; one register, so no method gets a register bump. Deterministic per-site
   key in `1..255` (same literal differs across methods). Methods crossing the
   64K code-unit ceiling keep literals; a DEX already carrying the helper is
   refused so a second pass cannot double-encode.
3. `HardeningDialog` gains an **Encrypt string literals** checkbox (off by
   default); encryption runs before manifest rules, one output. Strings-only
   runs skip the manifest step.
4. Files: `feature/hardening/StringEncryptor.java`,
   `feature/hardening/HardeningDialog.java`, `res/values/strings.xml`,
   `docs/HARDENING.md`, `test/.../StringEncryptorTest.java`.
5. Tests: 7 JVM cases (replacement + helper, plaintext absence, Unicode
   roundtrip, per-key payloads, `minLength`, second-pass refusal, helper
   register count, APK roundtrip preserving unrelated entries); all green.
   `:app:assembleFullDebug` green.
6. Device proof: patched fixture DEX ran under `app_process` on arm64 and
   printed `main-encrypted-6767` and `hello-bench-6767`; helper-only fixture
   printed `A`, `AB`, `ABC`, `ABCD` (pair-index arithmetic verified).
7. Trade-off documented: literals are no longer interned, so `==` comparisons
   on literals can change behaviour.
8. Deferred: anti-tamper digest stubs, control-flow obfuscation (own PRs, off
   by default; reuse BlackObfuscator/DexCfgObfuscator algorithms on the dexlib2
   IR, never GPL-2 code).

### Phase P1.2 — Signing export/import (branch proposal, PR #199)

1. `SigningMaterialIO` (pure Java + BouncyCastle) reads JKS/BKS/PKCS#12 and
   writes `<base>.p12` (protected by a fresh passphrase), `<base>-cert.pem`
    (public chain, leaf first). Protected export must not also emit an unencrypted
    private key. Blank alias picks the
   single private-key entry; duplicate names get `-1` suffixes.
2. Import rewrites any keystore as a local PKCS#12, re-opens and unlocks it to
   verify, then saves a profile with the same passphrase. `importPem` builds
   the container from cert PEM + PKCS#8/PKCS#1 key; encrypted PKCS#8 is
   rejected with a message pointing at the PKCS#12 route.
3. UI: `SigningProfilesDialog` gains per-row **Export** and header **Import
   key**, with passphrase prompts and IO-executor calls.
4. Files: `util/security/SigningMaterialIO.java`,
   `ui/common/SigningProfilesDialog.java`, `res/values/strings.xml`,
   `docs/SIGNING_MATERIAL.md`, `test/.../SigningMaterialIOTest.java`,
   `androidTest/.../SigningMaterialDeviceTest.java`.
5. Tests: 9 JVM cases (JKS/BKS export, PEM roundtrip with signature
   verification, alias preservation, wrong password, duplicate names,
   passphrase floor, sanitize) + 1 device case on RMX3939/Android 16.
6. No new dependency: `bcprov-jdk18on` was already present.

### Phase P1.3 — Python/Lua formatters (branch proposal, PR #200)

1. `ScriptIndentFormatter`: hand-written scanner, no ANTLR. Python opens a block
   on a logical line ending in `:`, closes on `else`/`elif`/`except`/`finally`/
   `case`, honors bracket and backslash continuations, and uses source
   indentation as the dedent signal. Lua opens on `function`/`then`/`do`/
   `repeat`, closes on `end`/`until`, treats `else`/`elseif` as close-and-open.
   Triple-quoted strings and Lua long strings/comments are byte-for-byte.
   Malformed input returns the document unchanged; formatting is idempotent.
2. `FormatterRegistry` routes `source.python` and `source.lua` through the Sora
   `AsyncFormatter` bridge.
3. Lua had no language entry: added `syntaxes/grammars/lua.tmLanguage.json`,
   `syntaxes/configs/lua.json`, the `languages.json` entry, `.lua` scope
   detection and the syntax picker label.
4. Files: `feature/editor/ScriptIndentFormatter.java`,
   `feature/editor/FormatterRegistry.java`,
   `ui/editor/UnifiedEditorFragment.java`, the Lua assets, `docs/FORMATTERS.md`.
5. Tests: 13 JVM cases in `ScriptIndentFormatterTest`; 3 device cases in
   `ScriptFormatterDeviceTest` on RMX3939/Android 16 (assets packaged, TM4E
   config load, both formatters under ART, registry routing).
   `:app:assembleFullDebug` green.
6. ANTLR rejected: the format action needs token spans, not a parse tree;
   the runtime plus generated lexers would add roughly 350 KB and a build step
   for no behavioural gain. Rationale documented.

### Phase P1.4 — Smooth paged editing (branch `feat/paged-smooth-scroll`)

1. Load page N±1 in the background, LRU cache of 3 pages, prefetch on scroll
   direction; keep 256K page size.
2. Cross-page search streams pages with a bounded matcher; results list with jump.
3. Memory budget: ≤ 24 MB for the editor over a 100 MB file; tests measure it.

### Phase P1.5 — LAN transfer (branch `feat/lan-transfer`)

1. NSD service `_mpmanager._tcp` + LocalSend-compatible discovery metadata, pinned
   protocol revision; pairing PIN; upload/download endpoints with progress.
2. Reuse the HTTP server transport and canonical-root rules; TLS optional, plain LAN
   HTTP + PIN documented.
3. Tests: two emulators (5554↔5556) transfer file/text both directions; interrupted
   transfer resumes or fails cleanly; discovery timeout.

### Phase P1.6 — S3/R2 (branch `feat/network-s3`)

1. `NetworkProfile.KIND_S3` with endpoint, region, bucket, access key, secret in the
   vault; path-style addressing for R2.
2. Operations: list, download, upload, delete, mkdir (prefix); progress + cancel.
3. Tests: minio-java against a local MinIO container on host for signing/listing;
   emulator UI browse against a mock endpoint; TLS errors surfaced.

### P2/P3

P2 items are independent, small-to-medium parity polish; pick in listed order after
P1.6. P3 items only on explicit operator request; cloud settings backup stays out.

---

## 6. Dependencies and compatibility

### 6.1 Present and load-bearing

| Dependency | Version | License | Used by |
| --- | --- | --- | --- |
| dexlib2/smali (`com.android.tools.smali`) | repo fork | BSD-3 | Log injection, dex patching, Jasm-adjacent work |
| ARSCLib (vendored `:apkkit` copy) | repo | Apache-2.0 | AXML/ARSC diff |
| Sora editor | 0.23.6 | LGPL-2.1 (dynamic) | Code editor |
| JSch fork (`mwiede`) | 2.28.8 | BSD-3 | SFTP |
| Commons Net / smbj | 3.11.1 / 0.14.0 | Apache-2.0 | FTP/SMB |
| zip4j / commons-compress / xz / junrar | 2.11.6 / 1.27.1 / 1.9 / 8.1.2 | Apache-2.0 / Apache-2.0 / Public Domain / UnRAR | Archives |
| BouncyCastle (`bcpkix` etc.) | via signing | MIT | Keys/signing |
| AndroidSVG | 1.4 | Apache-2.0 | SVG/CFG raster |
| ASM | **9.8** (pin; matches dex2jar transitive) | BSD-3 | Jasm disassembly/assembly |

### 6.2 Planned additions (research gate done; pin at integration)

| Dependency | Version to pin | License | Gate |
| --- | --- | --- | --- |
| minio-java | latest 8.x at integration time | Apache-2.0 | Android API 23, method count, OkHttp alignment |
| ANTLR4 runtime | 4.13.x | BSD-3 | Generated lexer size; no runtime grammar parsing |
| sshj **or** extend JSch | evaluate | Apache-2.0 / BSD-3 | ProxyJump support, host-key algorithms, APK size |
| AndroidX Media3 | latest stable | Apache-2.0 | Only when HLS starts |
| jUPnP | latest | verify | License + Android compatibility before adoption |

### 6.3 Platform constraints

- `minSdk 23`, `compileSdk/targetSdk 37`, Java 17, core-library desugaring (NIO variant).
- No Play Services, no Firebase, no AGPL.
- APK size is a budget: every new dependency is weighed against its feature (§7.3).
- GPL-3 app: Apache/MIT/BSD/LGPL(dynamic)/GPL-3 allowed; GPL-2-only forbidden; "Other"
  licenses require a manual read before merge.

---

## 7. Testing and verification strategy

### 7.1 Layers

1. **JVM unit tests** — every codec, parser, formatter, instrumenter; fixtures generated
   at test time (no opaque binaries committed).
2. **Instrumented/emulator tests** — API 35 x86_64 primary, API 23 spot-check for
   compatibility-sensitive paths.
3. **End-to-end** — real APK patched through the UI, installed or run through
   `app_process`, logcat/output asserted.
4. **Regression** — touched feature suites always; full build before PR.

### 7.2 Known baseline failures (not regressions)

`DirSizeCacheTest`, `SftpServerIntegrationTest`, `MpioServeProtocolTest`,
`ShizukuDirStatParseTest`, `ShizukuListingCacheTest`, `ParallelDeleteTreeTest` fail on
host for environmental reasons (documented in `docs/TEST_HARNESS.md`). Everything
else must stay green.

### 7.3 Budgets

| Surface | Budget |
| --- | --- |
| Large-file editor memory (100 MB file) | ≤ 24 MB |
| Paged editor page switch | ≤ 200 ms warm |
| Log injection on 5 MB DEX | ≤ 20 s debug emulator |
| HTTP server first byte | ≤ 150 ms LAN |
| New dependency size | ≤ 2 MB per feature unless justified in the PR |

### 7.4 PR discipline

- One feature, one branch, one PR, rebased on `origin/main`; diff contains only that
  feature + tests + docs.
- PR body: summary, scope, verification (tests + emulator evidence), dependency/license
  note, known limits.
- Update feature status and affected comparison rows in the same change. New UI
  enters the active UI plan in that change, with acceptance still explicitly open.

---

## 8. PR ledger and status refresh protocol

Merged feature ledger: #162–#188 (see §1.2). Open: #189 HTTP server, #191
log-injection exits, #192 docs audit, #193 Jasm listing, #194 field logging,
#195 Jasm editing, #196 HTTP writes, #198 string encryption, #199 signing
export/import, #200 Python/Lua formatters. Bench: P1.4 paged smooth scroll +
cross-page search.

Refresh rule: update §1.2, §1.3/§1.4 and affected comparison rows with the change
that changes status; update §3 only when the next item changes. Preserve the
same-change UI adoption inventory. Record actual reviewed heads and merge evidence
in the PR review report; branch code or an author's test count alone is not shipped
acceptance. Keep the original audit's implementation sketches separate from that
execution evidence.

---

## 9. Immediate next action

Finish the reviewed repair and merge queue in `docs/PR_REVIEW_2026-12-11.md` while
preserving the active UI implementation. #194/#196 depend on #191/#189; validate
their combined behavior before merging. Do not open duplicate paged/search or other
features already present in the queue. Refresh factual statuses from GitHub after
each verified batch; leave unresolved acceptance gates explicit.
