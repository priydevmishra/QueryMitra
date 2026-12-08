// A clear, honest error message, with the last SQL tried when there is one.
export default function ErrorBox({ message, sql }) {
  return (
    <div className="rounded-md border border-red-200 bg-red-50 p-4 text-sm text-red-900">
      <p>{message}</p>
      {sql && <pre className="mt-2 overflow-x-auto whitespace-pre-wrap text-xs text-red-800">Last SQL tried: {sql}</pre>}
    </div>
  )
}
