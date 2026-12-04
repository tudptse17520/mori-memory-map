// "Dữ liệu thật": the hosted console reads the app's Cloud Firestore directly, signed in with Google. The rules
// (firebase/firestore.rules) let a uid with admins/{uid} read profiles and reports, decide reports, write config/app
// (what every copy of the app follows) and append to adminLog; nothing else.
import { initializeApp, type FirebaseApp } from 'firebase/app'
import { connectAuthEmulator, getAuth, GoogleAuthProvider, onAuthStateChanged, reauthenticateWithPopup, signInWithCredential, signInWithPopup, signOut, type User } from 'firebase/auth'
import { addDoc, collection, connectFirestoreEmulator, deleteDoc, doc, getDoc, getDocs, getFirestore, limit, onSnapshot, orderBy, query, runTransaction, serverTimestamp, setDoc, Timestamp, updateDoc, type DocumentData, type Firestore } from 'firebase/firestore'
import { readMaintenanceWindow, type MaintenanceWindow } from './maintenance'
import { activeDaysOf, type Health, type LiveReport, type LiveUser, type Notice, type Signals, type Task, type Ticket, type TicketMessage } from './liveMetrics'

let app: FirebaseApp | null = null
let db: Firestore | null = null

/** The web app config baked in at build time (admin/.env.hosted.local, never committed); null = no live mode. */
export function liveConfig(): Record<string, string> | null {
  const raw = import.meta.env.VITE_FIREBASE_CONFIG as string | undefined
  if (!raw) return null
  try { return JSON.parse(raw) } catch { return null }
}

/**
 * Test build only (vite --mode emulator): the local Emulator Suite and its test account "owner". Declared before its
 * first use so the hosted build folds it to false and drops the emulator branches (UI21: they were in the bundle).
 */
const EMULATOR = import.meta.env.VITE_EMULATOR === '1'

export function init() {
  if (app) return
  const config = liveConfig()
  if (!config) throw new Error('Chưa cấu hình Firebase cho trang này')
  app = initializeApp(config)
  db = getFirestore(app)
  if (EMULATOR) {
    connectAuthEmulator(getAuth(app), 'http://127.0.0.1:9099', { disableWarnings: true })
    connectFirestoreEmulator(db, '127.0.0.1', 8080)
  }
}

export function currentUser(): User | null { return app ? getAuth(app).currentUser : null }

export function watchAuth(fn: (u: User | null) => void) {
  init()
  return onAuthStateChanged(getAuth(app!), fn)
}

export async function signIn(): Promise<void> {
  init()
  if (EMULATOR) {
    await signInWithCredential(getAuth(app!), GoogleAuthProvider.credential(JSON.stringify({ sub: 'owner', email: 'owner@example.com', email_verified: true, name: 'Chủ sở hữu' })))
    return
  }
  await signInWithPopup(getAuth(app!), new GoogleAuthProvider())
}

export async function signOutLive() {
  (await import('./liveStore')).stopLive()
  if (app) await signOut(getAuth(app))
}

/** True when the signed-in account has admins/{uid} (created by the owner in the Firebase Console). */
export async function isAdmin(): Promise<boolean> {
  const u = currentUser()
  if (!u || !db) return false
  try { return (await getDoc(doc(db, 'admins', u.uid))).exists() } catch { return false }
}

export function database(): Firestore { init(); return db! }

export const ms = (v: unknown) => (v instanceof Timestamp ? v.toMillis() : null)

export function toUser(id: string, x: DocumentData): LiveUser {
  return { uid: id, name: typeof x.displayName === 'string' ? x.displayName : 'Bạn Mori', createdAt: ms(x.createdAt), updatedAt: ms(x.updatedAt),
    activeDays: activeDaysOf(x.activeDays),
    plusBadge: x.plusBadge === true }
}

