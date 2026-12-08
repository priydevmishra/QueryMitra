import { describe, expect, it } from 'vitest'
import { blockingLoader, toValues, withData } from './chart.js'

const columns = [{ name: 'city', kind: 'TEXT' }, { name: 'revenue', kind: 'NUMBER' }]

describe('chart helpers', () => {
  it('turns rows into named objects', () => {
    expect(toValues(columns, [['Pune', 120], ['Delhi', null]])).toEqual([
      { city: 'Pune', revenue: 120 },
      { city: 'Delhi', revenue: null },
    ])
  })

  it('adds data without changing the original spec', () => {
    const spec = { mark: 'bar', encoding: {} }
    const full = withData(spec, columns, [['Pune', 1]])
    expect(full.data.values).toEqual([{ city: 'Pune', revenue: 1 }])
    expect(full.mark).toBe('bar')
    expect(spec.data).toBeUndefined()
  })

  it('refuses to load anything', async () => {
    await expect(blockingLoader.load('https://evil.example/x.json')).rejects.toThrow('disabled')
    await expect(blockingLoader.sanitize('x')).rejects.toThrow('disabled')
  })
})
