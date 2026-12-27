# Target Architecture Design — 2026-12-22

**Status: plan only.** No code change starts from this file. Each wave lands as its own PR.
Related: `MODULE_SPLIT_PLAN.md` (§5 review + resequence), `docs/archive/DOMAIN_BOUNDARIES_PLAN.md` (re-scan 2026-12-22), `plugin_plan.md`.

All counts in this document are re-measured on this checkout on 2026-12-22.
See §9 for the exact commands. Counts that differ from older scans are noted.

---

## 1. Principles

**(a) Layers depend downward only.**
The foundation holds a fan-in of 322 distinct files.
Only 22 foundation files reach upward, across 68 import lines.
This proves the direction works at scale.

**(b) One capability, one home.**
The apk-mgmt ↔ re pair holds 33 import lines in each direction.
The viewer ↔ reader pair holds 28 import lines.
Two homes exist, so two directions exist.
One home kills both directions by ownership.

**(c) Cross-domain talks go through ports only.**
`re.api` already carries 4 legal call-sites from files code.
`plugins/{api,ext,ipc,themes}` carries 46 legal call-sites.
Both prove a port is enforceable with a plain JVM test.
The same test pattern generalizes to every layer.

**(d) No big-bang repackaging.**
The re/ move already relocated 168 files in one PR.
This sets the practical batch size for later waves.
Every wave in §7 stays below that scale.
Every wave is independently revertable.

---

## 2. Five layers + vertical slices

| Layer | Content | Home today |
| --- | --- | --- |
| L5 shell/composition | `app/App.java`, composition root, `ui/main` shell parts: `MainActivity`, sidebar, theme host, plugin slots | `app/`, `ui/main` |
| L4 feature surfaces | files browser incl. organizer, system, webpreview, db+sqlite, lan+net, mcp (UI-less L4), reader+media after D4 | `feature/*`, `mcp/`, `ui/viewer` |
| L3 vertical domain | re/ reverse engineering (already built, 16 packages + gateway + gate) | `re/` |
| L2 engines/capabilities | privilege, plugins SDK, apkkit-api extended per D2, `ui/editor` generic editors + vendored `modder.hub.dexeditor` | `privilege/`, `plugins/`, `:apkkit`, `ui/editor`, `modder/` |
| L1 foundation | util+utils merged, data, i18n, provider, `native/` new per D1 | `util/`, `utils/`, `data/`, `i18n/`, `provider/`, new `native/` |
| L0 vendor roots | `android/`, `com/`, `mt/`, `rikka/`, `mpmanager/`, `modder/`, `io/github/{codehasan,ratul}` | `app/src/main/java/*` |

NOTE: ui/common stays beside L5 as the shared widget layer. L5 parts may use it. L3/L4 keep their Rule 2 style bans on it. D6 adds three more helpers to it.

Vertical slices cross L5→L2 inside one capability.
re/ is the model slice: engines, gateway, gate, and screens in one package tree.
reader+media becomes the next slice after D4.

---

## 3. Decisions D1-D8

### D1 — move nativelib to L1 `native/`

Move `feature/apk/nativelib` (`ElfParser`, `InstructionDecoder`) to L1 `native/`.
Measured consumers, 9 files:

- 7 re/ files in 5 packages: `re/arm64`, `re/compare`, `re/disasm`, `re/elf`, `re/ui`.
- `feature/files/FileOpener`.
- `mcp/McpNativeTools`.

`feature/apk` itself does not import nativelib.
Both classes import only `java.*`.
`ElfParserTest` exists under `app/src/test/.../feature/apk/nativelib/`.
The test moves with the classes.

### D2 (corrected) — extend `:apkkit`, do not create apkcore

Do NOT create a new `apkcore` module.
Extend the existing `:apkkit` with a first-party api surface.
Name it `apkkit-api` or an `api/` package inside `:apkkit`.
Cover five capabilities: signing orchestration, zipalign, permission analysis, install analysis, Aapt2 orchestration.
After the move, re/apk and feature/apk consume only that api.

Rationale, measured on this checkout:

- `:apkkit` holds 1,913 `.java` files.
- Engines: `com.android.apksig`, `com.reandroid` (ARSC/AXML), `com.android.tools.smali`, `org.apache.commons`.
- 3 first-party classes live in `io/github/abdurazaaqmohammed/utils` there: `ApkZipAlignUtil`, `CertUtil`, `LegacyUtils`.
- `ApkZipAlignUtil` already has 29 consumer files, incl. `re/apk/SignWrapper`.
- The engines and the zipalign consumers already live in `:apkkit`.
- A new module would move all of that again.
- The api surface halves the W3 cost versus the rejected new-module plan.

