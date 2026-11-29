import { AnimatePresence, motion } from 'motion/react'
import { ArrowUpRight, Check, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ago, api, dateTime, useData } from '../api'
import type { Page, PageProps } from '../App'
import type { Task } from '../types'
import { Card, CardHead, Empty, Loading, PageHead, Segmented, useUi } from '../ui/kit'

export default function Tasks({ go }: PageProps) {
  const [d, reload] = useData<{ tasks: Task[]; counts: Record<string, number> }>('/api/tasks')
  const [title, setTitle] = useState('')
  const [due, setDue] = useState('')
  const [tag, setTag] = useState('Việc')
  const [tab, setTab] = useState<'open' | 'done' | 'all'>('open')
  const { toast } = useUi()
  if (!d) return <Loading />
  const send = async (body: unknown, msg?: string) => { await api('/api/tasks', { body }); reload(); if (msg) toast(msg) }
  const list = d.tasks.filter((t) => tab === 'all' || (tab === 'open' ? !t.done : t.done)).sort((a, b) => a.due - b.due)
  const auto = [
    { label: 'Báo cáo vi phạm chờ xử lý', n: d.counts.reports, link: 'moderation' as Page },
    { label: 'Phiếu hỗ trợ chưa trả lời', n: d.counts.tickets, link: 'support' as Page },
    { label: 'Yêu cầu dữ liệu cá nhân chờ', n: d.counts.privacy, link: 'privacy' as Page },
  ]
  return (
    <div className="page">
      <PageHead title="Việc cần làm" sub="Việc của đội quản trị và những gì đang chờ trong hệ thống" />
      <div className="grid">
        {auto.map((a, i) => (
          <Card key={a.label} className="span-4" index={i} onClick={() => go(a.link)}>
            <div className="between"><span className="tiny">{a.label}</span><ArrowUpRight size={16} className="muted" /></div>
            <div className="big num" style={{ marginTop: 8, color: a.n ? 'var(--ink)' : 'var(--good)' }}>{a.n}</div>
            <div className="tiny">{a.n ? 'Chạm để mở' : 'Không còn gì chờ'}</div>
          </Card>
        ))}
      </div>
      <div className="grid">
        <Card className="span-4">
          <CardHead title="Thêm việc" />
          <form className="stack" onSubmit={(e) => { e.preventDefault(); if (!title.trim()) return; send({ title, due: due ? new Date(due).getTime() : undefined, tag }, 'Đã thêm việc').then(() => { setTitle(''); setDue('') }) }}>
            <div><label className="lbl" htmlFor="t-title">Việc</label><input id="t-title" className="field" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={120} placeholder="Ví dụ: Kiểm tra đánh giá trên Google Play" /></div>
            <div><label className="lbl" htmlFor="t-due">Hạn</label><input id="t-due" type="datetime-local" className="field" value={due} onChange={(e) => setDue(e.target.value)} /></div>
            <div><label className="lbl" htmlFor="t-tag">Nhóm</label>
              <select id="t-tag" className="field" value={tag} onChange={(e) => setTag(e.target.value)}>
                {['Việc', 'Kiểm duyệt', 'Hỗ trợ', 'Phát hành', 'Thông báo', 'Thử nghiệm', 'Quyền riêng tư'].map((x) => <option key={x}>{x}</option>)}
              </select>
            </div>
            <button className="btn primary" disabled={!title.trim()}><Plus size={16} /> Thêm</button>
          </form>
        </Card>
        <Card className="span-8" index={1}>
          <CardHead title="Danh sách">
            <Segmented id="tasks" value={tab} onChange={setTab} options={[{ id: 'open', label: 'Chưa xong', n: d.tasks.filter((t) => !t.done).length }, { id: 'done', label: 'Đã xong', n: d.tasks.filter((t) => t.done).length }, { id: 'all', label: 'Tất cả', n: d.tasks.length }]} />
          </CardHead>
          <AnimatePresence initial={false}>
            {list.map((t) => (
              <motion.div key={t.id} layout initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, x: 40 }} className="list-item">
                <button className={`switch ${t.done ? 'on' : ''}`} role="checkbox" aria-checked={t.done} aria-label={`Đánh dấu "${t.title}"`} style={{ width: 28, height: 28, borderRadius: 9 }}
                  onClick={() => send({ id: t.id, done: !t.done }, t.done ? 'Đã mở lại' : 'Hoàn thành')}>
                </button>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: 13.5, textDecoration: t.done ? 'line-through' : undefined, opacity: t.done ? 0.6 : 1 }}>{t.title}</div>
                  <div className="tiny">Hạn {dateTime(t.due)} · <span style={{ color: !t.done && t.due < Date.now() ? 'var(--bad)' : undefined }}>{ago(t.due)}</span></div>
                </div>
                <span className="badge info">{t.tag}</span>
                {t.link && <button className="btn sm glass-btn" onClick={() => go(t.link as Page)}>Mở</button>}
                <button className="btn sm ghost icon" aria-label="Xoá việc" onClick={() => send({ id: t.id, remove: true }, 'Đã xoá việc')}><Trash2 size={15} /></button>
              </motion.div>
            ))}
          </AnimatePresence>
          {list.length === 0 && <Empty><Check size={26} />Không còn việc nào ở đây.</Empty>}
        </Card>
      </div>
    </div>
  )
}
