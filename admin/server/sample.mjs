// Sample data for the Mori admin console (owner decision 2026-11-13: sample data first). Deterministic (seeded),
// made-up people only; nothing is read from a real account.
//
// Every number on the console is derived from one simulation: each sample person has a sign-up day, an engagement
// level and a day-by-day record of whether they opened Mori and how many memories they saved. Active people, memories,
// retention, Mori+ revenue and so on are all counted from that record, so the figures agree with each other and with
// the user table. A Firestore provider can later replace this module with the same shapes.

function rng(seed) {
  let s = seed >>> 0
  return () => {
    s = (s + 0x6d2b79f5) >>> 0
    let t = s
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const FAMILY = ['Nguyễn', 'Trần', 'Lê', 'Phạm', 'Hoàng', 'Huỳnh', 'Phan', 'Vũ', 'Võ', 'Đặng', 'Bùi', 'Đỗ', 'Hồ', 'Ngô', 'Dương']
const GIVEN = ['An', 'Bình', 'Chi', 'Dũng', 'Giang', 'Hà', 'Hải', 'Hạnh', 'Hiếu', 'Hoa', 'Huy', 'Khánh', 'Lan', 'Linh', 'Long',
  'Mai', 'Minh', 'My', 'Nam', 'Ngân', 'Ngọc', 'Nhi', 'Phong', 'Phúc', 'Quân', 'Quỳnh', 'Sơn', 'Tâm', 'Thảo', 'Thư', 'Trang',
  'Trinh', 'Tú', 'Tuấn', 'Uyên', 'Vy', 'Yến']
export const PROVINCES = ['TP. Hồ Chí Minh', 'Hà Nội', 'Đà Nẵng', 'Lâm Đồng', 'Khánh Hòa', 'Huế', 'Hải Phòng', 'Cần Thơ',
  'Quảng Ninh', 'An Giang', 'Gia Lai', 'Nghệ An', 'Đắk Lắk', 'Lào Cai', 'Ninh Bình', 'Đồng Nai']
const PROVINCE_WEIGHT = [26, 22, 9, 6, 5, 5, 5, 4, 4, 3, 2, 3, 2, 2, 2, 2]
const ANDROID = ['Android 16', 'Android 15', 'Android 14', 'Android 13', 'Android 12', 'Android 11']
const ANDROID_WEIGHT = [24, 31, 22, 12, 7, 4]
const DEVICES = ['Galaxy S26', 'Galaxy Z Flip7', 'Galaxy A56', 'Galaxy A36', 'Pixel 10', 'Xiaomi 15', 'OPPO Reno14', 'vivo V50', 'Redmi Note 15']
const DEVICE_WEIGHT = [14, 8, 16, 12, 6, 9, 11, 9, 15]
const SOURCES = ['Bạn bè mời', 'Tìm trên Google Play', 'TikTok', 'Facebook', 'Instagram', 'Khác']
const SOURCE_WEIGHT = [34, 22, 18, 12, 9, 5]
const REASONS = ['Nội dung không phù hợp', 'Quấy rối', 'Giả mạo', 'Spam', 'Thông tin cá nhân', 'Bạo lực']
export const DAY = 86_400_000
export const PRICE = { 'Tháng': 39_000, 'Năm': 349_000 }
/** Google Play keeps 15% of subscription payments. */
export const PLAY_FEE = 0.15
/** Days simulated (the oldest sign-up is this many days ago). */
export const SPAN = 300

export function buildSample(now = Date.now()) {
  const r = rng(20261114)
  const pick = (a) => a[Math.floor(r() * a.length)]
  const weighted = (a, w) => {
    const total = w.reduce((s, x) => s + x, 0)
    let x = r() * total
    for (let i = 0; i < a.length; i++) { x -= w[i]; if (x <= 0) return a[i] }
    return a.at(-1)
  }
  // Day index: 0 = SPAN-1 days ago, SPAN-1 = today. dayStart(i) is local midnight of that day.
  const today0 = new Date(now); today0.setHours(0, 0, 0, 0)
  const dayStart = (i) => today0.getTime() - (SPAN - 1 - i) * DAY
  // A moment inside day i; for today, never later than now.
  const within = (i) => dayStart(i) + Math.floor(r() * (i === SPAN - 1 ? Math.max(1, now - dayStart(i)) : DAY))

  const users = []
  for (let i = 0; i < 240; i++) {
    // More people joined recently (the app is growing).
    const joinDay = SPAN - 1 - Math.floor(r() ** 1.7 * (SPAN - 1))
    const engagement = 0.15 + 0.85 * r() ** 0.8
    // Many people drift away in their first weeks; some stay for good.
    const churnDay = r() < 0.46 ? joinDay + 1 + Math.floor(r() ** 2 * 70) : Infinity
    const active = new Uint8Array(SPAN)
    const saved = new Uint8Array(SPAN)
    let memories = 0, streak = 0, best = 0, lastActive = -1
    for (let d = joinDay; d < SPAN; d++) {
      if (d >= churnDay) break
      const weekday = new Date(dayStart(d)).getDay()
      const weekend = weekday === 0 || weekday === 6 ? 1.15 : 1
      const p = d === joinDay ? 1 : Math.min(0.92, (0.03 + 0.55 * engagement) * weekend)
      if (r() < p) {
        active[d] = 1
        lastActive = d
        const n = r() < 0.55 + 0.3 * engagement ? 1 + Math.floor(r() * 3 * engagement) : 0
        saved[d] = n
        memories += n
        streak = n > 0 ? streak + 1 : 0
        best = Math.max(best, streak)
      } else streak = 0
    }
    const plusChance = 0.02 + 0.2 * engagement
    let plus = null
    if (r() < plusChance && lastActive >= 0) {
      const startDay = joinDay + Math.floor(r() * Math.max(1, Math.min(SPAN - 1, lastActive) - joinDay))
      const plan = r() < 0.58 ? 'Năm' : 'Tháng'
      const trial = r() < 0.35
      // A third of trials are cancelled before the first payment; paying plans are cancelled less often.
      const cancelDay = trial && r() < 0.34 ? startDay + 1 + Math.floor(r() * 6) : r() < 0.16 ? startDay + 20 + Math.floor(r() * 140) : Infinity
      plus = { startDay, plan, cancelDay: cancelDay < SPAN ? cancelDay : null, badge: r() < 0.8, trial }
    }
    const provinceName = weighted(PROVINCES, PROVINCE_WEIGHT)
    const joined = within(joinDay)
    users.push({
      id: 'u' + String(1000 + i),
      name: `${pick(FAMILY)} ${pick(GIVEN)}`,
      joinDay, engagement, churnDay, active, saved, memories,
      streak: lastActive === SPAN - 1 || lastActive === SPAN - 2 ? streak : 0,
      bestStreak: best,
      lastActive,
      joined, lastSeen: Math.max(joined + 60_000, within(Math.max(joinDay, lastActive))),
      friends: Math.floor(r() ** 2 * 30 * engagement + (r() < 0.7 ? 1 : 0)),
      province: provinceName,
      platform: weighted(ANDROID, ANDROID_WEIGHT),
      device: weighted(DEVICES, DEVICE_WEIGHT),
      source: weighted(SOURCES, SOURCE_WEIGHT),
      appVersion: lastActive >= SPAN - 2 ? (r() < 0.78 ? '0.17.0' : '0.16.2') : lastActive >= SPAN - 14 ? (r() < 0.6 ? '0.16.2' : '0.15.0') : '0.15.0',
      lang: r() < 0.9 ? 'vi' : 'en',
      plus,
      status: r() < 0.025 ? 'disabled' : 'active',
      syncOn: r() < 0.3 + 0.4 * engagement,
      photoShare: 0.62 + r() * 0.2,
      videoShare: 0.08 + r() * 0.1,
      // Cloud storage holds what syncs: metadata and one small cover per memory (~60–120 KB), not the photos.
      storageMb: Math.round(memories * (0.06 + r() * 0.06) * 10) / 10,
      notes: [],
    })
  }

  // Subscription payments from the plans: monthly plans pay every 30 days, yearly plans once a year.
  const payments = []
  let pid = 9000
  for (const u of users) {
    if (!u.plus) continue
    const step = u.plus.plan === 'Năm' ? 365 : 30
    const first = u.plus.startDay + (u.plus.trial ? 7 : 0)
    const end = u.plus.cancelDay ?? SPAN
    for (let d = first; d < end && d < SPAN; d += step) {
      const failed = r() < 0.025
      const refunded = !failed && r() < 0.018
      payments.push({ id: 'pay' + pid++, user: u.id, plan: u.plus.plan, amount: PRICE[u.plus.plan], day: d,
        at: within(d), status: failed ? 'failed' : refunded ? 'refunded' : 'paid',
        method: 'Google Play', promo: r() < 0.08 ? 'MORI20' : null })
    }
  }
  payments.sort((a, b) => b.at - a.at)

  const reports = []
  for (let i = 0; i < 34; i++) {
    const from = pick(users), about = pick(users)
    const at = now - Math.floor(r() ** 1.4 * 20 * DAY)
    reports.push({
      id: 'rp' + (500 + i), at,
      reason: pick(REASONS),
      kind: r() < 0.6 ? 'Ký ức được chia sẻ' : r() < 0.6 ? 'Tin nhắn' : 'Hồ sơ',
      from: from.id, about: about.id,
      status: i < 11 ? 'open' : r() < 0.62 ? 'resolved' : 'dismissed',
      severity: r() < 0.2 ? 'high' : r() < 0.6 ? 'medium' : 'low',
      handledAt: null,
      note: '',
    })
  }
  for (const x of reports) if (x.status !== 'open') x.handledAt = x.at + Math.floor((1 + r() * 30) * 3_600_000)
  reports.sort((a, b) => b.at - a.at)

  const SUBJECTS = [
    ['Không đồng bộ được ký ức', 'Đồng bộ', 'high'], ['Mua Mori+ nhưng chưa mở khoá', 'Thanh toán', 'high'],
    ['Bản đồ không hiện ảnh', 'Bản đồ', 'medium'], ['Muốn đổi tên hiển thị', 'Tài khoản', 'low'],
    ['App bị chậm khi mở thế giới 3D', 'Hiệu năng', 'medium'], ['Không thấy bạn bè', 'Bạn bè', 'medium'],
    ['Hỏi về quyền riêng tư vị trí', 'Quyền riêng tư', 'low'], ['Hoàn tiền gói tháng', 'Thanh toán', 'medium'],
    ['Video ký ức không phát', 'Ký ức', 'medium'], ['Widget không cập nhật', 'Widget', 'low'],
    ['Quên chuỗi ngày, xin khôi phục', 'Chuỗi ngày', 'low'], ['Lỗi khi đăng nhập Google', 'Tài khoản', 'high'],
  ]
  const tickets = []
  for (let i = 0; i < 22; i++) {
    const [subject, category, priority] = SUBJECTS[i % SUBJECTS.length]
    const u = pick(users)
    const at = now - Math.floor(r() ** 1.3 * 14 * DAY)
    const status = i < 7 ? 'open' : i < 11 ? 'pending' : 'solved'
    const messages = [{ from: 'user', text: `${subject}. Mình dùng ${u.device}, ${u.platform}.`, at }]
    if (status !== 'open') messages.push({ from: 'team', text: 'Cảm ơn bạn, đội Mori đang kiểm tra và sẽ phản hồi sớm.', at: at + 2 * 3_600_000 })
    if (status === 'solved') messages.push({ from: 'team', text: 'Đã xử lý xong. Bạn mở lại app để thấy thay đổi nhé.', at: at + 20 * 3_600_000 })
    tickets.push({ id: 'tk' + (300 + i), user: u.id, subject, category, priority, status, at, messages,
      firstReplyMin: status === 'open' ? null : 40 + Math.floor(r() * 300), csat: status === 'solved' ? (r() < 0.82 ? 5 : r() < 0.6 ? 4 : 3) : null })
  }
  tickets.sort((a, b) => b.at - a.at)

  const privacy = []
  for (let i = 0; i < 9; i++) {
    const u = pick(users)
    const at = now - Math.floor(r() * 26 * DAY)
    privacy.push({ id: 'pv' + (70 + i), user: u.id, type: r() < 0.55 ? 'export' : 'delete', at, due: at + 30 * DAY,
      status: i < 4 ? 'pending' : 'done', doneAt: i < 4 ? null : at + Math.floor((1 + r() * 6) * DAY) })
  }
  privacy.sort((a, b) => b.at - a.at)

  const flags = [
    { key: 'world3d', name: 'Thế giới ký ức 3D', on: true, rollout: 100, plusOnly: true, desc: 'Dạo quanh nơi đã đến trong thế giới 3D.' },
    { key: 'droneFlight', name: 'Bay 3D trên bản đồ', on: true, rollout: 100, plusOnly: true, desc: 'Bay drone qua các ký ức trên bản đồ thật.' },
    { key: 'liveLocation', name: 'Vị trí trực tiếp', on: true, rollout: 60, plusOnly: true, desc: 'Chia sẻ vị trí trực tiếp với bạn bè.' },
    { key: 'jar', name: 'Lọ đom đóm', on: true, rollout: 100, plusOnly: true, desc: 'Mỗi ký ức là một con đom đóm trong lọ.' },
    { key: 'voiceNotes', name: 'Nhật ký giọng nói', on: true, rollout: 40, plusOnly: true, desc: 'Ghi lời kể kèm ký ức.' },
    { key: 'trips', name: 'Chuyến đi tự động', on: true, rollout: 100, plusOnly: true, desc: 'Gom ký ức thành chuyến đi.' },
    { key: 'widget', name: 'Widget màn hình chính', on: true, rollout: 100, plusOnly: false, desc: 'Một ký ức mỗi ngày trên màn hình chính.' },
    { key: 'holidayIcons', name: 'Biểu tượng ngày lễ', on: true, rollout: 100, plusOnly: false, desc: 'Đổi biểu tượng app theo ngày lễ.' },
    { key: 'cloudSync', name: 'Đồng bộ đám mây', on: true, rollout: 100, plusOnly: false, desc: 'Sao lưu ký ức (người dùng tự bật).' },
    { key: 'aiCaptions', name: 'Gợi ý chú thích', on: false, rollout: 0, plusOnly: true, desc: 'Gợi ý chú thích cho ảnh (chưa ra mắt).' },
  ]
  const experiments = [
    { key: 'paywallCopy', name: 'Lời mời Mori+', status: 'running', started: now - 12 * DAY, metric: 'Tỉ lệ nâng cấp',
      variants: [{ name: 'A · Hiện tại', users: 412, conversions: 23 }, { name: 'B · Nhấn mạnh 3D', users: 405, conversions: 31 }] },
    { key: 'onboardingMap', name: 'Màn hình chào có bản đồ', status: 'running', started: now - 6 * DAY, metric: 'Lưu ký ức đầu tiên',
      variants: [{ name: 'A · Hiện tại', users: 188, conversions: 121 }, { name: 'B · Bản đồ trước', users: 191, conversions: 139 }] },
    { key: 'yearlyBadge', name: 'Nhãn tiết kiệm gói năm', status: 'done', started: now - 40 * DAY, metric: 'Chọn gói năm',
      variants: [{ name: 'A · Không nhãn', users: 260, conversions: 118 }, { name: 'B · "Tiết kiệm 25%"', users: 262, conversions: 151 }], winner: 1 },
  ]
  const releases = [
    { version: '0.17.0', code: 17, at: now - 1 * DAY, rollout: 100, crashFree: 99.71, anr: 0.08, note: 'Sapphire và Mori+ vàng, widget, chuyến đi, lời kể', status: 'live' },
    { version: '0.16.2', code: 16, at: now - 12 * DAY, rollout: 100, crashFree: 99.52, anr: 0.12, note: 'Thế giới 3D, bay 3D', status: 'live' },
    { version: '0.15.0', code: 15, at: now - 30 * DAY, rollout: 100, crashFree: 99.31, anr: 0.19, note: 'Mori+ đầu tiên', status: 'live' },
    { version: '0.18.0', code: 18, at: now + 9 * DAY, rollout: 0, crashFree: null, anr: null, note: 'Đồng hồ, admin, sửa lỗi', status: 'planned' },
  ]
  const roles = [
    { key: 'owner', name: 'Chủ sở hữu', desc: 'Toàn quyền, kể cả cấp quyền, thanh toán và xoá dữ liệu.' },
    { key: 'admin', name: 'Quản trị', desc: 'Mọi việc vận hành, trừ cấp quyền chủ sở hữu.' },
    { key: 'moderator', name: 'Kiểm duyệt', desc: 'Báo cáo vi phạm, khoá tài khoản.' },
    { key: 'support', name: 'Hỗ trợ', desc: 'Phiếu hỗ trợ, xem hồ sơ người dùng.' },
    { key: 'analyst', name: 'Phân tích', desc: 'Chỉ xem số liệu, không thay đổi gì.' },
  ]
  const PERMS = ['Xem số liệu', 'Người dùng', 'Khoá tài khoản', 'Kiểm duyệt', 'Hỗ trợ', 'Thông báo', 'Tính năng & phát hành', 'Doanh thu', 'Quyền riêng tư', 'Đội ngũ & quyền', 'Cài đặt']
  const matrix = {
    owner: PERMS.map(() => true),
    admin: PERMS.map((p) => p !== 'Đội ngũ & quyền'),
    moderator: PERMS.map((p) => ['Xem số liệu', 'Người dùng', 'Khoá tài khoản', 'Kiểm duyệt'].includes(p)),
    support: PERMS.map((p) => ['Xem số liệu', 'Người dùng', 'Hỗ trợ', 'Quyền riêng tư'].includes(p)),
    analyst: PERMS.map((p) => p === 'Xem số liệu' || p === 'Doanh thu'),
  }
  const team = [
    { id: 'a1', name: 'Chủ sở hữu', role: 'owner', lastSeen: now - 2 * 60_000, twoFactor: true, since: now - 300 * DAY },
    { id: 'a2', name: 'Lê Minh Quân', role: 'admin', lastSeen: now - 40 * 60_000, twoFactor: true, since: now - 120 * DAY },
    { id: 'a3', name: 'Phạm Thảo Vy', role: 'moderator', lastSeen: now - 5 * 3_600_000, twoFactor: true, since: now - 80 * DAY },
    { id: 'a4', name: 'Đỗ Hải Yến', role: 'support', lastSeen: now - 26 * 3_600_000, twoFactor: false, since: now - 45 * DAY },
    { id: 'a5', name: 'Vũ Ngọc Long', role: 'analyst', lastSeen: now - 3 * DAY, twoFactor: true, since: now - 20 * DAY },
  ]
  const audit = []
  const acts = [['đã xử lý báo cáo', 'moderation'], ['đã bỏ qua báo cáo', 'moderation'], ['đã bật cờ tính năng', 'features'],
    ['đã đổi tỉ lệ phát hành', 'features'], ['đã gửi thông báo', 'announcements'], ['đã khoá tài khoản', 'users'],
    ['đã trả lời phiếu hỗ trợ', 'support'], ['đã xuất dữ liệu người dùng', 'privacy'], ['đã tạo mã khuyến mãi', 'billing']]
  for (let i = 0; i < 60; i++) {
    const [what, area] = pick(acts)
    audit.push({ at: now - Math.floor(r() * 20 * DAY), who: pick(team).name, what, area, target: pick(users).id, ip: '192.168.2.' + (2 + Math.floor(r() * 40)) })
  }
  audit.sort((a, b) => b.at - a.at)
  const announcements = [
    { id: 'an1', title: 'Chào mừng bộ màu mới', body: 'Mori khoác áo sapphire, Mori+ khoác áo vàng kim.', audience: 'Tất cả', channel: 'Trong app', at: now - DAY, state: 'sent', reach: 0, opened: 0 },
    { id: 'an2', title: 'Khám phá ký ức trong Mori', body: 'Xem lại những khoảnh khắc bạn đã lưu.', audience: 'Mori+', channel: 'Thông báo đẩy', at: now + DAY, state: 'scheduled', reach: 0, opened: 0 },
    { id: 'an3', title: 'Bảo trì ngắn đêm thứ Bảy', body: 'Đồng bộ tạm dừng 15 phút lúc 2 giờ sáng.', audience: 'Tất cả', channel: 'Trong app', at: now - 9 * DAY, state: 'sent', reach: 0, opened: 0 },
  ]
  const promos = [
    { code: 'MORI20', discount: 20, plan: 'Năm', limit: 200, active: true, expires: now + 40 * DAY, created: now - 50 * DAY },
    { code: 'TET2027', discount: 30, plan: 'Năm', limit: 500, active: false, expires: now + 90 * DAY, created: now - 2 * DAY },
    { code: 'BANBE', discount: 10, plan: 'Tháng', limit: 1000, active: true, expires: now + 120 * DAY, created: now - 70 * DAY },
  ]
  const integrations = [
    { key: 'firebaseAuth', name: 'Firebase Authentication', desc: 'Đăng nhập Google.', status: 'connected', lastSync: now - 60_000 },
    { key: 'firestore', name: 'Cloud Firestore', desc: 'Đồng bộ ký ức và bạn bè (người dùng tự bật).', status: 'connected', lastSync: now - 60_000 },
    { key: 'vietmap', name: 'Vietmap', desc: 'Bản đồ và ô bản đồ.', status: 'connected', lastSync: now - 5 * 60_000 },
    { key: 'play', name: 'Google Play Console', desc: 'Phát hành, đánh giá, thanh toán Mori+.', status: 'off', lastSync: null },
    { key: 'fcm', name: 'Firebase Cloud Messaging', desc: 'Gửi thông báo đẩy.', status: 'off', lastSync: null },
    { key: 'email', name: 'Email hỗ trợ', desc: 'Nhận phiếu hỗ trợ qua email.', status: 'off', lastSync: null },
    { key: 'watch', name: 'Mori Admin trên Galaxy Watch', desc: 'Ứng dụng đồng hồ đọc trang này qua Wi-Fi.', status: 'connected', lastSync: now - 30_000 },
  ]
  const incidents = [
    { id: 'in3', at: now - 6 * DAY, service: 'Bản đồ Vietmap', title: 'Ô bản đồ tải chậm', minutes: 22, severity: 'minor' },
    { id: 'in2', at: now - 23 * DAY, service: 'Firestore', title: 'Đồng bộ trễ ở khu vực châu Á', minutes: 41, severity: 'major' },
    { id: 'in1', at: now - 61 * DAY, service: 'Xác thực', title: 'Đăng nhập Google lỗi gián đoạn', minutes: 9, severity: 'minor' },
  ]
  const tasks = [
    { id: 't1', title: 'Duyệt các báo cáo nghiêm trọng', due: now + 3_600_000 * 4, done: false, tag: 'Kiểm duyệt', link: 'moderation' },
    { id: 't2', title: 'Trả lời phiếu hỗ trợ ưu tiên cao', due: now + 3_600_000 * 8, done: false, tag: 'Hỗ trợ', link: 'support' },
    { id: 't3', title: 'Hoàn tất yêu cầu xuất dữ liệu', due: now + 2 * DAY, done: false, tag: 'Quyền riêng tư', link: 'privacy' },
    { id: 't4', title: 'Chuẩn bị ghi chú phát hành 0.18.0', due: now + 6 * DAY, done: false, tag: 'Phát hành', link: 'releases' },
    { id: 't5', title: 'Xem kết quả thử nghiệm lời mời Mori+', due: now + 3 * DAY, done: false, tag: 'Thử nghiệm', link: 'features' },
    { id: 't6', title: 'Gửi thông báo bộ màu mới', due: now - DAY, done: true, tag: 'Thông báo', link: 'announcements' },
  ]
  const settings = {
    appName: 'Mori', defaultLang: 'vi', signupOpen: true, inviteOnly: false, minAge: 13,
    maxPhotosPerMemory: 10, maxVideoSeconds: 60, freeMemoriesLimit: 0,
    sessionMinutes: 60, require2fa: true, ipAllowlist: false,
    supportUrl: '', privacyUrl: '', termsUrl: '',
    dataRetentionDays: 30, crashReports: false,
  }
  return { now, dayStart, users, payments, reports, tickets, privacy, flags, experiments, releases, roles, perms: PERMS, matrix,
    team, audit, announcements, promos, integrations, incidents, tasks, settings, minVersion: '0.15.0', maintenance: false }
}