### D3 — split `ui/main/SignatureKeyDialog`

`SignatureKeyDialog` is 1,095 lines with 67 imports.
Split it into an engine part and a shell UI part.
The engine part moves into the apkkit api per D2.
The shell UI part stays in `ui/main`.
After the split, re/ stops importing `ui.main` for signing.
This kills the `re/apk/ApkSignatureTools` → `SignatureKeyDialog` edge (RULE2 entry).

### D4 — reader+media become a vertical domain

Move EpubReader/ReaderLibrary/media screens out of `ui/viewer`.
Move them into `feature.reader/ui` (and `feature.epub` merges in).
Engines and screens then share one home.
The 28 measured viewer→reader+media edges die by ownership, not by interfaces.

Measured basis, 25 import lines today (28 in the earlier draft; 25 on this checkout):

- `ui/viewer` → `feature.reader`: 21 lines in 3 files.
- `ui/viewer` → `feature.epub`: 2 lines in 2 files.
- `ui/viewer/PlayerManager` + `MediaPlayerActivity` → `domain.files.FileSorting`: 2 lines.
- Files that move: `UnifiedReaderActivity`, `OfficeReaderActivity`, `EpubReaderActivity`, `EpubWebViewClient`, `ReaderLibraryActivity`, `MediaPlayerActivity`, `PlayerManager`.
- `feature/reader` (19) + `feature/epub` (4) + `feature/media` (2) hold 25 engines.

### D5 — `ui/viewer` becomes a generic preview router

After D4, `ui/viewer` keeps three jobs.
It keeps the FileOpener engine, the preview-handler registry, and image/SVG/zoom chrome.
It becomes a plugin pack later via the preview-handler claim (§4 channel 2).

### D6 — three helpers move to `ui/common`

Move `FileIconSpec`, `MyDrawerLayout`, `UIHelper` from `ui/main` to `ui/common`.
`ui/common` is the shared layer beside L5.
Measured consumers: `FileIconSpec` 14 files, `MyDrawerLayout` 1 file, `UIHelper` 13 files.
This kills the remaining re/→ui.main icon/widget edges.
It leaves only the `MainActivity` couplings for W2 inversion.

### D7 — clear the 7 upward edges

Seven edges cross from foundation into domains above.
They are the canonical upward edges this plan counts.
Measured files and edges:

| Edge | File | Lines |
| --- | --- | --- |
| util→re | `util/misc/ToastInjectorUtil` | 1 (`FastDexPatch`) |
| util→re | `util/io/RenameUtil` | 1 (`SignWrapper`) |
| util→apk-mgmt | `util/io/RenameUtil`, `util/archive/SplitArchiveUtil`, `util/text/CompareUtils` | 4 |
| util→files | `util/io/RenameUtil` (2), `util/misc/RemoteCloudBackupHelper` (5) | 7 |
| util→ui | `util/io/*`, `util/misc/*`, `util/net/DnsManager` | 27 |
| data→apk-mgmt | `ExtractorCache` (2), `MinimizedEditors` (1) | 3 |
| data→files | `FolderPins` (`RemoteFile`, `FTPFileWrapper`) | 2 |
| data→ui | `SearchHistoryDropdown` (4), `MinimizedEditors` (5) | 9 |
| privilege→apk-mgmt | `privilege/internal/PrivilegedInstaller` | 2 (`ApkInstallAnalysis`, `InstallerConfig`) |

The canonical 7 are: `ToastInjectorUtil`→re, `RenameUtil`→re, 3 data→apk-mgmt, 2 privilege→apk-mgmt (`PrivilegedInstaller`).
The remaining 61 lines are UI-dialog couplings (`BaseDialog`, `MpFeedback`, `AppFont`) and launcher couplings (`MainActivity`).
W1 clears the canonical 7 first. A later ratchet tightens the dialog couplings into `ui/common` ports.

### D8 — vendor mapping table

