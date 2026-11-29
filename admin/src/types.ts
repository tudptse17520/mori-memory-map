// Shapes served by server/index.mjs.
export type Metric = { value: number | null; change?: number | null; cancels?: number; base?: number }
export type Kpis = Record<'activeUsers' | 'avgDau' | 'dauToday' | 'signups' | 'memories' | 'plusStarts' | 'mrr' | 'arr' | 'paying' | 'subscribers'
  | 'trials' | 'arppu' | 'ltv' | 'churn' | 'conversion' | 'gross' | 'refunds' | 'fee' | 'net' | 'wau' | 'mau' | 'stickiness' | 'users' | 'disabled', Metric>
export type Defs = Record<string, string>
export type Day = { t: number; dau: number; signups: number; memories: number; plusStarts: number; cancels: number; revenue: number; refunds: number; reads: number; writes: number; tiles: number }
export type User = {
  id: string; name: string; joined: number; lastSeen: number; memories: number; friends: number; streak: number; bestStreak: number
  province: string; platform: string; device: string; source: string; lang: string; appVersion: string; status: 'active' | 'disabled'
  syncOn: boolean; storageMb: number; activeDays30: number; reportsAbout: number
  plus: { plan: string; since: number; active: boolean; trial: boolean; cancelled: number | null; badge: boolean } | null
}
export type Report = { id: string; at: number; reason: string; kind: string; from: string; about: string; status: 'open' | 'resolved' | 'dismissed'
  severity: 'high' | 'medium' | 'low'; handledAt: number | null; note: string; fromName?: string; aboutName?: string; aboutReports?: number }
export type Audit = { at: number; who: string; what: string; area: string; target: string; ip: string }
export type Release = { version: string; code: number; at: number; rollout: number; crashFree: number | null; anr: number | null; note: string; status: string }
export type Task = { id: string; title: string; due: number; done: boolean; tag: string; link: string | null }
export type Service = { key: string; name: string; state: 'ok' | 'warn' | 'down'; latency: number; uptime: number }
export type Quota = { name: string; used: number; limit: number; unit: string }
export type Health = { services: Service[]; quotas: Quota[]; bars: Record<string, string[]>; days: number[]; incidents: { id: string; at: number; service: string; title: string; minutes: number; severity: string }[]; maintenance: boolean; minVersion: string }
export type Share = { name: string; count: number; share: number }
export type Province = { name: string; users: number; active: number; memories: number; plus: number }
