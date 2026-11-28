// UI21 Pha 3: end to end on the Firebase Emulator (project demo-mori) with the emulator build of Mori Admin.
// node e2e/run.mjs <out.json>   (emulators on 8080/9099 and `vite --mode emulator --port 5203` already running)
// Seeds the made-up dataset, signs in with the emulator test account, reads the numbers every page shows, compares
// them with e2e/expected.mjs, checks the CSV guard, then measures how fast a change reaches the page.
import { writeFileSync, readFileSync } from 'node:fs'
import { chromium } from 'playwright-core'
import { makeDataset } from './dataset.mjs'
import { expected } from './expected.mjs'

const OUT = process.argv[2] ?? 'e2e-result.json'
const BASE = 'http://127.0.0.1:8080/v1/projects/demo-mori/databases/(default)/documents'
const H = { 'content-type': 'application/json', authorization: 'Bearer owner' }
const PAGE = 'http://127.0.0.1:5203'

const v = (x) => x === null ? { nullValue: null } : typeof x === 'boolean' ? { booleanValue: x } : Number.isInteger(x) ? { integerValue: String(x) }
  : typeof x === 'number' ? { doubleValue: x } : Array.isArray(x) ? { arrayValue: { values: x.map(v) } } : x instanceof Date ? { timestampValue: x.toISOString() }
  : typeof x === 'object' ? { mapValue: { fields: fields(x) } } : { stringValue: String(x) }
const fields = (o) => Object.fromEntries(Object.entries(o).filter(([, y]) => y !== undefined).map(([k, y]) => [k, v(y)]))
async function put(path, data) {
  const r = await fetch(`${BASE}/${path}`, { method: 'PATCH', headers: H, body: JSON.stringify({ fields: fields(data) }) })
  if (!r.ok) throw new Error(path + ' ' + r.status + ' ' + (await r.text()).slice(0, 200))
}
const del = (path) => fetch(`${BASE}/${path}`, { method: 'DELETE', headers: H })

async function seed(ds) {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-mori/databases/(default)/documents', { method: 'DELETE' })
  for (const u of ds.users) { const { uid, ...rest } = u; await put('users/' + uid, rest) }
  for (const s of ds.signals) { const { uid, ...rest } = s; await put('signals/' + uid, { ...rest, updatedAt: new Date() }) }
  for (const r of ds.reports) { const { id, ...rest } = r; await put('reports/' + id, rest) }
  for (const t of ds.tickets) { const { id, ...rest } = t; await put('tickets/' + id, rest); await put(`tickets/${id}/messages/m1aaaaaaaa`, { from: 'user', text: 'Xin chào', at: rest.createdAt, by: rest.uid }) }
  for (const t of ds.tasks) { const { id, ...rest } = t; await put('adminTasks/' + id, { ...rest, createdAt: new Date(), createdBy: 'owner', doneAt: rest.done ? new Date() : null }) }
  for (const n of ds.notices) { const { id, ...rest } = n; await put('announcements/' + id, { ...rest, postedBy: 'owner' }) }
  await put('config/app', ds.control)
  for (const l of ds.log) { const { id, ...rest } = l; await put('adminLog/' + id, rest) }
  for (const w of ds.watches) { const { uid, ...rest } = w; await put('watchAdmins/' + uid, rest) }
}

const num = (s) => {
  if (s == null || s === '—') return null
  const t = String(s).replace(/[%\s₫]|KB|MB|GB/g, '').replace(/\./g, '').replace(',', '.')
  const n = Number(t)
  return Number.isFinite(n) ? n : s
}

async function read(page) {
  return page.evaluate(() => {
    const kpi = {}, tabs = {}, hero = {}
    document.querySelectorAll('.kpi').forEach((k) => {
      const l = k.querySelector('.label')?.childNodes[0]?.textContent?.trim()
      const v = k.querySelector('.value .odo')?.getAttribute('aria-label') ?? k.querySelector('.value')?.textContent?.trim()
      if (l) kpi[l] = v
    })
    document.querySelectorAll('.seg button').forEach((b) => { const n = b.querySelector('.n'); if (n) tabs[(b.textContent ?? '').slice(0, (b.textContent ?? '').length - (n.textContent ?? '').length).trim()] = n.textContent?.trim() })
    document.querySelectorAll('.hero-stats > div').forEach((d) => { hero[d.querySelector('span')?.textContent?.trim() ?? ''] = d.querySelector('b')?.textContent?.trim() })
    return { kpi, tabs, hero, text: document.querySelector('main')?.innerText ?? '', rows: document.querySelectorAll('main table tbody tr').length }
  })
}

