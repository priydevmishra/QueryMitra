import { downloadCsv } from '../csv.js'

// The rows the query returned. Numbers are right-aligned; NULL is shown dimmed.
export default function ResultTable({ result }) {
  const { columns, rows, truncated } = result
  if (rows.length === 0) {
    return <p className="text-sm text-neutral-400">The query returned no rows.</p>
  }
  return (
    <div className="rounded-lg border border-neutral-800 bg-neutral-900/60">
      <div className="max-h-[28rem] overflow-auto">
        <table className="min-w-full text-sm">
          <thead className="sticky top-0 bg-neutral-900">
            <tr className="border-b border-neutral-800">
              {columns.map((c) => (
                <th
                  key={c.name}
                  className={`px-4 py-2.5 text-xs font-medium uppercase tracking-wide text-neutral-400 ${c.kind === 'NUMBER' ? 'text-right' : 'text-left'}`}
                >
                  {c.name}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row, r) => (
              <tr key={r} className="border-t border-neutral-800/60 hover:bg-neutral-800/40">
                {row.map((value, c) => (
                  <td
                    key={c}
                    className={`px-4 py-2 text-neutral-200 ${columns[c].kind === 'NUMBER' ? 'text-right tabular-nums' : ''}`}
                  >
                    {value === null ? <span className="text-neutral-600">NULL</span> : String(value)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="flex items-center justify-between border-t border-neutral-800 px-4 py-2">
        <p className="text-xs text-neutral-500">
          {rows.length} rows{truncated && ' (row limit reached, there may be more)'}
        </p>
        <button
          type="button"
          onClick={() => downloadCsv(columns, rows)}
          className="rounded-md border border-neutral-700 px-2.5 py-1 text-xs text-neutral-300 hover:border-neutral-500 hover:text-white"
        >
          Download CSV
        </button>
      </div>
    </div>
  )
}
