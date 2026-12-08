package com.querymitra;

import com.querymitra.config.DbSettings;
import com.querymitra.config.SslMode;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * One real MySQL container with the sample store loaded, shared by all integration tests.
 * It runs the same init scripts as docker-compose (db/sample), so tests check what users get.
 */
public final class SampleDatabase {

    public static final String ROOT_PASSWORD = "root_test_pw";
    public static final String RO_USER = "querymitra_ro";
    public static final String RO_PASSWORD = "ro_test_pw";

    public static final MySQLContainer MYSQL = new MySQLContainer("mysql:9.7")
            .withDatabaseName("shop")
            .withUsername("root")
            .withPassword(ROOT_PASSWORD)
            .withEnv("SAMPLE_RO_PASSWORD", RO_PASSWORD)
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../db/sample")), "/docker-entrypoint-initdb.d/");

    static {
        MYSQL.start();
    }

    private SampleDatabase() {
    }

    public static DbSettings settings(String user, String password, SslMode sslMode, String sslCa) {
        return new DbSettings(MYSQL.getHost(), MYSQL.getMappedPort(3306), "shop", user, password,
                sslMode, sslCa, 10000, 15, 1000);
    }

    /** The read-only user, over TLS without certificate checks (fine for a local test container). */
    public static DbSettings readOnly() {
        return settings(RO_USER, RO_PASSWORD, SslMode.REQUIRED, null);
    }

    public static DbSettings root() {
        return settings("root", ROOT_PASSWORD, SslMode.REQUIRED, null);
    }

    /** A plain JDBC connection, without the pool's read-only flag, to test the user's own grants. */
    public static Connection connect(String user, String password) throws SQLException {
        Properties p = new Properties();
        p.setProperty("user", user);
        p.setProperty("password", password);
        p.setProperty("sslMode", "REQUIRED");
        String url = "jdbc:mysql://%s:%d/shop".formatted(MYSQL.getHost(), MYSQL.getMappedPort(3306));
        return DriverManager.getConnection(url, p);
    }
}
