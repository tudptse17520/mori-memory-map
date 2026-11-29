import { AnimatePresence, motion } from 'motion/react'
import { Clock, Headphones, Inbox, Send, Smile } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { ago, api, dateTime, dec, useData } from '../api'
import type { PageProps } from '../App'
import type { Defs } from '../types'
import { Avatar, Card, CardHead, Empty, Kpi, Loading, PageHead, Segmented, useUi } from '../ui/kit'

type Ticket = { id: string; user: string; userName: string; subject: string; category: string; priority: 'high' | 'medium' | 'low'
  status: 'open' | 'pending' | 'solved'; at: number; messages: { from: 'user' | 'team'; text: string; at: number }[]; firstReplyMin: number | null; csat: number | null }
type Data = { tickets: Ticket[]; firstResponseMin: number; csat: number; rated: number; definitions: Defs }

const CANNED = [
  'Cảm ơn bạn đã báo. Đội Mori đang kiểm tra và sẽ phản hồi trong hôm nay.',
  'Bạn thử mở Cài đặt → Đồng bộ, tắt rồi bật lại đồng bộ giúp mình nhé.',
  'Gói Mori+ mua trên Google Play sẽ mở khoá sau vài phút. Bạn khởi động lại app giúp mình.',
  'Mình đã xử lý xong. Bạn mở lại app để thấy thay đổi nhé.',
]
const STATUS = { open: 'Mới', pending: 'Đang chờ', solved: 'Đã giải quyết' }
const PRI = { high: ['bad', 'Cao'], medium: ['warn', 'Vừa'], low: ['muted', 'Thấp'] } as const

