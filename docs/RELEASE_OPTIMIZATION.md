# Release optimization pipeline

The readable source tree is the only development source of truth. Release
builds are transformed by Gradle/AGP/R8, never by editing `src/` or the
original resource files, and every transformed release ships with the metadata
needed to map it back to source.

## What runs on `assemble*Release`

`app/build.gradle` applies `gradle/release-optimization.gradle`. The script:

1. Wires `archiveReleaseOptimization` as a `finalizedBy` step of every
   `assemble<Variant>Release` task. Any future flavor/build-type combination
   that matches that naming convention is covered automatically.
2. Copies, for each release variant that produced an APK:
   - `mapping.txt` — R8's class/member mapping (retrace input);
   - `resources.txt` — resource shrinker report (what was removed and why);
   - `seeds.txt`, `usage.txt`, `configuration.txt` — R8 inputs when AGP emits
     them;
   - `resource-path-map.txt` — AAPT2's original `res/...` path → shortened
     path mapping (`app/build/reports/resources_config_map_file/<variant>/resources.cfg`).
3. Writes `checksums.sha256`, `size-report*.txt`/`.json`, `build-info.json`,
   `summary.txt` and `README.txt` into
   `release-optimization/<versionName>-<versionCode>-<git-sha>/<variant>/`.
4. Measures every APK: DEX/arsc/res/native/assets sizes, duplicate payloads by
   SHA-256, `zipalign -c 4` result and `apksigner verify` state. SDK tools are
   located through `local.properties` / `ANDROID_HOME`; missing tools are
   skipped without failing the build.

The archive directory is git-ignored and survives `./gradlew clean`. Back it up
or upload it as a CI artifact together with the matching APK. Do not commit it.

## Mapping and retrace

```
app/build/outputs/mapping/fullRelease/mapping.txt   # also archived
java -jar retrace.jar mapping.txt obfuscated-stacktrace.txt
```

Because `proguard-rules.pro` keeps all class names (anti-AV string-run policy)
and all first-party/interface/enum member names, the mapping primarily records
renamed third-party library members and the shrink result. The mapping is still
required to read release stack traces and to prove exactly what changed.

Resource path shortening only changes file paths. Logical names such as
`app_name`, `ic_launcher_*` and extension drawable names stay intact, which is
required by `ExtensionIcons`' `getIdentifier()` lookups. `resource-path-map.txt`
provides the original → shortened path relationship for inspection tools.

## ABI splits (opt-in)

Default release builds stay a single universal APK. To also emit per-ABI APKs
(plus the universal one):

```
./gradlew assembleFullRelease -Pmp.abiSplits=true
```

The pipeline reports each split separately. This is the largest per-device size
win for a multi-ABI app; the universal APK remains available for distribution
channels that require one file.

## Resource collapse and archive recompression (opt-in)

`-Pmp.andResGuard=true` adds a post-signing stage that rewrites the release
APK: `res/` is flattened, resource names are collapsed to a fixed string,
`resources.arsc` is rewritten, then the archive is re-aligned and re-signed.
It runs through the vendored fork in `tools/andresguard`, which understands
AGP's flattened `res/` layout and enables per-directory case sensitivity before
extraction so files that differ only by case are not merged.

Three switches ride along, all on by default and individually disableable:

| Property | Default | Effect |
|---|---|---|
| `mp.mergeDuplicatedRes` | `true` | Merge resource payloads with identical bytes into one entry |
| `mp.rootlessRes` | `true` | Emit resources directly under `res/` instead of `res/<type>/` |
| `mp.stripResExt` | `true` | Drop extensions from non-XML resource paths |

`-Pmp.zopfli=false` disables the archive recompression step that follows
(`tools/zopfli_repack.py`, 5 iterations, `mp.zopfliIterations` to change it).
The repacker keeps entry order, names, timestamps and attributes, and only
accepts a zopfli stream when it is smaller, so an entry can never grow.
Recompression costs build time only; the device decompressor is stock zlib.

Name-dependent lookups keep working because every framework namespace and the
whitelisted `R.drawable.*` names are untouched — `ExtensionIcons` resolves
extension icons by name through `getIdentifier()`, and the whitelist pins that
namespace. `resource_mapping_*.txt` and `merge_duplicated_res_mapping_*.txt`
are written next to the protected APK and archived per release.

Measured on `1.1.4 (14)` built from `aba7fa02` with `mp.r8Optimize=true`, same
test keystore throughout:

| Stage | APK |
|---|---:|
| R8 optimized, signed | 27,279,702 |
| + AndResGuard, duplicate merge, rootless layout, extension strip (unsigned) | 26,914,596 |
| + zopfli, 5 iterations (unsigned) | 25,939,012 |
| + zopfli, aligned and signed | 25,945,311 |

- Resource stage alone: −365,106 B against the R8-optimized artifact
- zopfli: 975,584 B off the archive (−3.62%), 940,672 B of that is raw
  DEFLATE saving; the rest is the central-directory delta before re-signing
- Signed result against the R8-only artifact: −1,334,391 B (−4.89%)

`apksigner` V1/V2/V3 and `zipalign -c 4` pass on the result, the stage is
deterministic (a second full run produced the same 25,945,311 B,
SHA-256 `508c6922156137e7ee4f339f7c58adfc54bfedef0ad0040bffd336dfc4876389`),
and the artifact installed over the previous build on a realme RMX3939
(Android 16, arm64-v8a).

## Deliberately not enabled

- **Third-party DEX packers (DPT-Shell)**: 46,856,201 B output against a
  31,788,961 B protected input (+15.1 MiB) — rejected on measurement.
- **R8 code optimizations (default)**: the host loads tool packs from separate
  DEX files via `DexClassLoader`; R8's closed-world optimizations can
  merge/abstractify classes those packs link against. `proguard-no-optimize.pro`
  is included by default. Opt in with `-Pmp.r8Optimize=true` only after running
  the pack test matrix on a device. Local 1.1.4 measurement: the opt-in build
  was ~1.16 MiB smaller and passed host UI smoke tests; packs were not
  exercised, so it remains off by default.
- **R8 full mode**: same pack risk with less predictable reflection behaviour;
  left disabled.
- **`useLegacyPackaging=false`**: `libmpio.so` must be extracted to
  `nativeLibraryDir` to be executable on Android 10+, so libraries stay
  compressed and extractable.

## Startup deferral

`WebProjectDetector.initAsync()` opens the SQLite detection cache on the
detector's worker thread. The app calls it from `App.onCreate`; detection falls
back to the in-memory cache until the store is ready. The persistent cache is
still warmed in the background, so first-paint work no longer pays for the
database open.

## Verifying a release

```
./gradlew assembleFullRelease
# reports + mappings:
ls app/../release-optimization/<version>-<code>-<sha>/fullRelease/
```

Check `size-report.txt` for `zipalign: OK` and the signature state, and keep
`mapping.txt` with the APK. The source tree is untouched by these tasks.
