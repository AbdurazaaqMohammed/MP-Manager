package io.github.abdurazaaqmohammed.feature.database.h2;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.Closeable;
import java.io.File;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;

/**
 * Table and row access for H2 1.4.x database files through JDBC.
 *
 * <p>The editor works on an isolated copy. H2 writes through the JDBC
 * connection, so mutations are committed per operation; the copy is only
 * copied back to the original path by the Save action.</p>
 */
public final class H2Editor implements Closeable {

    public static final int PAGE_SIZE = 100;
    public static final int MAX_RESULT_ROWS = 500;

    private final Context appContext;
    private final File file;
    private Connection connection;
    private boolean readOnly;

    public H2Editor(Context context, File file) {
        if (file == null) throw new IllegalArgumentException("file == null");
        this.appContext = context == null ? null : context.getApplicationContext();
        this.file = file;
    }

    public File file() {
        return file;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public boolean isOpen() {
        return connection != null;
    }

    public void open() throws Exception {
        // H2 is not packaged; it is downloaded and registered on first use.
        DatabaseRuntimeLibs.ensureH2Driver(appContext);
        String base = baseName(file);
        String url = "jdbc:h2:file:" + base + ";IFEXISTS=TRUE;DB_CLOSE_ON_EXIT=FALSE";
        try {
            connection = DriverManager.getConnection(url, "sa", "");
            connection.setAutoCommit(false);
            readOnly = false;
        } catch (SQLException first) {
            connection = DriverManager.getConnection(url + ";ACCESS_MODE_DATA=r", "sa", "");
            connection.setAutoCommit(true);
            readOnly = true;
        }
    }

    /** Strips the H2 suffix so the JDBC URL names the database, not the file. */
    public static String baseName(File file) {
        String path = file.getAbsolutePath();
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mv.db")) return path.substring(0, path.length() - 6);
        if (lower.endsWith(".h2.db")) return path.substring(0, path.length() - 6);
        if (lower.endsWith(".db")) return path.substring(0, path.length() - 3);
        return path;
    }

    // ---------------------------------------------------------------- schema

    public static final class Column {
        public final String name;
        public final String type;
        public final boolean nullable;
        public final String defaultValue;
        public final boolean primaryKey;
        public final int primaryKeyOrder;

        Column(String name, String type, boolean nullable, String defaultValue,
               boolean primaryKey, int primaryKeyOrder) {
            this.name = name;
            this.type = type == null ? "" : type;
            this.nullable = nullable;
            this.defaultValue = defaultValue;
            this.primaryKey = primaryKey;
            this.primaryKeyOrder = primaryKeyOrder;
        }

        public boolean binary() {
            String upper = type.toUpperCase(Locale.ROOT);
            return upper.contains("BLOB") || upper.contains("BINARY")
                    || upper.contains("VARBINARY") || upper.contains("RAW");
        }

        public String describe() {
            StringBuilder out = new StringBuilder(type);
            if (primaryKey) out.append(" · PRIMARY KEY");
            if (!nullable) out.append(" · NOT NULL");
            if (defaultValue != null) out.append(" · DEFAULT ").append(defaultValue);
            return out.toString();
        }
    }

    public static final class Table {
        public final String schema;
        public final String name;
        public final boolean view;
        public final List<Column> columns;
        public final List<Column> primaryKey;
        public final boolean editable;

        Table(String schema, String name, boolean view, List<Column> columns,
              List<Column> primaryKey, boolean editable) {
            this.schema = schema;
            this.name = name;
            this.view = view;
            this.columns = Collections.unmodifiableList(columns);
            this.primaryKey = Collections.unmodifiableList(primaryKey);
            this.editable = editable;
        }

        public String qualified() {
            return SqlNames.quote(schema) + "." + SqlNames.quote(name);
        }

        public String label() {
            return "PUBLIC".equals(schema) ? name : schema + "." + name;
        }

        public Column column(String columnName) {
            if (columnName == null) return null;
            for (Column column : columns) {
                if (column.name.equals(columnName) || column.name.equalsIgnoreCase(columnName)) {
                    return column;
                }
            }
            return null;
        }
    }

    public List<Table> loadTables() throws SQLException {
        requireOpen();
        List<Table> tables = new ArrayList<>();
        String sql = "SELECT TABLE_SCHEMA, TABLE_NAME, TABLE_TYPE FROM INFORMATION_SCHEMA.TABLES"
                + " WHERE TABLE_SCHEMA <> 'INFORMATION_SCHEMA'"
                + " AND TABLE_TYPE IN ('TABLE','VIEW')"
                + " ORDER BY TABLE_SCHEMA, TABLE_NAME";
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                String schema = rs.getString(1);
                String name = rs.getString(2);
                boolean view = "VIEW".equalsIgnoreCase(rs.getString(3));
                try {
                    tables.add(loadTable(schema, name, view));
                } catch (Exception ignored) {
                    // One inaccessible object must not hide the rest.
                }
            }
        }
        return tables;
    }

    public Table loadTable(String schema, String name) throws SQLException {
        return loadTable(schema, name, false);
    }

    public Table loadTable(String schema, String name, boolean view) throws SQLException {
        requireOpen();
        // H2 folds unquoted names to upper case; resolve the stored spelling
        // so callers may pass either case without breaking the catalog lookup.
        String actualSchema = schema;
        String actualName = name;
        String typeSql = "SELECT TABLE_SCHEMA, TABLE_NAME, TABLE_TYPE"
                + " FROM INFORMATION_SCHEMA.TABLES"
                + " WHERE UPPER(TABLE_SCHEMA) = UPPER(?) AND UPPER(TABLE_NAME) = UPPER(?)"
                + " AND TABLE_TYPE IN ('TABLE','VIEW')";
        try (PreparedStatement ps = connection.prepareStatement(typeSql)) {
            ps.setString(1, schema);
            ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    actualSchema = rs.getString(1);
                    actualName = rs.getString(2);
                    view = "VIEW".equalsIgnoreCase(rs.getString(3));
                }
            }
        }
        List<Column> columns = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COLUMN_NAME, TYPE_NAME, IS_NULLABLE, COLUMN_DEFAULT, ORDINAL_POSITION"
                        + " FROM INFORMATION_SCHEMA.COLUMNS"
                        + " WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?"
                        + " ORDER BY ORDINAL_POSITION")) {
            ps.setString(1, actualSchema);
            ps.setString(2, actualName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    columns.add(new Column(rs.getString(1), rs.getString(2),
                            !"NO".equalsIgnoreCase(rs.getString(3)),
                            rs.getString(4), false, 0));
                }
            }
        }
        List<Column> pk = readPrimaryKey(actualSchema, actualName, columns);
        boolean editable = !view && !readOnly && !pk.isEmpty();
        return new Table(actualSchema, actualName, view, columns, pk, editable);
    }

    private List<Column> readPrimaryKey(String schema, String name, List<Column> columns)
            throws SQLException {
        List<Column> ordered = new ArrayList<>();
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getPrimaryKeys(null, schema, name)) {
            while (rs.next()) {
                String columnName = rs.getString("COLUMN_NAME");
                int sequence = rs.getInt("KEY_SEQ");
                for (int i = 0; i < columns.size(); i++) {
                    if (!columns.get(i).name.equals(columnName)) continue;
                    Column base = columns.get(i);
                    ordered.add(new Column(base.name, base.type, base.nullable,
                            base.defaultValue, true, sequence));
                    break;
                }
            }
        }
        ordered.sort((a, b) -> Integer.compare(a.primaryKeyOrder, b.primaryKeyOrder));
        // Replace the plain columns with primary-key-aware copies.
        for (Column key : ordered) {
            for (int i = 0; i < columns.size(); i++) {
                if (columns.get(i).name.equals(key.name)) {
                    columns.set(i, new Column(key.name, key.type, key.nullable,
                            key.defaultValue, true, key.primaryKeyOrder));
                    break;
                }
            }
        }
        return ordered;
    }

    // ------------------------------------------------------------------ data

    public static final class Page {
        public final Table table;
        public final List<String> columnNames;
        public final List<String[]> rows;
        public final List<Object[]> keys;
        public final int totalRows;
        public final int baseRows;
        public final int pageIndex;
        public final int pageCount;

        Page(Table table, List<String> columnNames, List<String[]> rows, List<Object[]> keys,
             int totalRows, int baseRows, int pageIndex, int pageCount) {
            this.table = table;
            this.columnNames = columnNames;
            this.rows = rows;
            this.keys = keys;
            this.totalRows = totalRows;
            this.baseRows = baseRows;
            this.pageIndex = pageIndex;
            this.pageCount = pageCount;
        }
    }

    public Page loadPage(Table table, String filter, @Nullable String sortColumn,
                         boolean ascending, int requestedPage) throws SQLException {
        requireOpen();
        Filter where = buildFilter(table, filter);
        int total = count(table, where);
        int base = where.sql.isEmpty() ? total : count(table, buildFilter(table, ""));
        int pageCount = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));

        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(table.qualified());
        if (!where.sql.isEmpty()) sql.append(" WHERE ").append(where.sql);
        if (sortColumn != null && table.column(sortColumn) != null) {
            sql.append(" ORDER BY ").append(SqlNames.quote(sortColumn))
                    .append(ascending ? " ASC" : " DESC");
        }
        for (Column key : table.primaryKey) {
            sql.append(sql.toString().contains(" ORDER BY ") ? ", " : " ORDER BY ")
                    .append(SqlNames.quote(key.name)).append(" ASC");
        }
        sql.append(" LIMIT ").append(PAGE_SIZE).append(" OFFSET ").append(page * PAGE_SIZE);

        List<String> names = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        List<Object[]> keys = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            int index = 1;
            for (String arg : where.args) ps.setString(index++, arg);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) names.add(meta.getColumnLabel(i));
                while (rs.next()) {
                    String[] row = new String[names.size()];
                    Object[] key = new Object[table.primaryKey.size()];
                    for (int i = 0; i < names.size(); i++) {
                        row[i] = displayValue(rs, i + 1);
                        Column column = table.column(names.get(i));
                        if (column != null && column.primaryKey) {
                            for (int k = 0; k < table.primaryKey.size(); k++) {
                                if (table.primaryKey.get(k).name.equals(column.name)) {
                                    key[k] = rawValue(rs, i + 1);
                                }
                            }
                        }
                    }
                    rows.add(row);
                    keys.add(key);
                }
            }
        }
        return new Page(table, names, rows, keys, total, base, page, pageCount);
    }

    private static final class Filter {
        final String sql;
        final String[] args;

        Filter(String sql, String[] args) {
            this.sql = sql;
            this.args = args;
        }
    }

    private Filter buildFilter(Table table, String filter) {
        if (filter == null || filter.trim().isEmpty() || table.columns.isEmpty()) {
            return new Filter("", new String[0]);
        }
        List<Column> searchable = new ArrayList<>();
        for (Column column : table.columns) {
            if (!column.binary()) searchable.add(column);
        }
        if (searchable.isEmpty()) return new Filter("1=0", new String[0]);
        String pattern = "%" + filter.trim().replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
        StringBuilder sql = new StringBuilder();
        String[] args = new String[searchable.size()];
        for (int i = 0; i < searchable.size(); i++) {
            if (i > 0) sql.append(" OR ");
            sql.append("CAST(").append(SqlNames.quote(searchable.get(i).name))
                    .append(" AS VARCHAR) LIKE ? ESCAPE '\\'");
            args[i] = pattern;
        }
        return new Filter(sql.toString(), args);
    }

    private int count(Table table, Filter filter) throws SQLException {
        String sql = "SELECT COUNT(*) FROM " + table.qualified()
                + (filter.sql.isEmpty() ? "" : " WHERE " + filter.sql);
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int index = 1;
            for (String arg : filter.args) ps.setString(index++, arg);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // -------------------------------------------------------------- mutation

    public void insertRow(Table table, Map<String, Object> values) throws SQLException {
        requireEditable(table);
        LinkedHashMap<String, Object> bound = new LinkedHashMap<>();
        for (Column column : table.columns) {
            if (values == null) continue;
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(column.name)) {
                    bound.put(column.name, entry.getValue());
                    break;
                }
            }
        }
        if (bound.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one value or keep the defaults");
        }
        StringBuilder columns = new StringBuilder();
        StringBuilder marks = new StringBuilder();
        for (String column : bound.keySet()) {
            if (columns.length() > 0) {
                columns.append(", ");
                marks.append(", ");
            }
            columns.append(SqlNames.quote(column));
            marks.append('?');
        }
        String sql = "INSERT INTO " + table.qualified() + " (" + columns + ") VALUES (" + marks + ")";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int index = 1;
            for (Object value : bound.values()) setValue(ps, index++, value);
            ps.executeUpdate();
            connection.commit();
        } catch (SQLException e) {
            rollbackQuietly();
            throw e;
        }
    }

    public void updateRow(Table table, Object[] key, Map<String, Object> values)
            throws SQLException {
        requireEditable(table);
        if (values == null || values.isEmpty()) return;
        StringBuilder sql = new StringBuilder("UPDATE ").append(table.qualified()).append(" SET ");
        int index = 1;
        List<Object> args = new ArrayList<>();
        boolean first = true;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Column column = table.column(entry.getKey());
            if (column == null) throw new IllegalArgumentException("Unknown column: " + entry.getKey());
            if (column.primaryKey) continue;
            if (!first) sql.append(", ");
            first = false;
            sql.append(SqlNames.quote(column.name)).append(" = ?");
            args.add(entry.getValue());
        }
        if (first) return;
        sql.append(" WHERE ").append(wherePrimaryKey(table));
        for (Object value : key) args.add(value);
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            for (Object arg : args) setValue(ps, index++, arg);
            ps.executeUpdate();
            connection.commit();
        } catch (SQLException e) {
            rollbackQuietly();
            throw e;
        }
    }

    public void deleteRow(Table table, Object[] key) throws SQLException {
        requireEditable(table);
        String sql = "DELETE FROM " + table.qualified() + " WHERE " + wherePrimaryKey(table);
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < key.length; i++) setValue(ps, i + 1, key[i]);
            ps.executeUpdate();
            connection.commit();
        } catch (SQLException e) {
            rollbackQuietly();
            throw e;
        }
    }

    private static String wherePrimaryKey(Table table) {
        StringBuilder sql = new StringBuilder();
        for (Column column : table.primaryKey) {
            if (sql.length() > 0) sql.append(" AND ");
            sql.append(SqlNames.quote(column.name)).append(" = ?");
        }
        return sql.toString();
    }

    private void requireEditable(Table table) {
        requireOpen();
        if (table == null || !table.editable) {
            throw new IllegalStateException("This table has no primary key or is read-only");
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

    public SqlResult executeSql(String script) throws SQLException {
        requireOpen();
        if (readOnly) throw new IllegalStateException("This database is read-only");
        List<String> statements = SqliteSqlUtils.splitStatements(script);
        if (statements.isEmpty()) throw new IllegalArgumentException("Enter a statement to run");
        SqlResult last = null;
        boolean changed = false;
        int position = 0;
        for (String sql : statements) {
            position++;
            try (Statement statement = connection.createStatement()) {
                boolean hasResult = statement.execute(sql);
                if (hasResult) {
                    try (ResultSet rs = statement.getResultSet()) {
                        last = readResult(rs);
                    }
                } else {
                    int affected = statement.getUpdateCount();
                    changed = true;
                    last = new SqlResult(Collections.emptyList(), Collections.emptyList(),
                            affected, true, affected + (affected == 1 ? " row affected" : " rows affected"));
                }
                connection.commit();
            } catch (SQLException e) {
                rollbackQuietly();
                throw new SQLException("Statement " + position + ": " + e.getMessage(), e);
            }
        }
        if (changed && last != null && last.affectedRows > 0 && !last.hasRows()) {
            last = new SqlResult(last.columns, last.rows, last.affectedRows, true,
                    last.affectedRows + (last.affectedRows == 1 ? " row affected" : " rows affected"));
        }
        return last == null ? new SqlResult(Collections.emptyList(), Collections.emptyList(),
                0, false, "Done") : last;
    }

    private SqlResult readResult(ResultSet rs) throws SQLException {
        List<String> columns = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        ResultSetMetaData meta = rs.getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) columns.add(meta.getColumnLabel(i));
        while (rs.next() && rows.size() < MAX_RESULT_ROWS) {
            String[] row = new String[columns.size()];
            for (int i = 0; i < columns.size(); i++) row[i] = displayValue(rs, i + 1);
            rows.add(row);
        }
        String message = rows.size() >= MAX_RESULT_ROWS
                ? "Showing the first " + MAX_RESULT_ROWS + " rows"
                : rows.size() + (rows.size() == 1 ? " row" : " rows");
        return new SqlResult(columns, rows, 0, false, message);
    }

    // ------------------------------------------------------------- housekeeping

    /** Flushes and verifies that the file still opens and catalogs tables. */
    public void quickCheck() throws SQLException {
        requireOpen();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CHECKPOINT SYNC");
            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES")) {
                if (!rs.next()) throw new SQLException("Catalog query returned no rows");
            }
        }
        connection.commit();
    }

    public void checkpoint() throws SQLException {
        if (connection == null || readOnly) return;
        try (Statement statement = connection.createStatement()) {
            statement.execute("CHECKPOINT SYNC");
        }
        connection.commit();
    }

    @Override
    public void close() {
        if (connection == null) return;
        try {
            if (!readOnly) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("CHECKPOINT SYNC");
                }
                connection.commit();
            }
        } catch (Exception ignored) {
        }
        try {
            connection.close();
        } catch (Exception ignored) {
        }
        connection = null;
    }

    private void rollbackQuietly() {
        if (connection == null) return;
        try {
            connection.rollback();
        } catch (SQLException ignored) {
        }
    }

    private void requireOpen() {
        if (connection == null) throw new IllegalStateException("Database is not open");
    }

    private static void setValue(PreparedStatement ps, int index, @Nullable Object value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, java.sql.Types.NULL);
        } else {
            ps.setObject(index, value);
        }
    }

    private static String displayValue(ResultSet rs, int index) throws SQLException {
        Object value = rs.getObject(index);
        if (value == null) return null;
        if (value instanceof byte[] bytes) {
            return "[BLOB · " + SqliteSqlUtils.formatBytes(bytes.length) + "]";
        }
        if (value instanceof Blob blob) {
            long length = blob.length();
            return "[BLOB · " + SqliteSqlUtils.formatBytes(length) + "]";
        }
        if (value instanceof Clob clob) {
            long length = clob.length();
            String text = clob.getSubString(1, (int) Math.min(length, 4096));
            return length > 4096 ? text + "…" : text;
        }
        if (value instanceof java.math.BigDecimal decimal) return decimal.toPlainString();
        return String.valueOf(value);
    }

    private static Object rawValue(ResultSet rs, int index) throws SQLException {
        Object value = rs.getObject(index);
        if (value instanceof Blob blob) {
            return blob.getBytes(1, (int) Math.min(blob.length(), Integer.MAX_VALUE));
        }
        return value;
    }

    /** Double-quoted identifiers with embedded quotes escaped. */
    public static final class SqlNames {
        private SqlNames() {
        }

        public static String quote(String name) {
            return '"' + (name == null ? "" : name.replace("\"", "\"\"")) + '"';
        }
    }
}
