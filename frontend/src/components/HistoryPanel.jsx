// Past questions, newest first, from GET /api/history. Only the question, SQL and outcome are saved,
// never the rows, so "Ask again" runs the question again against the database.
const OUTCOME = {
  ANSWERED: { label: 'Answered', className: 'text-emerald-400' },
  NEEDS_CLARIFICATION: { label: 'Needed a clarification', className: 'text-amber-300' },
  FAILED: { label: 'Failed', className: 'text-rose-400' },
}

export default function HistoryPanel({ entries, busy, onAskAgain }) {
  return (
    <details className="rounded-xl border border-slate-800 bg-slate-900/40 px-4 py-3">
      <summary className="cursor-pointer text-sm text-slate-400 hover:text-slate-200">History · {entries.length}</summary>
      {entries.length === 0 ? (
        <p className="mt-3 text-sm text-slate-500">No questions yet.</p>
      ) : (
        <ul className="mt-3 divide-y divide-slate-800">
          {entries.map((e) => {
            const outcome = OUTCOME[e.outcome] ?? { label: e.outcome, className: '' }
            return (
              <li key={e.id} className="flex items-start justify-between gap-3 py-2.5 text-sm">
                <div className="min-w-0">
                  <p className="text-slate-200">{e.question}</p>
                  {e.clarifications.map((c, i) => (
                    <p key={i} className="text-xs text-slate-500">
                      {c.question} → {c.answer}
                    </p>
                  ))}
                  <p className="text-xs text-slate-500">
                    {new Date(e.askedAt).toLocaleString()} ·{' '}
                    <span className={outcome.className}>{outcome.label}</span>
                    {e.rowCount !== null && ` · ${e.rowCount} rows`}
                  </p>
                  {e.sql && (
                    <details className="mt-1">
                      <summary className="cursor-pointer text-xs text-slate-500 hover:text-slate-300">SQL</summary>
                      <pre className="mt-1 overflow-x-auto whitespace-pre-wrap rounded-lg bg-slate-950 p-2 font-mono text-xs text-emerald-200/90">{e.sql}</pre>
                    </details>
                  )}
                </div>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => onAskAgain(e.question, e.clarifications)}
                  className="shrink-0 rounded-md border border-slate-700 px-2.5 py-1 text-xs text-slate-300 hover:border-slate-500 hover:text-white disabled:opacity-50"
                >
                  Ask again
                </button>
              </li>
            )
          })}
        </ul>
      )}
    </details>
  )
}
