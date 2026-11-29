// The admin API. On the laptop it is the Node server (server/index.mjs) behind a 6-digit code. On the hosted page
// (VITE_HOSTED=1) there is no server: "Bản demo" answers the same API in the browser (src/backend/demo.ts) and "Dữ
// liệu thật" reads Firestore (src/backend/live.ts) for the pages that have real data.
import { useEffect, useState } from 'react'
import { csvText } from './csv'

const KEY = 'mori-admin-token'
const MODE_KEY = 'mori-admin-mode'

export class Unauthorized extends Error {}
export type Mode = 'server' | 'demo' | 'live'
export const HOSTED = import.meta.env.VITE_HOSTED === '1'

let memory: string | null = null
let onLost: (() => void) | null = null
/** Called once by the app: what to do when the session ends (laptop restarted, code changed, expired). */
export function onSessionLost(fn: () => void) { onLost = fn }

export function mode(): Mode {
  if (!HOSTED) return 'server'
  try { return localStorage.getItem(MODE_KEY) === 'live' ? 'live' : 'demo' } catch { return 'demo' }
}
export function setMode(m: 'demo' | 'live' | null) {
  try { if (m) localStorage.setItem(MODE_KEY, m); else localStorage.removeItem(MODE_KEY) } catch { /* ignore */ }
}

export function token(): string | null {
  if (memory) return memory
  try { return localStorage.getItem(KEY) } catch { return null }
}

export async function login(code: string): Promise<void> {
  const res = await fetch('/api/login', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ code }) })
  if (res.status === 429) throw new Error('Sai quá nhiều lần. Thử lại sau 1 phút.')
  if (!res.ok) throw new Unauthorized('Mã không đúng')
  const { token: t } = await res.json()
  memory = t
  try { localStorage.setItem(KEY, t) } catch { /* private mode: the session lasts for this page only */ }
}

export function logout() {
  if (mode() !== 'server') {
    if (mode() === 'live') import('./backend/live').then((l) => l.signOutLive()).catch(() => {})
    setMode(null)
    return
  }
  const t = token()
  if (t) fetch('/api/logout', { method: 'POST', headers: { authorization: `Bearer ${t}` } }).catch(() => {})
  try { localStorage.removeItem(KEY) } catch { /* ignore */ }
  memory = null
}

/** Pages without real data yet answer this in live mode. */
export class NotLive extends Error {}

export async function api<T>(path: string, init?: { method?: string; body?: unknown }): Promise<T> {
  const method = init?.method ?? (init?.body ? 'POST' : 'GET')
  if (mode() === 'demo') {
    const { demoCall } = await import('./backend/demo')
    const out = await demoCall(method, path, init?.body)
    if (out.status !== 200) throw new Error((out.body as { error?: string })?.error ?? 'Lỗi')
    return out.body as T
  }
  if (mode() === 'live') return (await import('./backend/liveApi')).liveApi<T>(path)
  const res = await fetch(path, {
    method,
    headers: { 'content-type': 'application/json', authorization: `Bearer ${token() ?? ''}` },
    body: init?.body ? JSON.stringify(init.body) : undefined,
  })
  if (res.status === 401) { try { localStorage.removeItem(KEY) } catch { /* ignore */ } memory = null; onLost?.(); throw new Unauthorized('Cần mã truy cập') }
  if (!res.ok) throw new Error((await res.json().catch(() => ({}))).error ?? 'Lỗi máy chủ')
  return res.json() as Promise<T>
}

/** Rows to a CSV file the spreadsheet opens in Vietnamese; cells starting with = + - @ cannot run as formulas. */
export function saveCsv(name: string, rows: (string | number | null | undefined)[][]) {
  saveBlob(name, new Blob([csvText(rows)], { type: 'text/csv;charset=utf-8' }))
}

function saveBlob(name: string, blob: Blob) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = name; a.click()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
}

/** Downloads a CSV export (the session token cannot ride on a plain link). */
export async function download(path: string, name: string) {
  if (mode() === 'demo') {
    const { demoCall } = await import('./backend/demo')
    const out = await demoCall('GET', path)
    if (!('csv' in out) || !out.csv) throw new Error('Không tải được')
    saveCsv(name, out.csv[1])
    return
  }
  if (mode() === 'live') throw new NotLive('Chưa có ở chế độ dữ liệu thật')
  const res = await fetch(path, { headers: { authorization: `Bearer ${token() ?? ''}` } })
  if (!res.ok) throw new Error('Không tải được')
  saveBlob(name, await res.blob())
}

/** Loads [path] (again whenever it or [deps] change). reload() fetches it again. */
export function useData<T>(path: string | null, deps: unknown[] = []): [T | null, () => void, boolean] {
  const [data, setData] = useState<T | null>(null)
  const [tick, setTick] = useState(0)
  const [loading, setLoading] = useState(false)
  useEffect(() => {
    if (!path) return
    let alive = true
    setLoading(true)
    api<T>(path).then((d) => { if (alive) { setData(d); setLoading(false) } }).catch(() => alive && setLoading(false))
    return () => { alive = false }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [path, tick, ...deps])
  return [data, () => setTick((t) => t + 1), loading]
}

const nf = new Intl.NumberFormat('vi-VN')
export const num = (n: number) => nf.format(Math.round(n))
export const dec = (n: number, d = 1) => new Intl.NumberFormat('vi-VN', { minimumFractionDigits: d, maximumFractionDigits: d }).format(n)
export const vnd = (n: number) => nf.format(Math.round(n)) + ' ₫'
export function vndShort(n: number): string {
  if (Math.abs(n) >= 1e9) return dec(n / 1e9, 2) + ' tỷ'
  if (Math.abs(n) >= 1e6) return dec(n / 1e6, 2) + ' tr'
  if (Math.abs(n) >= 1e3) return dec(n / 1e3, 0) + 'k'
  return nf.format(n) + ' ₫'
}
export const pct = (n: number, d = 1) => dec(n * 100, d) + '%'
export const day = (t: number) => new Date(t).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' })
export const date = (t: number) => new Date(t).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })
export const dateTime = (t: number) => new Date(t).toLocaleString('vi-VN', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })
export const weekday = (t: number) => new Date(t).toLocaleDateString('vi-VN', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
export function ago(t: number | null): string {
  if (t == null) return 'chưa có'
  const s = (Date.now() - t) / 1000
  if (s < 0) {
    const f = -s
    if (f < 3600) return `sau ${Math.max(1, Math.round(f / 60))} phút`
    if (f < 86400) return `sau ${Math.round(f / 3600)} giờ`
    return `sau ${Math.round(f / 86400)} ngày`
  }
  if (s < 60) return 'vừa xong'
  if (s < 3600) return `${Math.floor(s / 60)} phút trước`
  if (s < 86400) return `${Math.floor(s / 3600)} giờ trước`
  if (s < 86400 * 30) return `${Math.floor(s / 86400)} ngày trước`
  return date(t)
}
export const initials = (name: string) => name.split(' ').filter(Boolean).slice(-2).map((w) => w[0]).join('').toUpperCase()
