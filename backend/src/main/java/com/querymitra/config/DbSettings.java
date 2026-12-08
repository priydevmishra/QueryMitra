package com.querymitra.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Database settings, read from .env (see .env.example).
 *
 * @param host                hostname or IP of the MySQL server
 * @param port                MySQL port, usually 3306
 * @param name                the one database QueryMitra is allowed to read
 * @param user                a read-only MySQL user
 * @param password            that user's password
 * @param sslMode             TLS mode, VERIFY_IDENTITY by default
 * @param sslCa               optional path to a CA certificate (PEM) for TLS verification
 * @param connectTimeoutMs    how long to wait when opening a connection
 * @param queryTimeoutSeconds the longest a single query may run
 * @param maxRows             the most rows a query may return
 */
@ConfigurationProperties("querymitra.db")
public record DbSettings(
        String host,
        int port,
        String name,
        String user,
        String password,
        SslMode sslMode,
        String sslCa,
        int connectTimeoutMs,
        int queryTimeoutSeconds,
        int maxRows) {

    /** Extra time the network socket waits beyond the query timeout. */
    static final int SOCKET_TIMEOUT_MARGIN_SECONDS = 30;

    public DbSettings {
        requireText(host, "DB_HOST");
        requireText(name, "DB_NAME");
        requireText(user, "DB_USER");
        requireText(password, "DB_PASSWORD");
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("DB_PORT must be between 1 and 65535, got " + port);
        }
        if (sslMode == null) {
            sslMode = SslMode.VERIFY_IDENTITY;
        }
        if (connectTimeoutMs <= 0 || queryTimeoutSeconds <= 0 || maxRows <= 0) {
            throw new IllegalArgumentException(
                    "DB_CONNECT_TIMEOUT_MS, DB_QUERY_TIMEOUT_SECONDS and DB_MAX_ROWS must be positive");
        }
    }

    /**
     * The driver's socket timeout. It is always longer than the query timeout, so a slow query is
     * stopped cleanly by MySQL's query timeout instead of the socket being cut mid-query.
     */
    public int socketTimeoutMs() {
        return (queryTimeoutSeconds + SOCKET_TIMEOUT_MARGIN_SECONDS) * 1000;
    }

    public boolean hasCustomCa() {
        return sslCa != null && !sslCa.isBlank();
    }

    private static void requireText(String value, String envName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(envName + " is not set. Add it to your .env file.");
        }
    }

    /** Hide the password if this record is ever logged. */
    @Override
    public String toString() {
        return "DbSettings[host=%s, port=%d, name=%s, user=%s, sslMode=%s, sslCa=%s]"
                .formatted(host, port, name, user, sslMode, sslCa);
    }
}
