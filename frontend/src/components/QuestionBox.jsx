import { useState } from 'react'

// The question input. Enter sends; Shift+Enter adds a new line.
export default function QuestionBox({ onAsk, busy }) {
  const [question, setQuestion] = useState('')

  function submit(e) {
    e.preventDefault()
    if (question.trim() && !busy) onAsk(question.trim())
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-2 sm:flex-row">
      <textarea
        value={question}
        onChange={(e) => setQuestion(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && !e.shiftKey) submit(e)
        }}
        maxLength={1000}
        rows={2}
        placeholder="Ask a question, e.g. Which 5 cities had the most revenue last month?"
        className="flex-1 resize-none rounded-md border border-slate-300 bg-white px-3 py-2 focus:border-indigo-500 focus:outline-none"
        aria-label="Question"
      />
      <button
        type="submit"
        disabled={busy || !question.trim()}
        className="rounded-md bg-indigo-600 px-5 py-2 font-medium text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
      >
        {busy ? 'Working...' : 'Ask'}
      </button>
    </form>
  )
}
