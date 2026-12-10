# Test harness

Reusable fixtures for JVM tests, plus one golden test that drives several
foundations on the same input. The goal is fewer copy-pasted archive builders
and earlier notice when two layers disagree about a byte.

## Location

`app/src/test/java/io/github/abdurazaaqmohammed/testkit/` — unit-test source
set only. Nothing here ships in the APK.

| Class | Purpose |
| --- | --- |
| `TestWorkspace` | Disposable temp directory; resolves relative paths, blocks `..`/absolute escapes, deletes the tree on `close()` |
| `ByteFixtures` | Seeded ramps, seeded pseudo-random data, repeat, concat, insert |
| `ZipFixtures` | Fluent ZIP builder: text/binary entries, directory entries, stored or deflated, fixed DOS timestamp |

All generators are deterministic. A failing test reproduces byte-for-byte on
rerun, and two builds of the same fixture are byte-identical — required for
golden archive comparisons.

## Example

```java
try (TestWorkspace workspace = TestWorkspace.create()) {
    File zip = ZipFixtures.builder()
            .addText("AndroidManifest.xml", manifest)
            .add("classes.dex", ByteFixtures.pseudoRandom(8192, 21))
            .stored()
            .writeTo(workspace.file("v1/app.zip"));
}
```

## Cross-feature golden test

`CrossFeatureHarnessTest` builds two archive versions and walks them through
four shipped layers in one flow:

1. **Archive fixture** — `ZipFixtures` builds v1/v2 with a manifest change, a
   config change and a mid-file dex insertion.
2. **Paged IO** — `ChannelPagedSource` + `PagedLineReader` read the extracted
   config with a 64-byte input buffer; line text, byte offsets and reported
   source size are asserted.
3. **Diff kernel** — `HexDiffEngine` over `FileHexSource`: an identical pair
   reports `identical()`, the dex pair reports a changed region and exactly
   the inserted byte count.
4. **Credential vault** — the archive password is stored with
   `AesGcmSecretCodec`, the vault is reopened, the entry is found, and the
   sealed file is scanned to confirm the plaintext password is absent.

If paged offsets, diff run accounting or vault sealing drift, this test fails
before the per-feature suites do.

## Conventions

- Use `TestWorkspace` for anything that touches the filesystem; never write
  into the module directory.
- Prefer `ZipFixtures` over a local `ZipOutputStream` helper so compression
  method and timestamps stay intentional.
- No `Math.random()`, `System.currentTimeMillis()` or locale-dependent text in
  fixtures.
- JVM tests cannot use the Android Keystore, `StrictMode`, or clients whose
  constructors open sockets. Inject `SecretCodec` implementations
  (`AesGcmSecretCodec` with a JVM `SecretKey`) and use ABCs/fakes for protocol
  dispatch.
- Instrumented tests stay under `app/src/androidTest`; they may use the real
  Keystore and emulator services.

## Running

```powershell
# Only the harness
.\gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.testkit.*"

# Everything on the JVM
.\gradlew.bat :app:testFullDebugUnitTest
```

The full suite currently reports six host-only failures
(`DirSizeCacheTest`, `SftpServerIntegrationTest`, `MpioServeProtocolTest`,
`ShizukuDirStatParseTest`, `ShizukuListingCacheTest`, `ParallelDeleteTreeTest`)
that depend on Windows host behaviour. Treat those as a known baseline; any
other failure is a regression.

## Emulator matrix

JVM tests cover codecs, diff, archive and vault logic. Device checks cover the
Android-only boundaries:

- runtime: API 35 x86_64 emulator is the current smoke target;
- minimum: API 23 needs a dedicated device/emulator before release;
- layouts: 360 dp phone is the default window; a tablet profile (≥ 800 dp)
  is checked manually for dialogs added by a feature PR;
- the feature PR records the device, API level and the screens exercised.

Harness fixtures are not used by instrumented tests yet; they live in the
unit-test source set by design.
