import { useEffect } from 'react'

// Shown the first time someone opens QueryMitra (and again from "About").
// It explains what data they are looking at, what they can ask, and how to use it privately.
const REPO = 'https://github.com/priydevmishra/QueryMitra'

// Example questions for the sample store database. They fit the sample data (Jan 2025 to Jun 2026).
const SAMPLE_QUESTIONS = [
  'Which 5 cities had the most revenue?',
  'How many orders were placed in each month of 2026?',
  'What is the revenue for each product category?',
  'Who are our best customers?',
  'How many visits came from each traffic source?',
]

export default function WelcomeDialog({ status, schema, demo, onClose, onTry }) {
  const isSample = status?.database === 'shop'

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-black/70 px-4 py-10" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="welcome-title"
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-2xl space-y-6 rounded-lg border border-neutral-800 bg-neutral-900 p-6 text-sm text-neutral-300"
      >
        <div>
          <h2 id="welcome-title" className="text-xl font-semibold text-white">
            Welcome to Query<span className="text-orange-500">Mitra</span>
          </h2>
          <p className="mt-1 text-neutral-400">
            Ask questions about a MySQL database in plain English. You get the SQL, a table and a chart.
          </p>
        </div>

        {isSample && (
          <p className="rounded-md border border-orange-500/30 bg-orange-500/10 px-3 py-2 text-orange-200">
            You are trying it on <b>sample data</b>: a made-up online store. None of the customers, orders or payments
            are real.
          </p>
        )}

        {demo?.enabled && (
          <p className="rounded-md border border-neutral-700 bg-neutral-800/60 px-3 py-2 text-neutral-300">
            This is a <b>public demo</b>. Each visitor can ask {demo.questionsPerClient} questions in 24 hours, and
            answering a clarifying question counts as one. Questions are not saved here.
          </p>
        )}

        {schema && schema.tables.length > 0 && (
          <section>
            <h3 className="mb-2 font-medium text-white">What is in this database</h3>
            <ul className="space-y-1.5">
              {schema.tables.map((t) => (
                <li key={t.name}>
                  <span className="font-medium text-neutral-100">{t.name}</span>
                  {t.comment && <span className="text-neutral-500"> · {t.comment}</span>}
                  <div className="text-xs text-neutral-500">{t.columns.map((c) => c.name).join(', ')}</div>
                </li>
              ))}
            </ul>
          </section>
        )}

        {isSample && (
          <section>
            <h3 className="mb-2 font-medium text-white">Try one of these</h3>
            <div className="flex flex-col gap-1.5">
              {SAMPLE_QUESTIONS.map((q) => (
                <button
                  key={q}
                  type="button"
                  onClick={() => onTry(q)}
                  className="rounded-md border border-neutral-800 px-3 py-1.5 text-left text-neutral-200 hover:border-orange-500/60 hover:text-white"
                >
                  {q}
                </button>
              ))}
            </div>
            <p className="mt-2 text-xs text-neutral-500">
              The sample data runs from January 2025 to June 2026. Vague questions like "best customers" get a
              follow-up question instead of a guess.
            </p>
          </section>
        )}

        <section className="space-y-2">
          <h3 className="font-medium text-white">Use it with your own data, privately</h3>
          <ul className="list-disc space-y-1.5 pl-5 text-neutral-400">
            <li>
              QueryMitra is open source and meant to run on your own computer or your company's network. Download it
              from{' '}
              <a href={REPO} target="_blank" rel="noreferrer" className="text-orange-400 underline hover:text-orange-300">
                GitHub
              </a>{' '}
              and follow the README.
            </li>
            <li>
              Connect your own MySQL database with a read-only user. QueryMitra checks the user's permissions and
              refuses to start if it can change data.
            </li>
            <li>
              Your rows never go to the AI model. Only your question and the table structure (names, types,
              comments) are sent.
            </li>
            <li>
              To keep even that inside your network, point it at a model that runs on your own machine, such as
              Ollama, by changing the model address and names in <code className="text-neutral-300">.env</code>.
              Answer quality depends on the model you choose.
            </li>
          </ul>
        </section>

        <div className="flex justify-end">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg bg-orange-500 px-5 py-2 font-semibold text-neutral-950 hover:bg-orange-400"
          >
            Start exploring
          </button>
        </div>
      </div>
    </div>
  )
}
