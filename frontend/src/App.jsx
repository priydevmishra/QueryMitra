import { useEffect, useState } from 'react'
import { postEvents } from './sse.js'
import { getJson } from './api.js'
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
import WelcomeDialog from './components/WelcomeDialog.jsx'

const WELCOME_SEEN = 'querymitra.welcomeSeen'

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
  const [schema, setSchema] = useState(null)
  // Public demo: { enabled, questionsPerClient, remaining }. On your own computer enabled is false.
  const [demo, setDemo] = useState(null)
  // The welcome dialog opens on the first visit only; the browser remembers that it was seen.
  const [showWelcome, setShowWelcome] = useState(() => localStorage.getItem(WELCOME_SEEN) !== '1')

  useEffect(() => {
    getJson('/api/status')
      .then(setStatus)
      .catch((e) => setStatusError(e.message))
    getJson('/api/schema')
      .then(setSchema)
      .catch(() => setSchema(null))
    getJson('/api/glossary')
      .then(setGlossary)
      .catch(() => setGlossary(null))
    loadHistory()
    loadDemo()
  }, [])

  function loadHistory() {
    getJson('/api/history')
      .then(setHistory)
      .catch(() => setHistory([]))
  }

  function loadDemo() {
    getJson('/api/demo')
      .then(setDemo)
      .catch(() => setDemo(null))
  }

  function closeWelcome() {
    localStorage.setItem(WELCOME_SEEN, '1')
    setShowWelcome(false)
  }

  // A step event either finishes the running step with the same id, or adds a new line.
  // We note when each step started and ended, for the live timer.
  function addStep(step) {
    setSteps((prev) => {
      const last = prev[prev.length - 1]
      const at = Date.now()
      if (last && last.id === step.id && last.status === 'running') {
        const ended = step.status === 'running' ? null : at
        return [...prev.slice(0, -1), { ...step, startedAt: last.startedAt, endedAt: ended }]
      }
      return [...prev, { ...step, startedAt: at, endedAt: step.status === 'running' ? null : at }]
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
      if (demo?.enabled) loadDemo() // one question fewer left
    }
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6 px-4 py-10">
      <header className="space-y-3">
        <div className="flex items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-semibold tracking-tight text-white">
              Query<span className="text-orange-500">Mitra</span>
            </h1>
            <p className="text-sm text-neutral-400">Ask your MySQL database in plain English.</p>
          </div>
          <button type="button" onClick={() => setShowWelcome(true)} className="text-xs text-neutral-500 hover:text-orange-400">
            About
          </button>
        </div>
        <ConnectionStatus status={status} error={statusError} />
        {demo?.enabled && (
          <p className="text-xs text-neutral-500">
            Public demo on sample data:{' '}
            <span className={demo.remaining === 0 ? 'text-orange-400' : 'text-neutral-300'}>
              {demo.remaining} of {demo.questionsPerClient} questions left
            </span>{' '}
            for the next 24 hours.
          </p>
        )}
      </header>

      <QuestionBox onAsk={ask} busy={busy} />

      {steps.length > 0 && (
        <section className="rounded-lg border border-neutral-800 bg-neutral-900/60 p-5">
          <AgentSteps steps={steps} />
        </section>
      )}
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
        <section className="space-y-4">
          {chart && <ChartView chart={chart} result={answer.result} />}
          <ResultTable result={answer.result} />
          <SqlPanel sql={answer.sql} assumptions={answer.assumptions} />
        </section>
      )}

      <footer className="space-y-3 border-t border-neutral-800 pt-6">
        <GlossaryPanel glossary={glossary} />
        {/* The public demo keeps no history, so visitors never see each other's questions. */}
        {!demo?.enabled && <HistoryPanel entries={history} busy={busy} onAskAgain={ask} />}
      </footer>

      {showWelcome && status && (
        <WelcomeDialog
          status={status}
          schema={schema}
          demo={demo}
          onClose={closeWelcome}
          onTry={(question) => {
            closeWelcome()
            ask(question)
          }}
        />
      )}
    </div>
  )
}
