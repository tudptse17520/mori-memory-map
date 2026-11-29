// Real metrics from Firestore profiles (users/{uid}: createdAt, activeDays) and reports. Pure functions, so the numbers
// can be checked: every count says exactly which profiles it counts.

export type LiveUser = { uid: string; name: string; createdAt: number | null; updatedAt: number | null; activeDays: string[]; plusBadge: boolean }
export type LiveReport = { id: string; reporterUid: string; targetUid: string; shareId: string | null; reason: string; createdAt: number | null
  status: 'open' | 'resolved' | 'dismissed'; handledAt: number | null; handledBy: string | null }

/** signals/{uid}: what the app reports besides active days (app ProfileSignals.kt). Counts only, no content. */
export type Health = { s: number; c: number; a: number }
export type Signals = {
  uid: string
  device: { model: string; android: number; appVersion: string; appCode: number; lang: string } | null
  stats: { memories: number; photos: number; videos: number; voice: number; notes: number; places: number; capsules: number; storageKb: number } | null
  /** By "yyyy-mm-dd_versionCode": sessions, crashes, freezes. */
  health: Record<string, Health>
  province: string | null
  source: string | null
  updatedAt: number | null
}
export type Task = { id: string; title: string; tag: string; due: number | null; done: boolean; createdAt: number | null; createdBy: string; doneAt: number | null }
export type Ticket = { id: string; uid: string; name: string; kind: 'support' | 'export' | 'delete'; category: string; subject: string
  status: 'open' | 'pending' | 'solved'; createdAt: number | null; updatedAt: number | null; lastFrom: 'user' | 'admin'; appVersion: string }
export type TicketMessage = { id: string; from: 'user' | 'admin'; text: string; at: number | null; by: string }
export type Notice = { id: string; kind: 'push' | 'inapp'; title: string; body: string; audience: 'all' | 'plus'; postedAt: number | null; postedBy: string; removedAt: number | null }

/** activeDays as stored, made safe to use: day strings only, each once, oldest first (so the last is the latest). */
export function activeDaysOf(v: unknown): string[] {
  if (!Array.isArray(v)) return []
  return [...new Set(v.filter((k): k is string => typeof k === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(k)))].sort()
}

/** Local calendar day "yyyy-mm-dd", the same form the app writes. */
export function dayKey(t: number | Date): string {
  const d = new Date(t)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
export function dayStart(key: string): number {
  const [y, m, d] = key.split('-').map(Number)
  return new Date(y, m - 1, d).getTime()
}
export function addDays(key: string, n: number): string {
  const [y, m, d] = key.split('-').map(Number)
  return dayKey(new Date(y, m - 1, d + n))
}

function activeWithin(u: LiveUser, from: string, to: string) {
  return u.activeDays.some((k) => k >= from && k <= to)
}

export type LiveSummary = {
  today: string
  profiles: number
  activeToday: number
  wau: number
  mau: number
  reporting: number
  signups30: number
  series: { t: number; dau: number; signups: number }[]
  retention: { day: number; value: number; base: number }[]
  openReports: number
  reasons: { reason: string; count: number }[]
}

/** Everything the live overview shows, for the 30 days ending [today]. */
export function summarize(users: LiveUser[], reports: LiveReport[], today = dayKey(Date.now())): LiveSummary {
  const from30 = addDays(today, -29), from7 = addDays(today, -6)
  const series: LiveSummary['series'] = []
  for (let i = 29; i >= 0; i--) {
    const k = addDays(today, -i)
    series.push({ t: dayStart(k), dau: users.filter((u) => u.activeDays.includes(k)).length,
      signups: users.filter((u) => u.createdAt != null && dayKey(u.createdAt) === k).length })
  }
  // Return on day N: among profiles created at least N days ago and inside the 35-day window the app keeps, the share
  // that opened Mori exactly N days after the day they were created.
  const retention = [1, 3, 7, 14].map((n) => {
    const base = users.filter((u) => {
      if (u.createdAt == null) return false
      const c = dayKey(u.createdAt)
      return c >= addDays(today, -34) && addDays(c, n) <= today
    })
    const back = base.filter((u) => u.activeDays.includes(addDays(dayKey(u.createdAt!), n)))
    return { day: n, value: base.length ? back.length / base.length : 0, base: base.length }
  })
  const reasons = new Map<string, number>()
  for (const r of reports) reasons.set(r.reason, (reasons.get(r.reason) ?? 0) + 1)
  return {
    today,
    profiles: users.length,
    activeToday: users.filter((u) => u.activeDays.includes(today)).length,
    wau: users.filter((u) => activeWithin(u, from7, today)).length,
    mau: users.filter((u) => activeWithin(u, from30, today)).length,
    reporting: users.filter((u) => u.activeDays.length > 0).length,
    signups30: users.filter((u) => u.createdAt != null && dayKey(u.createdAt) >= from30).length,
    series,
    retention,
    openReports: reports.filter((r) => r.status === 'open').length,
    reasons: [...reasons.entries()].map(([reason, count]) => ({ reason, count })).sort((a, b) => b.count - a.count),
  }
}

export const REASONS: Record<string, string> = { spam: 'Spam', harassment: 'Quấy rối', inappropriate: 'Nội dung không phù hợp', other: 'Khác' }
