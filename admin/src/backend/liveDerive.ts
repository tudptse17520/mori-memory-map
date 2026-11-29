// Real figures for the pages beyond the overview, from profiles (users), signals/{uid} and tickets. Pure functions, so
// each number can be checked against the documents it counts (src/backend/liveDerive.test.ts).
import { addDays, dayKey, dayStart, type LiveUser, type Signals } from './liveMetrics.ts'

export type Share = { name: string; count: number }

/** Kilobytes in words: 900 KB, 12,3 MB, 1,25 GB. */
export const size = (kb: number) => {
  const f = (n: number, d: number) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: d }).format(n)
  return kb >= 1024 * 1024 ? f(kb / 1024 / 1024, 2) + ' GB' : kb >= 1024 ? f(kb / 1024, 1) + ' MB' : f(kb, 0) + ' KB'
}

/** Counts by [key], biggest first; people without a value are left out (the caller shows how many answered). */
export function shares(values: (string | null | undefined)[]): Share[] {
  const m = new Map<string, number>()
  for (const v of values) if (v) m.set(v, (m.get(v) ?? 0) + 1)
  return [...m.entries()].map(([name, count]) => ({ name, count })).sort((a, b) => b.count - a.count || a.name.localeCompare(b.name))
}

/** Android API level to its version name. */
export function androidName(api: number): string {
  const map: Record<number, string> = { 26: '8.0', 27: '8.1', 28: '9', 29: '10', 30: '11', 31: '12', 32: '12L', 33: '13', 34: '14', 35: '15', 36: '16', 37: '17' }
  return api ? `Android ${map[api] ?? `API ${api}`}` : 'Android'
}

export const LANGS: Record<string, string> = { vi: 'Tiếng Việt', en: 'English' }

export type HealthDay = { t: number; key: string; sessions: number; crashes: number; anrs: number; crashFree: number | null }
export type HealthVersion = { code: number; name: string; sessions: number; crashes: number; anrs: number; crashFree: number | null; people: number }

/** Sessions, crashes and freezes per day over [days] days ending [today], and per Mori version over the same days. */
export function health(signals: Signals[], today = dayKey(Date.now()), days = 30): { days: HealthDay[]; versions: HealthVersion[]; total: { sessions: number; crashes: number; anrs: number; crashFree: number | null; anrRate: number | null } } {
  const from = addDays(today, -(days - 1))
  const byDay = new Map<string, { s: number; c: number; a: number }>()
  const byCode = new Map<number, { s: number; c: number; a: number }>()
  for (const sig of signals) {
    for (const [k, h] of Object.entries(sig.health)) {
      const [d, code] = k.split('_')
      if (d < from || d > today) continue
      const x = byDay.get(d) ?? { s: 0, c: 0, a: 0 }; x.s += h.s; x.c += h.c; x.a += h.a; byDay.set(d, x)
      const v = byCode.get(Number(code)) ?? { s: 0, c: 0, a: 0 }; v.s += h.s; v.c += h.c; v.a += h.a; byCode.set(Number(code), v)
    }
  }
  const rate = (s: number, c: number) => (s > 0 ? Math.max(0, (s - c) / s) : null)
  const list: HealthDay[] = []
  for (let i = days - 1; i >= 0; i--) {
    const k = addDays(today, -i), x = byDay.get(k) ?? { s: 0, c: 0, a: 0 }
    list.push({ t: dayStart(k), key: k, sessions: x.s, crashes: x.c, anrs: x.a, crashFree: rate(x.s, x.c) })
  }
  const names = new Map<number, string>()
  for (const s of signals) if (s.device?.appCode) names.set(s.device.appCode, s.device.appVersion)
  const versions = [...byCode.entries()].map(([code, v]) => ({ code, name: names.get(code) ?? `mã ${code}`, sessions: v.s, crashes: v.c, anrs: v.a,
    crashFree: rate(v.s, v.c), people: signals.filter((s) => s.device?.appCode === code).length })).sort((a, b) => b.code - a.code)
  const s = list.reduce((a, x) => a + x.sessions, 0), c = list.reduce((a, x) => a + x.crashes, 0), a = list.reduce((n, x) => n + x.anrs, 0)
  return { days: list, versions, total: { sessions: s, crashes: c, anrs: a, crashFree: rate(s, c), anrRate: s > 0 ? a / s : null } }
}

export type ContentTotals = { people: number; memories: number; photos: number; videos: number; voice: number; notes: number; places: number; capsules: number; storageKb: number }

/** Memory counts summed over everyone who sent them ([people] of them). */
export function content(signals: Signals[]): ContentTotals {
  const t: ContentTotals = { people: 0, memories: 0, photos: 0, videos: 0, voice: 0, notes: 0, places: 0, capsules: 0, storageKb: 0 }
  for (const s of signals) {
    if (!s.stats) continue
    t.people++
    t.memories += s.stats.memories; t.photos += s.stats.photos; t.videos += s.stats.videos; t.voice += s.stats.voice
    t.notes += s.stats.notes; t.places += s.stats.places; t.capsules += s.stats.capsules; t.storageKb += s.stats.storageKb
  }
  return t
}

/** Opens by weekday over the last [weeks] full weeks of active days (Mon..Sun), from users' activeDays. */
export function weekdays(users: LiveUser[], today = dayKey(Date.now()), weeks = 4): { label: string; value: number }[] {
  const from = addDays(today, -(weeks * 7 - 1))
  const counts = [0, 0, 0, 0, 0, 0, 0]
  for (const u of users) for (const k of u.activeDays) if (k >= from && k <= today) counts[(new Date(dayStart(k)).getDay() + 6) % 7]++
  return ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((label, i) => ({ label, value: counts[i] }))
}

/** Weekly cohorts by profile creation inside the 35 days the app keeps: share active in each following week. */
export function cohorts(users: LiveUser[], today = dayKey(Date.now())): { week: string; size: number; weeks: (number | null)[] }[] {
  const start = (k: string) => { const d = new Date(dayStart(k)); return addDays(k, -((d.getDay() + 6) % 7)) }
  const first = start(addDays(today, -34))
  const out: { week: string; size: number; weeks: (number | null)[] }[] = []
  for (let w = first; w <= today; w = addDays(w, 7)) {
    const members = users.filter((u) => u.createdAt != null && start(dayKey(u.createdAt)) === w)
    if (!members.length) continue
    const weeks: (number | null)[] = []
    for (let i = 0; i < 5; i++) {
      const a = addDays(w, i * 7), b = addDays(a, 6)
      if (a > today) { weeks.push(null); continue }
      weeks.push(members.filter((u) => u.activeDays.some((k) => k >= a && k <= b)).length / members.length)
    }
    out.push({ week: w, size: members.length, weeks })
  }
  return out
}
