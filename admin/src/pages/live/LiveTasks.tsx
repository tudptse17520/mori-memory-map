import { Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ago, date } from '../../api'
import type { PageProps } from '../../App'
import { addTask, removeTask, setTaskDone } from '../../backend/live'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Empty, Loading, PageHead, Segmented, useUi } from '../../ui/kit'
import { useNames } from './common'

export const TAGS: Record<string, string> = { moderation: 'Kiểm duyệt', support: 'Hỗ trợ', privacy: 'Quyền riêng tư', release: 'Phát hành', control: 'Điều khiển app', other: 'Khác' }

export default function LiveTasks(_: PageProps) {
  const live = useLiveState()
  const name = useNames()
  const { toast, confirm } = useUi()
  const [tab, setTab] = useState<'open' | 'done' | 'all'>('open')
  const [title, setTitle] = useState('')
  const [tag, setTag] = useState('other')
  const [due, setDue] = useState('')
  const [busy, setBusy] = useState(false)
  if (!live.ready) return <Loading />
  const tasks = [...live.tasks].sort((a, b) => Number(a.done) - Number(b.done) || (a.due ?? Infinity) - (b.due ?? Infinity) || (b.createdAt ?? 0) - (a.createdAt ?? 0))
  const list = tasks.filter((t) => tab === 'all' || (tab === 'done' ? t.done : !t.done))
  const n = (k: typeof tab) => tasks.filter((t) => k === 'all' || (k === 'done' ? t.done : !t.done)).length
  const add = async () => {
    if (!title.trim()) return
    setBusy(true)
    try { await addTask(title, tag, due ? new Date(due + 'T23:59:00').getTime() : null); setTitle(''); setDue(''); toast('Đã thêm việc') } catch (e) { toast('Chưa lưu được: ' + (e as Error).message) }
    setBusy(false)
  }
  const late = (d: number | null) => d != null && d < Date.now()
  return (
    <div className="page">
      <PageHead title="Việc cần làm" sub="Việc của đội quản trị, ai cũng thấy ngay khi thêm hay xong" />
      <div className="grid">
        <Card className="span-4">
          <CardHead title="Thêm việc" />
          <div className="stack">
            <input className="field" value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} placeholder="Việc cần làm" aria-label="Việc cần làm"
              onKeyDown={(e) => { if (e.key === 'Enter') add() }} />
            <select className="field" value={tag} onChange={(e) => setTag(e.target.value)} aria-label="Nhóm">
              {Object.entries(TAGS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
            </select>
            <label className="lbl">Hạn (không bắt buộc)<input className="field" type="date" value={due} onChange={(e) => setDue(e.target.value)} style={{ marginTop: 6 }} /></label>
            <button className="btn primary" disabled={busy || !title.trim()} onClick={add}><Plus size={16} /> Thêm</button>
          </div>
        </Card>
        <Card className="span-8" index={1}>
          <CardHead title="Danh sách">
            <Segmented id="lt" value={tab} onChange={setTab} options={[{ id: 'open', label: 'Chưa xong', n: n('open') }, { id: 'done', label: 'Đã xong', n: n('done') }, { id: 'all', label: 'Tất cả', n: n('all') }]} />
          </CardHead>
          {list.map((t) => (
            <div key={t.id} className="list-item" style={{ fontSize: 13.5 }}>
              <input type="checkbox" checked={t.done} aria-label={t.done ? 'Mở lại' : 'Đánh dấu xong'} onChange={(e) => setTaskDone(t, e.target.checked).then(() => toast(e.target.checked ? 'Đã xong' : 'Đã mở lại'))} />
              <span className="badge info task-tag">{TAGS[t.tag] ?? t.tag}</span>
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ textDecoration: t.done ? 'line-through' : undefined, color: t.done ? 'var(--ink3)' : undefined }}>{t.title}</div>
                <div className="tiny">{name(t.createdBy) === 'Người dùng ' + t.createdBy.slice(0, 6) ? 'Quản trị viên' : name(t.createdBy)} · thêm {ago(t.createdAt)}{t.done && t.doneAt ? ` · xong ${ago(t.doneAt)}` : ''}</div>
              </div>
              {t.due && <span className="tiny" style={{ whiteSpace: 'nowrap', color: !t.done && late(t.due) ? 'var(--bad)' : undefined }}>{!t.done && late(t.due) ? 'Quá hạn ' : 'Hạn '}{date(t.due)}</span>}
              <button className="btn sm ghost" aria-label="Xoá việc" onClick={async () => { if (await confirm({ title: 'Xoá việc này?', text: t.title, ok: 'Xoá', danger: true })) removeTask(t).then(() => toast('Đã xoá')) }}><Trash2 size={14} /></button>
            </div>
          ))}
          {!list.length && <Empty>{tab === 'open' ? 'Không còn việc nào.' : 'Chưa có việc.'}</Empty>}
        </Card>
      </div>
    </div>
  )
}
