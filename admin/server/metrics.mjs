// Metrics for the Mori admin console, all counted from the per-person, per-day simulation in sample.mjs. Each one has
// a written definition (DEFINITIONS), shown next to the number on the console, so the figures can be checked.
import { DAY, PLAY_FEE, PRICE, PROVINCES, SPAN } from './sample.mjs'

export const DEFINITIONS = {
  dau: 'Người hoạt động trong ngày: số người mở Mori ít nhất một lần trong ngày đó (theo giờ Việt Nam).',
  activeUsers: 'Người hoạt động: số người khác nhau đã mở Mori ít nhất một lần trong khoảng thời gian đang chọn.',
  avgDau: 'DAU trung bình: trung bình số người hoạt động mỗi ngày trong khoảng đang chọn.',
  wau: 'WAU: số người khác nhau đã mở Mori trong 7 ngày gần nhất, tính cả hôm nay.',
  mau: 'MAU: số người khác nhau đã mở Mori trong 30 ngày gần nhất, tính cả hôm nay.',
  stickiness: 'Độ gắn bó = DAU trung bình 30 ngày ÷ MAU. Cho biết người dùng tháng mở app bao nhiêu phần ngày.',
  signups: 'Đăng ký mới: số tài khoản được tạo trong khoảng đang chọn.',
  memories: 'Ký ức mới: số ký ức được lưu trong khoảng đang chọn (ảnh, video, lời kể, ghi chú).',
  mrr: 'MRR (doanh thu định kỳ tháng): tổng giá trị một tháng của mọi gói Mori+ đang trả tiền. Gói năm tính 349.000 ₫ ÷ 12. Không tính người đang dùng thử.',
  arr: 'ARR = MRR × 12.',
  arppu: 'ARPPU = MRR ÷ số người đang trả tiền.',
  ltv: 'LTV ước tính = ARPPU ÷ tỉ lệ rời bỏ tháng (30 ngày gần nhất).',
  churn: 'Tỉ lệ rời bỏ = số gói Mori+ huỷ trong khoảng ÷ số gói đang hoạt động ở đầu khoảng.',
  conversion: 'Tỉ lệ chuyển đổi = người đang có Mori+ (kể cả dùng thử) ÷ tổng tài khoản.',
  gross: 'Doanh thu gộp: tổng các khoản thanh toán thành công trong khoảng (kể cả khoản sau đó hoàn tiền).',
  refunds: 'Hoàn tiền: tổng các khoản đã hoàn trong khoảng.',
  fee: 'Phí Google Play: 15% của (doanh thu gộp − hoàn tiền), mức phí cho gói đăng ký.',
  net: 'Doanh thu ròng = doanh thu gộp − hoàn tiền − phí Google Play.',
  retention: 'Giữ chân ngày N: trong những người đã đăng ký từ N ngày trở lên, tỉ lệ người mở app đúng ngày thứ N sau ngày đăng ký.',
  crashFree: 'Phiên không lỗi: tỉ lệ phiên dùng app không bị dừng đột ngột (theo bản phát hành).',
  firstResponse: 'Phản hồi đầu: thời gian trung bình từ lúc người dùng gửi phiếu tới lần trả lời đầu tiên.',
  csat: 'Hài lòng (CSAT): điểm trung bình 1–5 người dùng chấm sau khi phiếu được giải quyết.',
  resolution: 'Thời gian xử lý báo cáo: trung bình từ lúc nhận báo cáo tới lúc xử lý hoặc bỏ qua.',
}

const sum = (a, f) => a.reduce((s, x) => s + f(x), 0)
const today = SPAN - 1

function inTrial(u, d) {
  return u.plus && u.plus.trial && d >= u.plus.startDay && d < u.plus.startDay + 7
}
export function plusActiveOn(u, d) {
  return !!u.plus && d >= u.plus.startDay && (u.plus.cancelDay == null || d < u.plus.cancelDay)
}
function payingOn(u, d) {
  return plusActiveOn(u, d) && !inTrial(u, d)
}
function monthly(plan) {
  return plan === 'Năm' ? PRICE['Năm'] / 12 : PRICE['Tháng']
}