export function toReport(id: string, x: DocumentData): LiveReport {
  const status = x.status === 'resolved' || x.status === 'dismissed' ? x.status : 'open'
  return { id, reporterUid: String(x.reporterUid ?? ''), targetUid: String(x.targetUid ?? ''), shareId: typeof x.shareId === 'string' ? x.shareId : null,
    reason: String(x.reason ?? 'other'), createdAt: ms(x.createdAt), status, handledAt: ms(x.handledAt), handledBy: typeof x.handledBy === 'string' ? x.handledBy : null }
}

const str = (v: unknown, max = 200) => (typeof v === 'string' ? v.slice(0, max) : '')
const int = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? Math.max(0, Math.round(v)) : 0)

export function toSignals(id: string, x: DocumentData): Signals {
  const d = x.device, s = x.stats
  const health: Record<string, Health> = {}
  if (x.health && typeof x.health === 'object') {
    for (const [k, v] of Object.entries(x.health as Record<string, Record<string, unknown>>)) {
      if (/^\d{4}-\d{2}-\d{2}_\d+$/.test(k) && v && typeof v === 'object') health[k] = { s: int(v.s), c: int(v.c), a: int(v.a) }
    }
  }
  return {
    uid: id,
    device: d && typeof d === 'object' ? { model: str(d.model, 60) || 'Android', android: int(d.android), appVersion: str(d.appVersion, 20), appCode: int(d.appCode), lang: str(d.lang, 10) } : null,
    stats: s && typeof s === 'object' ? { memories: int(s.memories), photos: int(s.photos), videos: int(s.videos), voice: int(s.voice), notes: int(s.notes), places: int(s.places), capsules: int(s.capsules), storageKb: int(s.storageKb) } : null,
    health, province: str(x.province, 40) || null, source: str(x.source, 20) || null, updatedAt: ms(x.updatedAt),
  }
}

export const toTask = (id: string, x: DocumentData): Task => ({ id, title: str(x.title), tag: str(x.tag, 20) || 'other', due: ms(x.due), done: x.done === true,
  createdAt: ms(x.createdAt), createdBy: str(x.createdBy, 128), doneAt: ms(x.doneAt) })

export const toTicket = (id: string, x: DocumentData): Ticket => ({ id, uid: str(x.uid, 128), name: str(x.name, 60) || 'Bạn Mori',
  kind: x.kind === 'export' || x.kind === 'delete' ? x.kind : 'support', category: str(x.category, 20) || 'other', subject: str(x.subject, 120),
  status: x.status === 'pending' || x.status === 'solved' ? x.status : 'open', createdAt: ms(x.createdAt), updatedAt: ms(x.updatedAt),
  lastFrom: x.lastFrom === 'admin' ? 'admin' : 'user', appVersion: str(x.appVersion, 20) })

export const toMessage = (id: string, x: DocumentData): TicketMessage => ({ id, from: x.from === 'admin' ? 'admin' : 'user', text: str(x.text, 2000), at: ms(x.at), by: str(x.by, 128) })

export const toNotice = (id: string, x: DocumentData): Notice => ({ id, kind: x.kind === 'push' ? 'push' : 'inapp', title: str(x.title, 80), body: str(x.body, 300), audience: x.audience === 'plus' ? 'plus' : 'all',
  postedAt: ms(x.postedAt), postedBy: str(x.postedBy, 128), removedAt: ms(x.removedAt) })

// ---- Writes from the page (each also goes to adminLog).

export async function addTask(title: string, tag: string, due: number | null) {
  const u = currentUser(); if (!u) throw new Error('Chưa đăng nhập')
  await addDoc(collection(db!, 'adminTasks'), { title: title.trim().slice(0, 200), tag, due: due ? Timestamp.fromMillis(due) : null, done: false,
    createdAt: serverTimestamp(), createdBy: u.uid, doneAt: null })
  await log('đã thêm việc', 'tasks', title.slice(0, 80))
}
export async function setTaskDone(t: Task, done: boolean) {
  await updateDoc(doc(db!, 'adminTasks', t.id), { done, doneAt: done ? serverTimestamp() : null })
  await log(done ? 'đã xong việc' : 'đã mở lại việc', 'tasks', t.title.slice(0, 80))
}
export async function removeTask(t: Task) {
  await deleteDoc(doc(db!, 'adminTasks', t.id))
  await log('đã xoá việc', 'tasks', t.title.slice(0, 80))
}

