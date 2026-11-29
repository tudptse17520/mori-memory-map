// Mori admin server (owner decisions 2026-11-13/14): serves the console and a JSON API to the console, the phone and
// the Galaxy Watch. Sample data only (sample.mjs, metrics.mjs). Access needs the 6-digit code printed here at start
// (new every start); a session token then lives in memory only. Node's own http, no packages.
import http from 'node:http'
import { readFile, stat } from 'node:fs/promises'
import { randomInt, randomBytes, timingSafeEqual } from 'node:crypto'
import { networkInterfaces } from 'node:os'
import { extname, join, normalize } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createBackend } from './routes.mjs'

const PORT = Number(process.env.MORI_ADMIN_PORT || 5180)
const DIST = fileURLToPath(new URL('../dist/', import.meta.url))
const CODE = String(randomInt(0, 1_000_000)).padStart(6, '0')
const SESSION_MS = 12 * 3_600_000
const sessions = new Map()
const failures = new Map()
const backend = createBackend()

const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png',
  '.svg': 'image/svg+xml', '.json': 'application/json', '.ico': 'image/x-icon', '.webmanifest': 'application/manifest+json',
  '.woff2': 'font/woff2' }

const SECURITY = {
  'x-content-type-options': 'nosniff', 'referrer-policy': 'no-referrer', 'x-frame-options': 'DENY',
  'permissions-policy': 'camera=(), microphone=(), geolocation=()',
}

function send(res, status, body) {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', ...SECURITY })
  res.end(JSON.stringify(body))
}

function sendCsv(res, name, rows) {
  const esc = (v) => {
    const s = v == null ? '' : String(v)
    // Cells starting with = + - @ are prefixed so spreadsheets never run them as formulas.
    const safe = /^[=+\-@]/.test(s) ? "'" + s : s
    return /[",\n]/.test(safe) ? `"${safe.replace(/"/g, '""')}"` : safe
  }
  const text = '﻿' + rows.map((r) => r.map(esc).join(',')).join('\r\n')
  res.writeHead(200, { 'content-type': 'text/csv; charset=utf-8', 'content-disposition': `attachment; filename="${name}"`, 'cache-control': 'no-store', ...SECURITY })
  res.end(text)
}

async function body(req) {
  let raw = ''
  for await (const chunk of req) { raw += chunk; if (raw.length > 100_000) throw new Error('too large') }
  return raw ? JSON.parse(raw) : {}
}

async function api(req, res, path, q) {
  if (path === '/api/login' && req.method === 'POST') {
    // Five wrong codes from one device lock it out for a minute, so the 6-digit code cannot be guessed on the Wi-Fi.
    const who = req.socket.remoteAddress || '?'
    const tries = failures.get(who) || { count: 0, until: 0 }
    if (Date.now() < tries.until) return send(res, 429, { error: 'Sai quá nhiều lần, thử lại sau 1 phút' })
    const { code } = await body(req)
    const given = Buffer.from(String(code ?? '').padEnd(6).slice(0, 6))
    if (!timingSafeEqual(given, Buffer.from(CODE))) {
      tries.count += 1
      if (tries.count >= 5) { tries.count = 0; tries.until = Date.now() + 60_000 }
      failures.set(who, tries)
      return send(res, 401, { error: 'Mã không đúng' })
    }
    failures.delete(who)
    const token = randomBytes(24).toString('hex')
    sessions.set(token, Date.now() + SESSION_MS)
    backend.log('đã đăng nhập', 'auth', who.replace('::ffff:', ''), who.replace('::ffff:', ''))
    return send(res, 200, { token, expires: Date.now() + SESSION_MS })
  }
  const token = (req.headers.authorization || '').replace(/^Bearer /, '')
  const until = sessions.get(token)
  if (!until || until < Date.now()) { sessions.delete(token); return send(res, 401, { error: 'Cần mã truy cập' }) }
  if (path === '/api/logout' && req.method === 'POST') { sessions.delete(token); return send(res, 200, { ok: true }) }

  const ip = (req.socket.remoteAddress || '').replace('::ffff:', '')
  const out = await backend.handle(req.method, path, q, req.method === 'POST' ? await body(req) : {}, ip)
  if (out.csv) return sendCsv(res, out.csv[0], out.csv[1])
  return send(res, out.status, out.body)
}

async function file(res, path) {
  const clean = normalize(decodeURIComponent(path)).replace(/^([/\\])+/, '')
  let target = join(DIST, clean)
  if (!target.startsWith(DIST)) target = join(DIST, 'index.html')
  try {
    const s = await stat(target)
    if (s.isDirectory()) target = join(target, 'index.html')
  } catch { target = join(DIST, 'index.html') }
  try {
    const bytes = await readFile(target)
    const hashed = /[\\/]assets[\\/]/.test(target)
    res.writeHead(200, { 'content-type': TYPES[extname(target)] || 'application/octet-stream', ...SECURITY,
      'cache-control': target.endsWith('index.html') ? 'no-cache' : hashed ? 'public, max-age=31536000, immutable' : 'public, max-age=3600' })
    res.end(bytes)
  } catch {
    res.writeHead(500); res.end('Hãy chạy "npm run admin" để build trang trước.')
  }
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x')
  try {
    if (url.pathname.startsWith('/api/')) return await api(req, res, url.pathname, url.searchParams)
    return await file(res, url.pathname)
  } catch {
    send(res, 400, { error: 'Yêu cầu không hợp lệ' })
  }
})

server.listen(PORT, '0.0.0.0', () => {
  // Only real Wi-Fi/Ethernet addresses: skip virtual adapters (Hyper-V, WSL, VMware, VirtualBox) and link-local 169.254.x.
  const virtual = /vethernet|vmware|virtualbox|wsl|hyper-v|loopback|docker|bluetooth/i
  const lan = Object.entries(networkInterfaces()).filter(([name]) => !virtual.test(name)).flatMap(([, list]) => list ?? [])
    .filter((n) => n.family === 'IPv4' && !n.internal && !n.address.startsWith('169.254.')).map((n) => n.address)
  console.log('\n  Mori Admin (dữ liệu mẫu)')
  console.log(`  Trên laptop:     http://localhost:${PORT}`)
  if (lan.length === 0) console.log('  (Chưa thấy Wi-Fi: hãy nối laptop vào Wi-Fi để mở từ điện thoại/đồng hồ)')
  for (const ip of lan) console.log(`  Điện thoại/đồng hồ cùng Wi-Fi: http://${ip}:${PORT}`)
  console.log(`  Mã truy cập:     ${CODE}   (mã mới mỗi lần chạy)\n`)
})
