// Helpers for the chart. The server sends a checked Vega-Lite spec with no data in it.
// The rows never left this computer for the model, so we add them here, in the browser.

// Turns rows like [["Pune", 120]] into objects like [{ city: "Pune", revenue: 120 }].
export function toValues(columns, rows) {
  return rows.map((row) => Object.fromEntries(columns.map((c, i) => [c.name, row[i]])))
}

// The spec we give to vega-embed: the checked spec plus the data and a width that fits the page.
export function withData(spec, columns, rows) {
  return { ...spec, data: { values: toValues(columns, rows) }, width: 'container', autosize: { type: 'fit', contains: 'padding' } }
}

// A loader that refuses every file or URL. The server already blocks URLs in the spec;
// this is a second lock, so the chart can never fetch anything.
export const blockingLoader = {
  load: () => Promise.reject(new Error('Loading files or URLs is disabled')),
  sanitize: () => Promise.reject(new Error('Loading files or URLs is disabled')),
  http: () => Promise.reject(new Error('Loading files or URLs is disabled')),
  file: () => Promise.reject(new Error('Loading files or URLs is disabled')),
}
