// "Show SQL and assumptions": what actually ran, and the choices the model made.
export default function SqlPanel({ sql, assumptions }) {
  return (
    <details className="group rounded-xl border border-slate-800 bg-slate-900/60 px-4 py-3">
      <summary className="cursor-pointer text-sm text-slate-300 hover:text-white">Show SQL and assumptions</summary>
      <pre className="mt-3 overflow-x-auto whitespace-pre-wrap rounded-lg bg-slate-950 p-3 font-mono text-xs text-emerald-200/90">{sql}</pre>
      {assumptions.length > 0 ? (
        <ul className="mt-3 list-disc space-y-1 pl-5 text-sm text-slate-400">
          {assumptions.map((a, i) => <li key={i}>{a}</li>)}
        </ul>
      ) : (
        <p className="mt-3 text-sm text-slate-500">No assumptions were needed.</p>
      )}
    </details>
  )
}
