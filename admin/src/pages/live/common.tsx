import { CheckCircle2, RotateCcw, Send } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { dateTime, pct } from '../../api'
import { replyTicket, setTicketStatus, watchMessages } from '../../backend/live'
import type { Share } from '../../backend/liveDerive'
import type { Ticket, TicketMessage } from '../../backend/liveMetrics'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, CHART, Donut, Empty, useUi } from '../../ui/kit'

export const CATEGORY: Record<string, string> = { account: 'Tài khoản', sync: 'Đồng bộ', map: 'Bản đồ', friends: 'Bạn bè', plus: 'Mori+', bug: 'Lỗi', idea: 'Góp ý', other: 'Khác' }
export const KIND: Record<string, string> = { support: 'Hỗ trợ', export: 'Bản sao dữ liệu', delete: 'Xoá dữ liệu' }
export const STATUS: Record<string, [string, string]> = { open: ['Mới', 'bad'], pending: ['Chờ người dùng', 'warn'], solved: ['Xong', 'ok'] }

/** Name of a profile by uid, from the live profiles. */
export function useNames(): (uid: string) => string {
  const s = useLiveState()
  return (uid) => s.users.find((u) => u.uid === uid)?.name ?? (uid ? 'Người dùng ' + uid.slice(0, 6) : '—')
}

/** "12 / 40 người đã gửi": how many of all profiles a figure covers. */
export function Coverage({ n, total, what = 'đã gửi' }: { n: number; total: number; what?: string }) {
  return <div className="tiny" style={{ marginTop: 8 }}>{n} / {total} người {what}. Cần app 0.18 trở lên.</div>
}

/** A donut of shares with each slice's percent of [base]. */
export function ShareCard({ title, sub, rows, base, total, className = 'span-3', index = 0 }: { title: string; sub?: string; rows: Share[]; base: number; total: number; className?: string; index?: number }) {
  const named = rows.filter((r) => r.name !== 'Khác')
  const top = named.slice(0, 5)
  const rest = named.slice(5).reduce((s, r) => s + r.count, 0) + rows.filter((r) => r.name === 'Khác').reduce((s, r) => s + r.count, 0)
  const data = [...top.map((r, i) => ({ name: r.name, value: r.count, color: CHART[i] })), ...(rest ? [{ name: 'Khác', value: rest, color: 'var(--ink3)' }] : [])]
  return (
    <Card className={className} index={index}>
      <CardHead title={title} sub={sub} />
      {base ? (
        <div style={{ display: 'grid', justifyItems: 'center', gap: 12 }}>
          <Donut data={data} size={140} stroke={18} center={<div><b className="num" style={{ fontSize: 18 }}>{base}</b><div className="tiny">người</div></div>} />
          <div style={{ width: '100%' }}>
            {data.map((r) => (
              <div key={r.name} className="between" style={{ fontSize: 12.5, padding: '4px 0' }}>
                <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}><i style={{ display: 'inline-block', width: 9, height: 9, borderRadius: 3, background: r.color, marginRight: 7 }} />{r.name}</span>
                <b className="num">{r.value} · {pct(r.value / base)}</b>
              </div>
            ))}
          </div>
        </div>
      ) : <Empty>Chưa có ai gửi.</Empty>}
      <Coverage n={base} total={total} />
    </Card>
  )
}

/** One ticket's conversation, live, with the reply box. */
export function TicketThread({ t }: { t: Ticket }) {
  const [msgs, setMsgs] = useState<TicketMessage[] | null>(null)
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const { toast } = useUi()
  const end = useRef<HTMLDivElement>(null)
  useEffect(() => { setMsgs(null); return watchMessages(t.id, setMsgs) }, [t.id])
  useEffect(() => { end.current?.scrollIntoView({ block: 'nearest' }) }, [msgs?.length])
  const send = async (status: Ticket['status']) => {
    if (!text.trim()) return
    setBusy(true)
    try { await replyTicket(t, text, status); setText(''); toast(status === 'solved' ? 'Đã trả lời và đóng phiếu' : 'Đã gửi trả lời') } catch (e) { toast('Chưa gửi được: ' + (e as Error).message) }
    setBusy(false)
  }
  return (
    <div className="stack" style={{ gap: 12 }}>
      <div className="between" style={{ flexWrap: 'wrap' }}>
        <div style={{ minWidth: 0 }}><h3 style={{ fontSize: 17 }}>{t.subject}</h3>
          <div className="tiny">{t.name} · {KIND[t.kind]}{t.kind === 'support' ? ' · ' + (CATEGORY[t.category] ?? t.category) : ''} · app {t.appVersion || '—'}</div></div>
        <div className="row">
          <span className={`badge ${STATUS[t.status][1]}`}>{STATUS[t.status][0]}</span>
          {t.status === 'solved'
            ? <button className="btn sm glass-btn" onClick={() => setTicketStatus(t, 'open').then(() => toast('Đã mở lại'))}><RotateCcw size={14} /> Mở lại</button>
            : <button className="btn sm glass-btn" onClick={() => setTicketStatus(t, 'solved').then(() => toast('Đã đóng phiếu'))}><CheckCircle2 size={14} /> Đóng</button>}
        </div>
      </div>
      <div className="stack" style={{ gap: 8, maxHeight: 420, overflowY: 'auto', padding: 4 }}>
        {msgs === null && <div className="tiny">Đang tải…</div>}
        {msgs?.map((m) => (
          <div key={m.id} style={{ justifySelf: m.from === 'admin' ? 'end' : 'start', maxWidth: '85%', padding: '10px 14px', borderRadius: 16,
            background: m.from === 'admin' ? 'var(--primary-bg)' : 'var(--glass-strong)', color: m.from === 'admin' ? 'var(--primary-ink)' : 'var(--ink)', border: '1px solid var(--line)' }}>
            <div style={{ fontSize: 13.5, whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{m.text}</div>
            <div className="tiny" style={{ color: 'inherit', opacity: 0.7, marginTop: 4 }}>{m.from === 'admin' ? 'Mori' : t.name} · {m.at ? dateTime(m.at) : 'đang gửi'}</div>
          </div>
        ))}
        <div ref={end} />
      </div>
      <textarea className="field" rows={3} maxLength={2000} value={text} onChange={(e) => setText(e.target.value)} placeholder="Trả lời người dùng" aria-label="Trả lời" />
      <div className="row" style={{ flexWrap: 'wrap', justifyContent: 'flex-end' }}>
        <button className="btn glass-btn" disabled={busy || !text.trim()} onClick={() => send('pending')}><Send size={15} /> Gửi</button>
        <button className="btn primary" disabled={busy || !text.trim()} onClick={() => send('solved')}><CheckCircle2 size={15} /> Gửi và đóng</button>
      </div>
    </div>
  )
}
