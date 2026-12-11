package io.github.abdurazaaqmohammed.feature.sqlite;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.Nullable;

import java.io.Closeable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;

/**
 * Read/write access to a single SQLite database file.
 *
 * <p>The layer is intentionally independent from the UI: it resolves the real
 * row identity (rowid or primary-key tuple), keeps identifiers quoted, and
 * reports typed cells instead of flattening everything to text. Callers run
 * these methods off the main thread.</p>
 */
public final class SqliteEditor implements Closeable {

    public static final int PAGE_SIZE = 100;
    public static final int MAX_RESULT_ROWS = 500;

    private final File file;
    private final String passphrase;
    private final Context context;
    private final SqlCipherLibraries.Progress progress;
    private SqliteSession db;
    private boolean readOnly;
    private boolean writeAheadLog;

    public SqliteEditor(File file) {
        this(null, file, null, null);
    }

    /**
     * @param passphrase SQLCipher key, or {@code null} for a plain database.
     */
    public SqliteEditor(File file, @Nullable String passphrase) {
        this(null, file, passphrase, null);
    }

    /**
     * @param context    application context used to provision SQLCipher; only
     *                   required when {@code passphrase} is not empty
     * @param passphrase SQLCipher key, or {@code null} for a plain database
     * @param progress   optional SQLCipher download status sink
     */
    public SqliteEditor(@Nullable Context context, File file, @Nullable String passphrase,
                        @Nullable SqlCipherLibraries.Progress progress) {
        if (file == null) throw new IllegalArgumentException("file == null");
        this.context = context == null ? null : context.getApplicationContext();
        this.file = file;
        this.passphrase = passphrase;
        this.progress = progress;
    }

    public File file() {
        return file;
    }

