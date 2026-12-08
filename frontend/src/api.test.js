import { describe, expect, it } from 'vitest'
import { apiUrl, deviceId } from './api.js'

function memoryStorage() {
  const data = {}
  return {
    getItem: (k) => (k in data ? data[k] : null),
    setItem: (k, v) => {
      data[k] = String(v)
    },
  }
}

describe('apiUrl', () => {
  it('uses the same address when no base is set', () => {
    expect(apiUrl('/api/status', '')).toBe('/api/status')
  })

  it('puts the API address in front', () => {
    expect(apiUrl('/api/status', 'https://querymitra-api.onrender.com')).toBe(
      'https://querymitra-api.onrender.com/api/status',
    )
  })
})

describe('deviceId', () => {
  it('makes one id and then keeps it', () => {
    const storage = memoryStorage()
    const first = deviceId(storage)
    expect(first).toMatch(/^[A-Za-z0-9-]{8,64}$/) // the format the server accepts
    expect(deviceId(storage)).toBe(first)
  })
})
