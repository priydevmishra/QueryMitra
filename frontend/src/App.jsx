import { useEffect, useState } from 'react'
import { postEvents } from './sse.js'
import ConnectionStatus from './components/ConnectionStatus.jsx'
import QuestionBox from './components/QuestionBox.jsx'
import AgentSteps from './components/AgentSteps.jsx'
import ResultTable from './components/ResultTable.jsx'
import SqlPanel from './components/SqlPanel.jsx'
import ErrorBox from './components/ErrorBox.jsx'
import ClarifyButtons from './components/ClarifyButtons.jsx'
import ChartView from './components/ChartView.jsx'
import HistoryPanel from './components/HistoryPanel.jsx'
import GlossaryPanel from './components/GlossaryPanel.jsx'

export default function App() {
  const [status, setStatus] = useState(null)
  const [statusError, setStatusError] = useState(null)
  const [busy, setBusy] = useState(false)
  const [steps, setSteps] = useState([])
  const [answer, setAnswer] = useState(null) // the "result" event
  const [failure, setFailure] = useState(null) // the "failure" event, or a network error
  const [clarification, setClarification] = useState(null) // the "clarification" event
  const [chart, setChart] = useState(null) // the "chart" event, comes after the result
  // The question being answered and the clarifications given so far. The server keeps no state,
  // so we send both again with every answer.
  const [current, setCurrent] = useState({ question: '', clarifications: [] })
  const [history, setHistory] = useState([])
  const [glossary, setGlossary] = useState(null)

  useEffect(() => {
    fetch('/api/status')
      .then((r) => (r.ok ? r.json() : Promise.reject(new Error(`HTTP ${r.status}`))))
      .then(setStatus)
      .catch((e) => setStatusError(e.message))
    fetch('/api/glossary')
      .then((r) => (r.ok ? r.json() : null))
      .then(setGlossary)
      .catch(() => setGlossary(null))
    loadHistory()
  }, [])

  function loadHistory() {
    fetch('/api/history')
      .then((r) => (r.ok ? r.json() : []))
      .then(setHistory)
      .catch(() => setHistory([]))
  }

  // A step event either updates the running step with the same id, or adds a new line.
  function addStep(step) {
    setSteps((prev) => {
      const last = prev[prev.length - 1]
      if (last && last.id === step.id && last.status === 'running') return [...prev.slice(0, -1), step]
      return [...prev, step]
    })
  }

  async function ask(question, clarifications = []) {
    setBusy(true)
    setSteps([])
    setAnswer(null)
    setFailure(null)
    setClarification(null)
    setChart(null)
    setCurrent({ question, clarifications })
    try {
      await postEvents('/api/ask', { question, clarifications }, ({ name, data }) => {
        if (name === 'step') addStep(data)
        else if (name === 'result') setAnswer(data)
        else if (name === 'chart') setChart(data)
        else if (name === 'clarification') setClarification(data)
        else if (name === 'failure') setFailure(data)
      })
    } catch (e) {
      setFailure({ message: `Could not reach QueryMitra: ${e.message}` })
    } finally {
      setBusy(false)
      loadHistory() // the server saved this question; show it in the list
    }
  }

  return (
    <div className="mx-auto max-w-5xl space-y-5 px-4 py-6">
      <header className="space-y-2">
        <h1 className="text-2xl font-bold">QueryMitra</h1>
        <ConnectionStatus status={status} error={statusError} />
      </header>

      <QuestionBox onAsk={ask} busy={busy} />
      <GlossaryPanel glossary={glossary} />
      <AgentSteps steps={steps} />
      {clarification && (
        <ClarifyButtons
          clarification={clarification}
          busy={busy}
          onAnswer={(answer) =>
            ask(current.question, [...current.clarifications, { question: clarification.clarifyQuestion, answer }])
          }
        />
      )}
      {failure && <ErrorBox message={failure.message} sql={failure.lastSql} />}
      {answer && (
        <section className="space-y-3">
          {chart && <ChartView chart={chart} result={answer.result} />}
          <ResultTable result={answer.result} />
          <SqlPanel sql={answer.sql} assumptions={answer.assumptions} />
        </section>
      )}
      <HistoryPanel entries={history} busy={busy} onAskAgain={ask} />
    </div>
  )
}
