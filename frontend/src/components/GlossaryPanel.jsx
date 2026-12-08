// The business terms from the glossary file (QM_GLOSSARY_FILE), so you can see what "revenue" means here.
export default function GlossaryPanel({ glossary }) {
  if (!glossary || glossary.terms.length === 0) return null
  return (
    <details className="rounded-lg border border-neutral-800 bg-neutral-900/40 px-4 py-3">
      <summary className="cursor-pointer text-sm text-neutral-400 hover:text-neutral-200">
        Glossary · {glossary.terms.length} terms
      </summary>
      <dl className="mt-3 space-y-2 text-sm">
        {glossary.terms.map((t) => (
          <div key={t.name}>
            <dt className="font-medium text-neutral-200">{t.name}</dt>
            <dd className="text-neutral-400">{t.definition}</dd>
          </div>
        ))}
      </dl>
    </details>
  )
}
