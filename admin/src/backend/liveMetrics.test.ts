// node --test src/backend/liveMetrics.test.ts (Node 24 strips the types itself).
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { activeDaysOf, addDays, dayKey, dayStart, summarize, type LiveReport, type LiveUser } from './liveMetrics.ts'

const today = '2026-11-14'
const user = (uid: string, created: string | null, days: string[], plus = false): LiveUser =>
  ({ uid, name: uid, createdAt: created ? dayStart(created) + 3_600_000 : null, updatedAt: null, activeDays: days, plusBadge: plus })
const report = (id: string, reason: string, status: LiveReport['status'] = 'open'): LiveReport =>
  ({ id, reporterUid: 'a', targetUid: 'b', shareId: null, reason, createdAt: dayStart(today), status, handledAt: null, handledBy: null })

test('day keys round-trip and step across months', () => {
  assert.equal(addDays('2026-11-01', -1), '2026-10-31')
  assert.equal(addDays('2026-12-31', 1), '2027-01-01')
  assert.equal(dayKey(dayStart('2026-02-28') + 86_400_000), '2026-03-01')
})

test('active counts use exactly the listed days', () => {
  const users = [
    user('a', '2026-11-01', ['2026-11-13', today]),
    user('b', '2026-11-10', ['2026-11-09']),
    user('c', '2026-10-01', ['2026-10-10']),
    user('d', null, []),
  ]
  const s = summarize(users, [], today)
  assert.equal(s.profiles, 4)
  assert.equal(s.activeToday, 1)
  assert.equal(s.wau, 2) // a (today), b (5 days ago)
  assert.equal(s.mau, 2) // c's day is 35 days ago
  assert.equal(s.reporting, 3)
  assert.equal(s.series.length, 30)
  assert.equal(s.series.at(-1)!.dau, 1)
  assert.equal(s.series.at(-1)!.t, dayStart(today))
})

test('return on day N counts only profiles old enough', () => {
  const users = [
    user('a', '2026-11-10', ['2026-11-10', '2026-11-11']), // back on day 1
    user('b', '2026-11-10', ['2026-11-10']),               // not back
    user('c', '2026-11-14', [today]),                      // too new for day 1
  ]
  const s = summarize(users, [], today)
  const d1 = s.retention.find((r) => r.day === 1)!
  assert.equal(d1.base, 2)
  assert.equal(d1.value, 0.5)
  assert.equal(s.retention.find((r) => r.day === 7)!.base, 0)
})

test('sign-ups and reports', () => {
  const s = summarize([user('a', today, [today]), user('b', addDays(today, -40), [])], [report('1', 'spam'), report('2', 'spam', 'resolved'), report('3', 'other')], today)
  assert.equal(s.signups30, 1)
  assert.equal(s.series.at(-1)!.signups, 1)
  assert.equal(s.openReports, 2)
  assert.deepEqual(s.reasons, [{ reason: 'spam', count: 2 }, { reason: 'other', count: 1 }])
})

test('active days are cleaned and sorted, so the last one is the latest', () => {
  assert.deepEqual(activeDaysOf(['2026-11-15', 'bad', '2026-11-12', '2026-11-15', 7, '2026/11/01', '2026-10-16']), ['2026-10-16', '2026-11-12', '2026-11-15'])
  assert.deepEqual(activeDaysOf(undefined), [])
  assert.deepEqual(activeDaysOf('2026-11-15'), [])
})
