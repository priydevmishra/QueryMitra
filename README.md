# QueryMitra

Ask questions about your own MySQL database in plain English and get a table and a chart.

QueryMitra runs on your computer. It is not a hosted service: there is no account, no server of ours, and
the result rows never leave your computer. Only the question and the database structure go to the AI model
(see [Privacy](#privacy)).

What it does with a question:

1. Reads your schema (tables, columns, types, keys, comments) and your optional glossary of business terms.
2. **SQL Writer** (xAI `grok-4.7`) writes one SQL query, or asks you what you meant when the question can be
   read in ways that give different answers ("best customers": most orders or most revenue?).
3. **Java validator** (JSqlParser) checks it: exactly one `SELECT`, no writes, no file access, only known
   tables and allowed functions, a row limit.
4. **Verifier** (`grok-4.7`) checks joins, filters, date ranges and double counting against the question.
5. The query runs with a timeout as a **read-only** MySQL user. Problems go back to the writer, at most twice.
6. **Chart Agent** (`grok-4.3`) picks a chart from column names and the row count only. The chart is checked
   and drawn in your browser with your data.

You see every step live, the table, the chart and its spec, "Show SQL and assumptions", your history, and a
CSV download.

## Contents

- [What you need](#what-you-need)
- [Get an xAI API key and set a spending limit](#get-an-xai-api-key-and-set-a-spending-limit)
- [Quick start with the sample database](#quick-start-with-the-sample-database)
- [Connect your own database](#connect-your-own-database)
- [Glossary](#glossary)
- [Privacy](#privacy)
- [Security](#security)
- [Accuracy](#accuracy)
- [Limitations](#limitations)
- [Run the tests](#run-the-tests)
- [Develop](#develop)
- [License](#license)

## What you need

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows or Mac), or Docker Engine with
  the Compose plugin (Linux).
- An xAI API key.
- Git, to download the code.

You don't need Java, Maven or Node.js to use QueryMitra: Docker builds everything.

## Get an xAI API key and set a spending limit

1. Sign in at [console.x.ai](https://console.x.ai).
2. Add credits or a payment method in the billing section. Each question costs a few model calls
   (writer, verifier, maybe a retry, chart), so it costs a small amount of money.
3. Set a **spending limit** in the billing section, so a mistake can never cost more than you chose.
4. Create an API key. Copy it once; you put it in `.env` in the next step. Never share it or commit it.

## Quick start with the sample database

The sample database is a small online store (customers, products, orders, payments, visits) with data from
January 2025 to June 2026.

```bash
git clone https://github.com/priydevmishra/QueryMitra.git
cd QueryMitra
cp .env.example .env
```

On Windows PowerShell use `copy .env.example .env` instead of `cp`.

Open `.env` in a text editor and change:

- `XAI_API_KEY=` your key
- `SAMPLE_ROOT_PASSWORD` and `SAMPLE_RO_PASSWORD`: any new passwords
- `DB_PASSWORD`: the same value as `SAMPLE_RO_PASSWORD`
- `QM_TODAY=2026-06-30`: optional. The sample data ends on that day, so "last month" then means May 2026.

Start it:

```bash
docker compose --profile sample up --build
```

The first build takes a few minutes. When the log says `Connected to MySQL ... Read 5 tables`, open
<http://localhost:8080> and try:

- "Which 5 cities had the most revenue?" (a bar chart)
- "How many orders were placed in May 2026?" (a single number)
- "Who are our best customers?" (QueryMitra asks what "best" means)

Stop with `Ctrl+C`. Start again later with the same command. To delete the sample data and start fresh:
`docker compose --profile sample down -v` (this also deletes your history).

## Connect your own database

### 1. Create a read-only MySQL user

QueryMitra checks the user's grants at startup and **refuses to start** if the user can write, change the
schema, read files, or has admin privileges. Connect to your database as an admin and run (change the
database name and password):

```sql
CREATE USER 'querymitra_ro'@'%' IDENTIFIED BY 'a-long-random-password';
GRANT SELECT, SHOW VIEW ON your_database.* TO 'querymitra_ro'@'%';
```

`'%'` means "from any host". If you know where QueryMitra connects from, use that instead (for example
`'querymitra_ro'@'203.0.113.7'`).

### 2. Fill in `.env`

```properties
DB_HOST=...            # see the table below
DB_PORT=3306
DB_NAME=your_database
DB_USER=querymitra_ro
DB_PASSWORD=a-long-random-password
DB_SSL_MODE=VERIFY_IDENTITY
QM_GLOSSARY_FILE=      # empty, or your own glossary (the included one is for the sample database)
```

| Where your MySQL runs | `DB_HOST` |
|---|---|
| On this computer, QueryMitra in Docker | `host.docker.internal` |
| On this computer, QueryMitra without Docker | `127.0.0.1` |
| A remote server or cloud database | its hostname, like `db.example.com` |

**TLS.** Keep `DB_SSL_MODE=VERIFY_IDENTITY` for any database that isn't on your own computer: it encrypts the
connection and checks that the server is really your database. If your provider gives you a CA certificate
file, put it in the `certs` folder and set `DB_SSL_CA=/certs/<file name>`. `REQUIRED` encrypts but doesn't
check the certificate, so use it only for a database on your own computer. For a MySQL on your own computer
without TLS, use `DISABLED`.

**Databases on a private network.** If your database is only reachable through SSH, open a tunnel first
(`ssh -L 3307:localhost:3306 you@your-server`) and point QueryMitra at it (`DB_HOST=host.docker.internal`,
`DB_PORT=3307` when running in Docker).

### 3. Start it

```bash
docker compose up --build
```

Without `--profile sample`, the sample database doesn't start. If something is wrong (wrong password, a user
that can write, no TLS), QueryMitra stops with a short message that says what to fix.

QueryMitra reads the schema once at startup. Restart it after you change tables.

## Glossary

Words like "revenue" or "active customer" mean different things in different companies. Write what they mean
in your database in a text file, one term per line:

```text
# lines starting with # are comments
revenue: SUM(orders.quantity * orders.unit_price - orders.discount) for orders whose status is 'shipped' or 'delivered'.
active customer: a customer with at least one order that is not cancelled in the last 90 days.
```

Set `QM_GLOSSARY_FILE=glossary.txt` in `.env` (the included `glossary.txt` is an example for the sample
database: edit it for your own). The terms go to the SQL Writer and Verifier as data. They can't change any
safety rule. Limits: 100 terms, 500 characters per definition. The UI shows the terms under "Glossary".

## Other model providers

QueryMitra talks to any OpenAI-compatible chat API. The address, key and model names are all in `.env`:

| Provider | `XAI_BASE_URL` | `QM_SQL_MODEL` / `QM_CHART_MODEL` |
|---|---|---|
| xAI (default) | `https://api.x.ai/v1` | `grok-4.7` / `grok-4.3` |
| OpenRouter | `https://openrouter.ai/api/v1` | `x-ai/grok-4.7` / `x-ai/grok-4.3` |
| Ollama on your computer | `http://host.docker.internal:11434/v1` (in Docker) | a model you have pulled, like `gpt-oss:20b` |

With a local model such as [Ollama](https://ollama.com), nothing leaves your network, not even the question or
the schema. `XAI_API_KEY` must not be empty, so put any text there (`ollama`). Notes:

- Local models are usually less accurate than large hosted ones. Run the [evaluation](#accuracy) with your model.
- If the model fails to return valid JSON, set `QM_NATIVE_STRUCTURED_OUTPUT=false`.
- `QM_MAX_TOKENS` (default 8000) caps each reply. OpenRouter checks your credits against it.

The automated tests use a fake model server. To check a real provider, run `LiveLlmIT` and the evaluation with
your `.env`.

## Privacy

What is sent to xAI with each question:

- your question, and your answers to clarifying questions
- the structure of the relevant tables: table and column names, types, keys, and **comments**
- your glossary
- the SQL the model wrote, and short error messages from MySQL (quoted values in them are removed)
- for the chart: the result's column names, their kind (number, text, date) and the number of rows

What is **never** sent: result rows, sample values, or any other data from your tables.

Things to know:

- Table names, column names and comments can be sensitive themselves. Don't use QueryMitra if your schema
  must stay private from xAI.
- What xAI does with API requests is described in xAI's own terms and privacy policy.
- History (questions, SQL, row counts, never rows) is saved in `data/history.mv.db` on your computer (in
  Docker: the `history-data` volume). The file is not encrypted. Delete it to clear your history.
- CSV files are made in your browser from the rows on screen.

## Security

- **Read-only user, checked at startup.** QueryMitra refuses to run as a user that can write or has admin or
  file privileges. The connection is also set to read-only and refuses `LOAD DATA LOCAL` and multiple
  statements.
- **Every query is validated in Java** before it runs: one `SELECT` only, no `INTO OUTFILE`, no locking, no
  comments, no variables, only tables from your database, only allowlisted functions (no `SLEEP`,
  `LOAD_FILE`, `BENCHMARK`...), and a row limit. Then it runs with a time limit.
- **Model output is untrusted.** Schema comments and the glossary are treated as data, so text like "ignore
  your rules" in a comment can't turn off a safety check: the checks are code, not instructions to the model.
- **Charts are checked** against an allowlist: no data URLs, no expressions, no links or images. The browser
  also refuses to load anything from a chart spec.
- **Local only.** The app listens on 127.0.0.1 (Docker publishes the port on 127.0.0.1 only), checks the
  `Host` and `Origin` headers, and doesn't allow cross-origin requests. There is no login, so anyone who can
  use your computer can use it.
- **Secrets** stay in `.env`, which git ignores. Only `.env.example` is in the repository.
- **CSV export** puts a `'` before text cells that start with `=`, `+`, `-` or `@`, so a spreadsheet won't run
  them as formulas.

## Accuracy

`eval/questions.yml` has 30 questions about the sample database: 22 clear ones and 8 ambiguous ones where
QueryMitra must ask before answering. Each has a hand-written reference query, and a test
(`EvalReferenceIT`) proves that query gives the expected rows. The evaluation compares the **result rows**,
not the SQL text, so any correct query passes.

Run it (it calls the real model, so it costs a little money and takes several minutes):

```bash
cd backend
mvn verify -Dit.test=EvalIT -Dqm.eval=true
```

It writes `eval/report.md` with the accuracy for clear and ambiguous questions, every failure, and the SQL
the model wrote. Model output varies between runs, so run it more than once before trusting a number.

## Limitations

- MySQL only (tested with MySQL 9.7). One database per run.
- The model can still be wrong, especially on long or unusual questions. Always check "Show SQL and
  assumptions" before you rely on a number. See [Accuracy](#accuracy).
- Only read-only `SELECT` queries with allowlisted functions. Some valid but unusual SQL is refused.
- At most 1000 rows per answer and 15 seconds per query (both configurable in `.env`).
- Charts are a simple subset of Vega-Lite (bar, line, area, point, arc and a few more).
- The schema is read at startup; restart after schema changes.
- Very large schemas: only the tables that look relevant to the question are sent, and that pick can miss a
  table. Name the table in your question if that happens.
- No login, one user. Not meant to be put on a server or shared on a network.
- Each question costs money (several model calls).

## Run the tests

Backend (needs Java 21, Maven and Docker, because the integration tests start a real MySQL):

```bash
cd backend
mvn verify
```

No Java or Maven? Run the same tests inside Docker, from the project root (Git Bash, macOS or Linux):

```bash
docker run --rm -v "$PWD:/work" -v qm-m2:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /work/backend maven:3.9-eclipse-temurin-21 mvn verify
```

What the tests cover: malicious SQL against the validator (`SqlValidatorTest`), proof that the read-only user
can't write (`ReadOnlyUserIT`), the grants check, the whole question flow with a fake model (`AskIT`), unsafe
chart specs, CSV formula injection, history, glossary, and the evaluation file. `LiveLlmIT` calls the real
model and runs only when `XAI_API_KEY` is set; `EvalIT` runs only with `-Dqm.eval=true`.

Frontend (needs Node.js 20 or newer):

```bash
cd frontend
npm install
npm test
```

## Develop

Run the backend (Docker, or `mvn spring-boot:run` in `backend` with Java 21), then
`cd frontend && npm run dev` and open <http://127.0.0.1:5173>. Vite forwards `/api` calls to port 8080.

See [LEARNING.md](LEARNING.md) for how each part works, with interview questions and answers.

## License

[MIT](LICENSE)