export default function Support({ go, param }: PageProps) {
  const [d, reload] = useData<Data>('/api/support')
  const [tab, setTab] = useState<'open' | 'pending' | 'solved' | 'all'>('open')
  const [reply, setReply] = useState('')
  const { toast } = useUi()
  const end = useRef<HTMLDivElement>(null)
  const current = d?.tickets.find((t) => t.id === param) ?? null
  useEffect(() => { end.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' }) }, [current?.messages.length])
  // One column (phone, small laptop): the conversation sits under the inbox, so bring it into view on a tap.
  useEffect(() => { if (param && innerWidth <= 1280) setTimeout(() => document.getElementById('ticket-thread')?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 60) }, [param])
  if (!d) return <Loading />
  const list = d.tickets.filter((t) => tab === 'all' || t.status === tab)
  const n = (s: string) => d.tickets.filter((t) => s === 'all' || t.status === s).length
  const update = async (body: unknown, msg: string) => { await api(`/api/support/${current!.id}`, { body }); reload(); toast(msg) }
  return (
    <div className="page">
      <PageHead title="Hỗ trợ" sub="Phiếu hỗ trợ người dùng gửi từ app" />
      <div className="grid">
        <Kpi index={0} icon={<Inbox size={18} />} label="Phiếu mới" value={n('open')} hint={`${n('pending')} đang chờ người dùng`} />
        <Kpi index={1} icon={<Clock size={18} />} label="Phản hồi đầu" def={d.definitions.firstResponse} value={Math.round(d.firstResponseMin)} format={(x) => (x >= 60 ? `${dec(x / 60)} giờ` : `${x} phút`)} hint="Trung bình mọi phiếu đã trả lời" />
        <Kpi index={2} icon={<Smile size={18} />} label="Hài lòng (CSAT)" def={d.definitions.csat} value={Math.round(d.csat * 10) / 10} format={(x) => dec(x) + ' / 5'} hint={`${d.rated} lượt chấm`} />
        <Kpi index={3} icon={<Headphones size={18} />} label="Đã giải quyết" value={n('solved')} hint={`${dec((n('solved') / Math.max(1, d.tickets.length)) * 100, 0)}% tổng phiếu`} />
      </div>
      <div className="grid">
        <Card className="span-5">
          <CardHead title="Hộp thư">
            <Segmented id="sup" value={tab} onChange={setTab} options={[{ id: 'open', label: 'Mới', n: n('open') }, { id: 'pending', label: 'Chờ', n: n('pending') }, { id: 'solved', label: 'Xong', n: n('solved') }, { id: 'all', label: 'Tất cả', n: n('all') }]} />
          </CardHead>
          {list.map((t) => (
            <button key={t.id} className="list-item" onClick={() => go('support', t.id)}
              style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', textAlign: 'left', cursor: 'pointer', borderRadius: 14, padding: '11px 8px', background: t.id === param ? 'var(--glass-strong)' : 'transparent' }}>
              <Avatar name={t.userName} />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="between"><b style={{ fontSize: 13.5, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{t.subject}</b><span className="tiny" style={{ whiteSpace: 'nowrap' }}>{ago(t.at)}</span></div>
                <div className="row tiny" style={{ gap: 6, marginTop: 3 }}><span>{t.userName}</span>·<span>{t.category}</span><span className={`badge ${PRI[t.priority][0]}`}>{PRI[t.priority][1]}</span></div>
              </div>
            </button>
          ))}
          {list.length === 0 && <Empty>Hộp thư trống.</Empty>}
        </Card>
        <Card className="span-7" index={1}>
          <div id="ticket-thread" style={{ scrollMarginTop: 90 }} />
          {!current ? <Empty><Headphones size={28} />Chọn một phiếu để xem cuộc trò chuyện.</Empty> : (
            <div className="stack" style={{ gap: 14 }}>
              <div className="between" style={{ flexWrap: 'wrap' }}>
                <div><h3 style={{ fontSize: 18 }}>{current.subject}</h3><div className="tiny">{current.id} · {current.category} · gửi {dateTime(current.at)} · <button className="btn sm ghost" style={{ height: 22, padding: 0 }} onClick={() => go('users', current.user)}>{current.userName}</button></div></div>
                <div className="row">
                  <select className="field" style={{ height: 36, width: 160 }} value={current.priority} onChange={(e) => update({ priority: e.target.value }, 'Đã đổi mức ưu tiên')} aria-label="Ưu tiên">
                    <option value="high">Ưu tiên cao</option><option value="medium">Ưu tiên vừa</option><option value="low">Ưu tiên thấp</option>
                  </select>
                  <select className="field" style={{ height: 36, width: 150 }} value={current.status} onChange={(e) => update({ status: e.target.value }, 'Đã đổi trạng thái')} aria-label="Trạng thái">
                    {Object.entries(STATUS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
                  </select>
                </div>
              </div>
              <div className="stack" style={{ maxHeight: 380, overflowY: 'auto', padding: 4 }}>
                <AnimatePresence initial={false}>
                  {current.messages.map((m, i) => (
                    <motion.div key={i} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} style={{ justifySelf: m.from === 'team' ? 'end' : 'start', maxWidth: '82%' }}>
                      <div style={{ padding: '10px 14px', borderRadius: 18, fontSize: 13.5, lineHeight: 1.5, background: m.from === 'team' ? 'var(--primary-bg)' : 'var(--glass-strong)', color: m.from === 'team' ? 'var(--primary-ink)' : 'var(--ink)', border: '1px solid var(--line)' }}>{m.text}</div>
                      <div className="tiny" style={{ textAlign: m.from === 'team' ? 'right' : 'left', marginTop: 4 }}>{m.from === 'team' ? 'Đội Mori' : current.userName} · {dateTime(m.at)}</div>
                    </motion.div>
                  ))}
                </AnimatePresence>
                <div ref={end} />
              </div>
              <div className="row" style={{ flexWrap: 'wrap', gap: 6 }}>{CANNED.map((c) => <button key={c} className="btn sm glass-btn" onClick={() => setReply(c)} title={c}>{c.slice(0, 28)}…</button>)}</div>
              <textarea className="field" rows={3} value={reply} onChange={(e) => setReply(e.target.value)} placeholder="Trả lời người dùng…" maxLength={2000} />
              <div className="row" style={{ justifyContent: 'flex-end' }}>
                <button className="btn glass-btn" onClick={() => update({ status: 'solved' }, 'Đã đánh dấu giải quyết')}>Đánh dấu đã giải quyết</button>
                <button className="btn primary" disabled={!reply.trim()} onClick={() => update({ reply }, 'Đã gửi trả lời').then(() => setReply(''))}><Send size={15} /> Gửi</button>
              </div>
              <div className="tiny">Chưa nối email hoặc thông báo đẩy: câu trả lời được lưu trong phiếu.</div>
            </div>
          )}
        </Card>
      </div>
    </div>
  )
}
