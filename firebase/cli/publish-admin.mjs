// Publishes Mori Admin for the owner: run it yourself in this folder with `node publish-admin.mjs`.
// 1. Registers a "Mori Admin" web app in the Firebase project of app/google-services.json (only if none exists).
// 2. Writes its web config to admin/.env.hosted.local (never committed, never printed).
// 3. Builds the hosted page (admin/dist-hosted).
// 4. Deploys the Firestore rules (firebase/firestore.rules) and the page to Firebase Hosting; asks before deploying.
import { execSync, spawnSync } from 'node:child_process'
import { readFileSync, writeFileSync } from 'node:fs'
import { createInterface } from 'node:readline/promises'
import { fileURLToPath } from 'node:url'
import { join } from 'node:path'

const here = fileURLToPath(new URL('.', import.meta.url))
const root = join(here, '..', '..')
const project = JSON.parse(readFileSync(join(root, 'app', 'google-services.json'), 'utf8')).project_info.project_id
// The CLI is called directly with Node (not through npx, which can crash on exit on Windows); a JSON answer that says
// "success" counts even when the process exits oddly.
const cli = join(here, 'node_modules', 'firebase-tools', 'lib', 'bin', 'firebase.js')
const run = (args, inherit = false) => spawnSync(process.execPath, [cli, ...args, '--project', project],
  { cwd: here, encoding: 'utf8', input: '', stdio: inherit ? 'inherit' : ['pipe', 'pipe', 'pipe'], windowsHide: true })
function json(...args) {
  const out = run([...args, '--json'])
  const text = (out.stdout || '').trim()
  let parsed = null
  try { parsed = JSON.parse(text.slice(text.indexOf('{'))) } catch { /* below */ }
  if (!parsed || parsed.status !== 'success') {
    console.error(`Lệnh firebase ${args.join(' ')} không thành công.`)
    console.error(parsed?.error ?? (out.stderr || text || 'không có kết quả').toString().slice(0, 600))
    process.exit(1)
  }
  return parsed
}

console.log(`\nMori Admin → Firebase dự án ${project}\n`)

let apps = json('apps:list', 'WEB').result ?? []
let app = apps.find((a) => a.displayName === 'Mori Admin') ?? apps[0]
if (!app) {
  console.log('• Tạo ứng dụng web "Mori Admin"…')
  app = json('apps:create', 'WEB', 'Mori Admin').result
}
console.log('• Ứng dụng web: có')

const sdk = json('apps:sdkconfig', 'WEB', app.appId).result
const config = sdk.sdkConfig ?? sdk
const keep = Object.fromEntries(Object.entries(config).filter(([k]) => ['apiKey', 'authDomain', 'projectId', 'appId', 'storageBucket', 'messagingSenderId'].includes(k)))
writeFileSync(join(root, 'admin', '.env.hosted.local'), `VITE_FIREBASE_CONFIG=${JSON.stringify(keep)}\n`)
console.log('• Đã ghi cấu hình web vào admin/.env.hosted.local (không đưa lên Git)')

console.log('• Build trang web…')
execSync('npm run build:hosted', { cwd: join(root, 'admin'), stdio: 'inherit' })

const rl = createInterface({ input: process.stdin, output: process.stdout })
const answer = (await rl.question('\nĐăng luật Firestore và trang Mori Admin lên Firebase ngay bây giờ? (gõ "co" để đồng ý) ')).trim().toLowerCase()
rl.close()
if (answer !== 'co' && answer !== 'có') { console.log('Đã dừng, chưa đăng gì.'); process.exit(0) }

const deployed = run(['deploy', '--only', 'firestore:rules,hosting'], true)
if (deployed.status !== 0) console.log(`
(Tiến trình đăng kết thúc với mã ${deployed.status}. Nếu bên trên có dòng "Deploy complete!" thì đã đăng xong.)`)
console.log(`\nXong. Trang: https://${project}.web.app`)
console.log('Bước cuối: đăng nhập Google trên trang một lần, rồi thêm mã tài khoản của bạn vào bộ sưu tập "admins" trong Firebase Console → Firestore.')
