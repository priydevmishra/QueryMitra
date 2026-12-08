import { useEffect, useRef, useState } from 'react'
import embed from 'vega-embed'
import { blockingLoader, withData } from '../chart.js'

// Shows what the Chart Agent chose: a chart, one big number, or nothing (the table is enough).
export default function ChartView({ chart, result }) {
  if (chart.kind === 'NUMBER') return <BigNumber result={result} reason={chart.reason} />
  if (chart.kind !== 'CHART' || !chart.spec) {
    return chart.reason ? <p className="text-sm text-slate-500">No chart: {chart.reason}</p> : null
  }
  return <VegaChart chart={chart} result={result} />
}

function BigNumber({ result, reason }) {
  const value = result.rows[0]?.[0]
  return (
    <div className="rounded-md border border-slate-200 bg-white px-4 py-3">
      <p className="text-xs uppercase tracking-wide text-slate-500">{result.columns[0]?.name}</p>
      <p className="text-4xl font-bold tabular-nums">{value === null || value === undefined ? 'NULL' : String(value)}</p>
      {reason && <p className="mt-1 text-xs text-slate-500">{reason}</p>}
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
      <div className="rounded-md border border-slate-200 bg-white p-3">
        {error ? <p className="text-sm text-red-700">The chart could not be drawn: {error}</p> : <div ref={box} className="w-full" />}
      </div>
      <details className="rounded-md border border-slate-200 bg-white px-4 py-2">
        <summary className="cursor-pointer text-sm font-medium text-slate-700">Show chart spec</summary>
        {chart.reason && <p className="mt-2 text-sm text-slate-600">{chart.reason}</p>}
        <pre className="mt-2 overflow-x-auto rounded bg-slate-900 p-3 text-xs text-slate-100">
          {JSON.stringify(chart.spec, null, 2)}
        </pre>
      </details>
    </div>
  )
}
