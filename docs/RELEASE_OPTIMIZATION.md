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

## Deliberately not enabled

- **Resource name collapsing** (`--collapse-resource-names`): breaks
  `getIdentifier()`-based extension icons and other name lookups.
- **R8 code optimizations (default)**: the host loads tool packs from separate
  DEX files via `DexClassLoader`; R8's closed-world optimizations can
  merge/abstractify classes those packs link against. `proguard-no-optimize.pro`
  is included by default. Opt in with `-Pmp.r8Optimize=true` only after running
  the pack test matrix on a device. Local 1.1.4 measurement: the opt-in build
  was ~1.16 MiB smaller and passed host UI smoke tests; packs were not
  exercised, so it remains off by default.
- **R8 full mode**: same pack risk with less predictable reflection behaviour;
  left disabled.
- **Third-party DEX packers / resource obfuscators** (DPT-Shell, AndResGuard):
  either unmaintained on current AGP or require whitelisting every dynamic
  resource lookup; they add risk without a measurable win over AAPT2 path
  shortening.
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
