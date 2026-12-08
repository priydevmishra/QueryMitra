# Deploy a public demo (TiDB Cloud + Render + Vercel)

QueryMitra is built to run on your own computer. This guide puts a **public demo** on the internet so
people can try it on the sample database without installing anything.

```text
Browser ──> Vercel (React UI) ──> Render (Spring Boot API) ──> TiDB Cloud (sample MySQL data)
                                         └──> AI model API (xAI / OpenRouter / Bedrock)
```

## What demo mode changes

Turn it on with `QM_DEMO_MODE=true` (the Render Blueprint does this for you).

| | On your computer | Public demo |
|---|---|---|
| Questions | unlimited | 10 per visitor per 24 hours (`QM_DEMO_QUESTIONS_PER_CLIENT`) |
| Daily total | none | 200 for all visitors together (`QM_DEMO_QUESTIONS_PER_DAY`) |
| History | saved and shown | not saved, not shown (visitors would see each other's questions) |
| Status bar | shows database host and user | hides them |

How a visitor is counted:

- **By IP address and by browser.** The browser keeps a random id and sends it in the `X-QM-Device`
  header. A visitor is stopped when either their IP or their browser id reaches the limit.
- **Every request counts**, including answering a clarifying question, because each one costs AI calls.
- **The daily total is the real safety net.** Someone who keeps changing IP and clearing their browser
  can get past the per-visitor limit, but never past the daily total, so one day can never cost more than
  about `QM_DEMO_QUESTIONS_PER_DAY` questions.
- **Counts live in memory.** They start again when the service restarts. Render's free plan sleeps after
  15 minutes without traffic, which also restarts the count. That is acceptable for a demo, and the
  key limit you set at your AI provider (step 0) stays as a hard stop.

Everything else stays the same: the read-only database user and its startup check, the SQL validator,
timeouts, row limits, the chart spec validator, and no result rows sent to the AI model.

## 0. Before you start

- A GitHub repository with this code (Render and Vercel deploy from it).
- An AI API key with a **spending limit** set at the provider. On OpenRouter, set a key limit; on xAI, a
  monthly limit; on AWS, a budget alert. This is your last line of defence.
- Never put a key in a file that goes to git. On Render and Vercel you type secrets into their dashboards.

## 1. TiDB Cloud: the sample database

TiDB is MySQL compatible. QueryMitra was tested end to end against TiDB v8.5 in Docker with this same
sample data: the grants check (a user with INSERT is refused), schema reading, questions, charts and the
demo limits. Two TiDB differences are handled:

- TiDB refuses `SET SESSION TRANSACTION READ ONLY`, so set `DB_READ_ONLY_SESSION=false` (the Blueprint
  does). The read-only user and the SQL validator still protect the data.
- TiDB has no mandatory roles (`@@mandatory_roles`), so QueryMitra treats that as "none".

Not tested: TiDB Cloud itself (it needs an account). Its TLS setup is covered below.

1. Sign up at [tidbcloud.com](https://tidbcloud.com) and create a free **Starter** cluster. Pick a region
   close to your Render region (for example AWS Oregon `us-west-2` with Render Oregon).
2. Open the cluster, click **Connect**, and note:
   - the **host**, like `gateway01.us-west-2.prod.aws.tidbcloud.com`
   - the **port**: `4000`
   - the **user prefix**, the part before `.root` in the user name, like `3ABCdEfGh1jk`
   - the root password (generate one if asked)
3. Load the sample data. From the project folder in PowerShell, with Docker running
   (put in your host and prefix; it asks for the root password three times):

   ```powershell
   $h = "HOST"; $u = "PREFIX.root"
   ```

   ```powershell
   docker run --rm -it -v "${PWD}/db/sample:/s:ro" -e H=$h -e U=$u mysql:9.7 sh -c 'M="mysql -h $H -P 4000 -u $U -p --ssl-mode=VERIFY_IDENTITY --ssl-ca=/etc/pki/tls/certs/ca-bundle.crt"; $M -e "CREATE DATABASE IF NOT EXISTS shop" && $M shop < /s/01-schema.sql && $M shop < /s/02-data.sql'
   ```

4. Create the **read-only user** QueryMitra logs in as. In TiDB Cloud's **SQL Editor** (or the same
   `mysql` command without the file), run, with your prefix and a new strong password:

   ```sql
   CREATE USER 'PREFIX.qm_ro'@'%' IDENTIFIED BY 'a-new-strong-password';
   GRANT SELECT, SHOW VIEW ON shop.* TO 'PREFIX.qm_ro'@'%';
   SHOW GRANTS FOR 'PREFIX.qm_ro'@'%';
   ```

   `SHOW GRANTS` should list only `USAGE` and `SELECT,SHOW VIEW ON shop.*`. If the user can do more,
   QueryMitra refuses to start, which is what you want.

5. Check it worked: `SELECT COUNT(*) FROM shop.orders;` should return **400**.

TiDB Cloud Starter requires TLS, and its certificate is from a public authority that Java already trusts,
so `DB_SSL_MODE=VERIFY_IDENTITY` works without a CA file.

## 2. Render: the API

1. Push the code to GitHub.
2. In Render, choose **New > Blueprint**, pick the repository. Render reads [`render.yaml`](../render.yaml)
   and creates the `querymitra-api` web service from `backend/Dockerfile` (the first build takes several
   minutes).
3. Fill in the values it asks for:

   | Setting | Value |
   |---|---|
   | `QM_ALLOWED_HOSTS` | your service's name, like `querymitra-api.onrender.com` (no `https://`). If you don't know it yet, put a guess, then fix it after the first deploy. |
   | `QM_ALLOWED_ORIGINS` | your Vercel address, like `https://querymitra.vercel.app` (fill in after step 3, then redeploy) |
   | `DB_HOST` | the TiDB host |
   | `DB_USER` | `PREFIX.qm_ro` (the read-only user, never root) |
   | `DB_PASSWORD` | its password |
   | `XAI_API_KEY`, `XAI_BASE_URL`, `QM_SQL_MODEL`, `QM_CHART_MODEL` | your AI provider, as in your local `.env` (see the README's provider table) |

4. When it is live, open `https://YOUR-SERVICE.onrender.com/api/status`. You should see the `shop`
   database with 5 tables. A `403` means `QM_ALLOWED_HOSTS` doesn't match the address you opened.

The Render service also serves the UI itself, so `https://YOUR-SERVICE.onrender.com` already works as a
complete demo. Vercel is optional; it gives a faster first page while Render wakes up.

Notes on the free plan: the service sleeps after 15 minutes without visitors and the next visit waits
about a minute while it starts. Its disk is temporary, which is fine because demo mode keeps no history.

## 3. Vercel: the UI

1. In Vercel, **Add New > Project**, import the same repository.
2. Set **Root Directory** to `frontend`. Vercel reads [`frontend/vercel.json`](../frontend/vercel.json)
   for the build.
3. Add the environment variable `VITE_API_BASE_URL` = `https://YOUR-SERVICE.onrender.com` (no slash at
   the end). It is read at build time, so redeploy after changing it.
4. Deploy, then copy the Vercel address (like `https://querymitra.vercel.app`) into Render's
   `QM_ALLOWED_ORIGINS` and redeploy the Render service.

Only that exact address may call the API. Vercel preview deployments have other addresses and will be
refused unless you add them too (comma separated).

## 4. Check the demo

- The page shows "Public demo on sample data: 10 of 10 questions left".
- Ask "How many customers are there?" and you get **60**.
- The browser console shows no CORS errors. If it does, `QM_ALLOWED_ORIGINS` doesn't exactly match the
  Vercel address (check `https`, spelling, no trailing path).
- After 10 questions you get a clear "You have used your 10 demo questions" message.

## Settings reference

| Setting | Default | Meaning |
|---|---|---|
| `QM_DEMO_MODE` | `false` | Public demo mode on or off |
| `QM_DEMO_QUESTIONS_PER_CLIENT` | `10` | Questions per visitor (IP and browser) per 24 hours |
| `QM_DEMO_QUESTIONS_PER_DAY` | `200` | Questions for all visitors together per 24 hours |
| `QM_CLIENT_IP_HEADER` | empty | Header with the visitor's IP behind a proxy. `CF-Connecting-IP` on Render. Only use a header your host overwrites, or visitors can fake it. |
| `QM_ALLOWED_HOSTS` | `localhost:8080,127.0.0.1:8080` | Host names the server answers to |
| `QM_ALLOWED_ORIGINS` | empty | Other sites allowed to call the API (exact addresses, comma separated) |
| `DB_READ_ONLY_SESSION` | `true` | Also ask the server for read-only transactions. `false` for TiDB. |
| `PORT` | `8080` | Set by Render automatically |
| `VITE_API_BASE_URL` | empty | Build-time setting for the UI: where the API is |

## Limits of a public demo

- There is still **no login**. The limits slow down abuse; they don't stop a determined person from using
  up the daily total. Keep the provider spending limit set.
- `CF-Connecting-IP` comes from Render's network (Cloudflare), per Render's own articles. If Render
  changes that, update `QM_CLIENT_IP_HEADER`, or leave it empty to count by connection address.
- Your schema (table and column names) goes to the AI provider, as it does locally. For the sample data
  that is fine. Don't deploy a public demo on a real company database.
