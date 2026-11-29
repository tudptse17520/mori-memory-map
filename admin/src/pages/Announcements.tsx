import { CalendarClock, Megaphone, Send } from 'lucide-react'
import { useState } from 'react'
import { ago, api, dateTime, num, pct, useData } from '../api'
import type { PageProps } from '../App'
import { Card, CardHead, Empty, Loading, PageHead, Segmented, useUi } from '../ui/kit'

type Ann = { id: string; title: string; body: string; audience: string; channel: string; at: number; state: 'sent' | 'scheduled' | 'draft'; audienceSize: number; reach: number; opened: number }
type Data = { announcements: Ann[]; audiences: Record<string, number>; note: string }

export default function Announcements(_: PageProps) {
  const [d, reload] = useData<Data>('/api/announcements')
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [audience, setAudience] = useState('Tất cả')
  const [channel, setChannel] = useState('Trong app')
  const [when, setWhen] = useState('')
  const [tab, setTab] = useState<'all' | 'sent' | 'scheduled' | 'draft'>('all')
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const save = async () => {
    const at = when ? new Date(when).getTime() : undefined
    if (at && at <= Date.now()) { toast('Giờ hẹn phải ở tương lai'); return }
    if (!(await confirm({ title: at ? 'Hẹn giờ thông báo?' : 'Lưu bản nháp?', text: `${title} · tới ${audience} (${num(d.audiences[audience])} người) · ${channel}${at ? ` · lúc ${dateTime(at)}` : ''}.`, ok: at ? 'Hẹn giờ' : 'Lưu' }))) return
    await api('/api/announcements', { body: { title, body, audience, channel, at } })
    setTitle(''); setBody(''); setWhen(''); reload(); toast(at ? 'Đã hẹn giờ' : 'Đã lưu bản nháp')
  }
  const list = d.announcements.filter((a) => tab === 'all' || a.state === tab)
  const n = (s: string) => d.announcements.filter((a) => s === 'all' || a.state === s).length
  return (
    <div className="page">
      <PageHead title="Thông báo" sub="Gửi tin trong app hoặc thông báo đẩy tới một nhóm người dùng" />
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Soạn thông báo" sub={d.note} />
          <div className="stack" style={{ gap: 14 }}>
            <div><label className="lbl" htmlFor="a-title">Tiêu đề <span className="tiny">({title.length}/80)</span></label><input id="a-title" className="field" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={80} placeholder="Ví dụ: Khám phá ký ức trong Mori" /></div>
            <div><label className="lbl" htmlFor="a-body">Nội dung <span className="tiny">({body.length}/300)</span></label><textarea id="a-body" className="field" rows={4} value={body} onChange={(e) => setBody(e.target.value)} maxLength={300} /></div>
            <div className="form-grid">
              <div><label className="lbl">Gửi tới</label>
                <select className="field" value={audience} onChange={(e) => setAudience(e.target.value)}>{Object.entries(d.audiences).map(([k, v]) => <option key={k} value={k}>{k} · {num(v)} người</option>)}</select></div>
              <div><label className="lbl">Kênh</label><Segmented id="a-ch" value={channel} onChange={setChannel} options={[{ id: 'Trong app', label: 'Trong app' }, { id: 'Thông báo đẩy', label: 'Thông báo đẩy' }]} /></div>
              <div><label className="lbl" htmlFor="a-when">Hẹn giờ (để trống = bản nháp)</label><input id="a-when" type="datetime-local" className="field" value={when} onChange={(e) => setWhen(e.target.value)} /></div>
            </div>
            <div className="row" style={{ justifyContent: 'flex-end' }}>
              <button className="btn primary" disabled={!title.trim() || !body.trim()} onClick={save}>{when ? <><CalendarClock size={16} /> Hẹn giờ</> : <><Send size={16} /> Lưu bản nháp</>}</button>
            </div>
          </div>
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Xem trước" sub={channel === 'Thông báo đẩy' ? 'Trên màn hình khoá' : 'Trong app Mori'} />
          <div className="phone">
            <div className="notch" />
            <div className="clock">{new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' })}</div>
            <div className="note">
              <div className="row" style={{ gap: 8, marginBottom: 6 }}><img src="/favicon.png" alt="" style={{ width: 18, height: 18, borderRadius: 5 }} /><b style={{ fontSize: 11 }}>Mori</b><span style={{ marginLeft: 'auto', opacity: 0.6, fontSize: 10 }}>bây giờ</span></div>
              <b>{title || 'Tiêu đề thông báo'}</b>
              <div style={{ opacity: 0.85, marginTop: 3 }}>{body || 'Nội dung sẽ hiện ở đây.'}</div>
            </div>
          </div>
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Đã soạn">
          <Segmented id="ann" value={tab} onChange={setTab} options={[{ id: 'all', label: 'Tất cả', n: n('all') }, { id: 'sent', label: 'Đã gửi', n: n('sent') }, { id: 'scheduled', label: 'Hẹn giờ', n: n('scheduled') }, { id: 'draft', label: 'Nháp', n: n('draft') }]} />
        </CardHead>
        <div className="table-wrap">
          <table className="table">
            <thead><tr><th>Thông báo</th><th>Nhóm</th><th>Kênh</th><th>Thời điểm</th><th className="r">Tiếp cận</th><th className="r">Mở</th><th>Trạng thái</th><th /></tr></thead>
            <tbody>
              {list.map((a) => (
                <tr key={a.id}>
                  <td><b>{a.title}</b><div className="tiny">{a.body}</div></td>
                  <td>{a.audience}<div className="tiny">{num(a.audienceSize)} người</div></td>
                  <td>{a.channel}</td>
                  <td><span className="tiny">{dateTime(a.at)} · {ago(a.at)}</span></td>
                  <td className="r num">{a.reach ? num(a.reach) : '—'}</td>
                  <td className="r num">{a.reach ? `${num(a.opened)} (${pct(a.opened / a.reach, 0)})` : '—'}</td>
                  <td><span className={`badge ${a.state === 'sent' ? 'ok' : a.state === 'scheduled' ? 'info' : 'muted'}`}>{a.state === 'sent' ? 'Đã gửi' : a.state === 'scheduled' ? 'Hẹn giờ' : 'Nháp'}</span></td>
                  <td>{a.state === 'scheduled' && <button className="btn sm glass-btn" onClick={async () => { await api('/api/announcements', { body: { id: a.id, cancel: true } }); reload(); toast('Đã huỷ hẹn giờ') }}>Huỷ hẹn</button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {list.length === 0 && <Empty><Megaphone size={26} />Chưa có thông báo nào ở đây.</Empty>}
        <div className="tiny" style={{ marginTop: 10 }}>Tiếp cận = số người trong nhóm lúc gửi. Mở = số người đã mở (mẫu: 58% trong app, 31% thông báo đẩy).</div>
      </Card>
    </div>
  )
}
