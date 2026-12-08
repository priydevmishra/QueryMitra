import { describe, expect, it } from 'vitest'
import { safeCell, toCsv } from './csv.js'

describe('CSV export', () => {
  it.each([
    ['=1+1', "'=1+1"],
    ['+91 98765', "'+91 98765"],
    ['-2', "'-2"],
    ['@SUM(A1:A2)', "'@SUM(A1:A2)"],
    ['\tcmd', "'\tcmd"],
    ['\r=1', '"\'\r=1"'],
    ['=HYPERLINK("http://evil.example","click")', '"\'=HYPERLINK(""http://evil.example"",""click"")"'],
  ])('neutralises formula %j', (value, expected) => {
    expect(safeCell(value)).toBe(expected)
  })

  it('leaves normal values and real numbers alone', () => {
    expect(safeCell('Pune')).toBe('Pune')
    expect(safeCell(-5)).toBe('-5')
    expect(safeCell(12.5)).toBe('12.5')
    expect(safeCell(true)).toBe('true')
    expect(safeCell(null)).toBe('')
    expect(safeCell('2026-06-30')).toBe('2026-06-30')
  })

  it('quotes commas, quotes and line breaks', () => {
    expect(safeCell('Mumbai, MH')).toBe('"Mumbai, MH"')
    expect(safeCell('say "hi"')).toBe('"say ""hi"""')
    expect(safeCell('two\nlines')).toBe('"two\nlines"')
  })

  it('builds a whole file with a header row', () => {
    const columns = [{ name: 'city' }, { name: 'revenue' }]
    expect(toCsv(columns, [['Pune', 120], ['=evil', -3]])).toBe('city,revenue\r\nPune,120\r\n\'=evil,-3\r\n')
  })
})
