package com.querymitra.schema;

import com.querymitra.config.AiSettings;
import com.querymitra.config.DbSettings;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Runs once when the app starts:
 * <ol>
 *   <li>check that an xAI API key is configured,
 *   <li>connect to MySQL (explaining any error in plain words),
 *   <li>check the user's grants and refuse to start if it can do more than read,
 *   <li>read the schema.
 * </ol>
 * The result is kept here for the API to use.
 */
@Component
public class StartupCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupCheck.class);

    private final DataSource dataSource;
    private final DbSettings settings;
    private final AiSettings ai;

    private volatile ConnectionStatus status;
    private volatile SchemaInfo schema;

    public StartupCheck(DataSource dataSource, DbSettings settings, AiSettings ai) {
        this.dataSource = dataSource;
        this.settings = settings;
        this.ai = ai;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!ai.hasApiKey()) {
            throw new StartupFailedException("XAI_API_KEY is not set, so QueryMitra can't ask the AI model anything.",
                    "Add XAI_API_KEY=<your key> to your .env file. The README explains how to get a key.");
        }
        String serverVersion = connect();
        checkGrants();
        schema = new SchemaReader(dataSource).read(settings.name());

        boolean tlsWarning = !settings.sslMode().verifiesCertificate();
        if (tlsWarning) {
            log.warn("DB_SSL_MODE is {}: the server's certificate is NOT checked. "
                    + "Use VERIFY_IDENTITY for any database that is not on this machine.", settings.sslMode());
        }
        status = new ConnectionStatus(settings.host(), settings.port(), settings.name(), settings.user(),
                settings.sslMode(), tlsWarning, serverVersion, schema.tables().size());
        log.info("Connected to {} as {}. Read {} tables from `{}`.",
                serverVersion, settings.user(), schema.tables().size(), settings.name());
    }

    private String connect() {
        try (Connection c = dataSource.getConnection()) {
            return c.getMetaData().getDatabaseProductName() + " " + c.getMetaData().getDatabaseProductVersion();
        } catch (SQLException e) {
            throw new StartupFailedException(
                    "Could not connect to MySQL. " + ConnectionErrors.explain(e, settings),
                    "Fix the DB_ settings in your .env file and start QueryMitra again.");
        }
    }

    private void checkGrants() {
        JdbcClient jdbc = JdbcClient.create(dataSource);
        List<String> grants = jdbc.sql("SHOW GRANTS FOR CURRENT_USER()").query(String.class).list();
        String currentRole = jdbc.sql("SELECT CURRENT_ROLE()").query(String.class).single();
        String mandatoryRoles = mandatoryRoles(jdbc);

        List<String> problems = GrantsChecker.findProblems(grants, settings.name(), currentRole, mandatoryRoles);
        if (!problems.isEmpty()) {
            throw new StartupFailedException(
                    "The MySQL user '" + settings.user() + "' is not read-only, so QueryMitra refuses to run:\n  - "
                            + String.join("\n  - ", problems),
                    "Connect as a user that has only SELECT and SHOW VIEW on `" + settings.name() + "`. "
                            + "The README shows the exact CREATE USER and GRANT commands.");
        }
    }

    /** Server error "Unknown system variable". */
    private static final int UNKNOWN_SYSTEM_VARIABLE = 1193;

    /**
     * Roles the server gives every user. Some MySQL-compatible servers, like TiDB, don't have
     * this feature at all, so for them there are none.
     */
    private static String mandatoryRoles(JdbcClient jdbc) {
        try {
            return jdbc.sql("SELECT @@mandatory_roles").query(String.class).single();
        } catch (DataAccessException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == UNKNOWN_SYSTEM_VARIABLE) {
                return "";
            }
            throw e;
        }
    }

    public ConnectionStatus status() {
        return status;
    }

    public SchemaInfo schema() {
        return schema;
    }
}
