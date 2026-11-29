// UI21 Pha 3: a fixed, made-up dataset for the emulator (no real person). Same seed → same data. Some documents are
// deliberately awkward: missing fields, bad day strings, unsorted active days, health outside the 35-day window.

export function rng(seed) {
  let s = seed >>> 0
  return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 2 ** 32 }
}

const pad = (n) => String(n).padStart(2, '0')
export const dayKey = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
export const daysAgo = (today, n) => { const d = new Date(today); d.setDate(d.getDate() - n); return d }

const MODELS = ['Samsung SM-F741N', 'Samsung SM-A566B', 'Xiaomi Redmi Note 15', 'OPPO A79', 'Google Pixel 9']
const PROVINCES = ['TP. Hồ Chí Minh', 'Hà Nội', 'Đà Nẵng', 'Cần Thơ', 'Huế']
const SOURCES = ['friend', 'play', 'tiktok', 'facebook', 'search']
const REASONS = ['spam', 'harassment', 'inappropriate', 'other']

export function makeDataset(today = new Date(), seed = 2111) {
  const r = rng(seed)
  const pick = (a) => a[Math.floor(r() * a.length)]
  const users = [], signals = []
  for (let i = 1; i <= 40; i++) {
    const uid = 'u' + pad(i)
    const created = daysAgo(today, Math.floor(r() * 50))
    created.setHours(9, 0, 0, 0)
    const days = new Set()
    for (let k = 0; k < 35; k++) if (r() < (i % 4 === 0 ? 0.6 : 0.25)) { const d = daysAgo(today, k); if (d >= created) days.add(dayKey(d)) }
    let activeDays = [...days].sort()
    if (i === 7) activeDays = [dayKey(daysAgo(today, 0)), dayKey(daysAgo(today, 3)), dayKey(daysAgo(today, 30))] // newest first: unsorted on purpose
    if (i === 8) activeDays = [...activeDays, 'bad', '2026/11/01'] // bad entries are ignored
    const u = { uid, displayName: 'Người dùng ' + pad(i), createdAt: created, updatedAt: created, plusBadge: i % 5 === 0 }
    if (i !== 39) u.activeDays = activeDays // u39: no activeDays field
    if (i === 40) delete u.createdAt // u40: no createdAt
    users.push(u)
    if (i <= 30) {
      const code = i <= 20 ? 18 : 17
      const health = {}
      for (let k = 0; k < 40; k += 3) {
        const s = 1 + Math.floor(r() * 4), c = r() < 0.15 ? 1 : 0, a = r() < 0.08 ? 1 : 0
        health[`${dayKey(daysAgo(today, k))}_${code}`] = { s, c, a }
      }
      signals.push({ uid,
        device: i === 30 ? undefined : { model: pick(MODELS), android: 33 + (i % 4), appVersion: code === 18 ? '0.18.0' : '0.17.0', appCode: code, lang: i % 6 === 0 ? 'en' : 'vi' },
        stats: i === 29 ? undefined : { memories: 3 + i, photos: 5 + 2 * i, videos: i % 3, voice: i % 4 === 0 ? 1 : 0, notes: i % 2, places: Math.floor(i / 2), capsules: i % 7 === 0 ? 1 : 0, storageKb: 1500 * i },
        health, province: i % 3 === 0 ? undefined : PROVINCES[i % PROVINCES.length], source: i % 4 === 0 ? undefined : SOURCES[i % SOURCES.length] })
    }
  }
  const reports = []
  for (let i = 1; i <= 10; i++) {
    const status = i <= 5 ? 'open' : i <= 8 ? 'resolved' : 'dismissed'
    reports.push({ id: `u${pad(i + 10)}_u${pad(i)}`, reporterUid: `u${pad(i + 10)}`, targetUid: `u${pad(i)}`, shareId: null, reason: REASONS[i % 4],
      createdAt: daysAgo(today, i), status, ...(status !== 'open' ? { handledAt: daysAgo(today, 0), handledBy: 'owner' } : {}) })
  }
  const kinds = ['support', 'support', 'support', 'support', 'export', 'delete', 'support', 'export']
  const statuses = ['open', 'open', 'pending', 'solved', 'open', 'pending', 'solved', 'solved']
  const tickets = kinds.map((kind, i) => ({ id: 'tk' + pad(i + 1) + 'aaaaaa', uid: 'u' + pad(i + 1), name: 'Người dùng ' + pad(i + 1), kind, category: 'bug',
    subject: 'Phiếu ' + (i + 1), status: statuses[i], createdAt: daysAgo(today, i + 1), updatedAt: daysAgo(today, i), lastFrom: i % 2 ? 'admin' : 'user', appVersion: '0.18.0' }))
  const tasks = [
    { id: 't1', title: 'Việc 1', tag: 'moderation', due: daysAgo(today, 2), done: false },
    { id: 't2', title: 'Việc 2', tag: 'support', due: daysAgo(today, -3), done: false },
    { id: 't3', title: 'Việc 3', tag: 'release', due: null, done: false },
    { id: 't4', title: 'Việc 4', tag: 'other', due: daysAgo(today, 5), done: true },
    { id: 't5', title: 'Việc 5', tag: 'privacy', due: null, done: true },
  ]
  const notices = [
    { id: 'n1', title: 'Thẻ 1', body: 'Nội dung', audience: 'all', kind: 'inapp', postedAt: daysAgo(today, 3), removedAt: daysAgo(today, 2) },
    { id: 'n2', title: 'Đẩy 1', body: 'Nội dung', audience: 'plus', kind: 'push', postedAt: daysAgo(today, 1), removedAt: null },
    { id: 'n3', title: 'Thẻ 2', body: 'Nội dung', audience: 'all', postedAt: daysAgo(today, 0), removedAt: null },
  ]
  const control = { maintenance: false, maintenanceMessage: '', minVersionCode: 16, flags: { jar: false, games: false, world3d: true },
    announcement: { id: 'n3', title: 'Thẻ 2', body: 'Nội dung', audience: 'all', active: true }, updatedAt: daysAgo(today, 0), updatedBy: 'owner' }
  const log = Array.from({ length: 15 }, (_, i) => ({ id: 'l' + pad(i + 1), at: daysAgo(today, i), by: 'owner', what: i === 3 ? '=HYPERLINK("x")' : 'việc ' + (i + 1), area: 'control', target: 'app' }))
  const watches = [{ uid: 'watch1', linkedBy: 'owner', linkedAt: daysAgo(today, 1), code: 'K7M24Q', model: 'Galaxy Watch8' }]
  return { today: dayKey(today), users, signals, reports, tickets, tasks, notices, control, log, watches }
}
