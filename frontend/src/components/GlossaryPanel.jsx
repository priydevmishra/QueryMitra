// The business terms from the glossary file (QM_GLOSSARY_FILE), so you can see what "revenue" means here.
export default function GlossaryPanel({ glossary }) {
  if (!glossary || glossary.terms.length === 0) return null
  return (
    <details className="rounded-md border border-slate-200 bg-white px-4 py-2">
      <summary className="cursor-pointer text-sm font-medium text-slate-700">Glossary ({glossary.terms.length} terms)</summary>
      <dl className="mt-2 space-y-1 text-sm">
        {glossary.terms.map((t) => (
          <div key={t.name}>
            <dt className="inline font-medium text-slate-800">{t.name}: </dt>
            <dd className="inline text-slate-600">{t.definition}</dd>
          </div>
        ))}
      </dl>
    </details>
  )
}
