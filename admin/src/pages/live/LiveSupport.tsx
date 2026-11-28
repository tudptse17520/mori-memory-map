import { Headphones, Inbox, MessageCircleReply, ShieldCheck } from 'lucide-react'
import { useEffect, useState } from 'react'
import { ago } from '../../api'
import type { PageProps } from '../../App'
import type { Ticket } from '../../backend/liveMetrics'
import { useLiveState } from '../../backend/liveStore'
import { Avatar, Card, CardHead, Empty, Kpi, Loading, PageHead, Segmented } from '../../ui/kit'
import { CATEGORY, KIND, STATUS, TicketThread } from './common'

/** Support (kind support) and Privacy (kinds export, delete) share this inbox. */
export function TicketInbox({ go, param, page, kinds, title, sub }: PageProps & { page: 'support' | 'privacy'; kinds: Ticket['kind'][]; title: string; sub: string }) {
  const live = useLiveState()
  const [tab, setTab] = useState<'open' | 'pending' | 'solved' | 'all'>('open')
  useEffect(() => { if (param && innerWidth <= 1280) setTimeout(() => document.getElementById('ticket-thread')?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 60) }, [param])
  if (!live.ready) return <Loading />
  const mine = live.tickets.filter((t) => kinds.includes(t.kind))
  const list = mine.filter((t) => tab === 'all' || t.status === tab)
  const n = (s: string) => mine.filter((t) => s === 'all' || t.status === s).length
  const current = mine.find((t) => t.id === param) ?? null
  const answered = mine.filter((t) => t.lastFrom === 'admin' || t.status === 'solved').length
  return (
    <div className="page">
      <PageHead title={title} sub={sub} />
      <div className="grid">
        <Kpi index={0} icon={<Inbox size={18} />} label="Mới" value={n('open')} hint="chờ Mori trả lời" />
        <Kpi index={1} icon={<MessageCircleReply size={18} />} label="Chờ người dùng" value={n('pending')} hint="Mori đã trả lời" />
        <Kpi index={2} icon={page === 'support' ? <Headphones size={18} /> : <ShieldCheck size={18} />} label="Xong" value={n('solved')} hint={`trên ${mine.length} phiếu`} />
        <Kpi index={3} icon={<MessageCircleReply size={18} />} label="Đã trả lời" value={answered} hint={mine.length ? `${Math.round((answered / mine.length) * 100)}% số phiếu` : 'chưa có phiếu'} />
      </div>
      <div className="grid">
        <Card className="span-5">
          <CardHead title="Hộp thư">
            <Segmented id={'tk' + page} value={tab} onChange={setTab} options={[{ id: 'open', label: 'Mới', n: n('open') }, { id: 'pending', label: 'Chờ', n: n('pending') }, { id: 'solved', label: 'Xong', n: n('solved') }, { id: 'all', label: 'Tất cả', n: n('all') }]} />
          </CardHead>
          {list.map((t) => (
            <button key={t.id} className="list-item" onClick={() => go(page, t.id)}
              style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', textAlign: 'left', cursor: 'pointer', borderRadius: 14, padding: '11px 8px', background: t.id === param ? 'var(--glass-strong)' : 'transparent' }}>
              <Avatar name={t.name} />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="between"><b style={{ fontSize: 13.5, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{t.subject}</b><span className="tiny" style={{ whiteSpace: 'nowrap' }}>{ago(t.updatedAt)}</span></div>
                <div className="row tiny" style={{ gap: 6, marginTop: 3, flexWrap: 'wrap' }}><span>{t.name}</span>·<span>{t.kind === 'support' ? CATEGORY[t.category] ?? t.category : KIND[t.kind]}</span>
                  <span className={`badge ${STATUS[t.status][1]}`}>{STATUS[t.status][0]}</span></div>
              </div>
            </button>
          ))}
          {!list.length && <Empty>{mine.length ? 'Không có phiếu ở mục này.' : 'Chưa có phiếu nào. Người dùng gửi từ Cài đặt → Trợ giúp trong app.'}</Empty>}
        </Card>
        <Card className="span-7" index={1}>
          <div id="ticket-thread" style={{ scrollMarginTop: 90 }} />
          {current ? <TicketThread t={current} /> : <Empty><Headphones size={28} />Chọn một phiếu để xem và trả lời.</Empty>}
        </Card>
      </div>
    </div>
  )
}

export default function LiveSupport(p: PageProps) {
  return <TicketInbox {...p} page="support" kinds={['support']} title="Hỗ trợ" sub="Câu hỏi, lỗi và góp ý người dùng gửi từ app. Trả lời ở đây, người dùng thấy ngay." />
}
