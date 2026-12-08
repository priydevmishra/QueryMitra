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
    return <div className="text-xs text-slate-500">Connecting…</div>
  }
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-400">
      <span className="flex items-center gap-2">
        <span className="h-1.5 w-1.5 rounded-full bg-emerald-400 shadow-[0_0_6px] shadow-emerald-400" aria-hidden="true" />
        <span className="font-medium text-slate-200">{status.database}</span>
        <span>on {status.host}:{status.port}</span>
      </span>
      <span className="text-slate-600">·</span>
      <span>{status.user} (read-only)</span>
      <span className="text-slate-600">·</span>
      <span>{status.tableCount} tables</span>
      <span className="text-slate-600">·</span>
      <span className={status.tlsWarning ? 'text-amber-300/80' : ''} title={status.tlsWarning ? 'The certificate is not checked. Fine only for a database on this computer.' : ''}>
        TLS {status.sslMode}
        {status.tlsWarning && ' (local only)'}
      </span>
    </div>
  )
}
