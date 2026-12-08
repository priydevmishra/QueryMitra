// Live list of what the server is doing: reading schema, writing SQL, checking it, running it.
const ICONS = { running: '...', done: 'OK', failed: 'X' }
const COLORS = { running: 'text-slate-500', done: 'text-green-700', failed: 'text-red-700' }

export default function AgentSteps({ steps }) {
  if (steps.length === 0) return null
  return (
    <ol className="space-y-1 text-sm">
      {steps.map((step, i) => (
        <li key={i} className="flex gap-3">
          <span className={`w-8 shrink-0 font-mono text-xs leading-5 ${COLORS[step.status]}`}>{ICONS[step.status]}</span>
          <span className="min-w-0">
            <span className="font-medium">{step.label}</span>
            {step.detail && <span className="block truncate text-slate-500" title={step.detail}>{step.detail}</span>}
          </span>
        </li>
      ))}
    </ol>
  )
}
