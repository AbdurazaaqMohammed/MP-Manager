# AndResGuard (patched fork)

Resource-name collapse stage for the release pipeline. The release APK keeps
working resource IDs; `resources.arsc` keeps `radhe` as the name for every
resource and its file references move to a flat `r/<name>` layout, which
removes the readable type/name structure from the archive.

Original project: [leon406/AndResGuard](https://github.com/leon406/AndResGuard),
Apache-2.0. This tree is the fork's decompiled sources with local patches, kept
in-repo so the exact binary that produced a release can be rebuilt.

## Patches carried here

`src/com/tencent/mm/androlib/res/decoder/ARSCDecoder.java`

- Detect AAPT2's path-shortened (flattened) `res/` layout: every file sits
  directly under `res/`, so the old per-type directory scan saw no types and
  silently dropped every file while the arsc kept pointing at the old paths.
- One global rename-name pool for the whole package when the layout is
  flattened. Per-type pools reused the same name (`a.xml`) for different types
  and collided in the single output directory.
- Per-file rename entries keyed by the original `res/<file>` path. The old
  per-directory mapping could not tell two config variants apart and gave them
  the same target.
- Entry-level replace/whitelist bookkeeping keyed by the full resource id
  (`0xPPTTEEEE`) instead of the bare entry index. The index is unique only
  within a type; with one shared pool across types it skipped entries.
- An already-present target file is reused instead of failing the run. With
  flattened layouts the same source file can be referenced from several
  configs; the target name is deterministic per resource.
- The legacy `destResDir == rawResDir` file-count check is skipped for
  flattened layouts (it described the old one-dir-per-type layout); the
  resulting APK is verified against the arsc by the build instead.

`src/com/tencent/mm/util/FileOperation.java`

- Windows only: before extraction, each directory that receives APK entries is
  marked case-sensitive with `fsutil file setCaseSensitiveInfo`. The release APK
  contains resource files whose names differ only by case; on a case-insensitive
  filesystem one overwrote the other and the APK was unloadable.

`src/com/tencent/mm/androlib/ResourceApkBuilder.java`

- Skip the legacy file-count equality check for flattened layouts (see above).

`src/RunAndResGuard.java`

- Non-interactive entry point used by Gradle. Enables case sensitivity on the
  output directory, disables signing inside the tool (the Gradle task signs with
  the release keystore after `zipalign`), fixes `fixedResName` to `radhe`, keeps
  the root directory removed and whitelists the full drawable package so
  runtime `getIdentifier()` lookups keep working.

## Usage

Through Gradle, from the repository root:

```
./gradlew assembleFullRelease -Pmp.andResGuard=true
```

The protected APK, its resource mapping and a summary land in
`app/build/andresguard/fullRelease/` and in
`release-optimization/<version>/fullRelease/andresguard/`.

Standalone:

```
java -cp <compiled-classes>:<commons-io.jar> RunAndResGuard \
     app-full-release.apk out-dir zipalign radhe io.github.abdurazaaqmohammed.MPManager.R.drawable.*
```

## Notes

- `getIdentifier()` by name only survives for whitelisted names and framework
  resources; everything else is intentionally unresolvable by name. Verify a
  build's runtime name lookups on a device before shipping it.
- The stage rewrites an already-signed APK, so it always re-signs afterwards.
- The stage needs a writable output directory that supports per-directory case
  sensitivity. Windows is handled by the tool; macOS' default APFS volume is
  case-insensitive and has no per-directory switch, so run the stage on
  Windows/Linux or a case-sensitive volume.
