import { useState } from 'react'

// When the question could mean different things, the server asks. One button per meaning,
// plus a free-text box for anything else. Nothing has run against the database yet.
export default function ClarifyButtons({ clarification, onAnswer, busy }) {
  const [text, setText] = useState('')
  const { clarifyQuestion, options } = clarification

  function sendText(e) {
    e.preventDefault()
    if (text.trim() && !busy) onAnswer(text.trim())
  }

  return (
    <div className="space-y-4 rounded-lg border border-orange-500/30 bg-orange-500/5 p-5">
      <p className="font-medium text-orange-200">{clarifyQuestion}</p>
      <div className="grid gap-2 sm:grid-cols-2">
        {options.map((option) => (
          <button
            key={option.label}
            type="button"
            disabled={busy}
            onClick={() => onAnswer(`${option.label}: ${option.meaning}`)}
            className="rounded-lg border border-neutral-700 bg-neutral-900 px-3 py-2 text-left text-sm transition hover:border-orange-400/60 hover:bg-neutral-800 disabled:opacity-50"
          >
            <span className="block font-medium text-neutral-100">{option.label}</span>
            <span className="block text-xs text-neutral-400">{option.meaning}</span>
          </button>
        ))}
      </div>
      <form onSubmit={sendText} className="flex gap-2">
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          maxLength={300}
          placeholder="Or say what you mean in your own words"
          className="flex-1 rounded-lg border border-neutral-700 bg-neutral-900 px-3 py-1.5 text-sm text-neutral-100 placeholder:text-neutral-500 focus:border-orange-500/60 focus:outline-none"
          aria-label="Your own answer"
        />
        <button
          type="submit"
          disabled={busy || !text.trim()}
          className="rounded-lg bg-orange-500 px-4 py-1.5 text-sm font-semibold text-neutral-950 hover:bg-orange-400 disabled:bg-neutral-700 disabled:text-neutral-400"
        >
          Answer
        </button>
      </form>
    </div>
  )
}
