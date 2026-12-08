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
    <div className="space-y-3 rounded-md border border-indigo-200 bg-indigo-50 p-4">
      <p className="font-medium text-indigo-900">{clarifyQuestion}</p>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => (
          <button
            key={option.label}
            type="button"
            disabled={busy}
            onClick={() => onAnswer(`${option.label}: ${option.meaning}`)}
            className="rounded-md border border-indigo-300 bg-white px-3 py-2 text-left text-sm hover:bg-indigo-100 disabled:opacity-50"
          >
            <span className="block font-medium text-indigo-900">{option.label}</span>
            <span className="block text-slate-600">{option.meaning}</span>
          </button>
        ))}
      </div>
      <form onSubmit={sendText} className="flex gap-2">
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          maxLength={300}
          placeholder="Or say what you mean in your own words"
          className="flex-1 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm"
          aria-label="Your own answer"
        />
        <button
          type="submit"
          disabled={busy || !text.trim()}
          className="rounded-md bg-indigo-600 px-4 py-1.5 text-sm font-medium text-white disabled:opacity-50"
        >
          Answer
        </button>
      </form>
    </div>
  )
}
