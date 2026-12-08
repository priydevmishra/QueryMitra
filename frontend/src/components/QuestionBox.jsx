import { useState } from 'react'

// The question input. Enter sends; Shift+Enter adds a new line.
export default function QuestionBox({ onAsk, busy }) {
  const [question, setQuestion] = useState('')

  function submit(e) {
    e.preventDefault()
    if (question.trim() && !busy) onAsk(question.trim())
  }

  return (
    <form
      onSubmit={submit}
      className="flex items-end gap-2 rounded-lg border border-neutral-700/70 bg-neutral-900 p-2 focus-within:border-orange-500/60"
    >
      <textarea
        value={question}
        onChange={(e) => setQuestion(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && !e.shiftKey) submit(e)
        }}
        maxLength={1000}
        rows={2}
        placeholder="Which 5 cities had the most revenue last month?"
        className="flex-1 resize-none bg-transparent px-3 py-2 text-neutral-100 placeholder:text-neutral-500 focus:outline-none"
        aria-label="Question"
      />
      <button
        type="submit"
        disabled={busy || !question.trim()}
        className="rounded-lg bg-orange-500 px-5 py-2 text-sm font-semibold text-neutral-950 transition hover:bg-orange-400 disabled:cursor-not-allowed disabled:bg-neutral-700 disabled:text-neutral-400"
      >
        {busy ? 'Working…' : 'Ask'}
      </button>
    </form>
  )
}
