package com.querymitra.sql;

import com.querymitra.config.DbSettings;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/**
 * Runs one validated SELECT with a time limit and a row limit (rule 10).
 *
 * <p>Two timeouts, on purpose:
 * <ul>
 *   <li>{@code SET SESSION MAX_EXECUTION_TIME}: MySQL itself stops the SELECT.
 *   <li>{@code Statement.setQueryTimeout}: the driver cancels it if MySQL doesn't.
 * </ul>
 * The driver's socket timeout is longer than both (see {@link DbSettings#socketTimeoutMs()}).
 */
@Component
public class QueryRunner {

    /** MySQL error code for "maximum statement execution time exceeded". */
    private static final int MYSQL_MAX_EXECUTION_TIME_EXCEEDED = 3024;

    private final DataSource dataSource;
    private final DbSettings settings;

    public QueryRunner(DataSource dataSource, DbSettings settings) {
        this.dataSource = dataSource;
        this.settings = settings;
    }

    /** Thrown when the query fails. {@code timedOut} tells a slow query apart from an SQL error. */
    public static class QueryFailedException extends RuntimeException {
        private final boolean timedOut;
        private final int errorCode;

        QueryFailedException(String message, boolean timedOut, int errorCode, Throwable cause) {
            super(message, cause);
            this.timedOut = timedOut;
            this.errorCode = errorCode;
        }

        public boolean timedOut() {
            return timedOut;
        }

        public int errorCode() {
            return errorCode;
        }
    }

    public QueryResult run(String validatedSql) {
        int timeoutSeconds = settings.queryTimeoutSeconds();
        long start = System.nanoTime();
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("SET SESSION MAX_EXECUTION_TIME = " + (timeoutSeconds * 1000));
            st.setQueryTimeout(timeoutSeconds);
            st.setMaxRows(settings.maxRows()); // second guard, after the LIMIT the validator added

            try (ResultSet rs = st.executeQuery(validatedSql)) {
                List<QueryResult.ColumnInfo> columns = columns(rs.getMetaData());
                List<List<Object>> rows = new ArrayList<>();
                while (rs.next()) {
                    List<Object> row = new ArrayList<>(columns.size());
                    for (int i = 1; i <= columns.size(); i++) {
                        row.add(toJsonValue(rs.getObject(i)));
                    }
                    rows.add(row);
                }
                long elapsedMs = (System.nanoTime() - start) / 1_000_000;
                return new QueryResult(columns, rows, rows.size() >= settings.maxRows(), elapsedMs);
            }
        } catch (SQLTimeoutException e) {
            throw timeout(timeoutSeconds, e);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_MAX_EXECUTION_TIME_EXCEEDED) {
                throw timeout(timeoutSeconds, e);
            }
            throw new QueryFailedException("MySQL error " + e.getErrorCode() + ": " + e.getMessage(),
                    false, e.getErrorCode(), e);
        }
    }

    private static QueryFailedException timeout(int seconds, SQLException e) {
        return new QueryFailedException("The query took longer than " + seconds + " seconds and was stopped.",
                true, e.getErrorCode(), e);
    }

    private static List<QueryResult.ColumnInfo> columns(ResultSetMetaData meta) throws SQLException {
        List<QueryResult.ColumnInfo> columns = new ArrayList<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            columns.add(new QueryResult.ColumnInfo(meta.getColumnLabel(i), meta.getColumnTypeName(i),
                    kind(meta.getColumnType(i))));
        }
        return columns;
    }

    static QueryResult.Kind kind(int jdbcType) {
        return switch (jdbcType) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.DECIMAL,
                 Types.NUMERIC, Types.FLOAT, Types.REAL, Types.DOUBLE -> QueryResult.Kind.NUMBER;
            case Types.DATE, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE, Types.TIME -> QueryResult.Kind.DATE;
            case Types.BIT, Types.BOOLEAN -> QueryResult.Kind.BOOLEAN;
            default -> QueryResult.Kind.TEXT;
        };
    }

    /** Dates become ISO text ("2026-03-01", "2026-03-01T10:15") so the browser can show and chart them. */
    private static Object toJsonValue(Object value) {
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (value instanceof Timestamp t) {
            return t.toLocalDateTime().toString();
        }
        if (value instanceof LocalDateTime t) {
            return t.toString();
        }
        if (value instanceof java.time.temporal.Temporal t) {
            return t.toString();
        }
        if (value instanceof byte[]) {
            return "(binary)";
        }
        return value;
    }
}
