import { downloadCsv } from '../csv.js'

// The rows the query returned. Numbers are right-aligned; NULL is shown in grey.
export default function ResultTable({ result }) {
  const { columns, rows, truncated } = result
  if (rows.length === 0) {
    return <p className="text-sm text-slate-600">The query returned no rows.</p>
  }
  return (
    <div>
      <div className="max-h-[28rem] overflow-auto rounded-md border border-slate-200 bg-white">
        <table className="min-w-full text-sm">
          <thead className="sticky top-0 bg-slate-100">
            <tr>
              {columns.map((c) => (
                <th key={c.name} className={`px-3 py-2 font-semibold ${c.kind === 'NUMBER' ? 'text-right' : 'text-left'}`}>
                  {c.name}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row, r) => (
              <tr key={r} className="border-t border-slate-100">
                {row.map((value, c) => (
                  <td key={c} className={`px-3 py-1.5 ${columns[c].kind === 'NUMBER' ? 'text-right tabular-nums' : ''}`}>
                    {value === null ? <span className="text-slate-400">NULL</span> : String(value)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="mt-1 flex items-center justify-between">
        <p className="text-xs text-slate-500">
          {rows.length} rows{truncated && ' (row limit reached, there may be more)'}
        </p>
        <button
          type="button"
          onClick={() => downloadCsv(columns, rows)}
          className="rounded border border-slate-300 bg-white px-2 py-1 text-xs hover:bg-slate-50"
        >
          Download CSV
        </button>
      </div>
    </div>
  )
}
