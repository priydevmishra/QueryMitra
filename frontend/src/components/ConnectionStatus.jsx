// Which database we're connected to, and a warning when TLS doesn't check certificates.
export default function ConnectionStatus({ status, error }) {
  if (error) {
    return (
      <div className="rounded-lg border border-rose-500/30 bg-rose-500/10 px-4 py-2 text-sm text-rose-200">
        Not connected: {error}
      </div>
    )
  }
  if (!status) {
    return <div className="text-xs text-neutral-500">Connecting…</div>
  }
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-neutral-400">
      <span className="flex items-center gap-2">
        <span className="h-1.5 w-1.5 rounded-full bg-orange-500" aria-hidden="true" />
        <span className="font-medium text-neutral-200">{status.database}</span>
        {/* The public demo hides where the database is. */}
        {status.host && (
          <span>
            on {status.host}:{status.port}
          </span>
        )}
      </span>
      <span className="text-neutral-600">·</span>
      <span>{status.user ? `${status.user} (read-only)` : 'read-only user'}</span>
      <span className="text-neutral-600">·</span>
      <span>{status.tableCount} tables</span>
      <span className="text-neutral-600">·</span>
      <span className={status.tlsWarning ? 'text-amber-300/80' : ''} title={status.tlsWarning ? 'The certificate is not checked. Fine only for a database on this computer.' : ''}>
        TLS {status.sslMode}
        {status.tlsWarning && ' (local only)'}
      </span>
    </div>
  )
}
