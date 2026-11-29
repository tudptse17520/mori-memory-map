import { strict as assert } from 'node:assert'
import { test } from 'node:test'
import { cohorts, content, health, shares, weekdays } from './liveDerive.ts'
import type { LiveUser, Signals } from './liveMetrics.ts'

const sig = (uid: string, health: Signals['health'], stats: Signals['stats'] = null, code = 18): Signals =>
  ({ uid, device: { model: 'Samsung SM-F741N', android: 36, appVersion: '0.18.0', appCode: code, lang: 'vi' }, stats, health, province: null, source: null, updatedAt: null })

test('shares count answers only, biggest first', () => {
  assert.deepEqual(shares(['a', 'b', 'a', null, undefined, '']), [{ name: 'a', count: 2 }, { name: 'b', count: 1 }])
})

test('health sums sessions, crashes and freezes per day and version inside the window', () => {
  const h = health([
    sig('u1', { '2026-11-15_18': { s: 10, c: 1, a: 0 }, '2026-11-14_17': { s: 5, c: 0, a: 1 }, '2026-09-01_16': { s: 99, c: 9, a: 9 } }),
    sig('u2', { '2026-11-15_18': { s: 10, c: 0, a: 1 } }),
  ], '2026-11-15', 30)
  assert.equal(h.total.sessions, 25)
  assert.equal(h.total.crashes, 1)
  assert.equal(h.total.anrs, 2)
  assert.equal(h.total.crashFree, 24 / 25)
  const last = h.days.at(-1)!
  assert.deepEqual([last.key, last.sessions, last.crashes, last.anrs], ['2026-11-15', 20, 1, 1])
  assert.deepEqual(h.versions.map((v) => [v.code, v.sessions, v.people]), [[18, 20, 2], [17, 5, 0]])
  assert.equal(h.days.find((d) => d.key === '2026-11-13')!.crashFree, null)
})

test('content adds the counts of those who sent them', () => {
  const t = content([sig('a', {}, { memories: 3, photos: 5, videos: 1, voice: 0, notes: 2, places: 3, capsules: 0, storageKb: 900 }), sig('b', {})])
  assert.equal(t.people, 1)
  assert.equal(t.photos, 5)
  assert.equal(t.storageKb, 900)
})

const user = (createdAt: string, days: string[]): LiveUser => ({ uid: createdAt + days.join(), name: 'x', createdAt: new Date(createdAt + 'T10:00:00').getTime(), updatedAt: null, activeDays: days, plusBadge: false })

test('weekdays count opens by day of the week (Monday first)', () => {
  // 2026-11-09 is a Monday, 2026-11-15 a Sunday.
  const w = weekdays([user('2026-11-01', ['2026-11-09', '2026-11-15']), user('2026-11-01', ['2026-11-09'])], '2026-11-15', 1)
  assert.equal(w[0].value, 2)
  assert.equal(w[6].value, 1)
})

test('cohorts group by creation week and give the share active each week after', () => {
  const c = cohorts([user('2026-11-03', ['2026-11-03', '2026-11-10']), user('2026-11-04', ['2026-11-04'])], '2026-11-15')
  const row = c.find((r) => r.week === '2026-11-02')!
  assert.equal(row.size, 2)
  assert.deepEqual(row.weeks.slice(0, 3), [1, 0.5, null])
})
