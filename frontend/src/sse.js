// Reads a Server-Sent Events stream from a POST request.
// (The browser's EventSource only supports GET, and our question goes in a POST body.)

import { apiHeaders, apiUrl } from './api.js'

/** Turns one SSE block ("event: step\ndata: {...}") into { name, data }. */
export function parseEvent(block) {
  let name = 'message'
  const dataLines = []
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) name = line.slice(6).trim()
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).replace(/^ /, ''))
  }
  if (dataLines.length === 0) return null
  return { name, data: JSON.parse(dataLines.join('\n')) }
}

/** POSTs JSON to an API path and calls onEvent for every event in the response stream. */
export async function postEvents(path, body, onEvent, signal) {
  const response = await fetch(apiUrl(path), {
    method: 'POST',
    headers: apiHeaders({ 'Content-Type': 'application/json', Accept: 'text/event-stream' }),
    body: JSON.stringify(body),
    signal,
  })
  if (!response.ok) {
    let message = `Request failed (HTTP ${response.status})`
    try {
      const error = await response.json()
      if (error.message) message = error.message
    } catch {
      // not JSON, keep the generic message
    }
    throw new Error(message)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  for (;;) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
    let end
    while ((end = buffer.indexOf('\n\n')) >= 0) {
      const event = parseEvent(buffer.slice(0, end))
      buffer = buffer.slice(end + 2)
      if (event) onEvent(event)
    }
  }
}
