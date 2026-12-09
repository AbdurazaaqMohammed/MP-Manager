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

- **SQLCipher** needs `System.loadLibrary("sqlcipher")` before the first open;
  the session wrapper does this once.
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

SQLite adds BLOB hex editing, integrity check, CSV export, and transactional
CSV import:

- BLOB cells show a size badge in the grid; tapping one opens a hex editor.
  Values over 256 KB can only be cleared to NULL or edited through the SQL
  console.
- CSV export streams every row, with BLOBs as lower-case hex.
- CSV import uses the first line as a header, matches column names
  case-insensitively, and inserts all rows in one transaction. A bad value or
  constraint violation rolls the whole batch back.
- Import caps: 8 MB file, 50,000 data rows per import.

Key-value stores cap a full scan at 200,000 keys so a huge store cannot stall
the UI; paging and prefix filtering still work past that point.

## Save model

1. The editor stages an isolated working copy under the app cache; the original
   is untouched while browsing.
2. Every mutation runs in the engine's own transaction (SQLite/SQLCipher, H2,
   Realm). LevelDB/RocksDB writes go through the engine log and a checkpoint.
3. Save validates the working copy first: SQLite runs `PRAGMA quick_check` and
   a WAL checkpoint; H2 runs `CHECKPOINT SYNC` plus a catalog query before its
   final checkpoint.
4. With backups enabled, the original is copied once to `<name>.bak` before it
   is replaced.
5. The new file (or directory) is assembled in a sibling staging path and
   swapped in with a rename where possible, falling back to a copy.
6. The destination is re-read and reported with its byte count and SHA-256.
   Directory formats hash the sorted relative paths and file contents.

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
emulator. No API 37 system image was available in this environment, so API 37
behavior is compile-verified only; API 35 is the runtime test target.