function compare(page, got, want, results) {
  for (const [group, map] of Object.entries(want)) {
    if (typeof map !== 'object' || map === null) continue
    for (const [label, value] of Object.entries(map)) {
      const seen = num(got[group]?.[label])
      results.push({ page, what: `${group}: ${label}`, expected: value, actual: seen ?? null, pass: seen === value })
    }
  }
}

const ds = makeDataset()
const want = expected(ds)
await seed(ds)
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, acceptDownloads: true })
const page = await ctx.newPage()
const errors = []
page.on('pageerror', (e) => errors.push(String(e)))
await page.goto(PAGE)
await page.getByRole('button', { name: 'Đăng nhập bằng Google' }).waitFor()
await page.waitForTimeout(1500)
await page.getByRole('button', { name: 'Đăng nhập bằng Google' }).click()
// Not an admin yet: the page must refuse and show the account id.
const refused = await page.getByText('chưa có quyền quản trị').waitFor({ timeout: 15000 }).then(() => true, () => false)
await page.locator('code').first().waitFor({ timeout: 30000 }).catch(async () => console.log('PAGE:', (await page.locator('body').innerText()).slice(0, 400)))
const uid = (await page.locator('code').first().textContent())?.trim()
await put('admins/' + uid, { note: 'e2e' })
await page.getByRole('button', { name: 'Đăng nhập bằng Google' }).click()
await page.locator('.kpi').first().waitFor({ timeout: 20000 })

const results = [{ page: 'login', what: 'non-admin is refused', expected: true, actual: refused, pass: refused }]
const pages = { overview: want.overview, analytics: want.analytics, users: want.users, moderation: want.moderation, support: want.support,
  privacy: want.privacy, tasks: want.tasks, content: want.content, releases: want.releases, system: want.system, plus: want.plus }
for (const [p, w] of Object.entries(pages)) {
  await page.goto(`${PAGE}/#${p}`); await page.waitForTimeout(2500)
  compare(p, await read(page), w, results)
}
await page.goto(`${PAGE}/#announcements`); await page.waitForTimeout(2000)
{ const t = (await read(page)).text; const m = t.match(/(\d+) thông báo/); results.push({ page: 'announcements', what: 'history count', expected: want.announcements.count, actual: m ? Number(m[1]) : null, pass: m && Number(m[1]) === want.announcements.count }) }
await page.goto(`${PAGE}/#audit`); await page.waitForTimeout(2000)
{ const r = await read(page); results.push({ page: 'audit', what: 'rows', expected: want.audit.rows, actual: r.rows, pass: r.rows === want.audit.rows })
  const [dl] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: /Xuất CSV/ }).click()])
  const csv = readFileSync(await dl.path(), 'utf8')
  const ok = csv.includes(`"'=HYPERLINK(""x"")"`)
  results.push({ page: 'audit', what: 'CSV neutralises a formula cell', expected: true, actual: ok, pass: ok }) }
for (const p of ['team', 'features', 'finance', 'billing', 'integrations', 'settings']) {
  await page.goto(`${PAGE}/#${p}`); await page.waitForTimeout(1500)
  const r = await read(page)
  const ok = r.text.length > 40 && !/Không đọc được Firestore/.test(r.text)
  results.push({ page: p, what: 'renders with data', expected: true, actual: ok, pass: ok })
}
{ await page.goto(`${PAGE}/#team`); await page.waitForTimeout(1500); const t = (await read(page)).text
  const ok = t.includes('Galaxy Watch8'); results.push({ page: 'team', what: 'linked watch listed', expected: true, actual: ok, pass: ok }) }

