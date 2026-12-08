// "Show SQL and assumptions": what actually ran, and the choices the model made.
export default function SqlPanel({ sql, assumptions }) {
  return (
    <details className="rounded-md border border-slate-200 bg-white px-4 py-2">
      <summary className="cursor-pointer text-sm font-medium text-slate-700">Show SQL and assumptions</summary>
      <pre className="mt-2 overflow-x-auto whitespace-pre-wrap rounded bg-slate-900 p-3 text-xs text-slate-100">{sql}</pre>
      {assumptions.length > 0 ? (
        <ul className="mt-2 list-disc pl-5 text-sm text-slate-700">
          {assumptions.map((a, i) => <li key={i}>{a}</li>)}
        </ul>
      ) : (
        <p className="mt-2 text-sm text-slate-500">No assumptions were needed.</p>
      )}
    </details>
  )
}
