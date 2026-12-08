// A clear, honest error message, with the last SQL tried when there is one.
export default function ErrorBox({ message, sql }) {
  return (
    <div className="rounded-lg border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
      <p>{message}</p>
      {sql && (
        <pre className="mt-3 overflow-x-auto whitespace-pre-wrap rounded-lg bg-neutral-950/60 p-3 font-mono text-xs text-rose-200/80">
          Last SQL tried: {sql}
        </pre>
      )}
    </div>
  )
}
