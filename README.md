# QueryMitra

Ask questions about your own MySQL database in plain English and get a table and a chart.
Runs on your computer only. Work in progress: this is Phase 1 of 6.

## Phase 1: try it with the sample database

You need Docker Desktop (or Docker Engine with Compose on Linux).

```bash
cp .env.example .env          # then change the two sample passwords in .env (keep DB_PASSWORD = SAMPLE_RO_PASSWORD)
docker compose --profile sample up --build
```

When the log says `Connected to MySQL ... Read 5 tables`, open:

- http://localhost:8080/api/status : connection status
- http://localhost:8080/api/schema : the tables, columns, keys and comments QueryMitra read

Stop with `Ctrl+C`. To delete the sample data and start fresh: `docker compose --profile sample down -v`.

## Run the tests

Needs Java 21, Maven and Docker (the integration tests start a real MySQL):

```bash
cd backend
mvn verify
```

A full setup guide, connection guide (remote databases, TLS, tunnels, MySQL on your own computer),
privacy note and limitations come in Phase 6. See [LEARNING.md](LEARNING.md) for how it works.
