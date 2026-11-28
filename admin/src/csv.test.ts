import { strict as assert } from 'node:assert'
import { test } from 'node:test'
import { csvCell, csvText } from './csv.ts'

test('cells that a spreadsheet would run are neutralised', () => {
  for (const bad of ['=HYPERLINK("http://x","y")', '+1+1', '-2+3', '@SUM(A1)', '\t=1', '\r=1']) {
    assert.ok(csvCell(bad).replace(/^"/, '').startsWith("'"), bad)
  }
})

test('ordinary cells stay as they are, numbers too', () => {
  assert.equal(csvCell('Trần Trung'), 'Trần Trung')
  assert.equal(csvCell(42), '42')
  assert.equal(csvCell(-3), "'-3")
  assert.equal(csvCell(null), '')
})

test('quotes, commas and line breaks are quoted', () => {
  assert.equal(csvCell('a,b'), '"a,b"')
  assert.equal(csvCell('say "hi"'), '"say ""hi"""')
  assert.equal(csvCell('a\rb'), '"a\rb"')
  assert.equal(csvCell('a\nb'), '"a\nb"')
})

test('the file has a BOM and CRLF rows', () => {
  assert.equal(csvText([['a', 'b'], ['=x', 1]]), '﻿a,b\r\n\'=x,1')
})
