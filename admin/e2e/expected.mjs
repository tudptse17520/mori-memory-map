// UI21 Pha 3: what every page should show for the dataset, written again from the definitions on the pages, NOT from
// src/backend/liveDerive.ts or liveMetrics.ts, so a mistake there shows up as a difference.
import { dayKey, daysAgo } from './dataset.mjs'

const isDay = (k) => /^\d{4}-\d{2}-\d{2}$/.test(k)

export function expected(ds) {
  const today = new Date(ds.today + 'T12:00:00')
  const key = (n) => dayKey(daysAgo(today, n))
  const days = (u) => (u.activeDays ?? []).filter(isDay)
  const inRange = (u, from, to) => days(u).some((k) => k >= key(from) && k <= key(to))
  const users = ds.users
  const activeToday = users.filter((u) => days(u).includes(ds.today)).length
  const wau = users.filter((u) => inRange(u, 6, 0)).length
  const mau = users.filter((u) => inRange(u, 29, 0)).length
  const signups30 = users.filter((u) => u.createdAt && dayKey(u.createdAt) >= key(29)).length
  let dauSum = 0
  for (let n = 0; n < 30; n++) dauSum += users.filter((u) => days(u).includes(key(n))).length
  const latest = (u) => days(u).reduce((m, k) => (k > m ? k : m), '')
  const usersTabs = {
    'Tất cả': users.length,
    'Hôm nay': users.filter((u) => latest(u) === ds.today).length,
    '7 ngày': users.filter((u) => latest(u) >= key(6)).length,
    'Vắng 30 ngày': users.filter((u) => !latest(u) || latest(u) < key(29)).length,
    'Nhãn Mori+': users.filter((u) => u.plusBadge).length,
  }
  const open = ds.reports.filter((r) => r.status === 'open').length
  // Health: the 30 days ending today.
  let s = 0, c = 0, a = 0
  for (const sig of ds.signals) for (const [k, h] of Object.entries(sig.health)) { const d = k.slice(0, 10); if (d >= key(29) && d <= ds.today) { s += h.s; c += h.c; a += h.a } }
  const crashFree = s ? Math.round(((s - c) / s) * 10000) / 100 : null
  const anr = s ? Math.round((a / s) * 10000) / 100 : null
  const withStats = ds.signals.filter((x) => x.stats)
  const sum = (f) => withStats.reduce((n, x) => n + f(x.stats), 0)
  const support = ds.tickets.filter((t) => t.kind === 'support'), privacy = ds.tickets.filter((t) => t.kind !== 'support')
  const box = (list) => ({ 'Mới': list.filter((t) => t.status === 'open').length, 'Chờ người dùng': list.filter((t) => t.status === 'pending').length,
    'Xong': list.filter((t) => t.status === 'solved').length, 'Đã trả lời': list.filter((t) => t.lastFrom === 'admin' || t.status === 'solved').length })
  return {
    overview: { hero: { 'mở app hôm nay': activeToday, 'trong 7 ngày': wau, 'hồ sơ mới 30 ngày': signups30, 'báo cáo chờ': open },
      kpi: { 'Mở app hôm nay': activeToday, 'MAU': mau, 'Hồ sơ': users.length, 'Báo cáo chờ': open, 'Phiếu mới': ds.tickets.filter((t) => t.status === 'open').length,
        'Ký ức': sum((x) => x.memories), 'Việc chưa xong': ds.tasks.filter((t) => !t.done).length, 'Phiên không lỗi': crashFree } },
    analytics: { kpi: { 'MAU': mau, 'DAU trung bình': Math.round((dauSum / 30) * 10) / 10, 'Hồ sơ mới': signups30, 'Đã gửi thiết bị': ds.signals.filter((x) => x.device).length } },
    users: { tabs: usersTabs },
    moderation: { tabs: { 'Chờ xử lý': open, 'Đã xử lý': ds.reports.filter((r) => r.status === 'resolved').length, 'Đã bỏ qua': ds.reports.filter((r) => r.status === 'dismissed').length } },
    support: { kpi: box(support) },
    privacy: { kpi: box(privacy) },
    tasks: { tabs: { 'Chưa xong': ds.tasks.filter((t) => !t.done).length, 'Đã xong': ds.tasks.filter((t) => t.done).length, 'Tất cả': ds.tasks.length } },
    content: { kpi: { 'Tổng ký ức': sum((x) => x.memories), 'Video': sum((x) => x.videos), 'Lời kể': sum((x) => x.voice) } },
    releases: { kpi: { 'Phiên không lỗi': crashFree, 'ANR': anr } },
    system: { kpi: { 'Phiên không lỗi': crashFree, 'ANR': anr, 'Lần mở app': s } },
    plus: { kpi: { 'Hiện nhãn Mori+': users.filter((u) => u.plusBadge).length, 'Đang tạm dừng': Object.entries(ds.control.flags).filter(([key, value]) => key !== 'games' && value === false).length } },
    announcements: { count: ds.notices.length },
    audit: { rows: ds.log.length },
    team: { watches: ds.watches.length },
  }
}
