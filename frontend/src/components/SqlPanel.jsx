// "Show SQL and assumptions": what actually ran, and the choices the model made.
export default function SqlPanel({ sql, assumptions }) {
  return (
    <details className="group rounded-lg border border-neutral-800 bg-neutral-900/60 px-4 py-3">
      <summary className="cursor-pointer text-sm text-neutral-300 hover:text-white">Show SQL and assumptions</summary>
      <pre className="mt-3 overflow-x-auto whitespace-pre-wrap rounded-lg bg-neutral-950 p-3 font-mono text-xs text-orange-200/80">{sql}</pre>
      {assumptions.length > 0 ? (
        <ul className="mt-3 list-disc space-y-1 pl-5 text-sm text-neutral-400">
          {assumptions.map((a, i) => <li key={i}>{a}</li>)}
        </ul>
      ) : (
        <p className="mt-3 text-sm text-neutral-500">No assumptions were needed.</p>
      )}
    </details>
  )
}