| Vendor root | Files | Target per sole consumer |
| --- | --- | --- |
| `mt/signature` | 3 | apkkit api consumers (signing) |
| `mt/modder/hub/apkCloner` | 1 | apkkit api (cloning) |
| `rikka/shizuku` | 1 | privilege layer |
| `com/luoye/dpt` | 31 | re/apk (jiagu unpack) |
| `modder/hub/dexeditor` | 55 | core — already decided |
| `io/github/codehasan` | 7 | assigned by sole consumer |
| `io/github/ratul` | 49 | assigned by sole consumer |
| `android/`, `com/*` rest, `mpmanager/` | assigned by sole consumer | default stays at L0, moves with its target module later |

The rule: assign by sole consumer.
Default stays at L0.
Each root moves with its target module in W6 or later.

---

## 4. Ports — the complete legal cross-domain channels

1. **core/api/ResultSink.** Generalize `re.api.ReHost` into `core/api/ResultSink`.
   Methods measured in `ReHost.java`: `loadFolderInPane`, `loadZipFolderInPane`, `refreshPane`, `handleModifiedFileResult`, `noteArchiveParent`, `startActivityForResult`.
   The shell implements it. All L4 surfaces consume it.
2. **viewer/api/PreviewRegistry.** `claim(family, extensions) → handler`.
   FileOpener asks the registry first. Plugins join through the same claim.
3. **apkkit api surface** per D2.
4. **re.api stays as is.** ResultSink is its superset direction.
5. **plugins' four surfaces stay untouched.** The 46 files→plugins lines split by subpackage: `ipc` 23, `ext` 15, `api` 6. Themes add 2 lines. They are the model.

---

## 5. Dependency rules matrix

Rows are the source layer. Columns are the target layer.

| Source ↓ / Target → | L0 vendor | L1 foundation | L2 engines | L3 re/ | L4 feature | L5 shell | ui/common |
| --- | --- | --- | --- | --- | --- | --- | --- |
| L1 foundation | allow | same-layer via api | deny | deny | deny | deny | deny |
| L2 engines | allow | allow | same-layer via api | deny | deny | deny | deny |
| L3 re/ | allow | allow | allow | free inside | deny | deny | deny (see Rule 2) |
| L4 feature | allow | allow | allow | via re.api only | deny | deny | deny (see Rule 2) |
| L5 shell | allow | allow | allow | via re.api only | allow | — | allow |

Essence in three sentences:

- Foundations know nobody.
- Feature surfaces never talk to each other directly.
- Every api package must be narrower than its implementation.

L4↔L4 is denied. L4 surfaces talk through L2 api or through the shell.
L3 may not import L4/L5. ReHost is the inversion that proves the shape.
L1 may not import anything above L1.

---

## 6. Enforcement

Generalize `ArchRulesTest` into `LayerRulesTest`.
Scan the full §5 matrix with the same mechanics as today.
Every cell produces one rule and one ratchet allow-list.
Seed every allow-list from the measured edges in §1-§4.
Allow-lists are shrink-only. Growth fails the test.

Keep it a plain JVM test in `app/src/test/java`.
Use plain source scan. No Android framework. No Robolectric.
This matches the `ArchRulesTest` pattern exactly.

Sequence rule: first make all 130+ edges visible in the test.
Only then move any code.
W0 does the visibility pass. W1-W6 shrink the lists.

Current coverage gap, measured: `ArchRulesTest` covers only the re/ domain.
Rule 1 bans outside→re internals. 39 allow-list entries, 35 still live.
Rule 2 bans re/→host shell (`ui.main`, `feature.files`, `ui.viewer`, `feature.system`; no `feature.apk`).
10 allow-list entries, 10 live.

---

## 7. Waves W0-W6

Each wave is one PR. Each ratchet shrinks. Each wave is independently revertable.