/** Live messages of one ticket, oldest first. */
export function watchMessages(ticketId: string, fn: (m: TicketMessage[]) => void): () => void {
  return onSnapshot(query(collection(db!, 'tickets', ticketId, 'messages'), orderBy('at', 'asc')),
    (s) => fn(s.docs.map((d) => toMessage(d.id, d.data({ serverTimestamps: 'estimate' })))), () => fn([]))
}

/** Answers a ticket: the message, then the ticket's status and last side. */
export async function replyTicket(t: Ticket, text: string, status: Ticket['status']) {
  const u = currentUser(); if (!u) throw new Error('Chưa đăng nhập')
  const id = crypto.randomUUID().replace(/-/g, '')
  await setDoc(doc(db!, 'tickets', t.id, 'messages', id), { from: 'admin', text: text.trim().slice(0, 2000), at: serverTimestamp(), by: u.uid })
  await updateDoc(doc(db!, 'tickets', t.id), { status, lastFrom: 'admin', updatedAt: serverTimestamp() })
  await log('đã trả lời phiếu', t.kind === 'support' ? 'support' : 'privacy', t.subject.slice(0, 80))
}
export async function setTicketStatus(t: Ticket, status: Ticket['status']) {
  await updateDoc(doc(db!, 'tickets', t.id), { status, updatedAt: serverTimestamp() })
  await log(status === 'solved' ? 'đã đóng phiếu' : 'đã mở lại phiếu', t.kind === 'support' ? 'support' : 'privacy', t.subject.slice(0, 80))
}

/** Posts an in-app notice: config/app.announcement (what phones show) and its record in announcements/. */
export async function postNotice(title: string, body: string, audience: 'all' | 'plus') {
  const u = currentUser(); if (!u) throw new Error('Chưa đăng nhập')
  const t = title.trim().slice(0, 80), b = body.trim().slice(0, 300)
  const ref = await addDoc(collection(db!, 'announcements'), { title: t, body: b, audience, postedAt: serverTimestamp(), postedBy: u.uid, removedAt: null })
  await saveControl({ announcement: { id: ref.id, title: t, body: b, audience, active: true } }, 'đã đăng thông báo trong app', t)
}
// ---- Push notices (2026-11-15): Firebase Cloud Messaging, sent straight from this page with the admin's own Google
// sign-in (scope firebase.messaging, asked the first time a push is sent and kept for 50 minutes in memory only).
// The app listens on the topics "all" and "plus" and draws the notice itself (MoriPush.kt). No server of ours.
let fcmToken: { value: string; until: number } | null = null

async function messagingToken(): Promise<string> {
  if (fcmToken && fcmToken.until > Date.now()) return fcmToken.value
  const u = currentUser(); if (!u) throw new Error('Chưa đăng nhập')
  const provider = new GoogleAuthProvider()
  provider.addScope('https://www.googleapis.com/auth/firebase.messaging')
  const result = await reauthenticateWithPopup(u, provider)
  const token = GoogleAuthProvider.credentialFromResult(result)?.accessToken
  if (!token) throw new Error('Google không cấp quyền gửi thông báo')
  fcmToken = { value: token, until: Date.now() + 50 * 60_000 }
  return token
}

