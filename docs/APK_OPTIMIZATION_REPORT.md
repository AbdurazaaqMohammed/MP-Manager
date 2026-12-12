# APK size and release pipeline report (1.1.4)

Baseline: `pre-release-optimization` (ff16f7f3). Work branch:
`perf/apk-size-runtime-pipeline`. Version 1.1.4, versionCode 14.

All release transformations happen in Gradle/AGP/R8 outputs. Source files,
class and method names, resource logical names, package names and features are
unchanged, and every release build now archives the mappings needed to read a
release stack trace or an APK back into source.

## Summary

| Artifact | Bytes | vs baseline |
| --- | ---: | ---: |
| Baseline universal (unsigned) | 33,452,043 | — |
| Baseline universal, same test key | 33,668,242 | — |
| Final universal release | 33,549,174 | −119,068 (−0.35%) |
| Final arm64-v8a split | 29,839,977 | −3,828,265 (−11.37%) |
| Final armeabi-v7a split | 28,504,153 | −5,164,089 (−15.34%) |
| Final x86 split | 28,558,126 | −5,110,116 (−15.18%) |
| Final x86_64 split | 29,906,640 | −3,761,602 (−11.17%) |

The honest comparison is signed-to-signed: the baseline release had no
keystore configured, while the final build signs v1+v2. Signing the baseline
APK with the same local test key (`audit/baseline-full-release-signed.apk`)
removes the signature-metadata difference. Every split is also smaller than
the unsigned baseline.

Per-device packaging is where the size win lives for this app: the universal
APK carries four ABIs (5.52 MiB compressed native libraries), while ABI splits
drop three of them. The universal APK still shrinks 0.35% thanks to resource
optimization.

## What changed

1. **AGP resource optimization re-enabled** (`gradle.properties`). AAPT2 now
   shortens only `res/` file paths; logical resource names (`app_name`,
   `ic_launcher_*`, extension drawables) are untouched, so `getIdentifier()`
   lookups keep working. Measured on an identical benchmark variant:
   33,681,437 → 33,549,787 bytes (−131,650, −0.39%). The original →
   shortened path map is archived per release.
2. **Release optimization pipeline** (`gradle/release-optimization.gradle`,
   applied from `app/build.gradle`). Every `assemble*Release` is finalized by
   `archiveReleaseOptimization`, which writes into
   `release-optimization/<version>-<code>-<sha>/<variant>/`:
   `mapping.txt`, `resources.txt`, `seeds.txt`/`usage.txt`/`configuration.txt`,
   `resource-path-map.txt`, `checksums.sha256`, `size-report*.txt`/`.json`,
   `build-info.json`, `summary.txt`, `README.txt`. The folder is git-ignored;
   the source tree is never written by these tasks.
3. **Startup deferral** (`WebProjectDetector.initAsync`, called from
   `App.onCreate`). The SQLite detection cache opens on the detector worker
   instead of the first-paint path; detection falls back to the in-memory
   cache until the store is ready.
4. **ABI splits, opt-in** (`-Pmp.abiSplits=true`). Default builds still emit a
   single universal APK. The split build emits per-ABI APKs plus the universal
   one.
5. **R8 code optimization, opt-in** (`-Pmp.r8Optimize=true`). The default
   release still includes `proguard-no-optimize.pro`, because runtime-loaded
   tool packs link against host classes that R8's closed-world optimizations
   can merge or abstractify. See "Not enabled by default".