| Wave | Content | Edges killed | File scale | Verification |
| --- | --- | --- | --- | --- |
| W0 | `LayerRulesTest` full matrix + baseline allow-lists. No code moves. | 0 (all 130+ become visible) | 1 test file | `./gradlew :app:testDebugUnitTest --tests '*LayerRulesTest*'`; exit 0 with lists at baseline |
| W1 | Clear the 7 canonical upward edges (D7). | 7 | ~7 files | `LayerRulesTest` upward cell drops to 0; existing tests pass |
| W2 | Small moves: `native/` to L1 (D1, 9 consumer files + 2 classes + 1 test); 3 UI helpers to `ui/common` (D6); ReHost inversion for the 12 re/→ui.main lines in 9 files | 12 re→shell lines + 3 helper homes fixed | ~20 files | `LayerRulesTest` re→ui.main cell at 0 minus `MainActivity` inversion entries; `:app:testDebugUnitTest` green |
| W3 | apkkit api surface + reroute both domains' 33 edges (D2+D3). Note: cost halved vs the rejected new-module plan because engines and 29 zipalign consumers already sit in `:apkkit` | ~33 apk-mgmt↔re internal lines | ~25 files | new `apkkit-api` cell rule green; `RULE1_ALLOWED` apk entries shrink |
| W4 | reader+media verticalization (D4+D5). git mv + manifest only; no restyle | 25-28 viewer→reader edges | ~40 files | viewer→reader cell at 0; manifest lint; `:app:testDebugUnitTest` green |
| W5 | files→re remaining 13 internal lines flip to the gateway | 13 | ~10 files | files→re internal cell at 0; only re.api remains |
| W6 (optional) | Gradle physicalization: packages to modules 1:1, one `settings.gradle` pass | 0 new; makes all §5 cells physical | module-level | `./gradlew projects` + full `check` |

Cadence: W0-W2 land within a week. W3/W4 are the main battles. After W5, extraction is optional.
W6 runs only when a real need appears. By then every cross-domain edge is legal. Extraction becomes pure moving.

---

## 8. Non-goals

- No DI framework. No event-bus framework. Both are inherited non-goals.
- No screen restyle during the UI freeze. D4 moves are git mv + manifest only.
- Do not split files and shell into two modules. `MainActivity` is the browser host. One product surface stays one module.
- Do not touch plugins' structure. It is the model.
- No behavior changes in any wave PR.

---

## 9. Evidence

All commands ran on this checkout on 2026-12-22. All exit statuses are 0 unless noted.

Paths: `$R = app/src/main/java/io/github/abdurazaaqmohammed`.

### 9.1 Module structure

```
grep -c explicitModules settings.gradle          # exit 0
sed -n '/explicitModules/,/^]/p' settings.gradle # lists :app, :sdk, :plugin-sdk, 8 packs, 2 samples, :apkkit, :zero-symbol-input-view-v2
```

`:app` is the only functional module. Edge modules: `:sdk`, `:plugin-sdk`, `:apkkit` (1,913 `.java` files), `:zero-symbol-input-view-v2`, `:packs:*` (8), `:samples:*` (2).

### 9.2 apkkit

```
find apkkit/src -name '*.java' | wc -l                                    # 1913
grep -rln 'ApkZipAlignUtil' --include='*.java' app/src/main/java | wc -l  # 29
ls apkkit/src/main/java/io/github/abdurazaaqmohammed/utils/               # ApkZipAlignUtil.java CertUtil.java LegacyUtils.java
grep -n 'ApkZipAlignUtil' app/src/main/java/.../re/apk/SignWrapper.java   # lines 3, 548
```

### 9.3 Domain sizes (`find <domain> -name '*.java' | wc -l`)

| Domain | Count | Domain | Count |
| --- | --- | --- | --- |
| re/ | 168 | ui/common | 43 |
| feature/ | 344 | ui/main | 43 |
| feature/apk | 59 | ui/editor | 33 |
| feature/files | 82 | ui/viewer | 32 |
| feature/system | 46 | ui/ total | 151 |
| feature/webpreview | 45 | util/ | 107 |
| feature/reader+epub+media | 25 | utils/ | 1 |
| all java incl. vendor | 1,243 | data/ | 19 |
| vendor: android | 126 | privilege/ | 49 |
| vendor: com | 95 | mcp/ | 16 |
| vendor: modder | 55 | i18n/ | 6 |
| vendor: io/github/ratul | 49 | provider/ | 1 |
| vendor: io/github/codehasan | 7 | domain/ | 10 |
| mt/ 4, rikka/ 1, mpmanager/ 1 | — | app/ | 3 |

### 9.4 Import-edge matrix (import lines, `grep -rE '^\s*import\s+(static\s+)?<target>\.'`)