// Live: a phone opening Mori (today added to activeDays) must reach the overview without reload.
await page.goto(`${PAGE}/#overview`); await page.waitForTimeout(2500)
const idle = ds.users.filter((u) => u.activeDays && !u.activeDays.includes(ds.today)).slice(0, 10)
const lat = []
for (const u of idle) {
  const before = num((await read(page)).kpi['Mở app hôm nay'])
  const t0 = Date.now()
  await put('users/' + u.uid + '?updateMask.fieldPaths=activeDays', { activeDays: [...u.activeDays.filter((k) => /^\d{4}-\d{2}-\d{2}$/.test(k)), ds.today].sort() })
  await page.waitForFunction((b) => {
    const k = [...document.querySelectorAll('.kpi')].find((x) => x.querySelector('.label')?.childNodes[0]?.textContent?.trim() === 'Mở app hôm nay')
    return Number(k?.querySelector('.odo')?.getAttribute('aria-label')?.replace(/\./g, '')) === b + 1
  }, before, { timeout: 15000 })
  lat.push(Date.now() - t0)
}
lat.sort((a, b) => a - b)
const p = (q) => lat[Math.min(lat.length - 1, Math.floor(q * lat.length))]
results.push({ page: 'overview', what: 'live updates arrived', expected: idle.length, actual: lat.length, pass: lat.length === idle.length })

// A profile deleted on the phone side leaves every count, live.
const gone = ds.users[0].uid
const beforeProfiles = num((await read(page)).kpi['Hồ sơ'])
await del('users/' + gone)
const dropped = await page.waitForFunction((b) => {
  const k = [...document.querySelectorAll('.kpi')].find((x) => x.querySelector('.label')?.childNodes[0]?.textContent?.trim() === 'Hồ sơ')
  return Number(k?.querySelector('.odo')?.getAttribute('aria-label')?.replace(/\./g, '')) === b - 1
}, beforeProfiles, { timeout: 15000 }).then(() => true, () => false)
results.push({ page: 'overview', what: 'deleted profile leaves the count live', expected: true, actual: dropped, pass: dropped })

// UI21 Pha 3: two admins at once (laptop + phone size). One change reaches both without reload; a session that was
// offline while the change happened catches up when it reconnects.
const odo = (pg, label) => pg.evaluate((l) => {
  const k = [...document.querySelectorAll('.kpi')].find((x) => x.querySelector('.label')?.childNodes[0]?.textContent?.trim() === l)
  return Number(k?.querySelector('.odo')?.getAttribute('aria-label')?.replace(/\./g, ''))
}, label)
const waitOdo = (pg, label, value) => pg.waitForFunction(([l, v]) => {
  const k = [...document.querySelectorAll('.kpi')].find((x) => x.querySelector('.label')?.childNodes[0]?.textContent?.trim() === l)
  return Number(k?.querySelector('.odo')?.getAttribute('aria-label')?.replace(/\./g, '')) === v
}, [label, value], { timeout: 20000 }).then(() => true, () => false)
const ctx2 = await browser.newContext({ viewport: { width: 390, height: 844 } })
const page2 = await ctx2.newPage()
page2.on('pageerror', (e) => errors.push('second: ' + String(e)))
await page2.goto(PAGE)
await page2.getByRole('button', { name: 'Đăng nhập bằng Google' }).waitFor()
await page2.waitForTimeout(1500)
await page2.getByRole('button', { name: 'Đăng nhập bằng Google' }).click()
const second = await page2.locator('.kpi').first().waitFor({ timeout: 20000 }).then(() => true, () => false)
results.push({ page: 'two admins', what: 'second session signs in', expected: true, actual: second, pass: second })
const spare = ds.users.filter((u) => u.activeDays && !u.activeDays.includes(ds.today)).slice(10, 12)
const openDay = (u) => put('users/' + u.uid + '?updateMask.fieldPaths=activeDays',
  { activeDays: [...u.activeDays.filter((k) => /^\d{4}-\d{2}-\d{2}$/.test(k)), ds.today].sort() })
