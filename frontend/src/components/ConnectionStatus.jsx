// Top bar: which database we're connected to, and a warning when TLS doesn't check certificates.
export default function ConnectionStatus({ status, error }) {
  if (error) {
    return <div className="rounded-md bg-red-50 px-4 py-2 text-sm text-red-800">Not connected: {error}</div>
  }
  if (!status) {
    return <div className="text-sm text-slate-500">Connecting...</div>
  }
  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-600">
      <span className="flex items-center gap-2">
        <span className="h-2 w-2 rounded-full bg-green-500" aria-hidden="true" />
        Connected to <b className="text-slate-800">{status.database}</b> on {status.host}:{status.port}
      </span>
      <span>as {status.user} (read-only)</span>
      <span>{status.tableCount} tables</span>
      <span className={status.tlsWarning ? 'text-amber-700' : ''}>
        TLS: {status.sslMode}
        {status.tlsWarning && ' (certificate not checked, fine only for a local database)'}
      </span>
    </div>
  )
}
