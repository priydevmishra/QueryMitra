# QueryMitra

Ask questions about your own MySQL database in plain English and get the SQL, a table and a chart.

QueryMitra runs on your own computer. Nothing is hosted: there is no account and no server of ours, and your
result rows never leave your computer. Only the question and the structure of your tables go to the AI model
(see [Privacy](#privacy)).

To let others try it, you can also put a limited **public demo** on the sample data online
(TiDB Cloud + Render + Vercel): see [Deploy a public demo](#deploy-a-public-demo).

```text
You:        "Which 5 cities had the most revenue last month?"
QueryMitra: reads the schema -> writes SQL -> checks it -> verifies the logic -> runs it read-only -> draws a chart
```

## Screenshots

Question: *"tell me the user name who order most month wise"* on the sample database.

**Live agent steps.** The Verifier caught a problem in the first SQL, so the SQL Writer fixed it on the
first retry before anything ran:

![Agent steps with one retry](docs/screenshots/agent-steps.png)

**Chart.** The Chart Agent chose a bar chart from the column names and types only; the data was added in
the browser:

![Bar chart of the top customer each month](docs/screenshots/chart.png)

**Result table** with CSV export:

![Result table, 18 rows](docs/screenshots/result-table.png)

## Contents

- [Screenshots](#screenshots)
- [How it works](#how-it-works)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Quick start on Windows (sample database)](#quick-start-on-windows-sample-database)
- [Get an API key and set a spending limit](#get-an-api-key-and-set-a-spending-limit)
- [Choose a model provider](#choose-a-model-provider)
- [Connect your own database](#connect-your-own-database)
- [Glossary](#glossary)
- [Using the app](#using-the-app)
- [Deploy a public demo](#deploy-a-public-demo)
- [All settings](#all-settings)
- [Privacy](#privacy)
- [Security](#security)
- [Accuracy](#accuracy)
- [Limitations](#limitations)
- [Run the tests](#run-the-tests)
- [Develop](#develop)
- [Troubleshooting](#troubleshooting)
- [License](#license)

## How it works

```mermaid
flowchart LR
    Q[Question] --> S[Read schema and glossary]
    S --> W[SQL Writer agent]
    W -- unclear --> C[Clarifying question with 2-4 options]
    C -- your answer --> W
    W -- SQL --> V[Java validator<br/>JSqlParser]
    V --> R[Verifier agent]
    R --> M[(MySQL<br/>read-only user)]
    M --> T[Table]
    M --> A[Chart Agent]
    A --> K[Chart check] --> G[Chart drawn in the browser]
    V -. problem .-> W
    R -. problem .-> W
    M -. error .-> W
```

1. **Schema.** At startup QueryMitra reads your tables, columns, types, keys and comments. For each question it
   picks the relevant tables (all of them when the schema is small) and adds your glossary.
2. **SQL Writer** (an AI agent) writes one SQL query and lists its assumptions. If the question can be read in
   ways that give different answers ("best customers": most orders or most revenue?), it asks you instead,
   with 2 to 4 options the data supports, plus a free-text box. It never guesses.
3. **Java validator** (JSqlParser) checks the query: exactly one `SELECT`, no writes, no file access, no
   dangerous functions, only your tables, and a row limit.
4. **Verifier** (an AI agent) checks joins, filters, date ranges and double counting against the question.
5. **Run.** The query runs as a read-only MySQL user with a time limit. If validation, verification or MySQL
   finds a problem, it goes back to the writer, at most twice. After that, QueryMitra says honestly that it
   failed.
6. **Chart Agent** (an AI agent) sees only the column names, their kinds and the row count, never the values.
   It returns a Vega-Lite chart spec, which is checked against an allowlist. Your browser adds the rows and
   draws it. A single value is shown as a big number; when a chart doesn't help, you get just the table.

Every step is shown live in the browser while it runs.

## Tech stack

| Part | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, plain JDBC with HikariCP |
| AI | Spring AI 2.1 (OpenAI-compatible client) with structured output; xAI Grok models by default |
| SQL checking | JSqlParser 5.4 |
| Your database | MySQL (tested with 9.7) |
| History | H2 database in a local file |
| Frontend | React 19, Vite, Tailwind CSS 4, Vega-Lite 6 |
| Running it | Docker Compose |
| Tests | JUnit 5, Testcontainers (real MySQL), Vitest |

## Project structure

```text
QueryMitra/
├── backend/                    Spring Boot app (also serves the built UI)
│   ├── Dockerfile              builds the UI and the jar, runs as a non-root user
│   └── src/main/java/com/querymitra/
│       ├── agent/              SQL Writer, Verifier, Chart Agent, prompts, LlmCall (Spring AI)
│       ├── api/                REST and streaming endpoints (/api/ask, /api/status, /api/history ...)
│       ├── chart/              ChartSpecValidator: allowlist for Vega-Lite specs
│       ├── config/             settings from .env, MySQL connection pool, Host/Origin filter
│       ├── glossary/           reads glossary.txt
│       ├── history/            saves questions to the H2 file
│       ├── schema/             reads the schema, checks the user's grants at startup
│       ├── service/            QuestionService: runs the steps in order, with retries
│       └── sql/                SqlValidator, function allowlist, QueryRunner
├── frontend/                   React UI (question box, live steps, table, chart, history)
├── db/sample/                  sample online store: schema, data, read-only user
├── eval/questions.yml          30 evaluation questions with checked answers
├── glossary.txt                business terms for the sample database
├── docker-compose.yml
├── .env.example                copy to .env and fill in
├── LEARNING.md                 how each part works, with interview Q&A
└── LICENSE                     MIT
```

## Quick start on Windows (sample database)

The sample database is a made-up online store (customers, products, orders, payments, visits) with data from
January 2025 to June 2026. It runs in its own Docker container, so you don't need MySQL installed.

**You need:** [Docker Desktop](https://www.docker.com/products/docker-desktop/), [Git](https://git-scm.com/)
and an API key (next section). You don't need Java, Maven or Node.js: Docker builds everything.

**1. Download the code** (PowerShell):

```powershell
cd $HOME\Documents
git clone https://github.com/priydevmishra/QueryMitra.git
cd QueryMitra
copy .env.example .env
notepad .env
```

**2. Fill in `.env`** and save it:

- `XAI_API_KEY=` your key (and `XAI_BASE_URL` / model names if you don't use xAI, see
  [Choose a model provider](#choose-a-model-provider))
- `SAMPLE_ROOT_PASSWORD` and `SAMPLE_RO_PASSWORD`: any two new passwords
- `DB_PASSWORD`: the same value as `SAMPLE_RO_PASSWORD`
- `QM_TODAY=2026-06-30`: the sample data ends on that day, so "last month" means May 2026

`.env` holds your secrets. Git ignores it, so it is never committed.

**3. Start Docker Desktop**, wait until it says "Engine running", then in the `QueryMitra` folder:

```powershell
docker compose --profile sample up --build
```

The first build takes 5 to 10 minutes. It is ready when the log shows
`Connected to MySQL ... as querymitra_ro. Read 5 tables from shop`.

**4. Open <http://localhost:8080>.** A welcome window shows the tables and some example questions.

**Stop** with `Ctrl+C`. **Start again** with the same command (add `--build` only after the code changes).
**Delete the sample data and history:** `docker compose --profile sample down -v`.

The same commands work on macOS and Linux; use `cp` instead of `copy`.

## Get an API key and set a spending limit

Each question makes 3 or 4 model calls (writer, verifier, chart, sometimes a retry), so each question costs a
little money. Always set a spending limit.

**xAI (default):** sign in at [console.x.ai](https://console.x.ai), add credits in the billing section, set a
spending limit there, and create an API key.

**OpenRouter:** sign in at [openrouter.ai](https://openrouter.ai), add credits, and create a key.

Note: **Groq** (groq.com) is a different company from xAI's **Grok**. A Groq key doesn't work for Grok models.

## Choose a model provider

QueryMitra works with any OpenAI-compatible chat API. Set these lines in `.env`:

| Provider | `XAI_BASE_URL` | `QM_SQL_MODEL` | `QM_CHART_MODEL` |
|---|---|---|---|
| xAI (default) | `https://api.x.ai/v1` | `grok-4.7` | `grok-4.3` |
| OpenRouter | `https://openrouter.ai/api/v1` | `x-ai/grok-4.7` | `x-ai/grok-4.3` |
| Ollama on your computer | `http://host.docker.internal:11434/v1` | a model you pulled | a model you pulled |
| AWS Bedrock (Mantle API key) | `https://bedrock-mantle.us-west-2.api.aws/openai/v1` | `xai.grok-4.3` | `xai.grok-4.3` |

- `XAI_API_KEY` is the key for whichever provider you use. For Ollama, which needs no key, put any text
  (it must not be empty).
- `QM_MAX_TOKENS` (default 8000) is the most a single reply may use, thinking included. It caps the cost of a
  call. It is a ceiling, not what a call costs. OpenRouter checks your credits against it.
- If a model can't return the JSON format QueryMitra asks for, set `QM_NATIVE_STRUCTURED_OUTPUT=false`.
- With a local model nothing leaves your network, not even the question or the schema. Local models are usually
  less accurate than large hosted ones: run the [evaluation](#accuracy) to see how yours does.

The automated tests use a fake model server. To check your provider with real calls, run `LiveLlmIT` and the
evaluation (see [Run the tests](#run-the-tests)).

## Connect your own database

### 1. Create a read-only MySQL user

QueryMitra checks the user's grants at startup and **refuses to start** if the user can write, change the
schema, read files, or has admin privileges. As a MySQL admin, run (change the database name and password):

```sql
CREATE USER 'querymitra_ro'@'%' IDENTIFIED BY 'a-long-random-password';
GRANT SELECT, SHOW VIEW ON your_database.* TO 'querymitra_ro'@'%';
```

If you know where QueryMitra connects from, use that instead of `'%'` (for example
`'querymitra_ro'@'203.0.113.7'`).

### 2. Point `.env` at it

```properties
DB_HOST=host.docker.internal
DB_PORT=3306
DB_NAME=your_database
DB_USER=querymitra_ro
DB_PASSWORD=a-long-random-password
DB_SSL_MODE=VERIFY_IDENTITY
QM_GLOSSARY_FILE=
QM_TODAY=
```

| Where your MySQL runs | `DB_HOST` |
|---|---|
| On this computer, QueryMitra in Docker | `host.docker.internal` |
| On this computer, QueryMitra without Docker | `127.0.0.1` |
| A remote server or cloud database | its hostname, like `db.example.com` |

- **TLS:** keep `VERIFY_IDENTITY` for any database that isn't on your computer. It encrypts the connection and
  checks the server is really yours. If your provider gives you a CA certificate, put it in the `certs` folder
  and set `DB_SSL_CA=/certs/<file name>`. `REQUIRED` encrypts without checking the certificate: only for a
  database on your own computer. `DISABLED` is for a local MySQL without TLS.
- **Glossary:** the included `glossary.txt` is for the sample database. Leave `QM_GLOSSARY_FILE` empty, or write
  your own terms.
- **Today:** leave `QM_TODAY` empty to use the real date.
- **Private network:** if the database is only reachable over SSH, open a tunnel
  (`ssh -L 3307:localhost:3306 you@your-server`) and use `DB_HOST=host.docker.internal`, `DB_PORT=3307`.

### 3. Start without the sample database

```powershell
docker compose up --build
```

If something is wrong (wrong password, a user that can write, no TLS), QueryMitra stops with a short message
that says what to fix. It reads the schema once at startup, so restart it after you change tables.

## Glossary

Words like "revenue" mean different things in different companies. Define them in a text file, one per line:

```text
# lines starting with # are comments
revenue: SUM(orders.quantity * orders.unit_price - orders.discount) for orders whose status is 'shipped' or 'delivered'.
active customer: a customer with at least one order that is not cancelled in the last 90 days.
```

Set `QM_GLOSSARY_FILE=glossary.txt` in `.env`. The terms go to the SQL Writer and Verifier as data: they explain
words but can't change any safety rule. Limits: 100 terms, 500 characters per definition, 20 KB per file. A
mistake in the file stops startup with the line number.

## Using the app

- **Welcome window** on the first visit: what's in the database, example questions, and how to use QueryMitra
  privately. Open it again with "About".
- **Live steps:** each step shows who is working (SQL Writer, Validator, Verifier, MySQL, Chart Agent), a
  spinner and a timer while it runs, then a tick or a cross.
- **Clarifying questions:** pick one of the buttons or type what you mean.
- **Results:** the chart (or a big number), the table, "Show chart spec", and "Show SQL and assumptions".
- **Download CSV:** made in your browser from the rows on screen. Text cells that start with `=`, `+`, `-` or
  `@` get a `'` in front, so a spreadsheet won't run them as formulas.
- **History:** your last 50 questions with their SQL and outcome, and "Ask again".
- **Glossary:** the terms from your glossary file.

## Deploy a public demo

QueryMitra is built for your own computer, but you can put a **public demo on the sample data** online so
people can try it without installing anything. The full step-by-step guide is in
[docs/DEPLOY.md](docs/DEPLOY.md):

- **TiDB Cloud** (free, MySQL compatible) holds the sample database.
- **Render** runs the API from `backend/Dockerfile`, set up by [`render.yaml`](render.yaml).
- **Vercel** serves the UI from `frontend/` (optional: the Render service serves the UI too).

`QM_DEMO_MODE=true` turns on the protections a public server needs:

- each visitor can ask **10 questions per 24 hours**, counted per IP address and per browser
- all visitors together can ask **200 per 24 hours**, a hard ceiling on the AI bill
- history is not saved or shown, so visitors never see each other's questions
- the status bar hides the database host and user

Only the exact UI address in `QM_ALLOWED_ORIGINS` may call the API (no open CORS). Never deploy a public demo
on a real company database, and keep a spending limit at your AI provider.

## All settings

All settings are in `.env` (see `.env.example` for comments).

| Setting | Default | Meaning |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | | Where your MySQL database is |
| `DB_USER`, `DB_PASSWORD` | | The read-only user |
| `DB_SSL_MODE` | `VERIFY_IDENTITY` | `VERIFY_IDENTITY`, `VERIFY_CA`, `REQUIRED` or `DISABLED` |
| `DB_SSL_CA` | empty | CA certificate file (PEM) for TLS checks |
| `DB_CONNECT_TIMEOUT_MS` | `5000` | How long to wait for a connection |
| `DB_QUERY_TIMEOUT_SECONDS` | `15` | The longest a query may run |
| `DB_MAX_ROWS` | `1000` | The most rows an answer may have |
| `DB_READ_ONLY_SESSION` | `true` | Also ask the server for read-only transactions; `false` for TiDB |
| `XAI_API_KEY` | | API key of your model provider |
| `XAI_BASE_URL` | `https://api.x.ai/v1` | Address of the OpenAI-compatible API |
| `QM_SQL_MODEL` | `grok-4.7` | Model for the SQL Writer and Verifier |
| `QM_CHART_MODEL` | `grok-4.3` | Model for the Chart Agent |
| `QM_MAX_TOKENS` | `8000` | Most tokens one reply may use |
| `QM_NATIVE_STRUCTURED_OUTPUT` | `true` | Send the JSON schema to the API; `false` puts it in the prompt |
| `QM_TODAY` | empty | Fixed "today" (YYYY-MM-DD); empty = the real date |
| `QM_MAX_SCHEMA_TABLES`, `QM_MAX_SCHEMA_CHARS` | `40`, `12000` | Above these, only relevant tables are sent |
| `QM_GLOSSARY_FILE` | empty | Your glossary file |
| `QM_HISTORY_DIR` | `./data` | Folder for the history file |
| `SAMPLE_ROOT_PASSWORD`, `SAMPLE_RO_PASSWORD` | | Passwords for the sample database |
| `QM_DEMO_MODE`, `QM_DEMO_QUESTIONS_PER_CLIENT`, `QM_DEMO_QUESTIONS_PER_DAY`, `QM_CLIENT_IP_HEADER`, `QM_ALLOWED_HOSTS`, `QM_ALLOWED_ORIGINS` | | Public deployment only, see [docs/DEPLOY.md](docs/DEPLOY.md#settings-reference) |

## Privacy

Sent to the model provider with each question:

- your question, and your answers to clarifying questions
- the structure of the relevant tables: table and column names, types, keys and **comments**
- your glossary
- the SQL the model wrote, and short MySQL error messages (quoted values removed)
- for the chart: the column names, their kind (number, text, date) and the number of rows

**Never sent:** result rows, sample values, or any other data from your tables.

- Table names, column names and comments can be sensitive themselves. If they must stay private, use a local
  model (see [Choose a model provider](#choose-a-model-provider)).
- What the provider does with API requests is set by its own terms and privacy policy.
- History (questions, SQL, row counts; never rows) is saved in `data/history.mv.db` (in Docker: the
  `history-data` volume). The file isn't encrypted. Delete it to clear your history.

## Security

- **Read-only user, checked at startup.** QueryMitra refuses to run as a user that can write or has admin or file
  privileges. The connection is also set to read-only and refuses `LOAD DATA LOCAL` and multiple statements.
- **Every query is validated in Java** before it runs: one `SELECT`, no `INTO OUTFILE`, no locking, no comments,
  no variables, only your tables, only allowlisted functions (no `SLEEP`, `LOAD_FILE`, `BENCHMARK`...), and a
  row limit. Then it runs with a time limit.
- **Model output is untrusted.** Schema comments and the glossary are treated as data, so "ignore your rules" in a
  comment can't switch off a safety check: the checks are code, not instructions to the model.
- **Charts are checked** against an allowlist: no data URLs, no expressions, no links or images. The browser also
  refuses to load anything from a chart spec.
- **Local only.** The app listens on 127.0.0.1 (Docker publishes the port on 127.0.0.1 only), checks the `Host`
  and `Origin` headers, and doesn't allow cross-origin requests. There is no login, so don't put it on the
  internet: anyone could use it, and every question would spend your API credits.
- **Secrets** stay in `.env`, which git ignores. Only `.env.example` is in the repository.

## Accuracy

`eval/questions.yml` has 30 questions about the sample database: 22 clear ones and 8 ambiguous ones where
QueryMitra must ask before answering. Each has a hand-written reference query, and `EvalReferenceIT` proves that
query gives the expected rows. The evaluation compares **result rows**, not SQL text, so any correct query passes.

Run it with the real model (it costs a little and takes several minutes). With Java 21 and Maven:

```powershell
cd backend
mvn verify "-Dit.test=EvalIT" "-Dqm.eval=true"
```

Or with only Docker, from the project folder:

```powershell
docker run --rm -v "${PWD}:/work" -v qm-m2:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /work/backend maven:3.9-eclipse-temurin-21 mvn -B verify "-Dit.test=EvalIT" "-Dqm.eval=true"
```

It writes `eval/report.md`: accuracy for clear and ambiguous questions, each failure, and the SQL the model
wrote. Model output varies, so run it more than once before trusting a number.

## Limitations

- MySQL only, one database per run.
- The model can still be wrong, especially on long or unusual questions. Check "Show SQL and assumptions" before
  relying on a number.
- Only read-only `SELECT` queries with allowlisted functions. Some valid but unusual SQL is refused.
- At most 1000 rows and 15 seconds per query by default.
- Charts use a simple subset of Vega-Lite (bar, line, area, point, arc and a few more).
- The schema is read at startup; restart after schema changes.
- With very large schemas only the tables that look relevant are sent, and that can miss one. Name the table in
  your question if that happens.
- No login. On a public server, use demo mode (question limits, no history); see [docs/DEPLOY.md](docs/DEPLOY.md).
- Each question costs money.

## Run the tests

Backend (Java 21, Maven and Docker; the integration tests start a real MySQL):

```powershell
cd backend
mvn verify
```

With only Docker, from the project folder:

```powershell
docker run --rm -v "${PWD}:/work" -v qm-m2:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /work/backend maven:3.9-eclipse-temurin-21 mvn -B verify
```

Frontend (Node.js 20+):

```powershell
cd frontend
npm install
npm test
```

What the tests cover:

| Test | What it proves |
|---|---|
| `SqlValidatorTest` | 89 cases: malicious and unsafe SQL is rejected, safe SQL passes |
| `ReadOnlyUserIT` | the read-only user really cannot write, create, drop or read files |
| `GrantsCheckerTest`, `GrantsLiveIT` | startup refuses users with too many privileges |
| `AskIT` | the whole flow with a fake model: retries, clarifications, verifier, charts, history, no rows sent |
| `ChartSpecValidatorTest` | unsafe chart specs (data URLs, expressions, links, images) are rejected |
| `QueryRunnerIT` | the time limit and row limit work |
| `EvalReferenceIT` | the 30 evaluation answers are correct |
| `csv.test.js` | CSV formula injection is neutralised |
| `LiveLlmIT`, `EvalIT` | real model calls; run only with a key (`EvalIT` also needs `-Dqm.eval=true`) |

## Develop

Run the backend (Docker, or `mvn spring-boot:run` in `backend` with Java 21), then:

```powershell
cd frontend
npm install
npm run dev
```

Open <http://127.0.0.1:5173>. Vite forwards `/api` calls to the backend on port 8080.

[LEARNING.md](LEARNING.md) explains each phase: what was built, the data flow, and interview questions with
answers.

## Troubleshooting

| You see | Fix |
|---|---|
| `Incorrect API key provided` | The key is wrong or for another provider. A Groq key doesn't work for Grok. |
| `402 ... requires more credits, or fewer max_tokens` | Add credits at your provider, or lower `QM_MAX_TOKENS`. |
| QueryMitra stops at startup with a message about grants | The MySQL user can do more than read. Use the `GRANT` above. |
| `Communications link failure` | MySQL isn't reachable: check `DB_HOST`, `DB_PORT` and that MySQL is running. |
| Changes to `.env` have no effect | Restart: `Ctrl+C`, then start again. `.env.example` is not read. |
| The page doesn't load | Wait for `Read 5 tables` in the log, and use port 8080. |

## License

[MIT](LICENSE)
