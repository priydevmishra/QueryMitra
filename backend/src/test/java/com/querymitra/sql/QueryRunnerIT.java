package com.querymitra.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.querymitra.SampleDatabase;
import com.querymitra.config.DataSourceConfig;
import com.querymitra.config.DbSettings;
import com.querymitra.config.SslMode;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/** Runs queries against the real sample database: results, row limit, and the timeout (rule 10). */
class QueryRunnerIT {

    /** Read-only user, 2-second query timeout, at most 50 rows. */
    static final DbSettings SETTINGS = new DbSettings(SampleDatabase.MYSQL.getHost(),
            SampleDatabase.MYSQL.getMappedPort(3306), "shop", SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD,
            SslMode.REQUIRED, null, 10000, 2, 50);
    static final HikariDataSource POOL = DataSourceConfig.create(SETTINGS);
    static final QueryRunner RUNNER = new QueryRunner(POOL, SETTINGS);

    @AfterAll
    static void close() {
        POOL.close();
    }

    @Test
    void returnsColumnsWithKindsAndRows() {
        QueryResult r = RUNNER.run("SELECT status, COUNT(*) AS n, MIN(order_date) AS first_order "
                + "FROM orders GROUP BY status ORDER BY status");
        assertThat(r.columns()).extracting(QueryResult.ColumnInfo::name).containsExactly("status", "n", "first_order");
        assertThat(r.columns()).extracting(QueryResult.ColumnInfo::kind)
                .containsExactly(QueryResult.Kind.TEXT, QueryResult.Kind.NUMBER, QueryResult.Kind.DATE);
        assertThat(r.rows()).isNotEmpty();
        assertThat(r.rows().get(0).get(2)).isInstanceOf(String.class); // dates become ISO text
        assertThat(r.truncated()).isFalse();
    }

    @Test
    void jdbcMaxRowsIsASecondGuard() {
        // Even without a LIMIT (the validator always adds one), the driver stops at 50 rows.
        QueryResult r = RUNNER.run("SELECT order_id FROM orders");
        assertThat(r.rowCount()).isEqualTo(50);
        assertThat(r.truncated()).isTrue();
    }

    @Test
    void slowQueryIsStoppedByTheTimeout() {
        long start = System.currentTimeMillis();
        // SLEEP is blocked by the validator; here we call the runner directly to prove rule 10.
        assertThatThrownBy(() -> RUNNER.run("SELECT SLEEP(10) FROM orders LIMIT 1"))
                .isInstanceOfSatisfying(QueryRunner.QueryFailedException.class,
                        e -> assertThat(e.timedOut()).isTrue());
        assertThat(System.currentTimeMillis() - start).isLessThan(8_000);
    }

    @Test
    void heavyQueryIsStoppedByMysqlMaxExecutionTime() {
        // A huge cross join that would run for a long time.
        assertThatThrownBy(() -> RUNNER.run("SELECT COUNT(*) FROM orders a, orders b, orders c WHERE a.quantity + b.quantity * c.quantity = -1"))
                .isInstanceOfSatisfying(QueryRunner.QueryFailedException.class,
                        e -> assertThat(e.timedOut()).isTrue());
    }

    @Test
    void sqlErrorsAreReportedWithTheMySqlMessage() {
        assertThatThrownBy(() -> RUNNER.run("SELECT nope FROM orders"))
                .isInstanceOfSatisfying(QueryRunner.QueryFailedException.class, e -> {
                    assertThat(e.timedOut()).isFalse();
                    assertThat(e.getMessage()).contains("Unknown column 'nope'");
                });
    }

    @Test
    void theRunnerCannotWriteEvenIfAskedTo() {
        assertThatThrownBy(() -> RUNNER.run("DELETE FROM orders")).isInstanceOf(QueryRunner.QueryFailedException.class);
    }
}
