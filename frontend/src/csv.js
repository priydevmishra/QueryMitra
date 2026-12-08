// CSV export, made in the browser from the rows already on screen.
//
// Formula injection: a spreadsheet treats a cell that starts with = + - @ (or a tab or carriage
// return) as a formula. A value like =HYPERLINK("http://evil.example", "click") stored in your
// database could run when someone opens the CSV in Excel. So text cells that start with one of
// those characters get a ' in front, which makes the spreadsheet show them as plain text.
// Real numbers (like -5) are not text, so they are left alone.

const FORMULA_START = /^[=+\-@\t\r]/

export function safeCell(value) {
  if (value === null || value === undefined) return ''
  if (typeof value === 'number' || typeof value === 'boolean') return String(value)
  let text = String(value)
  if (FORMULA_START.test(text)) text = "'" + text
  // Quote the cell if it has a comma, quote or line break; double any quotes inside.
  if (/[",\r\n]/.test(text)) text = '"' + text.replaceAll('"', '""') + '"'
  return text
}

export function toCsv(columns, rows) {
  const lines = [columns.map((c) => safeCell(c.name)).join(',')]
  for (const row of rows) lines.push(row.map(safeCell).join(','))
  return lines.join('\r\n') + '\r\n'
}

// Starts a download of the CSV. The BOM at the start tells Excel the file is UTF-8 (for ₹, names in Hindi, etc.).
export function downloadCsv(columns, rows, fileName = 'querymitra-result.csv') {
  const blob = new Blob(['﻿' + toCsv(columns, rows)], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}