/** One row per day for days [from, to]: everything that can be counted per day. */
export function series(data, from, to = today) {
  const out = []
  for (let d = Math.max(0, from); d <= to; d++) {
    let dau = 0, signups = 0, memories = 0, plusStarts = 0, cancels = 0
    for (const u of data.users) {
      if (u.active[d]) dau++
      if (u.joinDay === d) signups++
      memories += u.saved[d]
      if (u.plus?.startDay === d) plusStarts++
      if (u.plus?.cancelDay === d) cancels++
    }
    const paid = data.payments.filter((p) => p.day === d && p.status !== 'failed')
    out.push({
      t: data.dayStart(d), d, dau, signups, memories, plusStarts, cancels,
      revenue: sum(paid, (p) => p.amount), refunds: sum(paid.filter((p) => p.status === 'refunded'), (p) => p.amount),
      // Backend load follows activity: the factors are what the app does per person and per memory.
      reads: dau * 140 + memories * 24, writes: dau * 6 + memories * 9, tiles: dau * 310,
    })
  }
  return out
}

function uniqueActive(data, from, to) {
  let n = 0
  for (const u of data.users) {
    for (let d = Math.max(0, from); d <= to; d++) if (u.active[d]) { n++; break }
  }
  return n
}

function payingCount(data, d) { return data.users.filter((u) => payingOn(u, d)).length }
function mrrOn(data, d) { return Math.round(sum(data.users.filter((u) => payingOn(u, d)), (u) => monthly(u.plus.plan))) }

/** Money for a period of days [from, to]: gross, refunds, Play fee and net, exactly from the payments. */
export function money(data, from, to = today) {
  const ps = data.payments.filter((p) => p.day >= from && p.day <= to)
  const gross = sum(ps.filter((p) => p.status !== 'failed'), (p) => p.amount)
  const refunds = sum(ps.filter((p) => p.status === 'refunded'), (p) => p.amount)
  const fee = Math.round((gross - refunds) * PLAY_FEE)
  return { gross, refunds, fee, net: gross - refunds - fee, count: ps.filter((p) => p.status === 'paid').length,
    failed: ps.filter((p) => p.status === 'failed').length }
}

function change(now, before) {
  return before === 0 ? (now === 0 ? 0 : null) : (now - before) / before
}

