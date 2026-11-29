// The few API paths the shell itself asks for, answered from Firestore in "Dữ liệu thật". Pages with real data use
// src/backend/live.ts directly; every other path answers NotLive, and the shell shows that page as demo-only.
import { NotLive } from '../api'
import { dayKey, REASONS } from './liveMetrics'
import { liveReady } from './liveStore'

/** The latest live picture (listeners keep it current; no cache to expire). */
export const liveData = () => liveReady()

export async function liveApi<T>(path: string): Promise<T> {
  const url = new URL(path, 'http://live')
  const { users, reports, tickets, tasks } = await liveData()
  const name = (uid: string) => users.find((u) => u.uid === uid)?.name ?? 'Người dùng ' + uid.slice(0, 6)
  const open = reports.filter((r) => r.status === 'open')
  const newTickets = tickets.filter((t) => t.status === 'open')
  const late = tasks.filter((t) => !t.done && t.due != null && t.due < Date.now())
  switch (url.pathname) {
    case '/api/live': {
      // Who is online right now is not known (the app keeps no sessions); the real count is who opened Mori today.
      const today = dayKey(Date.now())
      const people = users.filter((u) => u.activeDays.includes(today))
      return { online: { count: people.length, people: people.slice(0, 6).map((u) => ({ id: u.uid, name: u.name, plus: u.plusBadge })) }, label: 'mở app hôm nay',
        counts: { reports: open.length, tickets: newTickets.filter((t) => t.kind === 'support').length, privacy: newTickets.filter((t) => t.kind !== 'support').length,
          tasks: tasks.filter((t) => !t.done).length }, at: Date.now() } as T
    }
    case '/api/notifications':
      return { items: [
        ...open.map((r) => ({ id: r.id, kind: 'report', at: r.createdAt ?? Date.now(), title: `Báo cáo: ${REASONS[r.reason] ?? r.reason}`,
          text: `${name(r.reporterUid)} báo cáo ${name(r.targetUid)}`, link: 'moderation', severity: r.reason === 'harassment' ? 'high' : 'medium' })),
        ...newTickets.map((t) => ({ id: t.id, kind: t.kind === 'support' ? 'ticket' : 'privacy', at: t.updatedAt ?? Date.now(), title: t.subject,
          text: `${t.name} · ${t.kind === 'support' ? 'phiếu hỗ trợ' : t.kind === 'export' ? 'xin bản sao dữ liệu' : 'xin xoá dữ liệu'}`, link: t.kind === 'support' ? 'support' : 'privacy', severity: t.kind === 'delete' ? 'high' : 'medium' })),
        ...late.map((t) => ({ id: t.id, kind: 'system', at: t.due!, title: `Quá hạn: ${t.title}`, text: 'Việc cần làm', link: 'tasks', severity: 'low' })),
      ].sort((a, b) => b.at - a.at).slice(0, 30) } as T
    case '/api/search': {
      const q = (url.searchParams.get('q') ?? '').toLowerCase()
      return { users: users.filter((u) => u.name.toLowerCase().includes(q) || u.uid.toLowerCase().startsWith(q)).slice(0, 8)
        .map((u) => ({ id: u.uid, name: u.name, province: u.activeDays.at(-1) ? `mở app ${u.activeDays.at(-1)}` : 'chưa có ngày mở app' })), reports: [],
        tickets: tickets.filter((t) => t.subject.toLowerCase().includes(q) || t.name.toLowerCase().includes(q)).slice(0, 6).map((t) => ({ id: t.id, subject: t.subject, userName: t.name })) } as T
    }
    default:
      throw new NotLive('Trang này chưa có dữ liệu thật')
  }
}