if (second && spare.length === 2) {
  const a1 = await odo(page, 'Mở app hôm nay'), a2 = await odo(page2, 'Mở app hôm nay')
  await openDay(spare[0])
  const both = (await waitOdo(page, 'Mở app hôm nay', a1 + 1)) && (await waitOdo(page2, 'Mở app hôm nay', a2 + 1))
  results.push({ page: 'two admins', what: 'one change reaches both sessions live', expected: true, actual: both, pass: both })
  await ctx2.setOffline(true)
  await page2.waitForTimeout(1500)
  await openDay(spare[1])
  const laptop = await waitOdo(page, 'Mở app hôm nay', a1 + 2)
  await page2.waitForTimeout(3000)
  const stale = await odo(page2, 'Mở app hôm nay')
  await ctx2.setOffline(false)
  const caught = await waitOdo(page2, 'Mở app hôm nay', a2 + 2)
  results.push({ page: 'two admins', what: 'online session updates while the other is offline', expected: true, actual: laptop, pass: laptop })
  results.push({ page: 'two admins', what: 'offline session still shows the old number', expected: a2 + 1, actual: stale, pass: stale === a2 + 1 })
  results.push({ page: 'two admins', what: 'offline session catches up on reconnect', expected: true, actual: caught, pass: caught })
} else results.push({ page: 'two admins', what: 'enough idle users in the dataset', expected: 2, actual: spare.length, pass: false })

