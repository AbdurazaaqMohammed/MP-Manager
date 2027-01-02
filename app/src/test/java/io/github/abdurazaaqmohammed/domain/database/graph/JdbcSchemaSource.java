package io.github.abdurazaaqmohammed.domain.database.graph;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Pure-JVM SQLite adapter used by terminal tests. */
public final class JdbcSchemaSource implements SchemaSource, AutoCloseable {

    private final Connection connection;

    public JdbcSchemaSource(String jdbcUrl) {
        try {
            connection = DriverManager.getConnection(jdbcUrl);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA query_only=ON");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not open " + jdbcUrl, e);
        }
    }

    @Override
    public Cursor query(String sql) {
        try {
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery(sql);
            return new JdbcCursor(statement, resultSet);
        } catch (SQLException e) {
            throw new IllegalStateException("Query failed: " + sql, e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException ignored) {
        }
    }

    private static final class JdbcCursor implements SchemaSource.Cursor {
        private final Statement statement;
        private final ResultSet resultSet;

        JdbcCursor(Statement statement, ResultSet resultSet) {
            this.statement = statement;
            this.resultSet = resultSet;
        }

        @Override
        public boolean moveToNext() {
            try {
                return resultSet.next();
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public int columnIndex(String name) {
            try {
                return resultSet.findColumn(name) - 1;
            } catch (SQLException e) {
                return -1;
            }
        }

        @Override
        public int columnCount() {
            try {
                return resultSet.getMetaData().getColumnCount();
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public String columnName(int column) {
            try {
                return resultSet.getMetaData().getColumnName(column + 1);
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public String getString(int column) {
            try {
                return resultSet.getString(column + 1);
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public int getInt(int column) {
            try {
                return resultSet.getInt(column + 1);
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean isNull(int column) {
            try {
                return resultSet.getObject(column + 1) == null;
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void close() {
            try {
                resultSet.close();
            } catch (SQLException ignored) {
            }
            try {
                statement.close();
            } catch (SQLException ignored) {
            }
        }
    }
}
