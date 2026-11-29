// "Dữ liệu thật", live: one listener per collection the console shows, opened once after sign-in and kept while the page
// is open. Every change a phone makes (a profile, a report, config/app, the admin log, a linked watch) reaches every page
// at once, with no reload. Pages read the latest picture through useLiveState(); nothing else talks to Firestore for reads.
import { useSyncExternalStore } from 'react'
import { collection, doc, onSnapshot, type Unsubscribe } from 'firebase/firestore'
import { database, EMPTY_CONTROL, logQuery, toControl, toLog, toNotice, toReport, toSignals, toTask, toTicket, toUser, toWatch, type Control, type LinkedWatch, type LogEntry } from './live'
import type { LiveReport, LiveUser, Notice, Signals, Task, Ticket } from './liveMetrics'

export type LiveState = {
  users: LiveUser[]
  reports: LiveReport[]
  control: Control
  log: LogEntry[]
  watches: LinkedWatch[]
  admins: string[]
  signals: Record<string, Signals>
  tasks: Task[]
  tickets: Ticket[]
  notices: Notice[]
  /** When the last change arrived. */
  at: number
  /** True once profiles, reports and config/app have each arrived once. */
  ready: boolean
  error: string
}

const EMPTY: LiveState = { users: [], reports: [], control: EMPTY_CONTROL, log: [], watches: [], admins: [], signals: {}, tasks: [], tickets: [], notices: [], at: 0, ready: false, error: '' }
let state = EMPTY
const loaded = new Set<string>()
const listeners = new Set<() => void>()
let offs: Unsubscribe[] = []

function set(part: Partial<LiveState>, key: string) {
  loaded.add(key)
  state = { ...state, ...part, at: Date.now(), ready: loaded.has('users') && loaded.has('reports') && loaded.has('control'), error: '' }
  listeners.forEach((l) => l())
}

/** A refusal on profiles, reports or config/app is an error; the others (log, watches, admins) just stay empty. */
const fail = (key: string) => (e: unknown) => {
  if (key === 'users' || key === 'reports' || key === 'control') state = { ...state, error: String((e as Error)?.message ?? e) }
  else { loaded.add(key) }
  listeners.forEach((l) => l())
}

/** Opens the listeners (once). Safe to call from every page. */
export function startLive() {
  if (offs.length) return
  const db = database()
  offs = [
    onSnapshot(collection(db, 'users'), (s) => set({ users: s.docs.map((d) => toUser(d.id, d.data())) }, 'users'), fail('users')),
    onSnapshot(collection(db, 'reports'), (s) => set({ reports: s.docs.map((d) => toReport(d.id, d.data())).sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0)) }, 'reports'), fail('reports')),
    onSnapshot(doc(db, 'config', 'app'), (s) => set({ control: s.exists() ? toControl(s.data()) : EMPTY_CONTROL }, 'control'), fail('control')),
    onSnapshot(logQuery(300), (s) => set({ log: s.docs.map((d) => toLog(d.id, d.data())) }, 'log'), fail('log')),
    onSnapshot(collection(db, 'watchAdmins'), (s) => set({ watches: s.docs.map((d) => toWatch(d.id, d.data())) }, 'watches'), fail('watches')),
    onSnapshot(collection(db, 'admins'), (s) => set({ admins: s.docs.map((d) => d.id) }, 'admins'), fail('admins')),
    onSnapshot(collection(db, 'signals'), (s) => set({ signals: Object.fromEntries(s.docs.map((d) => [d.id, toSignals(d.id, d.data())])) }, 'signals'), fail('signals')),
    onSnapshot(collection(db, 'adminTasks'), (s) => set({ tasks: s.docs.map((d) => toTask(d.id, d.data({ serverTimestamps: 'estimate' }))) }, 'tasks'), fail('tasks')),
    onSnapshot(collection(db, 'tickets'), (s) => set({ tickets: s.docs.map((d) => toTicket(d.id, d.data({ serverTimestamps: 'estimate' }))).sort((a, b) => (b.updatedAt ?? 0) - (a.updatedAt ?? 0)) }, 'tickets'), fail('tickets')),
    onSnapshot(collection(db, 'announcements'), (s) => set({ notices: s.docs.map((d) => toNotice(d.id, d.data({ serverTimestamps: 'estimate' }))).sort((a, b) => (b.postedAt ?? 0) - (a.postedAt ?? 0)) }, 'notices'), fail('notices')),
  ]
}

/** Closes every listener (sign-out). */
export function stopLive() {
  offs.forEach((off) => off())
  offs = []
  loaded.clear()
  state = EMPTY
  listeners.forEach((l) => l())
}

export function subscribeLive(fn: () => void): () => void {
  listeners.add(fn)
  return () => { listeners.delete(fn) }
}

export function liveState(): LiveState { return state }

/** Resolves with the first full picture (or the error that prevented it). */
export function liveReady(): Promise<LiveState> {
  startLive()
  if (state.ready) return Promise.resolve(state)
  return new Promise((resolve, reject) => {
    const off = subscribeLive(() => {
      if (state.ready) { off(); resolve(state) } else if (state.error) { off(); reject(new Error(state.error)) }
    })
  })
}

/** The latest picture; the component renders again on every change. */
export function useLiveState(): LiveState {
  startLive()
  return useSyncExternalStore(subscribeLive, liveState)
}
