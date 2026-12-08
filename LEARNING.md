# Learning notes and interview Q&A

## Phase 1: database, read-only user, schema reading

### What was built

- A sample online store database (customers, products, orders, payments, visits) with fixed data.
- A read-only MySQL user that can only SELECT and SHOW VIEW on that database.
- A Spring Boot app that, at startup, connects to MySQL, checks the user's grants, and reads the schema.
- Two endpoints: `/api/status` and `/api/schema`.
- Docker Compose that runs the app on 127.0.0.1 only, plus the optional sample database.

### Data flow at startup

1. Spring reads settings from `.env` into `DbSettings`.
2. `DataSourceConfig` builds a Hikari connection pool. Connections are marked read-only, use the
   chosen TLS mode, and have connect and socket timeouts.
3. `StartupCheck` opens one connection. If it fails, `ConnectionErrors` turns the driver error into a
   plain sentence, and the app stops.
4. `StartupCheck` runs `SHOW GRANTS FOR CURRENT_USER()`, `SELECT CURRENT_ROLE()` and
   `SELECT @@mandatory_roles`, and passes the text to `GrantsChecker`. Any problem stops the app.
5. `SchemaReader` reads tables, columns, keys and comments from `information_schema` into `SchemaInfo`.
6. The controller serves the status and schema as JSON. `HostOriginFilter` checks every request first.

### Interview Q&A

**Q: Why do you need a read-only database user if you also validate the SQL?**
Defence in depth. The validator (Phase 2) can have bugs, and the LLM can be tricked. If the database
user can't write, even a bug can't damage data. There are three layers: grants (MySQL refuses),
a read-only connection (the driver refuses), and the SQL validator (our code refuses).

**Q: How does the grants check work, and why an allowlist?**
It parses each `SHOW GRANTS` line with a regex. Only global `USAGE` (meaning no privileges) and
`SELECT` / `SHOW VIEW` on the configured database pass. Everything else, including roles, proxy
grants, `WITH GRANT OPTION` and lines it doesn't understand, is refused. A denylist would miss
privileges that new MySQL versions add; an allowlist fails safe.

**Q: Why refuse roles?**
`SHOW GRANTS FOR CURRENT_USER()` doesn't show the privileges inside a role, so we can't verify them.
Refusing roles keeps the check simple and honest.

**Q: Why is the GrantsChecker separate from the code that queries MySQL?**
It's a pure function: text in, problems out. That makes it easy to unit test with 31 cases without a
database. The integration test then runs it against real MySQL users (root, a writer, a FILE user,
a role user).

**Q: What do the TLS modes mean?**
`REQUIRED` encrypts but doesn't check who you're talking to, so a man-in-the-middle is possible.
`VERIFY_CA` checks the certificate is signed by a trusted CA. `VERIFY_IDENTITY` also checks the host
name matches the certificate. We default to `VERIFY_IDENTITY`; the sample database uses `REQUIRED`
because it runs on the same computer.

**Q: How do you support a custom CA certificate?**
Providers give a `.pem` file, but the MySQL driver wants a Java truststore. `TrustStoreBuilder` reads
the PEM with `CertificateFactory`, writes a temporary PKCS12 truststore with a random password, and
passes it to the driver. With a custom CA we also set `fallbackToSystemTrustStore=false`, so only that
CA is trusted. A test proves `VERIFY_CA` works with the CA and fails without it.

**Q: Why is the socket timeout longer than the query timeout?**
The query timeout asks MySQL to stop a slow query cleanly. The socket timeout is a last resort for a
dead network. If the socket timeout were shorter, it would cut the connection mid-query and the user
would get a confusing network error instead of "query took too long". It is calculated as query
timeout + 30 seconds, so it can't be set wrong.

**Q: The app binds to 0.0.0.0 in Docker. Isn't that unsafe?**
Inside a container, 0.0.0.0 means "all of the container's interfaces", which Docker needs to forward
traffic. The safety comes from the port mapping `127.0.0.1:8080:8080`: on the host, only the loopback
address is published, so other machines can't connect.

**Q: Why check Host and Origin headers when the app is only on localhost?**
Your browser can still be used against localhost. DNS rebinding points an attacker's domain at
127.0.0.1, so their page can call your API; the `Host` header then shows their domain and we reject it.
Another website calling the API sends its own `Origin`, which we also reject. There is no CORS config
at all, because the UI is served from the same origin.

**Q: Why read the schema from information_schema instead of JDBC DatabaseMetaData?**
Both work. `information_schema` gives table and column comments reliably in three simple queries, and
the SQL is easy to read. MySQL only shows rows for tables the user may access.

**Q: How do you make startup errors readable?**
`StartupCheck` throws `StartupFailedException` with a problem and an action. A Spring Boot
`FailureAnalyzer` (registered in `META-INF/spring.factories`) prints them as "Description" and
"Action" instead of a long stack trace.

**Q: How do you test against a real MySQL?**
Testcontainers starts `mysql:9.7` in Docker and runs the same `db/sample` init scripts as Docker
Compose. One container is shared by all integration tests. Unit tests run with `mvn test`; integration
tests (`*IT`) run with `mvn verify` through the Failsafe plugin.

**Q: Why is the sample data generated by a script but committed as SQL?**
The script uses a fixed random seed, so the output is always identical. Committing the SQL means users
don't need Python, and the Phase 6 evaluation can rely on exact expected results.

**Q: Why does the read-only user script use a .sh file instead of .sql?**
So the password comes from `SAMPLE_RO_PASSWORD` in `.env` instead of being written in git.