/** Headline numbers for the last [range] days, each with the change against the [range] days before. */
export function kpis(data, range) {
  const from = today - range + 1, prevFrom = from - range, prevTo = from - 1
  const cur = series(data, from), prev = series(data, prevFrom, prevTo)
  const avg = (s) => (s.length ? sum(s, (x) => x.dau) / s.length : 0)
  const total = (s, k) => sum(s, (x) => x[k])
  const mrr = mrrOn(data, today), mrrBefore = mrrOn(data, from - 1)
  const paying = payingCount(data, today)
  const subsStart = data.users.filter((u) => plusActiveOn(u, from - 1)).length
  const cancels = data.users.filter((u) => u.plus?.cancelDay != null && u.plus.cancelDay >= from && u.plus.cancelDay <= today).length
  const subs30 = data.users.filter((u) => plusActiveOn(u, today - 30)).length
  const cancels30 = data.users.filter((u) => u.plus?.cancelDay != null && u.plus.cancelDay > today - 30).length
  const monthlyChurn = subs30 ? cancels30 / subs30 : 0
  const arppu = paying ? mrr / paying : 0
  const m = money(data, from), mp = money(data, prevFrom, prevTo)
  const mau = uniqueActive(data, today - 29, today)
  const dauToday = cur.at(-1).dau
  return {
    range,
    activeUsers: { value: uniqueActive(data, from, today), change: change(uniqueActive(data, from, today), uniqueActive(data, prevFrom, prevTo)) },
    avgDau: { value: Math.round(avg(cur) * 10) / 10, change: change(avg(cur), avg(prev)) },
    dauToday: { value: dauToday, change: change(dauToday, cur.at(-8)?.dau ?? 0) },
    signups: { value: total(cur, 'signups'), change: change(total(cur, 'signups'), total(prev, 'signups')) },
    memories: { value: total(cur, 'memories'), change: change(total(cur, 'memories'), total(prev, 'memories')) },
    plusStarts: { value: total(cur, 'plusStarts'), change: change(total(cur, 'plusStarts'), total(prev, 'plusStarts')) },
    mrr: { value: mrr, change: change(mrr, mrrBefore) },
    arr: { value: mrr * 12 },
    paying: { value: paying },
    subscribers: { value: data.users.filter((u) => plusActiveOn(u, today)).length },
    trials: { value: data.users.filter((u) => inTrial(u, today)).length },
    arppu: { value: Math.round(arppu) },
    ltv: { value: monthlyChurn > 0 ? Math.round(arppu / monthlyChurn) : null },
    churn: { value: subsStart ? cancels / subsStart : 0, cancels, base: subsStart },
    conversion: { value: data.users.filter((u) => plusActiveOn(u, today)).length / data.users.length },
    gross: { value: m.gross, change: change(m.gross, mp.gross) },
    refunds: { value: m.refunds },
    fee: { value: m.fee },
    net: { value: m.net, change: change(m.net, mp.net) },
    wau: { value: uniqueActive(data, today - 6, today) },
    mau: { value: mau },
    stickiness: { value: mau ? avg(series(data, today - 29)) / mau : 0 },
    users: { value: data.users.length },
    disabled: { value: data.users.filter((u) => u.status === 'disabled').length },
  }
}

export function retention(data) {
  const at = (n) => {
    const base = data.users.filter((u) => u.joinDay + n <= today)
    return { day: n, value: base.length ? base.filter((u) => u.active[u.joinDay + n]).length / base.length : 0, base: base.length }
  }
  return [at(1), at(3), at(7), at(14), at(30)]
}

/** Weekly cohorts of the last 8 sign-up weeks; cell k = share of the cohort active at least once in week k after. */
export function cohorts(data) {
  const out = []
  for (let w = 7; w >= 0; w--) {
    const start = today - (w + 1) * 7 + 1, end = start + 6
    const members = data.users.filter((u) => u.joinDay >= start && u.joinDay <= end)
    const row = []
    for (let k = 0; k <= w; k++) {
      const ws = start + k * 7, we = Math.min(today, ws + 6)
      const n = members.filter((u) => { for (let d = Math.max(ws, u.joinDay); d <= we; d++) if (u.active[d]) return true; return false }).length
      row.push(members.length ? Math.round((n / members.length) * 1000) / 10 : 0)
    }
    out.push({ week: data.dayStart(start), size: members.length, row })
  }
  return out
}

/** When people use Mori: active person-days spread over weekday × hour, from each person's own daily rhythm. */
export function heatmap(data, range) {
  const grid = Array.from({ length: 7 }, () => new Array(24).fill(0))
  const PEAKS = [0.2, 0.1, 0.05, 0.05, 0.05, 0.1, 0.4, 0.9, 1.1, 0.9, 0.8, 1.0, 1.5, 1.2, 0.9, 0.8, 0.9, 1.1, 1.4, 1.8, 2.3, 2.6, 2.0, 0.9]
  const peakSum = PEAKS.reduce((s, x) => s + x, 0)
  for (const u of data.users) {
    for (let d = today - range + 1; d <= today; d++) {
      if (!u.active[d]) continue
      const wd = (new Date(data.dayStart(d)).getDay() + 6) % 7
      // Hour from a stable hash of person and day, shaped by the daily peaks.
      let h = ((parseInt(u.id.slice(1), 10) * 2654435761 + d * 40503) >>> 0) / 4294967296 * peakSum
      let hour = 0
      while (hour < 23 && h > PEAKS[hour]) { h -= PEAKS[hour]; hour++ }
      grid[wd][hour]++
    }
  }
  return grid
}