export async function sendPush(title: string, body: string, audience: 'all' | 'plus') {
  const u = currentUser(); if (!u) throw new Error('Chưa đăng nhập')
  const project = liveConfig()?.projectId
  if (!project) throw new Error('Thiếu cấu hình Firebase')
  const t = title.trim().slice(0, 80), b = body.trim().slice(0, 300)
  const id = crypto.randomUUID().replace(/-/g, '').slice(0, 20)
  const res = await fetch(`https://fcm.googleapis.com/v1/projects/${project}/messages:send`, {
    method: 'POST',
    headers: { authorization: `Bearer ${await messagingToken()}`, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { topic: audience, data: { id, title: t, body: b, audience }, android: { priority: 'HIGH', ttl: '86400s' } } }),
  })
  if (!res.ok) {
    if (res.status === 401 || res.status === 403) fcmToken = null
    throw new Error(`FCM trả lỗi ${res.status}`)
  }
  await addDoc(collection(db!, 'announcements'), { title: t, body: b, audience, kind: 'push', postedAt: serverTimestamp(), postedBy: u.uid, removedAt: null })
  await log('đã gửi thông báo đẩy', 'announcements', t)
}

export async function removeNotice(c: Control) {
  const id = c.announcement?.id
  await saveControl({ announcement: c.announcement ? { ...c.announcement, active: false } : null }, 'đã gỡ thông báo trong app', c.announcement?.title ?? '')
  if (id) await updateDoc(doc(db!, 'announcements', id), { removedAt: serverTimestamp() }).catch(() => {})
}

export async function loadUsers(): Promise<LiveUser[]> {
  return (await getDocs(collection(db!, 'users'))).docs.map((d) => toUser(d.id, d.data()))
}

export async function loadReports(): Promise<LiveReport[]> {
  return (await getDocs(collection(db!, 'reports'))).docs.map((d) => toReport(d.id, d.data())).sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0))
}

export async function loadAdmins(): Promise<string[]> {
  const snap = await getDocs(collection(db!, 'admins'))
  return snap.docs.map((d) => d.id)
}

export async function decideReport(id: string, status: LiveReport['status']) {
  const u = currentUser()
  if (!u) throw new Error('Chưa đăng nhập')
  await updateDoc(doc(db!, 'reports', id), { status, handledAt: serverTimestamp(), handledBy: u.uid })
  await log(status === 'resolved' ? 'đã xử lý báo cáo' : status === 'dismissed' ? 'đã bỏ qua báo cáo' : 'đã mở lại báo cáo', 'moderation', id)
}

/** config/app: what every copy of the app follows (see app/.../feature/control/AppControl.kt). */
export type Control = {
  maintenance: boolean; maintenanceMessage: string; minVersionCode: number; flags: Record<string, boolean>
  maintenanceWindow: MaintenanceWindow | null
  announcement: { id: string; title: string; body: string; audience: 'all' | 'plus'; active: boolean } | null
  updatedAt: number | null; updatedBy: string | null
}
export const EMPTY_CONTROL: Control = { maintenance: false, maintenanceWindow: null, maintenanceMessage: '', minVersionCode: 0, flags: {}, announcement: null, updatedAt: null, updatedBy: null }

export async function loadControl(): Promise<Control> {
  const snap = await getDoc(doc(db!, 'config', 'app'))
  return snap.exists() ? toControl(snap.data()) : EMPTY_CONTROL
}

export function toControl(x: DocumentData): Control {
  return { maintenance: x.maintenance === true, maintenanceMessage: typeof x.maintenanceMessage === 'string' ? x.maintenanceMessage : '',
    maintenanceWindow: readMaintenanceWindow(x.maintenanceWindow),
    minVersionCode: Number.isInteger(x.minVersionCode) ? x.minVersionCode : 0, flags: x.flags && typeof x.flags === 'object' ? x.flags : {},
    announcement: x.announcement ?? null, updatedAt: ms(x.updatedAt), updatedBy: typeof x.updatedBy === 'string' ? x.updatedBy : null }
}

export type ControlPatch = Partial<Omit<Control, 'updatedAt' | 'updatedBy'>>