if (second) {
  const check = (what, pass) => results.push({ page: 'maintenance', what, expected: true, actual: pass, pass })
  await page.goto(`${PAGE}/#features`)
  await page2.goto(`${PAGE}/#features`)
  const panel = page2.locator('.maintenance-status')
  await panel.waitFor()
  const startButton = page2.getByRole('button', { name: 'Chọn giờ bắt đầu', exact: true })
  const picker = page2.getByRole('dialog', { name: 'Chọn giờ bắt đầu' })
  await startButton.click()
  await picker.waitFor()
  const bounds = await picker.boundingBox()
  const viewport = page2.viewportSize()
  check('mobile date picker stays inside the viewport', !!bounds && !!viewport &&
    bounds.x >= 0 && bounds.x + bounds.width <= viewport.width && bounds.y + bounds.height <= viewport.height)
  await picker.getByRole('button', { name: 'Tháng sau' }).click()
  const target = picker.getByRole('group', { name: 'Ngày' }).getByRole('button').first()
  await target.click()
  await picker.getByLabel('Giờ trên thiết bị', { exact: false }).fill('09:15')
  await picker.getByRole('button', { name: 'Chọn', exact: true }).click()
  check('selected future date includes exact hour', (await startButton.innerText()).includes('09:15'))
  await page2.getByRole('button', { name: 'Chọn giờ kết thúc', exact: true }).click()
  const endPicker = page2.getByRole('dialog', { name: 'Chọn giờ kết thúc' })
  await endPicker.getByLabel('Giờ trên thiết bị', { exact: false }).fill('10:30')
  await endPicker.getByRole('button', { name: 'Chọn', exact: true }).click()
  await page2.getByRole('button', { name: 'Lưu lịch', exact: true }).click()
  await page2.getByRole('alertdialog').getByRole('button', { name: 'Áp dụng', exact: true }).click()
  await page.getByText('Đã lên lịch', { exact: true }).waitFor()
  check('both sessions see the selected schedule', (await panel.innerText()).includes('09:15') && (await panel.innerText()).includes('10:30'))
  await page2.getByRole('button', { name: 'Hủy lịch', exact: true }).click()
  await page2.getByRole('alertdialog').getByRole('button', { name: 'Hủy lịch', exact: true }).click()
  await page.getByText('Mori đang hoạt động', { exact: true }).waitFor()
  await startButton.click()
  await page2.keyboard.press('Escape')
  check('escape keeps the selected date', (await startButton.innerText()).includes('09:15'))
  await startButton.click()
  await picker.getByRole('button', { name: 'Dùng mặc định', exact: true }).click()
  await page2.getByRole('button', { name: 'Chọn giờ kết thúc', exact: true }).click()
  await endPicker.getByRole('button', { name: 'Dùng mặc định', exact: true }).click()
  await page2.getByLabel('Chế độ', { exact: true }).selectOption('upgrade')
  await page2.getByRole('button', { name: '15 phút', exact: true }).click()
  await page2.getByRole('button', { name: 'Bắt đầu ngay', exact: true }).click()
  await page2.getByRole('alertdialog').getByRole('button', { name: 'Áp dụng', exact: true }).click()
  await page.getByText('Đang nâng cấp', { exact: true }).waitFor({ timeout: 15000 })
  await page2.getByText('Đang nâng cấp', { exact: true }).waitFor({ timeout: 15000 })
  check('mobile publishes countdown to both sessions', await panel.locator('time').isVisible())
  const initial = await panel.locator('time').innerText()
  await page2.waitForFunction((before) => document.querySelector('.maintenance-status time')?.textContent !== before, initial)
  const doc = await (await fetch(`${BASE}/config/app`, { headers: H })).json()
  check('schedule keeps flags, minimum version and older-client manual state', doc.fields.flags.mapValue.fields.jar.booleanValue === false &&
    doc.fields.minVersionCode.integerValue === '16' && doc.fields.maintenance.booleanValue === false &&
    doc.fields.maintenanceWindow.mapValue.fields.kind.stringValue === 'upgrade')
  await page2.getByRole('button', { name: 'Kết thúc', exact: true }).click()
  await page2.getByRole('alertdialog').getByRole('button', { name: 'Kết thúc bảo trì', exact: true }).click()
  await page.getByText('Mori đang hoạt động', { exact: true }).waitFor()
  check('ending the window dismisses the countdown in both sessions', await panel.locator('time').count() === 0)

  await page2.setViewportSize({ width: 320, height: 680 })
  await page2.getByRole('button', { name: 'Thêm', exact: true }).click()
  const sheet = page2.getByRole('navigation', { name: 'Tất cả trang' })
  await sheet.waitFor()
  await page2.waitForTimeout(450)
  const sheetBounds = await sheet.boundingBox()
  const navBounds = await page2.getByRole('navigation', { name: 'Điều hướng nhanh' }).boundingBox()
  check('mobile More sheet clears the bottom navigation', sheetBounds.y + sheetBounds.height <= navBounds.y)
  await page2.getByRole('button', { name: 'Thêm', exact: true }).click()
  await page2.getByRole('button', { name: /^Thông báo, / }).click()
  await page2.getByRole('dialog', { name: 'Thông báo' }).waitFor()
  await page2.getByRole('button', { name: 'Thêm', exact: true }).click()
  await page2.getByRole('dialog', { name: 'Thông báo' }).waitFor({ state: 'hidden' })
  check('mobile overlays do not stack', await sheet.isVisible())
  await page2.getByRole('button', { name: 'Thêm', exact: true }).click()
  for (const width of [320, 390, 768]) {
    await page2.setViewportSize({ width, height: 844 })
    const routes = width === 390
      ? ['overview', 'analytics', 'users', 'moderation', 'support', 'privacy', 'tasks', 'content', 'releases', 'system',
        'plus', 'finance', 'billing', 'integrations', 'settings', 'audit', 'team', 'announcements', 'features']
      : ['overview', 'users', 'features', 'releases', 'audit', 'team']
    for (const route of routes) {
      await page2.goto(`${PAGE}/#${route}`)
      await page2.locator('main .page').first().waitFor()
      await page2.waitForTimeout(300)
      check(`no page overflow at ${width}px on ${route}`, await page2.evaluate(() =>
        document.documentElement.scrollWidth <= document.documentElement.clientWidth + 1))
    }
  }
}
await ctx2.close()

await browser.close()
const failed = results.filter((r) => !r.pass)
const out = { at: new Date().toISOString(), today: ds.today, checks: results.length, failed: failed.length, latencyMs: { n: lat.length, p50: p(0.5), p95: p(0.95), max: lat.at(-1) }, pageErrors: errors, results }
writeFileSync(OUT, JSON.stringify(out, null, 2))
console.log(JSON.stringify({ checks: out.checks, failed: out.failed, latencyMs: out.latencyMs, pageErrors: errors.length }))
for (const f of failed) console.log('FAIL', f.page, f.what, 'expected', f.expected, 'got', f.actual)
