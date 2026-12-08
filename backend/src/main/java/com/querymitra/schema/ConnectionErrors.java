package com.querymitra.schema;

import com.querymitra.config.DbSettings;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.SQLException;
import javax.net.ssl.SSLHandshakeException;

/** Turns driver exceptions into messages a beginner can act on. */
public final class ConnectionErrors {

    private ConnectionErrors() {
    }

    public static String explain(Throwable error, DbSettings s) {
        String where = s.host() + ":" + s.port();

        // Look through the whole cause chain: the useful part is often wrapped several times.
        for (Throwable t = error; t != null; t = t.getCause()) {
            String msg = t.getMessage() == null ? "" : t.getMessage();

            if (t instanceof UnknownHostException) {
                return "Can't find the host '" + s.host() + "'. Check DB_HOST for typos.";
            }
            if (t instanceof ConnectException || t instanceof SocketTimeoutException) {
                return "Can't reach " + where + " within " + s.connectTimeoutMs() + " ms. "
                        + "Check DB_HOST and DB_PORT, that MySQL is running, and any firewall, "
                        + "IP allowlist or VPN in between.";
            }
            if (msg.contains("identity verification failed") || msg.contains("does not match")) {
                return "The server's certificate is not valid for the name '" + s.host() + "'. "
                        + "Use the host name written on the certificate, or set DB_SSL_MODE=VERIFY_CA.";
            }
            if (t instanceof SSLHandshakeException || msg.contains("PKIX path")) {
                return "The server's TLS certificate isn't trusted. Set DB_SSL_CA to the CA certificate "
                        + "file from your database provider.";
            }
            if (t instanceof SQLException sql) {
                switch (sql.getErrorCode()) {
                    case 1045:
                        return "Access denied for user '" + s.user() + "'. Check DB_USER and DB_PASSWORD, "
                                + "and that the user is allowed to connect from this machine's address.";
                    case 1049:
                        return "Database '" + s.name() + "' doesn't exist on " + where + ". Check DB_NAME.";
                    case 3159:
                        return "The server only accepts encrypted connections. Set DB_SSL_MODE to "
                                + "VERIFY_IDENTITY, VERIFY_CA or REQUIRED.";
                    default:
                        break;
                }
            }
        }
        return "Could not connect to " + where + ": " + rootMessage(error);
    }

    private static String rootMessage(Throwable error) {
        Throwable t = error;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage();
    }
}
