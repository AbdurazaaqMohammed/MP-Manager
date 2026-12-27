# Database editor

MP-Manager opens database files with a content-first router and hands each one
to an editor that can actually read it. Work happens on an isolated copy; the
original file is only replaced by an explicit Save, and only after a staged
write is verified.

## Format support

| Format | Detected by | Editing | Engine |
| --- | --- | --- | --- |
| SQLite (`.db`, `.sqlite`, extensionless app databases, Room) | `SQLite format 3\0` header | Full | Platform `SQLiteDatabase` |
| SQLCipher | No plain header + SQLite family name; passphrase prompt | Full | `net.zetetic:sqlcipher-android:4.21.0` |
| Realm | `TDRF`/Realm directory contents and `.realm` name | Full dynamic schema and rows | `io.realm:realm-android-library:10.19.0` |
| H2 1.x (`.mv.db`) | `H:2`/H2 header, `INFORMATION_SCHEMA` probe | Full | `com.h2database:h2:1.4.200` |
| LevelDB directory | `CURRENT` + `MANIFEST-*` + table files | Full key/value | `org.iq80.leveldb:leveldb:0.9` |
| RocksDB directory | `CURRENT` + `MANIFEST-*` + RocksDB table markers | Full key/value | `io.maryk.rocksdb:rocksdb-android:11.14.0` |
| H2 2.x | Header/newer catalog layout | Inspector only | — |
| DuckDB | `DUCK` header | Inspector only | — |
| LiteDB | `litedb` header | Inspector only | — |
| Berkeley DB | B-tree/hash magic | Inspector only | — |
| LMDB | `data.mdb` + `lock.mdb` | Inspector only | — |
| ObjectBox | `data.mdb` layout with ObjectBox markers | Inspector only | — |
| Couchbase Lite | Directory layout with `db.sqlite3` metadata | Inspector only | — |
| Unknown | Fallback | Inspector only | — |

"Inspector only" means the format is named and sized, and the file is never
modified. It does not claim an editing capability that does not exist.

### Engine notes

- **SQLCipher** keeps its Java API in the APK, but `libsqlcipher.so` is
  provisioned on the first encrypted-database open: pinned Maven Central AAR,
  SHA-256 plus ELF magic verification, atomic install into app-private storage,
  then `System.load(path)`. Plain databases never trigger the download. See
  `docs/database-runtime-dependencies.md` for hashes, cache layout and failure
  modes.
- **Realm** is opened as a `DynamicRealm`, so no generated model classes are
  needed. Schema version numbers are not rewritten; the file's stored version
  is left untouched. Realm's per-file configuration cache rejects two
  different configs on one path, so every session has its own working copy.
- **H2** is pinned to 1.4.200. H2 2.x files cannot be opened by that engine and
  are reported read-only. Newer H2 versions were rejected because their D8
  output requires API 26+ (`MethodHandle.invoke`), while this app supports
  API 23.
- **LevelDB 0.12** was rejected for the same API 26 requirement; 0.9 is used.
  LevelDB and RocksDB stores are directory formats and are opened through a
  directory entry point, not the single-file picker.

## What the editors do

All row editors share the same shape:

- table/class/keyspace picker, search or key-prefix filter, stable paging
  (100 rows per page);
- row or entry insert, edit, delete; copy where the engine supports it;
- schema display, plus schema editing for Realm (classes and fields);
- SQL console for SQLite/SQLCipher (multiple statements, result grid, history);
- save, discard, leave-protection dialog, verified save confirmation.

SQLite adds a three-tab table workspace, BLOB hex editing, integrity checks,
CSV/JSON/SQL export, transactional CSV import, and restore points:

- **Data** tab: paged grid with search, stable sorting, insert/edit/delete, and
  a rows-per-page selector (50/100/250/500). Default is 100 rows.
- **Structure** tab: field list (name, type, constraints) plus the table's
  `CREATE` statement with a Copy SQL action.
- **Info** tab: real file path, size, table count, capture fingerprint, page
  size, page count, free pages, schema version, encoding, journal mode,
  auto-vacuum, application id, SQLite version, schema object count, and Room
  schema version/identity when the file is a Room database.
- BLOB cells show a size badge in the grid; tapping one opens a hex editor.
  Values over 256 KB can only be cleared to NULL or edited through the SQL
  console.
- CSV export streams every row, with BLOBs as lower-case hex, and supports
  comma, semicolon, and tab delimiters.
- JSON export streams a JSON array of column/value objects. BLOBs are exported
  as hex strings so the file stays valid JSON.
- SQL export writes the `CREATE TABLE` statement followed by one `INSERT` per
  row; generated and hidden columns are skipped.
