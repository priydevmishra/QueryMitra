// Past questions, newest first, from GET /api/history. Only the question, SQL and outcome are saved,
// never the rows, so "Ask again" runs the question again against the database.
const OUTCOME = {
  ANSWERED: { label: 'Answered', className: 'text-green-700' },
  NEEDS_CLARIFICATION: { label: 'Needed a clarification', className: 'text-amber-700' },
  FAILED: { label: 'Failed', className: 'text-red-700' },
}

export default function HistoryPanel({ entries, busy, onAskAgain }) {
  return (
    <details className="rounded-md border border-slate-200 bg-white px-4 py-2">
      <summary className="cursor-pointer text-sm font-medium text-slate-700">History ({entries.length})</summary>
      {entries.length === 0 ? (
        <p className="mt-2 text-sm text-slate-500">No questions yet.</p>
      ) : (
        <ul className="mt-2 divide-y divide-slate-100">
          {entries.map((e) => {
            const outcome = OUTCOME[e.outcome] ?? { label: e.outcome, className: '' }
            return (
              <li key={e.id} className="flex items-start justify-between gap-3 py-2 text-sm">
                <div className="min-w-0">
                  <p className="font-medium text-slate-800">{e.question}</p>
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
                      <summary className="cursor-pointer text-xs text-slate-500">SQL</summary>
                      <pre className="mt-1 overflow-x-auto whitespace-pre-wrap rounded bg-slate-900 p-2 text-xs text-slate-100">{e.sql}</pre>
                    </details>
                  )}
                </div>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => onAskAgain(e.question, e.clarifications)}
                  className="shrink-0 rounded border border-slate-300 px-2 py-1 text-xs hover:bg-slate-50 disabled:opacity-50"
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
