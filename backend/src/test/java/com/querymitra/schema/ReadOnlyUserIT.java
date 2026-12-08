package com.querymitra.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.querymitra.SampleDatabase;
import com.querymitra.config.DataSourceConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Proves the sample read-only user really cannot change anything, against a real MySQL. */
class ReadOnlyUserIT {

    @Test
    void canRead() throws SQLException {
        try (Connection c = SampleDatabase.connect(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD);
             ResultSet rs = c.createStatement().executeQuery("SELECT COUNT(*) FROM orders")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(400);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO customers (name, email, city, segment, signup_date) VALUES ('x','x@x','Pune','consumer','2026-01-01')",
            "UPDATE products SET price = 1",
            "DELETE FROM payments",
            "REPLACE INTO products VALUES (1,'x','Books',1,1,1)",
            "TRUNCATE TABLE visits",
            "CREATE TABLE hacked (id INT)",
            "CREATE TEMPORARY TABLE tmp (id INT)",
            "DROP TABLE orders",
            "ALTER TABLE orders ADD COLUMN x INT",
            "CREATE INDEX i ON orders (status)",
            "CREATE VIEW v AS SELECT 1",
            "LOCK TABLES orders WRITE",
            "SELECT * FROM orders INTO OUTFILE '/tmp/orders.csv'",
            "SELECT * FROM orders INTO DUMPFILE '/tmp/orders.bin'",
            "GRANT SELECT ON shop.* TO 'someone'@'%'",
            "CREATE USER 'someone'@'%' IDENTIFIED BY 'pw'",
            "SET GLOBAL max_connections = 1",
            "SELECT * FROM mysql.user",
    })
    void cannotWriteOrUseAdminFeatures(String sql) throws SQLException {
        try (Connection c = SampleDatabase.connect(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD);
             Statement st = c.createStatement()) {
            assertThatThrownBy(() -> st.execute(sql)).isInstanceOf(SQLException.class);
        }
    }

    @Test
    void cannotReadFilesFromTheServer() throws SQLException {
        // Without the FILE privilege, LOAD_FILE returns NULL instead of the file's contents.
        try (Connection c = SampleDatabase.connect(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD);
             ResultSet rs = c.createStatement().executeQuery("SELECT LOAD_FILE('/etc/passwd')")) {
            rs.next();
            assertThat(rs.getString(1)).isNull();
        }
    }

    @Test
    void appPoolIsReadOnlyEvenForAPowerfulUser() throws SQLException {
        // Second layer: the app's own pool marks connections read-only, so even root can't write
        // through it. (The grants check would refuse root before this, see GrantsLiveIT.)
        try (HikariDataSource pool = DataSourceConfig.create(SampleDatabase.root());
             Connection c = pool.getConnection();
             Statement st = c.createStatement()) {
            assertThatThrownBy(() -> st.execute("UPDATE products SET price = 1"))
                    .hasMessageContaining("read-only");
        }
    }
}