    public boolean isOpen() {
        return db != null && db.isOpen();
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public boolean isWriteAheadLog() {
        return writeAheadLog;
    }

    /** Opens read-write when possible and falls back to a read-only inspection. */
    public void open() {
        if (passphrase == null || passphrase.isEmpty()) {
            db = AndroidSqliteSession.open(file);
        } else {
            if (context == null) {
                throw new IllegalStateException("SQLCipher requires an application context");
            }
            db = CipherSqliteSession.open(context, file, passphrase, progress);
        }
        readOnly = db.isReadOnly();
        writeAheadLog = "wal".equalsIgnoreCase(journalMode());
    }

    @Nullable
    private String journalMode() {
        if (db == null) return null;
        try (Cursor c = db.rawQuery("PRAGMA journal_mode", null)) {
            if (c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Forces WAL pages back into the main file. Returns false when busy. */
    public boolean checkpoint() {
        if (db == null || readOnly) return true;
        try (Cursor c = db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)) {
            if (c.moveToFirst() && c.getColumnCount() >= 3) {
                return c.getInt(0) == 0;
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not checkpoint the database: " + message(e), e);
        }
        return true;
    }

    /** Runs SQLite's fast consistency check on the open connection. */
    public void quickCheck() {
        List<String> problems = integrityProblems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Database integrity check failed: "
                    + android.text.TextUtils.join("; ", problems));
        }
    }

    /**
     * Runs {@code PRAGMA quick_check} and returns the reported problems.
     * An empty list means the file is consistent.
     */
    public List<String> integrityProblems() {
        if (db == null) throw new IllegalStateException("Database is not open");
        List<String> problems = new ArrayList<>();
        try (Cursor c = db.rawQuery("PRAGMA quick_check", null)) {
            while (c.moveToNext() && problems.size() < 20) {
                String value = c.getString(0);
                if (value != null && !"ok".equalsIgnoreCase(value)) problems.add(value);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not verify the database: " + message(e), e);
        }
        return problems;
    }

    /**
     * Runs the slower {@code PRAGMA integrity_check} and returns every problem
     * it reports. Used by the table tools dialog; the save path keeps the fast
     * check so a normal save does not scan the whole file twice.
     */
    public List<String> integrityProblemsFull() {
        if (db == null) throw new IllegalStateException("Database is not open");
        List<String> problems = new ArrayList<>();
        try (Cursor c = db.rawQuery("PRAGMA integrity_check", null)) {
            while (c.moveToNext() && problems.size() < 100) {
                String value = c.getString(0);
                if (value != null && !"ok".equalsIgnoreCase(value)) problems.add(value);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not verify the database: " + message(e), e);
        }
        return problems;
    }

    /**
     * Returns foreign-key violations reported by {@code PRAGMA foreign_key_check}.
     * Each row is {@code table|rowid|parent|constraintIndex}.
     */
    public List<String> foreignKeyProblems() {
        if (db == null) throw new IllegalStateException("Database is not open");
        List<String> problems = new ArrayList<>();
        try (Cursor c = db.rawQuery("PRAGMA foreign_key_check", null)) {
            while (c.moveToNext() && problems.size() < 100) {
                String table = c.getString(0);
                String rowId = c.isNull(1) ? "?" : c.getString(1);
                String parent = c.getString(2);
                problems.add(table + " row " + rowId + " -> " + parent);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not check foreign keys: " + message(e), e);
        }
        return problems;
    }

    /** Room metadata when this file is a Room database; null otherwise. */
    @Nullable
    public RoomInfo roomInfo() {
        if (db == null) throw new IllegalStateException("Database is not open");
        try (Cursor c = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='room_master_table'",
                null)) {
            if (!c.moveToFirst()) return null;
        } catch (Exception e) {
            return null;
        }
        String identity = null;
        try (Cursor c = db.rawQuery("SELECT identity_hash FROM room_master_table LIMIT 1", null)) {
            if (c.moveToFirst()) identity = c.getString(0);
        } catch (Exception ignored) {
        }
        int version = 0;
        try (Cursor c = db.rawQuery("PRAGMA user_version", null)) {
            if (c.moveToFirst()) version = c.getInt(0);
        } catch (Exception ignored) {
        }
        return new RoomInfo(identity, version);
    }

    /** Room identity hash and schema version. */
    public static final class RoomInfo {
        @Nullable
        public final String identityHash;
        public final int schemaVersion;

        RoomInfo(@Nullable String identityHash, int schemaVersion) {
            this.identityHash = identityHash;
            this.schemaVersion = schemaVersion;
        }
    }

    /**
     * Reads the database header facts shown on the Info tab: page geometry,
     * free pages, text encoding, journal mode and schema version. Each value is
     * read through its own PRAGMA so one unsupported pragma cannot hide the
     * rest of the report.
     */
    public Map<String, String> databaseInfo() {
        if (db == null) throw new IllegalStateException("Database is not open");
        Map<String, String> info = new LinkedHashMap<>();
        info.put("Page size", pragma("page_size", "?"));
        info.put("Page count", pragma("page_count", "?"));
        info.put("Free pages", pragma("freelist_count", "?"));
        info.put("Schema version", pragma("user_version", "?"));
        info.put("Encoding", pragma("encoding", "?"));
        info.put("Journal mode", pragma("journal_mode", "?"));
        info.put("Auto vacuum", pragma("auto_vacuum", "?"));
        info.put("Application id", pragma("application_id", "?"));
        info.put("SQLite version", queryValue("SELECT sqlite_version()"));
        int objects = 0;
        try (Cursor c = db.rawQuery(
                "SELECT count(*) FROM sqlite_master WHERE type IN ('table','view','index','trigger')",
                null)) {
            if (c.moveToFirst()) objects = c.getInt(0);
        } catch (Exception ignored) {
        }
        info.put("Schema objects", Integer.toString(objects));
        RoomInfo room = roomInfo();
        if (room != null) {
            info.put("Room schema version", Integer.toString(room.schemaVersion));
            if (room.identityHash != null) info.put("Room identity", room.identityHash);
        }
        return info;
    }

    private String pragma(String statement, String fallback) {
        try (Cursor c = db.rawQuery("PRAGMA " + statement, null)) {
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private String queryValue(String statement) {
        try (Cursor c = db.rawQuery(statement, null)) {
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (Exception ignored) {
        }
        return "?";
    }

    @Override
    public void close() {
        if (db != null) {
            try {
                db.close();
            } catch (Exception ignored) {
            }
            db = null;
        }
    }

    // ---------------------------------------------------------------- schema

    public static final class Column {
        public final String name;
        public final String declaredType;
        public final boolean notNull;
        public final int primaryKey;
        public final String defaultValue;
        public final boolean generated;
        public final boolean hidden;

        Column(String name, String declaredType, boolean notNull, int primaryKey,
               String defaultValue, boolean generated, boolean hidden) {
            this.name = name;
            this.declaredType = declaredType == null ? "" : declaredType;
            this.notNull = notNull;
            this.primaryKey = primaryKey;
            this.defaultValue = defaultValue;
            this.generated = generated;
            this.hidden = hidden;
        }

        /** SQLite treats only an exact INTEGER PRIMARY KEY as the rowid alias. */
        public boolean isIntegerPrimaryKey() {
            return primaryKey == 1 && "INTEGER".equalsIgnoreCase(declaredType.trim());
        }

        public String typeLabel() {
            if (declaredType.isEmpty()) return "ANY";
            return declaredType.toUpperCase(Locale.ROOT);
        }

        public boolean isBlobType() {
            return typeLabel().contains("BLOB");
        }

        public String describe() {
            StringBuilder sb = new StringBuilder(typeLabel());
            if (primaryKey > 0) sb.append(" · PRIMARY KEY");
            if (notNull) sb.append(" · NOT NULL");
            if (generated) sb.append(" · GENERATED");
            if (defaultValue != null) sb.append(" · DEFAULT ").append(defaultValue);
            return sb.toString();
        }

        /** Constraint-only description for the Structure tab's own Type column. */
        public String constraints() {
            StringBuilder sb = new StringBuilder();
            if (primaryKey > 0) sb.append("PRIMARY KEY");
            if (notNull) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("NOT NULL");
            }
            if (generated) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("GENERATED");
            }
            if (defaultValue != null) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("DEFAULT ").append(defaultValue);
            }
            return sb.length() == 0 ? "\u2014" : sb.toString();
        }
    }

    public static final class TableInfo {
        public final String name;
        public final String type;
        public final String sql;
        public final boolean view;
        public final boolean virtual;
        public final boolean withoutRowId;
        public final List<Column> columns;
        public final List<Column> primaryKeyColumns;
        public final String rowIdAlias;
        public final boolean editable;

        TableInfo(String name, String type, String sql, boolean view, boolean virtual,
                  boolean withoutRowId, List<Column> columns, List<Column> primaryKeyColumns,
                  String rowIdAlias, boolean editable) {
            this.name = name;
            this.type = type;
            this.sql = sql;
            this.view = view;
            this.virtual = virtual;
            this.withoutRowId = withoutRowId;
            this.columns = Collections.unmodifiableList(columns);
            this.primaryKeyColumns = Collections.unmodifiableList(primaryKeyColumns);
            this.rowIdAlias = rowIdAlias;
            this.editable = editable;
        }

        public boolean insertable() {
            return editable;
        }

        public Column column(String columnName) {
            if (columnName == null) return null;
            for (Column c : columns) {
                if (c.name.equals(columnName)) return c;
            }
            return null;
        }
    }

    public List<TableInfo> loadTables() {
        List<TableInfo> result = new ArrayList<>();
        if (db == null) return result;
        try (Cursor c = db.rawQuery(
                "SELECT name, type, sql FROM sqlite_master"
                        + " WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%'"
                        + " ORDER BY CASE WHEN name = 'android_metadata' THEN 1 ELSE 0 END,"
                        + " CASE type WHEN 'table' THEN 0 ELSE 1 END, name COLLATE NOCASE",
                null)) {
            while (c.moveToNext()) {
                String name = c.getString(0);
                try {
                    result.add(loadTable(name));
                } catch (Exception ignored) {
                    // A malformed object must not hide every other table.
                }
            }
        }
        return result;
    }

    public TableInfo loadTable(String name) {
        if (db == null) throw new IllegalStateException("Database is not open");
        String type = "table";
        String sql = null;
        try (Cursor c = db.rawQuery(
                "SELECT type, sql FROM sqlite_master WHERE name = ? LIMIT 1",
                new String[]{name})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("Table not found: " + name);
            type = c.getString(0);
            sql = c.isNull(1) ? null : c.getString(1);
        }
        boolean view = "view".equalsIgnoreCase(type);
        String upper = sql == null ? "" : sql.toUpperCase(Locale.ROOT);
        boolean virtual = upper.startsWith("CREATE VIRTUAL TABLE");
        boolean withoutRowId = !view && upper.contains("WITHOUT ROWID");

        List<Column> all = readColumns(name, sql);
        List<Column> visible = new ArrayList<>();
        List<Column> pk = new ArrayList<>();
        for (Column column : all) {
            if (!column.hidden) visible.add(column);
            if (column.primaryKey > 0) pk.add(column);
        }
        pk.sort((a, b) -> Integer.compare(a.primaryKey, b.primaryKey));

        String rowIdAlias = null;
        if (!view && !withoutRowId) rowIdAlias = chooseRowIdAlias(all);
        boolean hasIdentity = rowIdAlias != null || !pk.isEmpty();
        boolean editable = !view && !readOnly && hasIdentity;
        return new TableInfo(name, type, sql, view, virtual, withoutRowId,
                visible, pk, rowIdAlias, editable);
    }

    private List<Column> readColumns(String name, @Nullable String createSql) {
        // Absolute PRAGMA syntax works on every SQLite, but table_xinfo (SQLite
        // 3.26+) is the only one that reports hidden and generated columns.
        List<Column> columns = readPragmaColumns(
                "PRAGMA table_xinfo(" + SqliteSqlUtils.quoteStringLiteral(name) + ")", true);
        if (columns == null) {
            columns = readPragmaColumns(
                    "PRAGMA table_info(" + SqliteSqlUtils.quoteStringLiteral(name) + ")", false);
        }
        if (columns == null) {
            columns = readPragmaColumns(
                    "PRAGMA table_info(" + SqliteSqlUtils.quoteIdentifier(name) + ")", false);
        }
        if (columns == null) {
            // Last resort: rebuild the column list from the stored CREATE
            // statement when the engine understands neither PRAGMA.
            columns = columnsFromCreateTable(createSql);
        }
        return columns == null ? Collections.emptyList() : columns;
    }

    /**
     * Reads one PRAGMA cursor, or returns {@code null} when this SQLite build
     * does not understand the statement.
     *
     * <p>An unknown PRAGMA is not an error in SQLite: it succeeds without rows,
     * and Android then exposes a cursor with no columns at all. Older vendor
     * SQLite builds (for example Android 10 with a pre-3.26 SQLite, where
     * {@code table_xinfo} does not exist) took the whole table list down with
     * "column 'name' does not exist. Available columns: []" because the old
     * fallback only ran when {@code rawQuery} threw.</p>
     */
    @Nullable
    private List<Column> readPragmaColumns(String statement, boolean hasHidden) {
        List<Column> columns = new ArrayList<>();
        try (Cursor c = db.rawQuery(statement, null)) {
            int nameIdx = c.getColumnIndex("name");
            int typeIdx = c.getColumnIndex("type");
            int notNullIdx = c.getColumnIndex("notnull");
            int defaultIdx = c.getColumnIndex("dflt_value");
            int pkIdx = c.getColumnIndex("pk");
            if (nameIdx < 0 || typeIdx < 0 || notNullIdx < 0 || defaultIdx < 0 || pkIdx < 0) {
                return null;
            }
            int hiddenIdx = hasHidden ? c.getColumnIndex("hidden") : -1;
            while (c.moveToNext()) {
                int hidden = hiddenIdx >= 0 ? c.getInt(hiddenIdx) : 0;
                columns.add(new Column(
                        c.getString(nameIdx),
                        c.isNull(typeIdx) ? "" : c.getString(typeIdx),
                        c.getInt(notNullIdx) != 0,
                        c.getInt(pkIdx),
                        c.isNull(defaultIdx) ? null : c.getString(defaultIdx),
                        hidden == 2 || hidden == 3,
                        hidden == 1));
            }
        } catch (Exception e) {
            return null;
        }
        return columns;
    }

    private static final Set<String> COLUMN_CONSTRAINTS = new java.util.HashSet<>(
            java.util.Arrays.asList("CONSTRAINT", "NOT", "PRIMARY", "UNIQUE", "CHECK",
                    "DEFAULT", "COLLATE", "REFERENCES", "GENERATED", "AS"));

    /**
     * Best-effort column list from a stored {@code CREATE TABLE} statement,
     * used only when the runtime SQLite has no usable PRAGMA. Quoted names,
     * parenthesised types, NOT NULL, inline/table primary keys and defaults
     * are handled; virtual tables have no reliable SQL grammar here and are
     * left empty (their PRAGMAs exist on every SQLite that supports them).
     */
    @Nullable
    static List<Column> columnsFromCreateTable(@Nullable String sql) {
        if (sql == null) return null;
        String upper = sql.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("CREATE") || upper.startsWith("CREATE VIRTUAL TABLE")) {
            return null;
        }
        int open = sql.indexOf('(');
        if (open < 0) return null;
        int close = matchingParen(sql, open);
        if (close < 0) return null;

        List<String> primaryKeys = new ArrayList<>();
        List<Column> columns = new ArrayList<>();
        for (String chunk : splitTopLevel(sql.substring(open + 1, close))) {
            String definition = chunk.trim();
            if (definition.isEmpty()) continue;
            String head = firstWord(definition).toUpperCase(Locale.ROOT);
            if ("CONSTRAINT".equals(head)) {
                int afterName = skipWord(definition);
                head = firstWord(definition.substring(afterName)).toUpperCase(Locale.ROOT);
                definition = definition.substring(afterName).trim();
            }
            if (isConstraintHead(head)) {
                if ("PRIMARY".equals(head)) {
                    int listStart = definition.indexOf('(');
                    int listEnd = listStart < 0 ? -1 : matchingParen(definition, listStart);
                    if (listEnd > listStart) {
                        for (String key : splitTopLevel(
                                definition.substring(listStart + 1, listEnd))) {
                            primaryKeys.add(unquoteIdentifier(key.trim()));
                        }
                    }
                }
                continue;
            }
            Column column = parseColumnDefinition(definition);
            if (column != null) columns.add(column);
        }
        if (!primaryKeys.isEmpty()) {
            List<Column> withKeys = new ArrayList<>(columns.size());
            for (Column column : columns) {
                int position = 0;
                for (int i = 0; i < primaryKeys.size(); i++) {
                    if (primaryKeys.get(i).equalsIgnoreCase(column.name)) {
                        position = i + 1;
                        break;
                    }
                }
                withKeys.add(position == column.primaryKey ? column : new Column(
                        column.name, column.declaredType, column.notNull, position,
                        column.defaultValue, column.generated, column.hidden));
            }
            columns = withKeys;
        }
        return columns;
    }

    private static boolean isConstraintHead(String word) {
        return "PRIMARY".equals(word) || "UNIQUE".equals(word)
                || "CHECK".equals(word) || "FOREIGN".equals(word);
    }

    @Nullable
    private static Column parseColumnDefinition(String definition) {
        String name;
        int cursor;
        char first = definition.charAt(0);
        if (first == '"' || first == '\'' || first == '`' || first == '[') {
            int end = quotedEnd(definition, 0);
            if (end < 0) return null;
            name = unquoteIdentifier(definition.substring(0, end + 1));
            cursor = end + 1;
        } else {
            int space = 0;
            while (space < definition.length() && !Character.isWhitespace(definition.charAt(space))) {
                space++;
            }
            name = definition.substring(0, space);
            cursor = space;
        }
        if (name.isEmpty()) return null;

        String rest = definition.substring(cursor).trim();
        int constraintAt = constraintIndex(rest);
        String type = rest.substring(0, constraintAt).trim();
        String constraints = rest.substring(constraintAt);

        boolean notNull = constraints.toUpperCase(Locale.ROOT).contains("NOT NULL");
        boolean generated = constraints.toUpperCase(Locale.ROOT).contains("GENERATED");
        int primaryKey = 0;
        if (constraints.toUpperCase(Locale.ROOT).contains("PRIMARY KEY")) primaryKey = 1;
        String defaultValue = extractDefault(constraints);
        return new Column(name, type, notNull, primaryKey, defaultValue, generated, false);
    }

    /** Index where the first column-constraint keyword starts, ignoring quotes. */
    private static int constraintIndex(String text) {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\'' || ch == '"' || ch == '`' || ch == '[') {
                int end = quotedEnd(text, i);
                if (end < 0) return text.length();
                i = end;
            } else if (ch == '(') {
                depth++;
            } else if (ch == ')') {
                depth--;
            } else if (depth == 0 && Character.isLetter(ch)) {
                int start = i;
                while (i < text.length()
                        && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_')) {
                    i++;
                }
                if (COLUMN_CONSTRAINTS.contains(text.substring(start, i).toUpperCase(Locale.ROOT))) {
                    return start;
                }
                i--;
            }
        }
        return text.length();
    }

    @Nullable
    private static String extractDefault(String constraints) {
        String upper = constraints.toUpperCase(Locale.ROOT);
        int keyword = upper.indexOf("DEFAULT");
        if (keyword < 0) return null;
        int i = keyword + "DEFAULT".length();
        while (i < constraints.length() && Character.isWhitespace(constraints.charAt(i))) i++;
        if (i >= constraints.length()) return null;
        char ch = constraints.charAt(i);
        if (ch == '(') {
            int end = matchingParen(constraints, i);
            return end < 0 ? null : constraints.substring(i, end + 1).trim();
        }
        if (ch == '\'' || ch == '"' || ch == '`' || ch == '[') {
            int end = quotedEnd(constraints, i);
            return end < 0 ? null : constraints.substring(i, end + 1).trim();
        }
        int end = i;
        while (end < constraints.length() && !Character.isWhitespace(constraints.charAt(end))) end++;
        return constraints.substring(i, end).trim();
    }

    private static int matchingParen(String text, int open) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\'' || ch == '"' || ch == '`' || ch == '[') {
                int end = quotedEnd(text, i);
                if (end < 0) return -1;
                i = end;
            } else if (ch == '(') {
                depth++;
            } else if (ch == ')') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private static int quotedEnd(String text, int start) {
        char open = text.charAt(start);
        char close = open == '[' ? ']' : open;
        for (int i = start + 1; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == close) {
                if (close != ']' && i + 1 < text.length() && text.charAt(i + 1) == close) {
                    i++;
                    continue;
                }
                return i;
            }
        }
        return -1;
    }

    private static List<String> splitTopLevel(String text) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\'' || ch == '"' || ch == '`' || ch == '[') {
                int end = quotedEnd(text, i);
                if (end < 0) break;
                i = end;
            } else if (ch == '(') {
                depth++;
            } else if (ch == ')') {
                depth--;
            } else if (ch == ',' && depth == 0) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    private static String unquoteIdentifier(String value) {
        if (value.length() < 2) return value;
        char first = value.charAt(0);
        char last = value.charAt(value.length() - 1);
        if (first == '[' && last == ']') return value.substring(1, value.length() - 1);
        if ((first == '"' || first == '\'' || first == '`') && last == first) {
            String inner = value.substring(1, value.length() - 1);
            String doubled = String.valueOf(first) + first;
            return inner.replace(doubled, String.valueOf(first));
        }
        return value;
    }

    private static String firstWord(String text) {
        int end = 0;
        while (end < text.length()) {
            char ch = text.charAt(end);
            if (Character.isWhitespace(ch) || ch == '(') break;
            end++;
        }
        return text.substring(0, end);
    }

    private static int skipWord(String text) {
        int i = 0;
        while (i < text.length() && !Character.isWhitespace(text.charAt(i))) i++;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) i++;
        return i;
    }

    private static String chooseRowIdAlias(List<Column> columns) {
        String[] candidates = {"rowid", "_rowid_", "oid"};
        for (String candidate : candidates) {
            boolean shadowed = false;
            for (Column column : columns) {
                if (column.name.equalsIgnoreCase(candidate)) {
                    shadowed = true;
                    break;
                }
            }
            if (!shadowed) return candidate;
        }
        return null;
    }

    public static final class SchemaObject {
        public final String type;
        public final String name;
        public final String tableName;
        public final String sql;
        public final List<Column> columns;

        SchemaObject(String type, String name, String tableName, String sql, List<Column> columns) {
            this.type = type;
            this.name = name;
            this.tableName = tableName;
            this.sql = sql;
            this.columns = columns;
        }
    }

    /** One column of an index, including expressions and sort direction. */
    public static final class IndexColumn {
        public final String name;
        public final String collation;
        public final boolean descending;

        IndexColumn(String name, String collation, boolean descending) {
            this.name = name;
            this.collation = collation;
            this.descending = descending;
        }
    }

    /** Everything the schema browser shows for an index. */
    public static final class IndexInfo {
        public final String name;
        public final String table;
        public final String sql;
        public final boolean unique;
        public final boolean partial;
        public final String origin;
        public final List<IndexColumn> columns;

        IndexInfo(String name, String table, String sql, boolean unique, boolean partial,
                  String origin, List<IndexColumn> columns) {
            this.name = name;
            this.table = table;
            this.sql = sql;
            this.unique = unique;
            this.partial = partial;
            this.origin = origin;
            this.columns = Collections.unmodifiableList(columns);
        }
    }

    /** Reads an index definition by name. Returns {@code null} when it is gone. */
    public IndexInfo loadIndexInfo(String indexName) {
        if (db == null) throw new IllegalStateException("Database is not open");
        String table = null;
        String sql = null;
        try (Cursor c = db.rawQuery(
                "SELECT tbl_name, sql FROM sqlite_master WHERE type = 'index' AND name = ? LIMIT 1",
                new String[]{indexName})) {
            if (!c.moveToFirst()) return null;
            table = c.getString(0);
            sql = c.isNull(1) ? null : c.getString(1);
        }
        boolean unique = false;
        boolean partial = false;
        String origin = "";
        try (Cursor c = db.rawQuery(
                "PRAGMA index_list(" + SqliteSqlUtils.quoteIdentifier(table) + ")", null)) {
            int nameIdx = c.getColumnIndex("name");
            int uniqueIdx = c.getColumnIndex("unique");
            int originIdx = c.getColumnIndex("origin");
            int partialIdx = c.getColumnIndex("partial");
            while (nameIdx >= 0 && c.moveToNext()) {
                if (!indexName.equals(c.getString(nameIdx))) continue;
                if (uniqueIdx >= 0) unique = c.getInt(uniqueIdx) != 0;
                if (originIdx >= 0) origin = c.getString(originIdx);
                if (partialIdx >= 0) partial = c.getInt(partialIdx) != 0;
                break;
            }
        } catch (Exception ignored) {
        }
        List<IndexColumn> columns = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "PRAGMA index_xinfo(" + SqliteSqlUtils.quoteIdentifier(indexName) + ")", null)) {
            int nameIdx = c.getColumnIndex("name");
            int descIdx = c.getColumnIndex("desc");
            int collIdx = c.getColumnIndex("coll");
            int keyIdx = c.getColumnIndex("key");
            while (nameIdx >= 0 && c.moveToNext()) {
                if (keyIdx >= 0 && c.getInt(keyIdx) == 0) continue;
                String columnName = c.isNull(nameIdx) ? null : c.getString(nameIdx);
                boolean descending = descIdx >= 0 && c.getInt(descIdx) != 0;
                String collation = collIdx < 0 || c.isNull(collIdx) ? null : c.getString(collIdx);
                if (columnName == null) columnName = "(expression)";
                columns.add(new IndexColumn(columnName, collation, descending));
            }
        } catch (Exception ignored) {
            try (Cursor c = db.rawQuery(
                    "PRAGMA index_info(" + SqliteSqlUtils.quoteIdentifier(indexName) + ")", null)) {
                int nameIdx = c.getColumnIndex("name");
                while (nameIdx >= 0 && c.moveToNext()) {
                    String columnName = c.isNull(nameIdx) ? "(expression)" : c.getString(nameIdx);
                    columns.add(new IndexColumn(columnName, null, false));
                }
            } catch (Exception alsoIgnored) {
            }
        }
        return new IndexInfo(indexName, table, sql, unique, partial, origin, columns);
    }

    /** Row count for any table or view. Used by the schema browser. */
    public long countRows(String objectName) {
        if (db == null) throw new IllegalStateException("Database is not open");
        try (Cursor c = db.rawQuery(
                "SELECT count(*) FROM " + SqliteSqlUtils.quoteIdentifier(objectName), null)) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        }
    }

    public List<SchemaObject> loadSchemaObjects() {
        List<SchemaObject> result = new ArrayList<>();
        if (db == null) return result;
        try (Cursor c = db.rawQuery(
                "SELECT type, name, tbl_name, sql FROM sqlite_master"
                        + " WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%'"
                        + " ORDER BY CASE WHEN name = 'android_metadata' THEN 1 ELSE 0 END,"
                        + " CASE type"
                        + " WHEN 'table' THEN 0 WHEN 'view' THEN 1 WHEN 'index' THEN 2 ELSE 3 END,"
                        + " name COLLATE NOCASE",
                null)) {
            while (c.moveToNext()) {
                String type = c.getString(0);
                String name = c.getString(1);
                String tableName = c.getString(2);
                String sql = c.getString(3);
                List<Column> columns = Collections.emptyList();
                if ("table".equals(type) || "view".equals(type)) {
                    try {
                        List<Column> all = readColumns(name, sql);
                        List<Column> visible = new ArrayList<>();
                        for (Column column : all) if (!column.hidden) visible.add(column);
                        columns = visible;
                    } catch (Exception ignored) {
                    }
                }
                result.add(new SchemaObject(type, name, tableName, sql, columns));
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ data

    public static final class Cell {
        public final int type;
        public final String text;
        public final boolean numeric;

        Cell(int type, String text, boolean numeric) {
            this.type = type;
            this.text = text;
            this.numeric = numeric;
        }

        public boolean isNull() {
            return type == Cursor.FIELD_TYPE_NULL;
        }

        public boolean isBlob() {
            return type == Cursor.FIELD_TYPE_BLOB;
        }
    }

    /** Identifies one row either by SQLite rowid or by a primary-key tuple. */
    public static final class RowKey {
        public final long rowId;
        public final Object[] primaryKeyValues;

        RowKey(long rowId, Object[] primaryKeyValues) {
            this.rowId = rowId;
            this.primaryKeyValues = primaryKeyValues;
        }

        public boolean usesRowId() {
            return primaryKeyValues == null;
        }
    }

    public static final class Page {
        public final TableInfo table;
        public final List<String> columnNames;
        public final List<Cell[]> rows;
        public final List<RowKey> keys;
        /** Rows matching the active search, or every row when no search is active. */
        public final int totalRows;
        /** Rows in the table before the search filter is applied. */
        public final int baseRows;
        public final int pageIndex;
        public final int pageCount;
        /** Rows per page used to compute {@link #pageIndex} offsets. */
        public final int pageSize;

        Page(TableInfo table, List<String> columnNames, List<Cell[]> rows,
             List<RowKey> keys, int totalRows, int baseRows, int pageIndex, int pageCount,
             int pageSize) {
            this.table = table;
            this.columnNames = columnNames;
            this.rows = rows;
            this.keys = keys;
            this.totalRows = totalRows;
            this.baseRows = baseRows;
            this.pageIndex = pageIndex;
            this.pageCount = pageCount;
            this.pageSize = pageSize;
        }
    }

    public Page loadPage(TableInfo table, String filter, @Nullable String sortColumn,
                         boolean sortAscending, int requestedPage) {
        return loadPage(table, filter, sortColumn, sortAscending, requestedPage, PAGE_SIZE);
    }

    /**
     * Loads one page with an explicit page size. The table tools use this so
     * dense and sparse tables can share one pager.
     */
    public Page loadPage(TableInfo table, String filter, @Nullable String sortColumn,
                         boolean sortAscending, int requestedPage, int pageSize) {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (pageSize < 1) pageSize = PAGE_SIZE;
        Filter where = buildFilter(table, filter);
        int total = count(table, where);
        int base = where.sql.isEmpty() ? total : count(table, buildFilter(table, ""));
        int pageCount = Math.max(1, (total + pageSize - 1) / pageSize);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));

        String ridAlias = null;
        if (table.rowIdAlias != null) {
            ridAlias = "_mp_rowid_" + table.name.hashCode();
            while (hasColumn(table, ridAlias)) ridAlias += "_";
        }

        StringBuilder sql = new StringBuilder("SELECT ");
        if (ridAlias != null) {
            sql.append(SqliteSqlUtils.quoteIdentifier(table.rowIdAlias))
                    .append(" AS ").append(SqliteSqlUtils.quoteIdentifier(ridAlias)).append(", ");
        }
        sql.append("* FROM ").append(SqliteSqlUtils.quoteIdentifier(table.name));
        if (!where.sql.isEmpty()) sql.append(" WHERE ").append(where.sql);
        appendOrder(sql, table, sortColumn, sortAscending, ridAlias);
        sql.append(" LIMIT ").append(pageSize).append(" OFFSET ").append(page * pageSize);

        List<String> names = new ArrayList<>();
        List<Cell[]> rows = new ArrayList<>();
        List<RowKey> keys = new ArrayList<>();
        try (Cursor c = db.rawQuery(sql.toString(), where.args)) {
            String[] cursorNames = c.getColumnNames();
            int start = ridAlias == null ? 0 : 1;
            for (int i = start; i < cursorNames.length; i++) names.add(cursorNames[i]);
            while (c.moveToNext()) {
                RowKey key = readRowKey(c, table, ridAlias);
                Cell[] cells = new Cell[names.size()];
                for (int i = 0; i < names.size(); i++) {
                    int index = i + start;
                    cells[i] = readCell(c, index);
                }
                keys.add(key);
                rows.add(cells);
            }
        }
        return new Page(table, names, rows, keys, total, base, page, pageCount, pageSize);
    }

    private static boolean hasColumn(TableInfo table, String name) {
        for (Column c : table.columns) if (c.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    private static final class Filter {
        final String sql;
        final String[] args;

        Filter(String sql, String[] args) {
            this.sql = sql;
            this.args = args;
        }
    }

    private Filter buildFilter(TableInfo table, String filter) {
        if (filter == null || filter.trim().isEmpty() || table.columns.isEmpty()) {
            return new Filter("", null);
        }
        String pattern = SqliteSqlUtils.containsPattern(filter.trim());
        List<Column> searchable = new ArrayList<>();
        for (Column column : table.columns) {
            // CASTing image blobs to text is expensive and never matches text.
            if (!column.isBlobType()) searchable.add(column);
        }
        if (searchable.isEmpty()) return new Filter("0", null);
        StringBuilder sql = new StringBuilder();
        String[] args = new String[searchable.size()];
        for (int i = 0; i < searchable.size(); i++) {
            if (i > 0) sql.append(" OR ");
            sql.append("CAST(").append(SqliteSqlUtils.quoteIdentifier(searchable.get(i).name))
                    .append(" AS TEXT) LIKE ? ESCAPE '\\'");
            args[i] = pattern;
        }
        return new Filter(sql.toString(), args);
    }

    private int count(TableInfo table, Filter filter) {
        String sql = "SELECT count(*) FROM " + SqliteSqlUtils.quoteIdentifier(table.name)
                + (filter.sql.isEmpty() ? "" : " WHERE " + filter.sql);
        try (Cursor c = db.rawQuery(sql, filter.args)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private static void appendOrder(StringBuilder sql, TableInfo table, @Nullable String sortColumn,
                                    boolean asc, @Nullable String ridAlias) {
        List<String> identity = new ArrayList<>();
        if (ridAlias != null) {
            identity.add(SqliteSqlUtils.quoteIdentifier(ridAlias));
        } else {
            for (Column column : table.primaryKeyColumns) {
                identity.add(SqliteSqlUtils.quoteIdentifier(column.name));
            }
        }
        boolean sorted = false;
        if (sortColumn != null && table.column(sortColumn) != null) {
            sql.append(" ORDER BY ").append(SqliteSqlUtils.quoteIdentifier(sortColumn))
                    .append(asc ? " ASC" : " DESC");
            sorted = true;
        }
        if (!identity.isEmpty()) {
            sql.append(sorted ? ", " : " ORDER BY ");
            for (int i = 0; i < identity.size(); i++) {
                if (i > 0) sql.append(", ");
                sql.append(identity.get(i)).append(" ASC");
            }
        }
    }

    private RowKey readRowKey(Cursor c, TableInfo table, @Nullable String ridAlias) {
        if (ridAlias != null) return new RowKey(c.getLong(0), null);
        if (table.primaryKeyColumns.isEmpty()) return null;
        Object[] values = new Object[table.primaryKeyColumns.size()];
        for (int i = 0; i < table.primaryKeyColumns.size(); i++) {
            Column column = table.primaryKeyColumns.get(i);
            int index = c.getColumnIndexOrThrow(column.name);
            values[i] = readObject(c, index);
        }
        return new RowKey(0L, values);
    }

    private static Object readObject(Cursor c, int index) {
        switch (c.getType(index)) {
            case Cursor.FIELD_TYPE_INTEGER:
                return c.getLong(index);
            case Cursor.FIELD_TYPE_FLOAT:
                return c.getDouble(index);
            case Cursor.FIELD_TYPE_BLOB:
                return c.getBlob(index);
            case Cursor.FIELD_TYPE_NULL:
                return null;
            case Cursor.FIELD_TYPE_STRING:
            default:
                return c.getString(index);
        }
    }

    private static Cell readCell(Cursor c, int index) {
        int type = c.getType(index);
        switch (type) {
            case Cursor.FIELD_TYPE_NULL:
                return new Cell(type, null, false);
            case Cursor.FIELD_TYPE_INTEGER:
                return new Cell(type, String.valueOf(c.getLong(index)), true);
            case Cursor.FIELD_TYPE_FLOAT:
                return new Cell(type, String.valueOf(c.getDouble(index)), true);
            case Cursor.FIELD_TYPE_BLOB: {
                byte[] blob = c.getBlob(index);
                int length = blob == null ? 0 : blob.length;
                return new Cell(type, "[BLOB · " + SqliteSqlUtils.formatBytes(length) + "]", false);
            }
            case Cursor.FIELD_TYPE_STRING:
            default:
                return new Cell(type, c.getString(index), false);
        }
    }

    // -------------------------------------------------------------- mutation

    public void updateCell(TableInfo table, RowKey key, String columnName, @Nullable String value) {
        updateCell(table, key, columnName, (Object) value);
    }

    /**
     * Updates one cell with a typed value: {@code Long}, {@code Double},
     * {@code byte[]}, {@code String} or {@code null}. Passing a String keeps
     * SQLite affinity conversion, which is what an untouched text field wants.
     */
    public void updateCell(TableInfo table, RowKey key, String columnName, @Nullable Object value) {
        requireEditable(table, key);
        Column column = table.column(columnName);
        if (column == null) throw new IllegalArgumentException("Unknown column: " + columnName);
        if (column.generated) throw new IllegalArgumentException("Generated columns cannot be edited");
        runUpdate(table, key, column, value);
    }

    /** Applies several column changes in one transaction; null values store NULL. */
    public void updateRow(TableInfo table, RowKey key, Map<String, Object> values) {
        requireEditable(table, key);
        if (values == null || values.isEmpty()) return;
        db.beginTransaction();
        try {
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                Column column = table.column(entry.getKey());
                if (column == null) {
                    throw new IllegalArgumentException("Unknown column: " + entry.getKey());
                }
                if (column.generated) {
                    throw new IllegalArgumentException("Generated columns cannot be edited");
                }
                runUpdate(table, key, column, entry.getValue());
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void runUpdate(TableInfo table, RowKey key, Column column, @Nullable Object value) {
        StringBuilder sql = new StringBuilder("UPDATE ")
                .append(SqliteSqlUtils.quoteIdentifier(table.name))
                .append(" SET ").append(SqliteSqlUtils.quoteIdentifier(column.name)).append(" = ?");
        Object[] identity = identityArguments(table, key);
        appendIdentityWhere(sql, table, key);
        Object[] args = new Object[identity.length + 1];
        args[0] = value;
        System.arraycopy(identity, 0, args, 1, identity.length);
        db.execSQL(sql.toString(), args);
    }

    /** @return inserted rowid when available, otherwise 1 for success. */
    public long insertRow(TableInfo table, Map<String, String> values, Set<String> nullColumns) {
        LinkedHashMap<String, Object> bound = new LinkedHashMap<>();
        for (Column column : table.columns) {
            if (column.generated) continue;
            if (nullColumns != null && nullColumns.contains(column.name)) {
                bound.put(column.name, null);
            } else if (values != null && values.containsKey(column.name)) {
                bound.put(column.name, values.get(column.name));
            }
        }
        return insertRowTyped(table, bound);
    }

    /**
     * Inserts a row using typed values. Only keys present in {@code values}
     * are written, so absent columns keep their DEFAULT; a key mapped to
     * {@code null} stores an explicit NULL.
     */
    public long insertRowTyped(TableInfo table, Map<String, Object> values) {
        if (table == null || !table.insertable()) throw new IllegalArgumentException("Table is read-only");
        LinkedHashMap<String, Object> bound = new LinkedHashMap<>();
        for (Column column : table.columns) {
            if (column.generated) continue;
            if (values != null && values.containsKey(column.name)) {
                bound.put(column.name, values.get(column.name));
            }
        }
        String sql;
        if (bound.isEmpty()) {
            sql = "INSERT INTO " + SqliteSqlUtils.quoteIdentifier(table.name) + " DEFAULT VALUES";
        } else {
            StringBuilder columns = new StringBuilder();
            StringBuilder placeholders = new StringBuilder();
            for (String column : bound.keySet()) {
                if (columns.length() > 0) {
                    columns.append(", ");
                    placeholders.append(", ");
                }
                columns.append(SqliteSqlUtils.quoteIdentifier(column));
                placeholders.append('?');
            }
            sql = "INSERT INTO " + SqliteSqlUtils.quoteIdentifier(table.name)
                    + " (" + columns + ") VALUES (" + placeholders + ")";
        }
        SqliteSession.Statement statement = db.compile(sql);
        try {
            int index = 1;
            for (Object value : bound.values()) {
                bindValue(statement, index++, value);
            }
            if (table.rowIdAlias != null) return statement.executeInsert();
            statement.execute();
            return 1L;
        } finally {
            statement.close();
        }
    }

    public int deleteRow(TableInfo table, RowKey key) {
        requireEditable(table, key);
        StringBuilder sql = new StringBuilder("DELETE FROM ")
                .append(SqliteSqlUtils.quoteIdentifier(table.name));
        appendIdentityWhere(sql, table, key);
        SqliteSession.Statement statement = db.compile(sql.toString());
        try {
            bindIdentity(statement, table, key);
            return statement.executeUpdateDelete();
        } finally {
            statement.close();
        }
    }

    /**
     * Reads the raw bytes of one BLOB cell. The binary grid only shows a
     * size badge, so the hex editor fetches the current value right before
     * it opens; keeping bytes out of the paged cursor is what lets a large
     * table stay responsive.
     */
    @Nullable
    public byte[] readBlob(TableInfo table, RowKey key, String columnName) {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (table == null || key == null) {
            throw new IllegalArgumentException("Row has no stable identity");
        }
        Column column = table.column(columnName);
        if (column == null) throw new IllegalArgumentException("Unknown column: " + columnName);
        StringBuilder sql = new StringBuilder("SELECT ")
                .append(SqliteSqlUtils.quoteIdentifier(column.name))
                .append(" FROM ").append(SqliteSqlUtils.quoteIdentifier(table.name));
        appendIdentityWhere(sql, table, key);
        sql.append(" LIMIT 1");
        try (Cursor c = db.rawQuery(sql.toString(),
                stringArguments(identityArguments(table, key)))) {
            if (!c.moveToFirst()) return null;
            return c.getBlob(0);
        }
    }

    /**
     * Inserts many rows in one transaction. Any failing row rolls the whole
     * batch back, so a half-parsed CSV never lands in the working copy.
     *
     * @return number of inserted rows
     */
    public int importRows(TableInfo table, List<Map<String, Object>> rows) {
        if (table == null || !table.insertable()) {
            throw new IllegalArgumentException("Table is read-only");
        }
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("There are no rows to import");
        }
        db.beginTransaction();
        try {
            for (Map<String, Object> row : rows) insertRowTyped(table, row);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return rows.size();
    }

    /** Inserts a lazily parsed batch in one transaction. */
    public int importRows(TableInfo table, Iterable<Map<String, Object>> rows) {
        if (table == null || !table.insertable()) {
            throw new IllegalArgumentException("Table is read-only");
        }
        int inserted = 0;
        db.beginTransaction();
        try {
            for (Map<String, Object> row : rows) {
                insertRowTyped(table, row);
                inserted++;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return inserted;
    }

    /** Streams a whole table as a JSON array of column/value objects. */
    public int exportJson(TableInfo table, java.io.Writer out) throws java.io.IOException {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (table == null) throw new IllegalArgumentException("Choose a table first");
        int rows = 0;
        out.write("[\n");
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + SqliteSqlUtils.quoteIdentifier(table.name), null)) {
            String[] names = c.getColumnNames();
            while (c.moveToNext()) {
                if (rows > 0) out.write(",\n");
                out.write("  {");
                for (int i = 0; i < names.length; i++) {
                    if (i > 0) out.write(", ");
                    out.write(jsonString(names[i]));
                    out.write(": ");
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL:
                            out.write("null");
                            break;
                        case Cursor.FIELD_TYPE_INTEGER:
                            out.write(Long.toString(c.getLong(i)));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            out.write(Double.toString(c.getDouble(i)));
                            break;
                        case Cursor.FIELD_TYPE_BLOB:
                            out.write(jsonString(SqliteSqlUtils.hex(c.getBlob(i))));
                            break;
                        default:
                            out.write(jsonString(c.getString(i)));
                    }
                }
                out.write('}');
                rows++;
            }
        }
        out.write("\n]\n");
        out.flush();
        return rows;
    }

    /**
     * Writes a SQL dump: schema first, then one INSERT per row. Generated and
     * hidden columns are skipped so the dump can be executed again.
     */
    public int exportSql(TableInfo table, java.io.Writer out) throws java.io.IOException {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (table == null) throw new IllegalArgumentException("Choose a table first");
        if (table.sql != null && !table.sql.trim().isEmpty()) {
            out.write(table.sql.trim());
            if (!table.sql.trim().endsWith(";")) out.write(';');
            out.write("\n");
        }
        List<String> columns = new ArrayList<>();
        for (Column column : table.columns) {
            if (!column.generated && !column.hidden) columns.add(column.name);
        }
        StringBuilder select = new StringBuilder("SELECT ");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) select.append(", ");
            select.append(SqliteSqlUtils.quoteIdentifier(columns.get(i)));
        }
        select.append(" FROM ").append(SqliteSqlUtils.quoteIdentifier(table.name));

        int rows = 0;
        try (Cursor c = db.rawQuery(select.toString(), null)) {
            while (c.moveToNext()) {
                StringBuilder sql = new StringBuilder("INSERT INTO ")
                        .append(SqliteSqlUtils.quoteIdentifier(table.name)).append(" (");
                for (int i = 0; i < columns.size(); i++) {
                    if (i > 0) sql.append(", ");
                    sql.append(SqliteSqlUtils.quoteIdentifier(columns.get(i)));
                }
                sql.append(") VALUES (");
                for (int i = 0; i < columns.size(); i++) {
                    if (i > 0) sql.append(", ");
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL:
                            sql.append("NULL");
                            break;
                        case Cursor.FIELD_TYPE_INTEGER:
                            sql.append(c.getLong(i));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            sql.append(c.getDouble(i));
                            break;
                        case Cursor.FIELD_TYPE_BLOB:
                            sql.append("X'").append(SqliteSqlUtils.hex(c.getBlob(i))).append('\'');
                            break;
                        default:
                            sql.append(SqliteSqlUtils.quoteStringLiteral(c.getString(i)));
                    }
                }
                sql.append(");\n");
                out.write(sql.toString());
                rows++;
            }
        }
        out.flush();
        return rows;
    }

    private static String jsonString(@Nullable String value) {
        if (value == null) return "null";
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.append('"').toString();
    }

    /** Streams every row of a table to a writer as CSV. */
    public int exportCsv(TableInfo table, java.io.Writer out) throws java.io.IOException {
        return exportCsv(table, out, ',');
    }

    /**
     * Streams every row of a table to a writer as delimited text. BLOBs are
     * written as plain lower-case hex so the file stays text-only and can be
     * imported back into a BLOB-typed column.
     *
     * @return number of data rows written
     */
    public int exportCsv(TableInfo table, java.io.Writer out, char delimiter)
            throws java.io.IOException {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (table == null) throw new IllegalArgumentException("Choose a table first");
        int rows = 0;
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + SqliteSqlUtils.quoteIdentifier(table.name), null)) {
            String[] names = c.getColumnNames();
            for (int i = 0; i < names.length; i++) {
                if (i > 0) out.write(delimiter);
                out.write(csvField(names[i], delimiter));
            }
            out.write("\r\n");
            while (c.moveToNext()) {
                for (int i = 0; i < c.getColumnCount(); i++) {
                    if (i > 0) out.write(delimiter);
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL:
                            break;
                        case Cursor.FIELD_TYPE_INTEGER:
                            out.write(Long.toString(c.getLong(i)));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            out.write(Double.toString(c.getDouble(i)));
                            break;
                        case Cursor.FIELD_TYPE_BLOB: {
                            byte[] blob = c.getBlob(i);
                            out.write(SqliteSqlUtils.hex(blob));
                            break;
                        }
                        default:
                            out.write(csvField(c.getString(i), delimiter));
                    }
                }
                out.write("\r\n");
                rows++;
            }
        }
        out.flush();
        return rows;
    }

    private static String csvField(@Nullable String value) {
        return csvField(value, ',');
    }

    private static String csvField(@Nullable String value, char delimiter) {
        if (value == null) return "";
        boolean needsQuotes = value.indexOf(delimiter) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? '"' + escaped + '"' : escaped;
    }

    private static String[] stringArguments(Object[] args) {
        String[] out = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            out[i] = args[i] == null ? null : String.valueOf(args[i]);
        }
        return out;
    }

    /** Copies a row in place, omitting an INTEGER PRIMARY KEY so it auto-assigns. */
    public long duplicateRow(TableInfo table, RowKey key) {
        requireEditable(table, key);
        if (table.rowIdAlias == null) {
            throw new IllegalArgumentException("Rows without a rowid cannot be duplicated");
        }
        List<String> columns = new ArrayList<>();
        for (Column column : table.columns) {
            if (column.generated) continue;
            if (column.isIntegerPrimaryKey()) continue;
            columns.add(SqliteSqlUtils.quoteIdentifier(column.name));
        }
        String sql;
        if (columns.isEmpty()) {
            sql = "INSERT INTO " + SqliteSqlUtils.quoteIdentifier(table.name) + " DEFAULT VALUES";
        } else {
            String list = android.text.TextUtils.join(", ", columns);
            sql = "INSERT INTO " + SqliteSqlUtils.quoteIdentifier(table.name)
                    + " (" + list + ") SELECT " + list + " FROM "
                    + SqliteSqlUtils.quoteIdentifier(table.name)
                    + " WHERE " + SqliteSqlUtils.quoteIdentifier(table.rowIdAlias) + " = ?";
        }
        SqliteSession.Statement statement = db.compile(sql);
        try {
            if (!columns.isEmpty()) statement.bindLong(1, key.rowId);
            return statement.executeInsert();
        } finally {
            statement.close();
        }
    }

    private void requireEditable(TableInfo table, RowKey key) {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (table == null || !table.editable) throw new IllegalArgumentException("This object is read-only");
        if (key == null) throw new IllegalArgumentException("Row has no stable identity");
    }

    private static void appendIdentityWhere(StringBuilder sql, TableInfo table, RowKey key) {
        if (key.usesRowId()) {
            sql.append(" WHERE ").append(SqliteSqlUtils.quoteIdentifier(table.rowIdAlias)).append(" = ?");
            return;
        }
        sql.append(" WHERE ");
        for (int i = 0; i < table.primaryKeyColumns.size(); i++) {
            if (i > 0) sql.append(" AND ");
            sql.append(SqliteSqlUtils.quoteIdentifier(table.primaryKeyColumns.get(i).name))
                    .append(" IS ?");
        }
    }

    private static Object[] identityArguments(TableInfo table, RowKey key) {
        if (key.usesRowId()) return new Object[]{key.rowId};
        Object[] values = new Object[table.primaryKeyColumns.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = i < key.primaryKeyValues.length ? key.primaryKeyValues[i] : null;
        }
        return values;
    }

    private static void bindIdentity(SqliteSession.Statement statement, TableInfo table, RowKey key) {
        Object[] values = identityArguments(table, key);
        for (int i = 0; i < values.length; i++) {
            bindValue(statement, i + 1, values[i]);
        }
    }

    private static void bindValue(SqliteSession.Statement statement, int index, @Nullable Object value) {
        if (value == null) {
            statement.bindNull(index);
        } else if (value instanceof Long) {
            statement.bindLong(index, (Long) value);
        } else if (value instanceof Integer) {
            statement.bindLong(index, (Integer) value);
        } else if (value instanceof Double) {
            statement.bindDouble(index, (Double) value);
        } else if (value instanceof Float) {
            statement.bindDouble(index, (Float) value);
        } else if (value instanceof byte[]) {
            statement.bindBlob(index, (byte[]) value);
        } else {
            statement.bindString(index, String.valueOf(value));
        }
    }

    // ------------------------------------------------------------------- SQL

    public static final class SqlResult {
        public final List<String> columns;
        public final List<String[]> rows;
        public final int affectedRows;
        public final boolean changed;
        public final String message;

        SqlResult(List<String> columns, List<String[]> rows, int affectedRows,
                  boolean changed, String message) {
            this.columns = columns;
            this.rows = rows;
            this.affectedRows = affectedRows;
            this.changed = changed;
            this.message = message;
        }

        public boolean hasRows() {
            return columns != null && !columns.isEmpty();
        }
    }

    /**
     * Executes one or more statements. Result rows from the last SELECT are
     * returned; DML/DDL reports an affected-row count instead.
     */
    public SqlResult executeSql(String script) {
        if (db == null) throw new IllegalStateException("Database is not open");
        if (readOnly) throw new IllegalStateException("This database is read-only");
        List<String> statements = SqliteSqlUtils.splitStatements(script);
        if (statements.isEmpty()) throw new IllegalArgumentException("Enter a statement to run");

        SqlResult last = null;
        boolean changed = false;
        int index = 0;
        for (String statement : statements) {
            index++;
            String keyword = SqliteSqlUtils.firstKeyword(statement);
            boolean resultStatement = SqliteSqlUtils.isResultStatement(keyword);
            try {
                if (resultStatement || "WITH".equals(keyword)) {
                    SqlResult result = runQuery(statement, keyword);
                    if (!resultStatement) changed |= result.changed;
                    else changed = false;
                    last = result;
                } else {
                    int affected = runMutation(statement, keyword);
                    changed = true;
                    last = new SqlResult(Collections.emptyList(), Collections.emptyList(),
                            affected, true, describeMutation(keyword, affected));
                }
            } catch (Exception e) {
                String message = message(e);
                if (statements.size() > 1) message = "Statement " + index + ": " + message;
                throw new IllegalStateException(message, e);
            }
        }
        if (last == null) {
            last = new SqlResult(Collections.emptyList(), Collections.emptyList(), 0,
                    changed, statements.size() + " statements executed");
        } else if (changed && last.affectedRows > 0 && !last.hasRows()) {
            last = new SqlResult(last.columns, last.rows, last.affectedRows, true,
                    last.affectedRows + (last.affectedRows == 1 ? " row affected" : " rows affected"));
        }
        return new SqlResult(last.columns, last.rows, last.affectedRows, changed, last.message);
    }

    private SqlResult runQuery(String statement, String keyword) {
        List<String> columns = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        boolean changed = false;
        int rowCount = 0;
        try (Cursor c = db.rawQuery(statement, null)) {
            String[] names = c.getColumnNames();
            Collections.addAll(columns, names);
            if (names.length == 0 && "WITH".equals(keyword)) {
                // WITH may wrap INSERT/UPDATE/DELETE. Stepping executes it.
                c.moveToFirst();
                changed = true;
            } else {
                while (c.moveToNext() && rows.size() < MAX_RESULT_ROWS) {
                    String[] row = new String[names.length];
                    for (int i = 0; i < names.length; i++) {
                        Cell cell = readCell(c, i);
                        row[i] = cell.isNull() ? "NULL" : cell.text;
                    }
                    rows.add(row);
                    rowCount++;
                }
            }
        }
        String message;
        if (columns.isEmpty()) {
            message = changed ? "Statement executed" : "Done";
        } else if (rows.size() >= MAX_RESULT_ROWS) {
            message = "Showing the first " + MAX_RESULT_ROWS + " rows";
        } else {
            message = rowCount + (rowCount == 1 ? " row" : " rows");
        }
        return new SqlResult(columns, rows, 0, changed, message);
    }

    private int runMutation(String statement, String keyword) {
        if ("INSERT".equals(keyword) || "REPLACE".equals(keyword)
                || "UPDATE".equals(keyword) || "DELETE".equals(keyword)) {
            SqliteSession.Statement compiled = db.compile(statement);
            try {
                return compiled.executeUpdateDelete();
            } finally {
                compiled.close();
            }
        }
        db.execSQL(statement);
        return 0;
    }

    private static String describeMutation(String keyword, int affected) {
        if ("INSERT".equals(keyword) || "REPLACE".equals(keyword)
                || "UPDATE".equals(keyword) || "DELETE".equals(keyword)) {
            return affected + (affected == 1 ? " row affected" : " rows affected");
        }
        return "Statement executed";
    }

    private static String message(Throwable t) {
        String m = t.getMessage();
        if (m == null || m.trim().isEmpty()) return t.getClass().getSimpleName();
        return m;
    }
}
