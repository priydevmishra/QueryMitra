package com.querymitra.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the connection pool for the user's MySQL database. */
@Configuration
public class DataSourceConfig {

    /**
     * @param readOnlySession also ask the server for read-only transactions (DB_READ_ONLY_SESSION).
     *                        TiDB refuses that command, so turn it off for TiDB. The read-only user
     *                        and the SQL validator still protect the data.
     */
    @Bean
    public HikariDataSource dataSource(DbSettings settings,
                                       @Value("${querymitra.db.read-only-session:true}") boolean readOnlySession) {
        return create(settings, readOnlySession);
    }

    /** Static so tests can build a pool without starting Spring. */
    public static HikariDataSource create(DbSettings s) {
        return create(s, true);
    }

    public static HikariDataSource create(DbSettings s, boolean readOnlySession) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("querymitra-mysql");
        config.setJdbcUrl("jdbc:mysql://%s:%d/%s".formatted(s.host(), s.port(), s.name()));
        config.setUsername(s.user());
        config.setPassword(s.password());

        // Extra safety on top of the read-only user: the driver marks every connection read-only.
        // TiDB refuses this (DB_READ_ONLY_SESSION=false), so it can be turned off there.
        config.setReadOnly(readOnlySession);
        config.setMaximumPoolSize(5);
        config.setConnectionTimeout(s.connectTimeoutMs() + 1000L);
        // Don't connect while the pool is created. StartupCheck connects and explains any error.
        config.setInitializationFailTimeout(-1);

        // Connector/J settings, passed as properties so nothing sensitive goes in the URL.
        config.addDataSourceProperty("sslMode", s.sslMode().name());
        config.addDataSourceProperty("connectTimeout", s.connectTimeoutMs());
        config.addDataSourceProperty("socketTimeout", s.socketTimeoutMs());
        // Don't let the server ask the client to upload local files (LOAD DATA LOCAL).
        config.addDataSourceProperty("allowLoadLocalInfile", false);
        // One statement per call: "SELECT 1; DROP TABLE x" is rejected by the driver too.
        config.addDataSourceProperty("allowMultiQueries", false);

        if (s.hasCustomCa()) {
            TrustStoreBuilder.TrustStore trustStore = TrustStoreBuilder.fromPem(Path.of(s.sslCa()));
            config.addDataSourceProperty("trustCertificateKeyStoreUrl", trustStore.path().toUri().toString());
            config.addDataSourceProperty("trustCertificateKeyStoreType", "PKCS12");
            config.addDataSourceProperty("trustCertificateKeyStorePassword", trustStore.password());
            // Trust only the CA the user gave us, not every CA the JVM knows.
            config.addDataSourceProperty("fallbackToSystemTrustStore", false);
        }
        return new HikariDataSource(config);
    }
}
