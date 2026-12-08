# QueryMitra

Ask questions about your own MySQL database in plain English and get a table and a chart.
Runs on your computer only. Work in progress: Phase 5 of 6 (questions, clarifications, verified safe SQL, results table, charts, history, CSV export, glossary).

## Try it with the sample database

You need Docker Desktop (or Docker Engine with Compose on Linux) and an xAI API key.

```bash
cp .env.example .env          # then set XAI_API_KEY, and change the two sample passwords (keep DB_PASSWORD = SAMPLE_RO_PASSWORD)
docker compose --profile sample up --build
```

When the log says `Connected to MySQL ... Read 5 tables`, open http://localhost:8080 and ask a question,
for example "Which 5 cities had the most revenue?". You see each step live, the result table, and
"Show SQL and assumptions".

Also available:

- http://localhost:8080/api/status : connection status
- http://localhost:8080/api/schema : the tables, columns, keys and comments QueryMitra read

Stop with `Ctrl+C`. To delete the sample data and start fresh: `docker compose --profile sample down -v`.

## Run the tests

Backend: needs Java 21, Maven and Docker (the integration tests start a real MySQL):

```bash
cd backend
mvn verify
```

No Java or Maven? Run the same tests inside Docker (from the project root):

```bash
docker run --rm -v "$PWD:/work" -v qm-m2:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock   -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /work/backend maven:3.9-eclipse-temurin-21 mvn verify
```

`LiveLlmIT` makes real calls to xAI and runs only when `XAI_API_KEY` is set (in the environment or `.env`).

Frontend: needs Node.js 20 or newer:

```bash
cd frontend
npm install
npm test
```

## Develop the UI

Run the backend (Docker or `mvn spring-boot:run`), then `cd frontend && npm run dev` and open
http://127.0.0.1:5173. Vite forwards `/api` calls to the backend on port 8080.

A full setup guide, connection guide (remote databases, TLS, tunnels, MySQL on your own computer),
privacy note and limitations come in Phase 6. See [LEARNING.md](LEARNING.md) for how it works.