function share(list, key) {
  const m = new Map()
  for (const x of list) m.set(x[key], (m.get(x[key]) || 0) + 1)
  return [...m.entries()].map(([name, count]) => ({ name, count, share: count / Math.max(1, list.length) })).sort((a, b) => b.count - a.count)
}

export function breakdowns(data) {
  const mauUsers = data.users.filter((u) => { for (let d = today - 29; d <= today; d++) if (u.active[d]) return true; return false })
  return {
    base: mauUsers.length,
    devices: share(mauUsers, 'device'),
    platforms: share(mauUsers, 'platform'),
    versions: share(mauUsers, 'appVersion'),
    sources: share(data.users, 'source'),
    langs: share(data.users, 'lang'),
    provinces: PROVINCES.map((p) => {
      const us = data.users.filter((u) => u.province === p)
      return { name: p, users: us.length, active: us.filter((u) => mauUsers.includes(u)).length, memories: sum(us, (u) => u.memories),
        plus: us.filter((u) => plusActiveOn(u, today)).length }
    }).sort((a, b) => b.users - a.users),
  }
}

export function funnel(data) {
  const all = data.users
  return [
    { step: 'Tạo tài khoản', value: all.length },
    { step: 'Lưu ký ức đầu tiên', value: all.filter((u) => u.memories > 0).length },
    { step: 'Có ít nhất 1 bạn', value: all.filter((u) => u.friends > 0).length },
    { step: 'Bật đồng bộ', value: all.filter((u) => u.syncOn).length },
    { step: 'Từng dùng Mori+', value: all.filter((u) => u.plus).length },
  ]
}

export function content(data) {
  let photos = 0, videos = 0, voice = 0, notes = 0, storage = 0
  for (const u of data.users) {
    const p = Math.round(u.memories * u.photoShare), v = Math.round(u.memories * u.videoShare)
    const vo = u.plus ? Math.round((u.memories - p - v) * 0.5) : 0
    photos += p; videos += v; voice += vo; notes += u.memories - p - v - vo; storage += u.storageMb
  }
  return { total: photos + videos + voice + notes, photos, videos, voice, notes, storageMb: storage,
    perUser: sum(data.users, (u) => u.memories) / data.users.length,
    top: [...data.users].sort((a, b) => b.memories - a.memories).slice(0, 8).map((u) => ({ id: u.id, name: u.name, memories: u.memories, streak: u.bestStreak })) }
}

export function plusSummary(data) {
  const months = []
  for (let k = 11; k >= 0; k--) {
    const d = today - k * 30
    const m = money(data, d - 29, d)
    months.push({ t: data.dayStart(d), mrr: mrrOn(data, d), subscribers: data.users.filter((u) => plusActiveOn(u, d)).length,
      paying: payingCount(data, d), gross: m.gross, net: m.net })
  }
  const active = data.users.filter((u) => plusActiveOn(u, today))
  return {
    months,
    byPlan: Object.keys(PRICE).map((plan) => ({ plan, price: PRICE[plan], count: active.filter((u) => u.plus.plan === plan).length,
      mrr: Math.round(sum(active.filter((u) => u.plus.plan === plan && payingOn(u, today)), () => monthly(plan))) })),
    badgeShown: active.filter((u) => u.plus.badge).length,
    trials: active.filter((u) => inTrial(u, today)).length,
    trialConversion: (() => {
      const ended = data.users.filter((u) => u.plus?.trial && u.plus.startDay + 7 <= today)
      return ended.length ? ended.filter((u) => u.plus.cancelDay == null || u.plus.cancelDay > u.plus.startDay + 7).length / ended.length : 0
    })(),
  }
}

export { today as TODAY, payingOn, inTrial, mrrOn }