- CSV import reads the file as a stream, uses the first line as a header,
  matches column names case-insensitively, and inserts all rows in one
  transaction. A bad value or constraint violation rolls the whole batch back.
  Empty fields store NULL; quoted-empty handling is not implemented yet.
- Large imports are limited by disk and memory pressure, not by a fixed row
  or byte cap.
- Table tools add a full `PRAGMA integrity_check` plus `PRAGMA
  foreign_key_check` and a restore-point picker.
- The Schema action opens a full-screen browser (Tables / Views / Indexes /
  Triggers) with a search box, live field and record counts, and one tap to
  open a table or view in the editor. Index rows show uniqueness, origin
  (manual / UNIQUE constraint / PRIMARY KEY constraint), partial-index state,
  indexed fields with collation and DESC order; triggers show their table and
  `CREATE` statement. Every object detail sheet can copy its SQL.
- On narrow screens (under 400 dp) the table picker moves to its own row and
  Save collapses to its icon, so the toolbar and pager stay reachable at
  360×640 dp.

Key-value stores cap a full scan at 200,000 keys so a huge store cannot stall
the UI; paging and prefix filtering still work past that point.

## Save model

1. The editor stages an isolated working copy under the app cache; the original
   is untouched while browsing. SQLite also copies the live `-wal` and
   `-journal` sidecars, so committed pages are never dropped.
2. The original file is fingerprinted when the database opens: size, newest
   modification time, file count, and SHA-256 digests of the main file and
   every sidecar. Before a save replaces anything, the fingerprint is checked
   again. A changed file aborts the save with a reopen message instead of
   overwriting outside changes.
3. Every mutation runs in the engine's own transaction (SQLite/SQLCipher, H2,
   Realm). LevelDB/RocksDB writes go through the engine log and a checkpoint.
4. Save validates the working copy first: SQLite runs `PRAGMA quick_check`,
   `PRAGMA foreign_key_check`, and a WAL checkpoint; H2 runs its catalog check
   and final checkpoint.
5. With backups enabled, a versioned restore point is created before the
   original is replaced: `<name>.bak`, then timestamped `<name>.bak-*`
   snapshots. The newest four are kept. SQLite backups copy sidecars first and
   fold the WAL in so a restore point is self-contained.
6. The new file (or directory) is assembled in a sibling staging path and
   swapped in with a rename where possible, falling back to a copy. When the
   swap fails, the previous tree or restore point is put back.
7. After the swap the destination is re-opened with the real engine and
   re-checked. A mismatch rolls back and is reported instead of being called a
   successful save.
8. An interrupted save leaves `.mpsave`/`.mpold` paths behind; the next open
   restores the previous state and clears the leftovers.
9. The destination is re-read and reported with its byte count and SHA-256.
   Directory formats hash the sorted relative paths and file contents. The
   digest is evidence of a landed copy, not proof of database correctness; the
   engine-level reopen and integrity checks are what gate a successful save.

## Android notes

- `minSdk 23`, `compileSdk`/`targetSdk` 37.
- Files outside app storage are staged through the existing readable-copy and
  SAF flows; no broad storage permission is requested by the database editor.
- Native engines ship for the ABIs already supported by the app; the x86_64
  emulator builds and runs all editors.

## Tests

JVM coverage (CSV parsing, hex helpers, save plumbing):

```
.\gradlew.bat :app:testLiteDebugUnitTest
```

Last run in this environment: 891 tests completed, 876 passed, 9 skipped, and
6 failures caused by the Windows host rather than the database code:

- `SftpServerIntegrationTest` and `ParallelDeleteTreeTest` cannot create
  symlinks without the Windows symlink privilege.
- `MpioServeProtocolTest` and `ShizukuDirStatParseTest` assume POSIX path
  separators.
- `ShizukuListingCacheTest` and `DirSizeCacheTest` fail on host-specific cache
  and cooldown timing behavior.

All database editor unit tests pass.

Instrumented coverage (real files for every claim above):

```
.\gradlew.bat :app:connectedLiteDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=\
io.github.abdurazaaqmohammed.feature.database.SqliteToolsEditorTest,\
io.github.abdurazaaqmohammed.feature.database.DatabaseFormatTest,\
io.github.abdurazaaqmohammed.feature.database.RealmEditorTest,\
io.github.abdurazaaqmohammed.feature.database.KeyValueEditorTest,\
io.github.abdurazaaqmohammed.feature.database.H2EditorTest
```

The instrumented suite runs on an API 35 (`android-35/google_apis/x86_64`)
emulator. The last full editor run passed 14/14 tests on API 35. No API 37
system image was available in this environment, so API 37 behavior is
compile-verified only; API 35 is the runtime test target. Native ABIs shipped
by the app are arm64-v8a, armeabi-v7a, x86, and x86_64; runtime testing in this
environment covers x86_64 only.
