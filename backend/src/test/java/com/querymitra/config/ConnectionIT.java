package com.querymitra.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.querymitra.SampleDatabase;
import com.querymitra.schema.ConnectionErrors;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** TLS verification, custom CA and plain-language connection errors, against a real MySQL. */
class ConnectionIT {

    /** MySQL generates its own CA at first start. We copy it out to act as a "custom CA". */
    private static Path caFile;

    @BeforeAll
    static void copyServerCa() throws Exception {
        caFile = Files.createTempFile("mysql-ca", ".pem");
        SampleDatabase.MYSQL.copyFileFromContainer("/var/lib/mysql/ca.pem", caFile.toString());
    }

    /** Connects and returns null on success, or the plain-language error. */
    private static String tryConnect(DbSettings s) {
        try (HikariDataSource pool = DataSourceConfig.create(s); Connection c = pool.getConnection()) {
            return null;
        } catch (SQLException e) {
            return ConnectionErrors.explain(e, s);
        }
    }

    @Test
    void verifyCaWithCustomCaConnects() {
        DbSettings s = SampleDatabase.settings(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD,
                SslMode.VERIFY_CA, caFile.toString());
        assertThat(tryConnect(s)).isNull();
    }

    @Test
    void verifyCaWithoutTheCaIsRefused() {
        DbSettings s = SampleDatabase.settings(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD,
                SslMode.VERIFY_CA, null);
        assertThat(tryConnect(s)).contains("isn't trusted").contains("DB_SSL_CA");
    }

    @Test
    void verifyIdentityRefusesACertificateForAnotherName() {
        // MySQL's auto-generated certificate is not issued for "localhost", so identity check must fail.
        DbSettings s = SampleDatabase.settings(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD,
                SslMode.VERIFY_IDENTITY, caFile.toString());
        assertThat(tryConnect(s)).contains("not valid for the name");
    }

    @Test
    void wrongPasswordIsExplained() {
        DbSettings s = SampleDatabase.settings(SampleDatabase.RO_USER, "wrong", SslMode.REQUIRED, null);
        assertThat(tryConnect(s)).contains("Access denied").contains("DB_PASSWORD");
    }

    @Test
    void unknownDatabaseIsExplained() {
        DbSettings s = new DbSettings(SampleDatabase.MYSQL.getHost(), SampleDatabase.MYSQL.getMappedPort(3306),
                "no_such_db", "root", SampleDatabase.ROOT_PASSWORD, SslMode.REQUIRED, null, 3000, 15, 1000);
        assertThat(tryConnect(s)).contains("doesn't exist").contains("DB_NAME");
    }

    @Test
    void unreachableServerIsExplainedQuickly() {
        DbSettings s = new DbSettings("127.0.0.1", 1, "shop", "u", "p", SslMode.REQUIRED, null, 1000, 15, 1000);
        long start = System.currentTimeMillis();
        String error = tryConnect(s);
        if (error == null) {
            fail("expected a connection error");
        }
        assertThat(error).contains("Can't reach 127.0.0.1:1");
        assertThat(System.currentTimeMillis() - start).isLessThan(10_000);
    }
}
