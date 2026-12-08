import { useEffect, useRef, useState } from 'react'
import embed from 'vega-embed'
import { blockingLoader, withData } from '../chart.js'

// Our own chart colours for the dark page. This comes from the app, not from the model,
// so it doesn't go through the spec check.
const DARK_CHART = {
  background: 'transparent',
  font: 'ui-sans-serif, system-ui, sans-serif',
  view: { stroke: 'transparent' },
  axis: {
    domainColor: '#404040',
    gridColor: '#262626',
    tickColor: '#404040',
    labelColor: '#a3a3a3',
    titleColor: '#d4d4d4',
    titleFontWeight: 500,
  },
  legend: { labelColor: '#a3a3a3', titleColor: '#d4d4d4' },
  title: { color: '#e5e5e5', fontWeight: 500 },
  range: { category: ['#f97316', '#d4d4d4', '#fdba74', '#737373', '#c2410c', '#a3a3a3', '#fed7aa', '#525252'] },
  mark: { color: '#f97316' },
  bar: { cornerRadiusEnd: 2 },
  line: { strokeWidth: 2 },
}

// Shows what the Chart Agent chose: a chart, one big number, or nothing (the table is enough).
export default function ChartView({ chart, result }) {
  if (chart.kind === 'NUMBER') return <BigNumber result={result} reason={chart.reason} />
  if (chart.kind !== 'CHART' || !chart.spec) return null
  return <VegaChart chart={chart} result={result} />
}

function BigNumber({ result, reason }) {
  const value = result.rows[0]?.[0]
  return (
    <div className="rounded-lg border border-neutral-800 bg-neutral-900/60 px-5 py-4">
      <p className="text-xs uppercase tracking-wide text-neutral-500">{result.columns[0]?.name}</p>
      <p className="mt-1 text-4xl font-semibold tabular-nums text-white">
        {value === null || value === undefined ? 'NULL' : String(value)}
      </p>
      {reason && <p className="mt-1 text-xs text-neutral-500">{reason}</p>}
    </div>
  )
}

function VegaChart({ chart, result }) {
  const box = useRef(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    let view = null
    let cancelled = false
    setError(null)
    embed(box.current, withData(chart.spec, result.columns, result.rows), {
      actions: false, // no "open in editor" links that send the data elsewhere
      loader: blockingLoader,
      renderer: 'svg',
      config: DARK_CHART,
    })
      .then((r) => {
        if (cancelled) r.finalize()
        else view = r
      })
      .catch((e) => setError(e.message))
    return () => {
      cancelled = true
      if (view) view.finalize()
    }
  }, [chart, result])

  return (
    <div className="space-y-2">
      <div className="rounded-lg border border-neutral-800 bg-neutral-900/60 p-4">
        {error ? (
          <p className="text-sm text-rose-300">The chart could not be drawn: {error}</p>
        ) : (
          <div ref={box} className="w-full" />
        )}
      </div>
      <details className="rounded-lg border border-neutral-800 bg-neutral-900/60 px-4 py-3">
        <summary className="cursor-pointer text-sm text-neutral-300 hover:text-white">Show chart spec</summary>
        {chart.reason && <p className="mt-3 text-sm text-neutral-400">{chart.reason}</p>}
        <pre className="mt-3 overflow-x-auto rounded-lg bg-neutral-950 p-3 font-mono text-xs text-neutral-300">
          {JSON.stringify(chart.spec, null, 2)}
        </pre>
      </details>
    </div>
  )
}
