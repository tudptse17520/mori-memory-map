// Mori Admin API on the sample data, shared by the laptop server (server/index.mjs) and the hosted page, which runs
// it in the browser as the demo (src/backend). Pure JavaScript: no Node or browser APIs beyond Date and Math.
import { buildSample, DAY, PLAY_FEE, PRICE, SPAN } from './sample.mjs'
import {
  breakdowns, cohorts, content, DEFINITIONS, funnel, heatmap, kpis, money, plusActiveOn, plusSummary, retention, series, TODAY,
} from './metrics.mjs'

const ME = 'Chủ sở hữu'
const hex = (n) => Array.from({ length: n }, () => Math.floor(Math.random() * 256).toString(16).padStart(2, '0')).join('')

export function createBackend() {
const data = buildSample()

function log(what, area, target, ip) {
  data.audit.unshift({ at: Date.now(), who: ME, what, area, target, ip: ip || '' })
}

const sum = (a, f) => a.reduce((s, x) => s + f(x), 0)
const userById = (id) => data.users.find((u) => u.id === id)
const nameOf = (id) => userById(id)?.name ?? id
const rangeOf = (q) => ([7, 30, 90].includes(Number(q.get('range'))) ? Number(q.get('range')) : 30)
const str = (v, max) => String(v ?? '').trim().slice(0, max)

function userView(u) {
  const d = TODAY
  const plusOn = plusActiveOn(u, d)
  return {
    id: u.id, name: u.name, joined: u.joined, lastSeen: u.lastSeen, memories: u.memories, friends: u.friends, streak: u.streak,
    bestStreak: u.bestStreak, province: u.province, platform: u.platform, device: u.device, source: u.source, lang: u.lang,
    appVersion: u.appVersion, status: u.status, syncOn: u.syncOn, storageMb: u.storageMb,
    activeDays30: sum(Array.from(u.active.slice(SPAN - 30)), (x) => x),
    plus: u.plus ? { plan: u.plus.plan, since: data.dayStart(u.plus.startDay), active: plusOn, trial: u.plus.trial && d < u.plus.startDay + 7 && plusOn,
      cancelled: u.plus.cancelDay != null ? data.dayStart(u.plus.cancelDay) : null, badge: u.plus.badge } : null,
    reportsAbout: data.reports.filter((x) => x.about === u.id).length,
  }
}

function openCounts() {
  return {
    reports: data.reports.filter((x) => x.status === 'open').length,
    tickets: data.tickets.filter((x) => x.status === 'open').length,
    privacy: data.privacy.filter((x) => x.status === 'pending').length,
    tasks: data.tasks.filter((x) => !x.done).length,
  }
}

function health() {
  const last = series(data, TODAY).at(-1)
  const services = [
    { key: 'auth', name: 'Xác thực', state: 'ok', latency: 84, uptime: 99.98 },
    { key: 'firestore', name: 'Firestore', state: 'ok', latency: 112, uptime: 99.95 },
    { key: 'storage', name: 'Lưu trữ ảnh', state: 'ok', latency: 140, uptime: 99.99 },
    { key: 'maps', name: 'Bản đồ Vietmap', state: last.tiles > 80_000 ? 'warn' : 'ok', latency: 96, uptime: 99.97 },
    { key: 'admin', name: 'Máy chủ admin', state: 'ok', latency: 3, uptime: 100 },
  ]
  // 90 days of daily status per service, from the incident list.
  const days = Array.from({ length: 90 }, (_, i) => data.dayStart(TODAY - 89 + i))
  const bars = Object.fromEntries(services.map((s) => [s.key, days.map((t) => {
    const hit = data.incidents.find((x) => x.service === s.name && x.at >= t && x.at < t + DAY)
    return hit ? (hit.severity === 'major' ? 'major' : 'minor') : 'ok'
  })]))
  return {
    services, bars, days,
    quotas: [
      { name: 'Lượt đọc Firestore', used: last.reads, limit: 50_000, unit: 'lượt/ngày' },
      { name: 'Lượt ghi Firestore', used: last.writes, limit: 20_000, unit: 'lượt/ngày' },
      { name: 'Ô bản đồ Vietmap', used: last.tiles, limit: 100_000, unit: 'ô/ngày' },
      { name: 'Dung lượng ảnh', used: Math.round(sum(data.users, (u) => u.storageMb) / 102.4) / 10, limit: 5, unit: 'GB' },
    ],
    incidents: data.incidents, maintenance: data.maintenance, minVersion: data.minVersion,
  }
}

function overview(range) {
  const k = kpis(data, range)
  return {
    sample: true, range, kpi: k, definitions: DEFINITIONS, counts: openCounts(),
    series: series(data, TODAY - range + 1).map(strip),
    goal: { label: 'MAU so với mục tiêu tháng', value: k.mau.value, target: 220 },
    newest: [...data.users].sort((a, b) => b.joined - a.joined).slice(0, 7).map(userView),
    online: online(),
    funnel: funnel(data), retention: retention(data),
    provinces: breakdowns(data).provinces.slice(0, 8),
    activity: data.audit.slice(0, 8), releases: data.releases, tasks: data.tasks,
    health: health(), plus: plusSummary(data),
  }
}

function strip(x) { const { d, ...rest } = x; return rest }

// "Online now": people whose last activity was within 5 minutes. Simulated: among people active today, a few
// open the app at each look (their lastSeen moves to now).
function online() {
  const now = Date.now()
  const todays = data.users.filter((u) => u.active[TODAY])
  const hour = new Date().getHours()
  const busy = [0.2, 0.1, 0.05, 0.05, 0.05, 0.1, 0.4, 0.9, 1.1, 0.9, 0.8, 1, 1.5, 1.2, 0.9, 0.8, 0.9, 1.1, 1.4, 1.8, 2.3, 2.6, 2, 0.9][hour]
  // How many are usually online at this hour: a share of today's active people, shaped by the daily rhythm.
  const target = Math.round(todays.length * 0.045 * busy)
  let list = data.users.filter((u) => now - u.lastSeen < 300_000)
  for (let i = list.length; i < target; i++) {
    const u = todays[Math.floor(Math.random() * todays.length)]
    if (u && !list.includes(u)) { u.lastSeen = now - Math.floor(Math.random() * 240_000); list.push(u) }
  }
  list = list.sort((a, b) => b.lastSeen - a.lastSeen)
  return { count: list.length, people: list.slice(0, 6).map((u) => ({ id: u.id, name: u.name, plus: plusActiveOn(u, TODAY) })) }
}

function notifications() {
  const out = []
  for (const r of data.reports.filter((x) => x.status === 'open').slice(0, 5))
    out.push({ id: r.id, kind: 'report', at: r.at, title: `Báo cáo: ${r.reason}`, text: `${nameOf(r.from)} báo cáo ${nameOf(r.about)}`, link: 'moderation', severity: r.severity })
  for (const t of data.tickets.filter((x) => x.status === 'open').slice(0, 4))
    out.push({ id: t.id, kind: 'ticket', at: t.at, title: `Phiếu hỗ trợ: ${t.subject}`, text: nameOf(t.user), link: 'support', severity: t.priority })
  for (const p of data.privacy.filter((x) => x.status === 'pending'))
    out.push({ id: p.id, kind: 'privacy', at: p.at, title: p.type === 'delete' ? 'Yêu cầu xoá dữ liệu' : 'Yêu cầu xuất dữ liệu', text: `${nameOf(p.user)} · hạn ${new Date(p.due).toLocaleDateString('vi-VN')}`, link: 'privacy', severity: 'medium' })
  for (const q of health().quotas.filter((x) => x.used / x.limit > 0.7))
    out.push({ id: 'q-' + q.name, kind: 'system', at: Date.now() - 600_000, title: `Hạn mức ${Math.round((q.used / q.limit) * 100)}%: ${q.name}`, text: `${q.used} / ${q.limit} ${q.unit}`, link: 'system', severity: 'medium' })
  return out.sort((a, b) => b.at - a.at)
}

function watch() {
  const k = kpis(data, 7)
  return {
    sample: true,
    dau: k.dauToday.value, dauChange: k.dauToday.change ?? 0, signupsToday: series(data, TODAY).at(-1).signups,
    plusSubscribers: k.subscribers.value, mrr: k.mrr.value, crashFree: data.releases[0].crashFree, openReports: openCounts().reports,
    goal: { label: 'MAU', value: k.mau.value, target: 220 }, spark: series(data, TODAY - 13).map((x) => x.dau),
    reports: data.reports.filter((x) => x.status === 'open').slice(0, 6).map((x) => ({ id: x.id, reason: x.reason, kind: x.kind, severity: x.severity, at: x.at })),
    services: health().services.map(({ name, state, latency }) => ({ name, state, latency })), maintenance: data.maintenance, minVersion: data.minVersion,
  }
}

function search(q) {
  const t = q.toLowerCase()
  if (t.length < 2) return { users: [], reports: [], tickets: [] }
  return {
    users: data.users.filter((u) => u.name.toLowerCase().includes(t) || u.id.includes(t) || u.province.toLowerCase().includes(t)).slice(0, 6).map(userView),
    reports: data.reports.filter((x) => x.id.includes(t) || x.reason.toLowerCase().includes(t)).slice(0, 4),
    tickets: data.tickets.filter((x) => x.id.includes(t) || x.subject.toLowerCase().includes(t)).slice(0, 4).map((x) => ({ ...x, userName: nameOf(x.user) })),
  }
}

const routes = []
const route = (method, pattern, fn) => routes.push({ method, pattern, fn })

route('GET', /^\/api\/overview$/, ({ q }) => overview(rangeOf(q)))
route('GET', /^\/api\/watch$/, () => watch())
route('GET', /^\/api\/live$/, () => ({ online: online(), counts: openCounts(), at: Date.now() }))
route('GET', /^\/api\/notifications$/, () => ({ items: notifications() }))
route('GET', /^\/api\/search$/, ({ q }) => search(str(q.get('q'), 60)))
route('GET', /^\/api\/definitions$/, () => DEFINITIONS)

route('GET', /^\/api\/analytics$/, ({ q }) => {
  const range = rangeOf(q)
  return { range, kpi: kpis(data, range), series: series(data, TODAY - range + 1).map(strip), previous: series(data, TODAY - 2 * range + 1, TODAY - range).map(strip),
    retention: retention(data), cohorts: cohorts(data), heatmap: heatmap(data, range), funnel: funnel(data), breakdowns: breakdowns(data), definitions: DEFINITIONS }
})

route('GET', /^\/api\/tasks$/, () => ({ tasks: data.tasks, counts: openCounts() }))
route('POST', /^\/api\/tasks$/, async ({ b, ip }) => {
    if (b.id) {
    const t = data.tasks.find((x) => x.id === b.id)
    if (!t) return [404, { error: 'Không có' }]
    if (typeof b.done === 'boolean') { t.done = b.done; log(b.done ? 'đã hoàn thành việc' : 'đã mở lại việc', 'tasks', t.title, ip) }
    if (b.remove) { data.tasks.splice(data.tasks.indexOf(t), 1); log('đã xoá việc', 'tasks', t.title, ip) }
  } else {
    const title = str(b.title, 120)
    if (!title) return [400, { error: 'Thiếu tên việc' }]
    const due = Number.isFinite(b.due) ? b.due : Date.now() + DAY
    data.tasks.unshift({ id: 't' + hex(3), title, due, done: false, tag: str(b.tag, 30) || 'Việc', link: null })
    log('đã thêm việc', 'tasks', title, ip)
  }
  return { tasks: data.tasks, counts: openCounts() }
})

route('GET', /^\/api\/users$/, ({ q }) => {
  const text = str(q.get('q'), 60).toLowerCase()
  const filter = q.get('filter') || 'all'
  const sort = q.get('sort') || 'lastSeen'
  const page = Math.max(0, Number(q.get('page')) || 0)
  let list = data.users.filter((u) => !text || u.name.toLowerCase().includes(text) || u.id.includes(text) || u.province.toLowerCase().includes(text) || u.device.toLowerCase().includes(text))
  if (filter === 'plus') list = list.filter((u) => plusActiveOn(u, TODAY))
  if (filter === 'active') list = list.filter((u) => u.active.slice(SPAN - 7).some(Boolean))
  if (filter === 'inactive') list = list.filter((u) => Date.now() - u.lastSeen > 30 * DAY)
  if (filter === 'new') list = list.filter((u) => u.joinDay > TODAY - 7)
  if (filter === 'disabled') list = list.filter((u) => u.status === 'disabled')
  if (filter === 'reported') list = list.filter((u) => data.reports.some((x) => x.about === u.id))
  const key = { lastSeen: (u) => -u.lastSeen, joined: (u) => -u.joined, memories: (u) => -u.memories, streak: (u) => -u.streak, name: (u) => u.name }[sort] ?? ((u) => -u.lastSeen)
  list = [...list].sort((a, b) => { const x = key(a), y = key(b); return typeof x === 'string' ? x.localeCompare(y, 'vi') : x - y })
  const counts = { all: data.users.length, plus: data.users.filter((u) => plusActiveOn(u, TODAY)).length,
    active: data.users.filter((u) => u.active.slice(SPAN - 7).some(Boolean)).length, new: data.users.filter((u) => u.joinDay > TODAY - 7).length,
    inactive: data.users.filter((u) => Date.now() - u.lastSeen > 30 * DAY).length, disabled: data.users.filter((u) => u.status === 'disabled').length,
    reported: new Set(data.reports.map((x) => x.about)).size }
  return { total: list.length, page, pageSize: 25, users: list.slice(page * 25, page * 25 + 25).map(userView), counts }
})
route('GET', /^\/api\/users\/(u\d+)$/, ({ m }) => {
  const u = userById(m[1])
  if (!u) return [404, { error: 'Không có' }]
  return userDetail(u)
})
route('POST', /^\/api\/users\/(u\d+)$/, async ({ m, b, ip }) => {
  const u = userById(m[1])
  if (!u) return [404, { error: 'Không có' }]
    if (b.status === 'active' || b.status === 'disabled') { u.status = b.status; log(b.status === 'disabled' ? 'đã khoá tài khoản' : 'đã mở khoá tài khoản', 'users', u.id, ip) }
  if (typeof b.note === 'string' && b.note.trim()) { u.notes.unshift({ at: Date.now(), who: ME, text: str(b.note, 500) }); log('đã thêm ghi chú', 'users', u.id, ip) }
  if (b.grantPlus === true && !plusActiveOn(u, TODAY)) {
    u.plus = { startDay: TODAY, plan: 'Tháng', cancelDay: null, badge: true, trial: true }
    log('đã tặng 7 ngày dùng thử Mori+', 'users', u.id, ip)
  }
  if (b.resetStreak === true) { log('đã khôi phục chuỗi ngày', 'users', u.id, ip); u.streak = Math.max(u.streak, u.bestStreak) }
  return userDetail(u)
})
function userDetail(u) {
  const days = []
  for (let d = SPAN - 30; d < SPAN; d++) days.push({ t: data.dayStart(d), active: u.active[d], memories: u.saved[d] })
  return { user: userView(u), notes: u.notes, days,
    reports: data.reports.filter((x) => x.about === u.id || x.from === u.id).map((x) => ({ ...x, fromName: nameOf(x.from), aboutName: nameOf(x.about) })),
    tickets: data.tickets.filter((x) => x.user === u.id), payments: data.payments.filter((p) => p.user === u.id).slice(0, 12),
    audit: data.audit.filter((a) => a.target === u.id).slice(0, 10) }
}

route('GET', /^\/api\/reports$/, () => {
  const handled = data.reports.filter((x) => x.handledAt)
  return { reports: data.reports.map((x) => ({ ...x, fromName: nameOf(x.from), aboutName: nameOf(x.about),
    aboutReports: data.reports.filter((y) => y.about === x.about).length })),
    avgResolutionH: handled.length ? sum(handled, (x) => x.handledAt - x.at) / handled.length / 3_600_000 : 0, definitions: DEFINITIONS }
})
route('POST', /^\/api\/reports\/bulk$/, async ({ b, ip }) => {
    const ids = Array.isArray(b.ids) ? b.ids.slice(0, 100) : []
  if (!['resolved', 'dismissed'].includes(b.status)) return [400, { error: 'Sai trạng thái' }]
  let n = 0
  for (const x of data.reports) if (ids.includes(x.id) && x.status === 'open') { x.status = b.status; x.handledAt = Date.now(); n++ }
  log(`${b.status === 'resolved' ? 'đã xử lý' : 'đã bỏ qua'} ${n} báo cáo`, 'moderation', ids.join(' '), ip)
  return { changed: n }
})
route('POST', /^\/api\/reports\/(rp\d+)$/, async ({ m, b, ip }) => {
  const x = data.reports.find((y) => y.id === m[1])
    if (!x || !['open', 'resolved', 'dismissed'].includes(b.status)) return [400, { error: 'Sai' }]
  x.status = b.status
  x.handledAt = b.status === 'open' ? null : Date.now()
  if (typeof b.note === 'string') x.note = str(b.note, 300)
  log(b.status === 'resolved' ? 'đã xử lý báo cáo' : b.status === 'dismissed' ? 'đã bỏ qua báo cáo' : 'đã mở lại báo cáo', 'moderation', x.id, ip)
  if (b.disableUser === true) { const u = userById(x.about); if (u) { u.status = 'disabled'; log('đã khoá tài khoản', 'users', u.id, ip) } }
  return { report: x }
})

route('GET', /^\/api\/support$/, () => {
  const replied = data.tickets.filter((t) => t.firstReplyMin != null)
  const rated = data.tickets.filter((t) => t.csat != null)
  return { tickets: data.tickets.map((t) => ({ ...t, userName: nameOf(t.user) })),
    firstResponseMin: replied.length ? sum(replied, (t) => t.firstReplyMin) / replied.length : 0,
    csat: rated.length ? sum(rated, (t) => t.csat) / rated.length : 0, rated: rated.length, definitions: DEFINITIONS }
})
route('POST', /^\/api\/support\/(tk\d+)$/, async ({ m, b, ip }) => {
  const t = data.tickets.find((x) => x.id === m[1])
  if (!t) return [404, { error: 'Không có' }]
    const reply = str(b.reply, 2000)
  if (reply) {
    t.messages.push({ from: 'team', text: reply, at: Date.now() })
    if (t.firstReplyMin == null) t.firstReplyMin = Math.round((Date.now() - t.at) / 60_000)
    if (t.status === 'open') t.status = 'pending'
    log('đã trả lời phiếu hỗ trợ', 'support', t.id, ip)
  }
  if (['open', 'pending', 'solved'].includes(b.status)) { t.status = b.status; log(`đã đổi phiếu sang "${b.status}"`, 'support', t.id, ip) }
  if (['high', 'medium', 'low'].includes(b.priority)) t.priority = b.priority
  return { ticket: { ...t, userName: nameOf(t.user) } }
})

route('GET', /^\/api\/privacy$/, () => ({ requests: data.privacy.map((p) => ({ ...p, userName: nameOf(p.user) })) }))
route('POST', /^\/api\/privacy\/(pv\d+)$/, async ({ m, b, ip }) => {
  const p = data.privacy.find((x) => x.id === m[1])
  if (!p) return [404, { error: 'Không có' }]
    if (b.status === 'done' && p.status !== 'done') {
    p.status = 'done'; p.doneAt = Date.now()
    log(p.type === 'delete' ? 'đã hoàn tất xoá dữ liệu' : 'đã xuất dữ liệu người dùng', 'privacy', p.user, ip)
  }
  return { request: { ...p, userName: nameOf(p.user) } }
})

route('GET', /^\/api\/content$/, () => ({ ...content(data), daily: series(data, TODAY - 29).map((x) => ({ t: x.t, memories: x.memories })),
  provinces: breakdowns(data).provinces }))

route('GET', /^\/api\/plus$/, () => {
  const k = kpis(data, 30)
  return { sample: true, prices: PRICE, ...plusSummary(data), kpi: k, definitions: DEFINITIONS,
    recent: data.users.filter((u) => u.plus).sort((a, b) => b.plus.startDay - a.plus.startDay).slice(0, 12).map(userView),
    cancelled: data.users.filter((u) => u.plus?.cancelDay != null).sort((a, b) => b.plus.cancelDay - a.plus.cancelDay).slice(0, 8).map(userView),
    note: 'Chưa có thanh toán thật: số liệu Mori+ là dữ liệu mẫu.' }
})

route('GET', /^\/api\/finance$/, ({ q }) => {
  const range = rangeOf(q)
  const from = TODAY - range + 1
  const filter = q.get('status') || 'all'
  const list = data.payments.filter((p) => p.day >= from && (filter === 'all' || p.status === filter))
  return { range, fee: PLAY_FEE, kpi: kpis(data, range), money: money(data, from), definitions: DEFINITIONS,
    daily: series(data, from).map((x) => ({ t: x.t, revenue: x.revenue, refunds: x.refunds })),
    months: plusSummary(data).months,
    counts: { all: data.payments.filter((p) => p.day >= from).length, paid: data.payments.filter((p) => p.day >= from && p.status === 'paid').length,
      refunded: data.payments.filter((p) => p.day >= from && p.status === 'refunded').length, failed: data.payments.filter((p) => p.day >= from && p.status === 'failed').length },
    payments: list.slice(0, 60).map((p) => ({ ...p, userName: nameOf(p.user) })) }
})
route('POST', /^\/api\/payments\/(pay\d+)\/refund$/, async ({ m, b, ip }) => {
  const p = data.payments.find((x) => x.id === m[1])
  if (!p || p.status !== 'paid') return [400, { error: 'Không hoàn được khoản này' }]
  p.status = 'refunded'
  log(`đã hoàn tiền ${p.amount.toLocaleString('vi-VN')} ₫`, 'billing', p.id, ip)
  return { payment: p }
})

route('GET', /^\/api\/billing$/, () => ({ promos: data.promos.map((x) => ({ ...x, used: data.payments.filter((p) => p.promo === x.code).length })), prices: PRICE, fee: PLAY_FEE }))
route('POST', /^\/api\/billing\/promos$/, async ({ b, ip }) => {
    if (b.code && typeof b.active === 'boolean') {
    const x = data.promos.find((p) => p.code === b.code)
    if (!x) return [404, { error: 'Không có' }]
    x.active = b.active
    log(b.active ? 'đã bật mã khuyến mãi' : 'đã tắt mã khuyến mãi', 'billing', x.code, ip)
  } else {
    const code = str(b.code, 20).toUpperCase()
    if (!/^[A-Z0-9]{4,20}$/.test(code)) return [400, { error: 'Mã gồm 4–20 chữ in hoa hoặc số' }]
    if (data.promos.some((p) => p.code === code)) return [400, { error: 'Mã đã có' }]
    const discount = Math.max(5, Math.min(90, Math.round(Number(b.discount) || 10)))
    data.promos.unshift({ code, discount, plan: b.plan === 'Tháng' ? 'Tháng' : 'Năm', limit: Math.max(1, Math.min(100000, Math.round(Number(b.limit) || 100))),
      active: true, expires: Date.now() + Math.max(1, Math.min(365, Number(b.days) || 30)) * DAY, created: Date.now() })
    log('đã tạo mã khuyến mãi', 'billing', code, ip)
  }
  return { promos: data.promos.map((x) => ({ ...x, used: data.payments.filter((p) => p.promo === x.code).length })) }
})

route('GET', /^\/api\/flags$/, () => ({ flags: data.flags, experiments: data.experiments }))
route('POST', /^\/api\/flags$/, async ({ b, ip }) => {
  const { key, on, rollout } = b
  const f = data.flags.find((x) => x.key === key)
  if (!f) return [404, { error: 'Không có' }]
  if (typeof on === 'boolean') { f.on = on; log(on ? 'đã bật cờ tính năng' : 'đã tắt cờ tính năng', 'features', key, ip) }
  if (Number.isFinite(rollout)) { f.rollout = Math.max(0, Math.min(100, Math.round(rollout))); log('đã đổi tỉ lệ phát hành', 'features', `${key} ${f.rollout}%`, ip) }
  return { flags: data.flags, experiments: data.experiments }
})
route('POST', /^\/api\/experiments\/(\w+)$/, async ({ m, b, ip }) => {
  const x = data.experiments.find((e) => e.key === m[1])
  if (!x) return [404, { error: 'Không có' }]
    if (['running', 'paused', 'done'].includes(b.status)) { x.status = b.status; log(`đã chuyển thử nghiệm sang "${b.status}"`, 'features', x.key, ip) }
  if (Number.isInteger(b.winner) && x.variants[b.winner]) { x.winner = b.winner; x.status = 'done'; log('đã chọn phương án thắng', 'features', `${x.key} ${x.variants[b.winner].name}`, ip) }
  return { flags: data.flags, experiments: data.experiments }
})

route('GET', /^\/api\/releases$/, () => ({ releases: data.releases, minVersion: data.minVersion, maintenance: data.maintenance,
  versions: breakdowns(data).versions }))
route('POST', /^\/api\/releases$/, async ({ b, ip }) => {
    if (typeof b.minVersion === 'string' && /^\d+\.\d+\.\d+$/.test(b.minVersion)) { data.minVersion = b.minVersion; log('đã đổi phiên bản tối thiểu', 'releases', b.minVersion, ip) }
  if (typeof b.maintenance === 'boolean') { data.maintenance = b.maintenance; log(b.maintenance ? 'đã bật chế độ bảo trì' : 'đã tắt chế độ bảo trì', 'releases', 'app', ip) }
  if (b.version && Number.isFinite(b.rollout)) {
    const r = data.releases.find((x) => x.version === b.version)
    if (r) { r.rollout = Math.max(0, Math.min(100, Math.round(b.rollout))); if (r.rollout > 0 && r.status === 'planned') r.status = 'rolling'; log('đã đổi tỉ lệ phát hành bản', 'releases', `${r.version} ${r.rollout}%`, ip) }
  }
  return { releases: data.releases, minVersion: data.minVersion, maintenance: data.maintenance, versions: breakdowns(data).versions }
})
// The watch and older consoles use this one.
route('POST', /^\/api\/settings$/, async ({ b, ip }) => {
    if (typeof b.minVersion === 'string' && /^\d+\.\d+\.\d+$/.test(b.minVersion)) { data.minVersion = b.minVersion; log('đã đổi phiên bản tối thiểu', 'releases', b.minVersion, ip) }
  if (typeof b.maintenance === 'boolean') { data.maintenance = b.maintenance; log(b.maintenance ? 'đã bật chế độ bảo trì' : 'đã tắt chế độ bảo trì', 'releases', 'app', ip) }
  return health()
})

route('GET', /^\/api\/announcements$/, () => ({ announcements: data.announcements.map(withReach), audiences: audiences(),
  note: 'Chưa nối dịch vụ gửi thông báo (Firebase Cloud Messaging): thông báo chỉ lưu ở đây.' }))
route('POST', /^\/api\/announcements$/, async ({ b, ip }) => {
    if (b.id && b.cancel) {
    const a = data.announcements.find((x) => x.id === b.id)
    if (a && a.state === 'scheduled') { a.state = 'draft'; log('đã huỷ hẹn giờ thông báo', 'announcements', a.title, ip) }
  } else {
    const title = str(b.title, 80), text = str(b.body, 300)
    if (!title || !text) return [400, { error: 'Thiếu tiêu đề hoặc nội dung' }]
    const when = Number.isFinite(b.at) && b.at > Date.now() ? b.at : null
    const a = { id: 'an' + hex(3), title, body: text, audience: Object.keys(audiences()).includes(b.audience) ? b.audience : 'Tất cả',
      channel: b.channel === 'Thông báo đẩy' ? 'Thông báo đẩy' : 'Trong app', at: when ?? Date.now(), state: when ? 'scheduled' : 'draft', reach: 0, opened: 0 }
    data.announcements.unshift(a)
    log(when ? 'đã hẹn giờ thông báo' : 'đã soạn thông báo', 'announcements', title, ip)
  }
  return { announcements: data.announcements.map(withReach), audiences: audiences() }
})
function audiences() {
  return { 'Tất cả': data.users.filter((u) => u.status === 'active').length, 'Mori+': data.users.filter((u) => plusActiveOn(u, TODAY)).length,
    'Không hoạt động 14 ngày': data.users.filter((u) => Date.now() - u.lastSeen > 14 * DAY).length,
    'Người mới 7 ngày': data.users.filter((u) => u.joinDay > TODAY - 7).length }
}
function withReach(a) {
  const size = audiences()[a.audience] ?? 0
  return { ...a, audienceSize: size, reach: a.state === 'sent' ? size : 0, opened: a.state === 'sent' ? Math.round(size * (a.channel === 'Thông báo đẩy' ? 0.31 : 0.58)) : 0 }
}

route('GET', /^\/api\/team$/, () => ({ team: data.team, roles: data.roles, perms: data.perms, matrix: data.matrix }))
route('POST', /^\/api\/team$/, async ({ b, ip }) => {
    const role = data.roles.find((r) => r.key === b.role)?.key
  if (b.id) {
    const m = data.team.find((x) => x.id === b.id)
    if (!m || !role || m.role === 'owner') return [400, { error: 'Không đổi được' }]
    m.role = role; log('đã đổi vai trò', 'team', `${m.name} → ${role}`, ip)
  } else {
    const name = str(b.name, 60)
    if (!name || !role || role === 'owner') return [400, { error: 'Thiếu tên hoặc vai trò' }]
    data.team.push({ id: 'a' + hex(3), name, role, lastSeen: null, twoFactor: false, since: Date.now(), invited: true })
    log('đã mời thành viên', 'team', `${name} (${role})`, ip)
  }
  return { team: data.team, roles: data.roles, perms: data.perms, matrix: data.matrix }
})

route('GET', /^\/api\/audit$/, ({ q }) => {
  const text = str(q.get('q'), 60).toLowerCase(), area = q.get('area') || 'all', who = q.get('who') || 'all'
  const list = data.audit.filter((a) => (area === 'all' || a.area === area) && (who === 'all' || a.who === who) &&
    (!text || a.what.toLowerCase().includes(text) || String(a.target).toLowerCase().includes(text) || a.who.toLowerCase().includes(text)))
  return { total: list.length, audit: list.slice(0, 300), areas: [...new Set(data.audit.map((a) => a.area))], people: [...new Set(data.audit.map((a) => a.who))] }
})

route('GET', /^\/api\/integrations$/, () => ({ integrations: data.integrations }))
route('POST', /^\/api\/integrations$/, async ({ b, ip }) => {
    const x = data.integrations.find((i) => i.key === b.key)
  if (!x) return [404, { error: 'Không có' }]
  if (b.sync) { x.lastSync = Date.now(); log('đã đồng bộ lại', 'integrations', x.name, ip) }
  return { integrations: data.integrations }
})

route('GET', /^\/api\/health$/, () => health())
route('GET', /^\/api\/system$/, () => ({ ...health(), load: series(data, TODAY - 29).map((x) => ({ t: x.t, reads: x.reads, writes: x.writes, tiles: x.tiles })),
  releases: data.releases }))

route('GET', /^\/api\/config$/, () => ({ settings: data.settings }))
route('POST', /^\/api\/config$/, async ({ b, ip }) => {
    const s = data.settings
  const changed = []
  for (const [k, v] of Object.entries(b)) {
    if (!(k in s)) continue
    if (typeof s[k] === 'boolean' && typeof v === 'boolean') { s[k] = v; changed.push(k) }
    else if (typeof s[k] === 'number' && Number.isFinite(v)) { s[k] = Math.max(0, Math.min(100000, Math.round(v))); changed.push(k) }
    else if (typeof s[k] === 'string' && typeof v === 'string') {
      const val = str(v, 200)
      if (/Url$/.test(k) && val && !/^https:\/\/[^\s]+$/.test(val)) return [400, { error: 'Đường dẫn phải bắt đầu bằng https://' }]
      s[k] = val; changed.push(k)
    }
  }
  if (changed.length) log('đã đổi cài đặt', 'settings', changed.join(', '), ip)
  return { settings: s }
})

route('GET', /^\/api\/export\/users\.csv$/, () => ['csv', 'mori-nguoi-dung.csv', [
  ['Mã', 'Tên', 'Ngày đăng ký', 'Lần cuối mở app', 'Ký ức', 'Bạn', 'Chuỗi', 'Tỉnh thành', 'Thiết bị', 'Android', 'Phiên bản', 'Mori+', 'Trạng thái'],
  ...data.users.map((u) => { const v = userView(u); return [v.id, v.name, new Date(v.joined).toISOString(), new Date(v.lastSeen).toISOString(), v.memories, v.friends, v.streak,
    v.province, v.device, v.platform, v.appVersion, v.plus?.active ? v.plus.plan : '', v.status] })]])
route('GET', /^\/api\/export\/payments\.csv$/, () => ['csv', 'mori-thanh-toan.csv', [
  ['Mã', 'Người dùng', 'Gói', 'Số tiền (₫)', 'Thời điểm', 'Trạng thái', 'Mã khuyến mãi'],
  ...data.payments.map((p) => [p.id, p.user, p.plan, p.amount, new Date(p.at).toISOString(), p.status, p.promo ?? ''])]])
route('GET', /^\/api\/export\/audit\.csv$/, () => ['csv', 'mori-nhat-ky.csv', [
  ['Thời điểm', 'Người làm', 'Việc', 'Khu vực', 'Đối tượng', 'IP'], ...data.audit.map((a) => [new Date(a.at).toISOString(), a.who, a.what, a.area, a.target, a.ip])]])


/**
 * Answers one API call: [path] like "/api/overview", [query] a URLSearchParams, [body] the parsed JSON body (POST).
 * Returns { status, body } or { csv: [name, rows] }.
 */
async function handle(method, path, query, body = {}, ip = '') {
  for (const r of routes) {
    if (r.method !== method) continue
    const m = path.match(r.pattern)
    if (!m) continue
    const out = await r.fn({ q: query, m, b: body ?? {}, ip })
    if (Array.isArray(out) && out[0] === 'csv') return { csv: [out[1], out[2]] }
    if (Array.isArray(out) && typeof out[0] === 'number') return { status: out[0], body: out[1] }
    return { status: 200, body: out }
  }
  return { status: 404, body: { error: 'Không có' } }
}

return { handle, log }
}
