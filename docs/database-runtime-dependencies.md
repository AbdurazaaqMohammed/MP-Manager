# Runtime SQLCipher native library

The database editor still supports encrypted databases, but the SQLCipher
native library is no longer shipped inside the APK. It is downloaded on first
use, verified against pinned SHA-256 digests, cached in app-private storage and
loaded from that cache.

## What stays in the APK

- `net.zetetic:sqlcipher-android:4.21.0` Java API classes (~133 KB in the AAR,
  ~267 KB unzipped). All `net.zetetic.database.sqlcipher.*` types still resolve
  without a download.
- Android's platform `android.database.sqlite` API for plain databases.
- Realm, H2, LevelDB and RocksDB dependencies, unchanged.

## What is downloaded

| Item | Source | Size | Verification |
| --- | --- | --- | --- |
| `sqlcipher-android-4.21.0.aar` | `https://repo1.maven.org/maven2/net/zetetic/sqlcipher-android/4.21.0/` | 4,054,568 bytes | SHA-256 `ad958083ba8b8151a5323cea38ebe965537264fe86de744320760910dda4cc9a` |
| `jni/<abi>/libsqlcipher.so` | extracted from the AAR | 1.0–2.2 MB per ABI | per-ABI SHA-256 below, plus ELF magic |

Per-ABI digests of `libsqlcipher.so`:

| ABI | SHA-256 |
| --- | --- |
| `arm64-v8a` | `26a256f3b14f1290c4a07a6949adfe927d14d3999fb67363f85f50e8749690a2` |
| `armeabi-v7a` | `d0c76742a0d781831d6d1e9a466a318bb81e878d4763e46bc957765e5387b552` |
| `x86` | `1131cbc3f3dbe0aeffb556dccf1603aa82f0af8b97fa9d71366e1002dcef8cb3` |
| `x86_64` | `a532a6b1b6d603a6abfae41bcba1c0a629e47719bb678777eccd3433dec57b30` |

Only the artifact matching the device's preferred supported ABI is loaded; the
AAR is downloaded once per ABI.

## Flow

`SqlCipherLibraries.ensureLoaded(context, progress)` runs on the database
worker thread and is called from `CipherSqliteSession.open(...)`:

1. Resolve the ABI from `Build.SUPPORTED_ABIS`; unsupported devices get a
   non-retryable `UnavailableException` (`UNSUPPORTED_ABI`).
2. If a cached library exists, re-check its SHA-256 and ELF header. A corrupt
   cache entry is deleted and rebuilt.
3. Otherwise download the AAR to `cache/runtime-libs` over HTTPS only. Redirects
   are followed manually and must stay on `repo1.maven.org` or
   `repo.maven.apache.org`. Two attempts are made with timeouts.
4. Verify the AAR digest before opening it, then extract the single
   `jni/<abi>/libsqlcipher.so` entry, verify its digest and ELF magic, and move
   it atomically into
   `files/runtime-libs/sqlcipher/4.21.0/<abi>/libsqlcipher.so`.
5. `chmod 0444` plus `File.setReadOnly()` satisfy Android 14+ requirements for
   dynamically loaded code; a still-writable file is refused.
6. `System.load()` the verified path. A load failure deletes the file so the
   next attempt downloads it again.

The AAR stays in the cache directory so a later re-extraction does not need the
network; if the system evicts it, the verified library in `files/` is used
directly. Once loaded, the process never re-downloads.

## UI behaviour

- Plain databases never touch this path.
- An encrypted database shows a progress dialog (status text plus a determinate
  bar when the server reports a length). Statuses arrive from the worker thread
  and are posted to the UI.
- Failures are shown in a dialog titled "Encrypted database support" with the
  specific reason (offline, download, integrity, storage, unsupported ABI,
  load). Retryable failures offer Retry; unsupported ABIs only offer OK.
- Wrong-passphrase handling is unchanged: the existing key prompt is shown
  again.

## Failure modes

| Reason | Meaning | Retry |
| --- | --- | --- |
| `OFFLINE` | no connection on first use | yes |
| `DOWNLOAD` | timeout, HTTP error, redirect problem | yes |
| `INTEGRITY` | hash/ELF/zip verification failed; artifact discarded | yes |
| `STORAGE` | cache directory or free-space problem | yes |
| `UNSUPPORTED_ABI` | no pinned library for this CPU | no |
| `LOAD` | verified library rejected by the dynamic linker | yes |

No failure is silent: every path throws `UnavailableException` with a
user-readable message, and the viewer shows it.

## APK size

Debug `full` build on the same machine, before and after excluding
`**/libsqlcipher.so`:

| Build | APK size |
| --- | --- |
| before | 93.98 MB |
| after | 88.01 MB |

The excluded libraries total 7,504 KB uncompressed (arm64 2,063 KB,
armeabi-v7a 1,034 KB, x86 2,209 KB, x86_64 2,198 KB); the APK shrinks by about
6 MB after compression. The library is downloaded only on devices that open an
encrypted database.

## Tests

- `SqlCipherLibrariesTest` (JVM): SHA-256 vector and ELF detection.
- `SqlCipherProvisioningTest` (instrumented): first-use download, cached
  second use with no download, encrypted create/reopen through `SqliteEditor`,
  and plain-database open without the optional library.
- `SqlCipherFailureTest` (instrumented): corrupt cached AAR is discarded and
  replaced; offline first use reports a retryable failure. Both tests skip
  themselves unless the process starts in the required state.
- `EngineProbeTest` exercises SQLCipher create/reopen/wrong-key against the
  runtime-provisioned library.

`libsqlcipher.so` is excluded from packaging in `app/build.gradle`; the
dependency stays declared for its Java classes.
