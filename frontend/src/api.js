// Where the API lives, and the headers every call sends.
//
// On your own computer the UI and the API share one address, so the base URL is empty.
// When the UI is deployed on its own (for example on Vercel), set VITE_API_BASE_URL at build time
// to the API's address, like https://querymitra-api.onrender.com

const BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '')
const DEVICE_KEY = 'querymitra.deviceId'

/** The full URL of an API path like /api/status. */
export function apiUrl(path, base = BASE) {
  return base + path
}

/**
 * A random id this browser keeps, so the public demo can count questions per browser.
 * It identifies nothing about you; clearing site data makes a new one.
 */
export function deviceId(storage = localStorage) {
  let id = storage.getItem(DEVICE_KEY)
  if (!id) {
    id = crypto.randomUUID()
    storage.setItem(DEVICE_KEY, id)
  }
  return id
}

/** Headers for every API call, plus any extra ones. */
export function apiHeaders(extra = {}) {
  return { 'X-QM-Device': deviceId(), ...extra }
}

/** GET an API path and return its JSON, or null when it fails. */
export async function getJson(path) {
  const response = await fetch(apiUrl(path), { headers: apiHeaders() })
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
  return response.json()
}
