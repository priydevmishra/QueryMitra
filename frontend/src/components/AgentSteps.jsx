import { useEffect, useState } from 'react'

// Live list of what the server is doing. Each step shows who does it (an AI agent, Java or MySQL),
// a moving indicator while it runs, and how long it took.
const WHO = {
  schema: { name: 'Schema', ai: false },
  write: { name: 'SQL Writer', ai: true },
  validate: { name: 'Validator', ai: false },
  verify: { name: 'Verifier', ai: true },
  run: { name: 'MySQL', ai: false },
  chart: { name: 'Chart Agent', ai: true },
}

export default function AgentSteps({ steps }) {
  const now = useNow(steps.some((s) => s.status === 'running'))
  if (steps.length === 0) return null
  return (
    <ol className="relative space-y-3 border-l border-neutral-700/70 pl-6">
      {steps.map((step, i) => {
        const who = WHO[step.id] ?? { name: step.id, ai: false }
        const seconds = step.startedAt ? Math.max(0, Math.round(((step.endedAt ?? now) - step.startedAt) / 1000)) : null
        return (
          <li key={i} className="relative">
            <StatusDot status={step.status} />
            <div className="flex flex-wrap items-baseline gap-x-2">
              <span className={`text-sm font-medium ${step.status === 'failed' ? 'text-rose-300' : 'text-neutral-100'}`}>
                {step.label}
              </span>
              <span className={`text-xs ${who.ai ? 'text-orange-400/90' : 'text-neutral-500'}`}>
                {who.ai ? `${who.name} (AI)` : who.name}
              </span>
              {seconds !== null && (seconds > 0 || step.status === 'running') && (
                <span className="text-xs tabular-nums text-neutral-500">{seconds}s</span>
              )}
            </div>
            {step.status === 'running' && who.ai && (
              <p className="mt-0.5 animate-pulse text-xs text-neutral-400">thinking…</p>
            )}
            {step.detail && (
              <p
                className={`mt-0.5 truncate text-xs ${step.status === 'failed' ? 'text-rose-300/80' : 'text-neutral-400'}`}
                title={step.detail}
              >
                {step.detail}
              </p>
            )}
          </li>
        )
      })}
    </ol>
  )
}

function StatusDot({ status }) {
  const base = 'absolute -left-[31px] top-0.5 flex h-4 w-4 items-center justify-center rounded-full ring-4 ring-neutral-900'
  if (status === 'running') {
    return (
      <span className={`${base} bg-neutral-900`}>
        <span className="h-4 w-4 animate-spin rounded-full border-2 border-orange-400 border-t-transparent" />
      </span>
    )
  }
  if (status === 'failed') {
    return <span className={`${base} bg-rose-500 text-[10px] font-bold text-neutral-900`}>✕</span>
  }
  return <span className={`${base} bg-orange-500 text-[10px] font-bold text-neutral-900`}>✓</span>
}

// The current time, updated every second while something is running (for the live timer).
function useNow(active) {
  const [now, setNow] = useState(Date.now())
  useEffect(() => {
    if (!active) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [active])
  return now
}
