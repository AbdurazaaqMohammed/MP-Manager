package io.github.abdurazaaqmohammed.domain.database.h2;

/** Filter holder widened from origin H2Editor private nested Filter (A2 row 19, origin lines 339-347). */
public final class H2Filter {

    public final String sql;
    public final String[] args;

    public H2Filter(String sql, String[] args) {
        this.sql = sql;
        this.args = args;
    }
}