/** Save against the latest server value so a web setting never overwrites a concurrent change from the watch. */
export async function saveControl(changes: ControlPatch, what: string, target: string) {
  const u = currentUser()
  if (!u) throw new Error('Chưa đăng nhập')
  const ref = doc(db!, 'config', 'app')
  const entry = doc(collection(db!, 'adminLog'))
  await runTransaction(db!, async tx => {
    const latest = await tx.get(ref)
    const current = latest.exists() ? toControl(latest.data()) : EMPTY_CONTROL
    const c = { ...current, ...changes }
    tx.set(ref, { maintenance: c.maintenance, maintenanceMessage: c.maintenanceMessage.slice(0, 300),
      ...(c.maintenanceWindow || latest.data()?.maintenanceWindow !== undefined ? { maintenanceWindow: c.maintenanceWindow } : {}),
      ...(latest.data()?.calendarOccasions !== undefined ? { calendarOccasions: latest.data()?.calendarOccasions } : {}),
      minVersionCode: Math.max(0, Math.min(1_000_000, Math.round(c.minVersionCode))), flags: { ...current.flags, ...changes.flags },
      announcement: c.announcement, updatedAt: serverTimestamp(), updatedBy: u.uid })
    tx.set(entry, { at: serverTimestamp(), by: u.uid, what: what.slice(0, 200), area: 'control', target: target.slice(0, 200) })
  })
}

export async function log(what: string, area: string, target: string) {
  const u = currentUser()
  if (!u) return
  await addDoc(collection(db!, 'adminLog'), { at: serverTimestamp(), by: u.uid, what: what.slice(0, 200), area: area.slice(0, 40), target: target.slice(0, 200) })
}

export type LogEntry = { id: string; at: number | null; by: string; what: string; area: string; target: string }
export const toLog = (id: string, x: DocumentData): LogEntry => ({ id, at: ms(x.at), by: String(x.by ?? ''), what: String(x.what ?? ''), area: String(x.area ?? ''), target: String(x.target ?? '') })
export const logQuery = (max = 300) => query(collection(db!, 'adminLog'), orderBy('at', 'desc'), limit(max))
export async function loadLog(max = 300): Promise<LogEntry[]> {
  return (await getDocs(logQuery(max))).docs.map((d) => toLog(d.id, d.data()))
}

/** Watches linked to the real data (watchAdmins/{uid}). */
export type LinkedWatch = { uid: string; model: string; linkedAt: number | null; linkedBy: string }
export const toWatch = (id: string, x: DocumentData): LinkedWatch => ({ uid: id, model: String(x.model ?? 'Đồng hồ'), linkedAt: ms(x.linkedAt), linkedBy: String(x.linkedBy ?? '') })
export async function loadWatches(): Promise<LinkedWatch[]> {
  return (await getDocs(collection(db!, 'watchAdmins'))).docs.map((d) => toWatch(d.id, d.data()))
}

/** Links the watch showing [raw] (6 characters, spaces or a dash allowed). Returns its model name. */
export async function linkWatch(raw: string): Promise<string> {
  const u = currentUser()
  if (!u) throw new Error('Chưa đăng nhập')
  const code = raw.toUpperCase().replace(/[^A-Z0-9]/g, '')
  if (!/^[A-HJ-NP-Z2-9]{6}$/.test(code)) throw new Error('Mã gồm 6 ký tự, xem trên đồng hồ')
  const link = await getDoc(doc(db!, 'watchLinks', code)).catch(() => null)
  if (!link || !link.exists()) throw new Error('Không thấy mã này. Kiểm tra lại mã trên đồng hồ')
  const x = link.data()
  if (x.expiresAt instanceof Timestamp && x.expiresAt.toMillis() < Date.now()) throw new Error('Mã đã hết hạn. Đồng hồ sẽ hiện mã mới')
  await setDoc(doc(db!, 'watchAdmins', String(x.watchUid)), { linkedBy: u.uid, linkedAt: serverTimestamp(), code, model: String(x.model ?? '') })
  await deleteDoc(doc(db!, 'watchLinks', code)).catch(() => {})
  await log('đã liên kết đồng hồ', 'team', String(x.model ?? code))
  return String(x.model ?? 'Đồng hồ')
}

export async function unlinkWatch(w: LinkedWatch) {
  await deleteDoc(doc(db!, 'watchAdmins', w.uid))
  await log('đã gỡ liên kết đồng hồ', 'team', w.model)
}
