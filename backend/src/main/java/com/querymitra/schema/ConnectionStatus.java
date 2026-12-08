package com.querymitra.schema;

import com.querymitra.config.SslMode;

/** What the UI shows in its connection status bar. Never contains the password. */
public record ConnectionStatus(
        String host,
        int port,
        String database,
        String user,
        SslMode sslMode,
        boolean tlsWarning,
        String serverVersion,
        int tableCount) {
}