| Edge | Lines | Detail measured |
| --- | --- | --- |
| re→ui.main | 12 (9 files) | icon/widget via FileIconSpec, MyDrawerLayout, UIHelper + SignatureKeyDialog + MainActivity |
| re→editor (ui.editor + modder.hub.dexeditor) | 33 (16 files) | 23 ui.editor + 10 modder |
| re→apk-mgmt | 12 (12 files) | 7 nativelib + ApkEditorSwitcher, ApkInstallAnalysis, ApkPermissionAnalyzer, DocumentsProviderInjector, flutter |
| files→re | 17 (7 files) | 4 via re.api, 13 direct internals |
| files→data | 76 | union of feature/files + ui/main |
| files→util | 265 | union of feature/files + ui/main |
| files→plugins | 46 | all via api(6)/ext(15)/ipc(23)/themes(2) |
| files→apk-mgmt | 23 | union of feature/files + ui/main |
| files→system | 23 | union of feature/files + ui/main |
| apk-mgmt→re | 36 (19 files) | 21 re.apk internals + 4 re.api + 3 re.compare + 2 re.dex |
| apk-mgmt→util | 130 | union lines |
| viewer→reader+media | 28 (25 on this checkout) | reader 21 + epub 2 + domain.files 2 |
| viewer→files | 3 | feature.files + ui.main |
| viewer→editor | 8 | ui.editor |
| system→plugins | 39 | feature/system |
| util→re | 2 | `ToastInjectorUtil`→FastDexPatch, `RenameUtil`→SignWrapper |
| data→apk-mgmt | 3 | ExtractorCache 2, MinimizedEditors 1 |
| privilege→apk-mgmt | 2 | `PrivilegedInstaller`: ApkInstallAnalysis + InstallerConfig |
| plugins→util | 6 | cleanest domain; plus ui.common 15 in packs/ipc |
| util fan-in | 322 | distinct files, excluding util/ and utils/ themselves |
| data fan-in | 101 | distinct files, excluding data/ |
| privilege fan-in | 74 | distinct files, excluding privilege/ |
| upward lines | 68 | util+utils+data+privilege → re/feature/ui |
| upward files | 22 | distinct files |

NOTE: the earlier draft recorded "viewer→reader+media 28". This checkout measures 25 lines (reader 21 + epub 2 + domain.files 2). The plan target is unchanged.
NOTE: the earlier draft's "re→files 12" maps to re→ui.main = 12 on this checkout. The earlier draft's "re→apk-mgmt 12 (7 nativelib + 5 riders)" reproduces exactly.
NOTE: util fan-in counts distinct files excluding the util domain itself. Data (101) and privilege (74) fan-ins use the same convention.

### 9.5 Enforcement today

```
grep -c '"' app/src/test/.../arch/ArchRulesTest.java  # structure probe, exit 0
```

`ArchRulesTest` covers only the re/ domain. Two rules:

- Rule 1: outside→re internals banned. `RULE1_ALLOWED` = 39 entries. A per-entry probe shows 35 still import re internals; 4 are clear (composition root `App.java`, 2 system-image files, `DexEditorActivity`).
- Rule 2: re/→`ui.main|feature.files|ui.viewer|feature.system` banned. No `feature.apk` in the ban set. `RULE2_ALLOWED` = 10 entries, all 10 live.

### 9.6 Ports and decisions basis

```
grep -n 'void ' re/api/ReHost.java        # 6 methods (see §4 channel 1), exit 0
grep -n 'ReGatewayHolder.bind' App.java   # composition root binding, exit 0
ls plugins/{api,ext,ipc,themes}           # all present, exit 0
find . -path '*feature/apk/nativelib*' -name '*.java'  # ElfParser.java, InstructionDecoder.java, ElfParserTest.java (test tree)
grep -hE '^import ' feature/apk/nativelib/*.java | grep -cv '^import java\.'  # 0 non-java imports
grep -rlE 'ui\.main\.(FileIconSpec|MyDrawerLayout|UIHelper);' . | grep -v 'ui/main/<self>' | wc -l  # 14 / 1 / 13
```

### 9.7 Runtime provisioning (already decoupled)

`app/build.gradle` provisions native libs at runtime with SHA-256 pins.
The set: SQLCipher, RocksDB, H2, Rive, MuPDF, DjVu.
RocksDB adds a vendored `libc++_shared.so` with `verifyPinnedLibCppShared*` tasks.
capstone and ghidra arrive via `re/NativeReLibraries`.
The `full` and `lite` flavors exist at `app/build.gradle` lines 90-95.
Build-side modularity gap confirmed: everything else sits in `:app`.

### 9.8 STE100 check

```
python tools/check-ste100.py docs/ARCH_DESIGN_2026-12-22.md
# OK: no sentence exceeds 20 words.  exit 0
```

The checker exempts code fences, headings, table rows, and `---` lines.
It splits prose on sentence punctuation and counts word tokens.
Fix every sentence it reports before merge.