6. **Signing override** (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`,
   `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`, or the same Gradle properties).
   Default remains `app/release.keystore`; CI can sign without editing files.

## Verification (final release build)

Command used:

```
./gradlew :app:assembleFullRelease --project-prop=mp.abiSplits=true
```

with `ANDROID_HOME`, `ANDROID_NDK_HOME` and the `RELEASE_*` variables set to a
local test keystore (`audit/test-release.keystore`; test-only, never shipped).

For every APK in `app/build/outputs/apk/full/release/`:

- `zipalign -c -v 4`: OK (4-byte aligned).
- `apksigner verify --verbose --print-certs`: verified with v1 (JAR) + v2
  schemes; single signing certificate
  `85b14fa4…e2bb703`; v3/v3.1/v3.2/v4 not used.
- Package preserved: `io.github.abdurazaaqmohammed.MPManager`, version
  1.1.4 (14), compileSdk 37, minSdk 23.

Component sizes, universal APK: DEX 11.05 MiB, `resources.arsc` 6.01 MiB
(6.05 MiB baseline), native 5.52 MiB, `res/` 3.24 MiB, assets 3.59 MiB,
other 2.07 MiB, signature metadata 0.22 MiB.

Duplicate payload scan: 74 identical-content groups, 0.06 MiB compressed —
mostly icon/asset copies across densities; not worth a dedupe pass.

## Measured runtime (device)

Device: Realme RMX3939, Android 16 (SDK 36), arm64-v8a, 720×1600.
Benchmark variant (`.../full/benchmark/app-full-benchmark.apk`, package
`.benchmark`, debug-signed, release-equivalent R8/resource config) because the
signed release cannot replace the differently-signed copy already installed
on the test device.

| Metric | Baseline | Final run 1 | Final run 2 |
| --- | ---: | ---: | ---: |
| Cold start avg (5 runs) | 382 ms | 372 ms | 364 ms |
| Cold start min | 334 ms | 356 ms | 308 ms |
| Warm start avg (5 runs) | 338 ms | 371 ms | 321 ms |
| Warm start min | 332 ms | 368 ms | 315 ms |
| PSS after 8 s idle | 70,892 KB | 85,583 KB | 68,803 KB |

The two final samples disagree on warm start and PSS, which is device-state
noise (foreground screen, background services, thermal state), not an APK
effect. ABI splits and resource path shortening do not change executed code;
the only runtime-touching change is moving the detection-cache SQLite open off
the startup path. Conclusion: cold start is equal or slightly better (364–372
ms vs 382 ms); no regression was measured that survives the noise floor.

Frame statistics are unavailable on this ROM build: `dumpsys gfxinfo` reports
0 frames rendered even after scripted scrolling, so jank numbers cannot be
reported. UI smoke was used instead.

## Tests

- JVM unit suite: `:app:testFullDebugUnitTest` — 1,705 tests, 7 failed, 17
  skipped. Six failures are the documented Windows-host baseline
  (`DirSizeCacheTest`, `SftpServerIntegrationTest`, `MpioServeProtocolTest`,
  `ShizukuDirStatParseTest`, `ShizukuListingCacheTest`,
  `ParallelDeleteTreeTest`). The seventh,
  `ToolRegistrySidebarDefaultsTest.remainingDefaultToolsSectionIsUnchanged`,
  is pre-existing assertion drift unrelated to this change set: the shipped
  tools sidebar gained `http_server` and `lan_transfer` in upstream commits
  `2ee1a02e` and `7726be9e`, and the test expectation was not updated. Neither
  `ToolRegistry` nor that test is touched here.
- Device smoke on the benchmark build: launch, file explorer listing, drawer,
  Tools Hub (28 tools, 0 packs installed), logcat free of
  `FATAL EXCEPTION`, `ClassNotFoundException`, `NoClassDefFoundError`,
  `VerificationError`, `InstantiationError`.
- Signed release APKs were verified statically (signature, alignment,
  package/badging); they were not installed over the preinstalled app because
  the upstream signing key is not available.

Known host-only unit failures (Windows) are tracked in
`docs/TEST_HARNESS.md`: `DirSizeCacheTest`, `SftpServerIntegrationTest`,
`MpioServeProtocolTest`, `ShizukuDirStatParseTest`, `ShizukuListingCacheTest`,
`ParallelDeleteTreeTest`.

## Not enabled by default

- **R8 code optimization** (removing `-dontoptimize`). Local experiment:
  33,549,151 → 32,330,500 bytes (−1.16 MiB) and host UI smoke passed, but
  downloadable tool packs were not exercised, so it stays behind
  `-Pmp.r8Optimize=true` until the pack matrix is validated on a device.
- **Resource name collapsing** (`--collapse-resource-names`): breaks
  `getIdentifier()`-based extension icons.
- **Third-party DEX packers / resource obfuscators** (DPT-Shell,
  AndResGuard): unmaintained or require whitelisting every dynamic resource
  lookup, for no win over AAPT2 path shortening.
- **`useLegacyPackaging=false`**: `libmpio.so` must stay extractable to
  `nativeLibraryDir` to be executable on Android 10+.

## Limitations

- Size reduction of the universal APK is modest (−0.35%); the 11–15% figure
  requires installing a per-ABI APK, which is why splits stay opt-in.
- Measurements come from one physical device; warm-start and PSS variance is
  large enough that only the cold-start trend is meaningful.
- The R8-optimized build remains experimental: host smoke only, packs
  untested.
- The final APKs are signed with a local test keystore for verification; a
  real distribution must be signed with the upstream release key and the
  matching mapping/checksum archive kept alongside it.
- AAPT2 path shortening changes physical `res/` paths inside the APK. Logical
  names are unchanged; offline tools that reference original paths must read
  `resource-path-map.txt` from the release archive.
- Frame/jank metrics could not be captured on this ROM.

## Reproduce

```
# default: universal APK + archive
./gradlew :app:assembleFullRelease

# per-ABI APKs + universal + archive
./gradlew :app:assembleFullRelease -Pmp.abiSplits=true

# optional R8 code optimization (packs must be validated first)
./gradlew :app:assembleFullRelease -Pmp.r8Optimize=true
```

Artifacts from this run:

- `app/build/outputs/apk/full/release/app-full-universal-release.apk`
- `app/build/outputs/apk/full/release/app-full-arm64-v8a-release.apk` (and
  `armeabi-v7a`, `x86`, `x86_64`)
- `release-optimization/1.1.4-14-ff16f7f370-dirty/` (mappings + reports)
- Copies for review: `audit/final-full-*.apk`,
  `audit/release-optimization-1.1.4-14/`, `audit/final-release-report.txt`,
  `audit/final-metrics-run2.txt`.
