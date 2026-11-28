// CSV for spreadsheets, safe to open: a cell a user could have written (a name, a ticket subject) never runs as a
// formula. OWASP "CSV injection": a cell starting with = + - @, tab or carriage return gets a leading apostrophe.

const FORMULA = /^[=+\-@\t\r]/

export function csvCell(v: string | number | null | undefined): string {
  const s = v == null ? '' : String(v)
  const safe = FORMULA.test(s) ? "'" + s : s
  return /[",\r\n]/.test(safe) ? `"${safe.replace(/"/g, '""')}"` : safe
}

/** The whole file: a BOM so Excel reads UTF-8 (Vietnamese), CRLF lines. */
export function csvText(rows: (string | number | null | undefined)[][]): string {
  return '﻿' + rows.map((r) => r.map(csvCell).join(',')).join('\r\n')
}
