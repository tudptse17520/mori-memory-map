import { BellRing, Megaphone, X } from 'lucide-react'
import { useState } from 'react'
import { dateTime } from '../../api'
import type { PageProps } from '../../App'
import { postNotice, removeNotice, sendPush } from '../../backend/live'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Empty, Loading, PageHead, Segmented, useUi } from '../../ui/kit'

export default function LiveAnnouncements(_: PageProps) {
  const live = useLiveState()
  const { toast, confirm } = useUi()
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [audience, setAudience] = useState<'all' | 'plus'>('all')
  const [busy, setBusy] = useState(false)
  const [kind, setKind] = useState<'inapp' | 'push'>('inapp')
  if (!live.ready) return <Loading />
  const c = live.control
  const showing = c.announcement?.active ? c.announcement : null
  const who = audience === 'plus' ? 'Người dùng Mori+' : 'Mọi người'
  const post = async () => {
    const push = kind === 'push'
    if (!(await confirm(push
      ? { title: 'Gửi thông báo đẩy?', text: `${who} nhận ngay trên điện thoại, kể cả khi Mori đang đóng. Không thu hồi được.`, ok: 'Gửi' }
      : { title: 'Đăng thông báo?', text: `${who} thấy thẻ này khi mở Mori.${showing ? ' Thông báo đang hiện sẽ được thay.' : ''}`, ok: 'Đăng' }))) return
    setBusy(true)
    try {
      if (push) await sendPush(title, body, audience); else await postNotice(title, body, audience)
      setTitle(''); setBody(''); toast(push ? 'Đã gửi' : 'Đã đăng')
    } catch (e) { toast((push ? 'Chưa gửi được: ' : 'Chưa đăng được: ') + (e as Error).message) }
    setBusy(false)
  }
  return (
    <div className="page">
      <PageHead title="Thông báo" sub="Thẻ thông báo trong app. Điện thoại đang mở Mori thấy ngay, không cần mở lại." />
      <div className="grid">
        <Card className="span-7">
          <CardHead title="Soạn thông báo" />
          <div className="stack">
            <div><div className="lbl">Kiểu</div>
              <Segmented id="nk" value={kind} onChange={setKind} options={[{ id: 'inapp', label: 'Thẻ trong app' }, { id: 'push', label: 'Thông báo đẩy' }]} /></div>
            <label className="lbl">Tiêu đề ({title.length}/80)<input className="field" maxLength={80} value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Ví dụ: Khám phá ký ức trong Mori" style={{ marginTop: 6 }} /></label>
            <label className="lbl">Nội dung ({body.length}/300)<textarea className="field" rows={4} maxLength={300} value={body} onChange={(e) => setBody(e.target.value)} style={{ marginTop: 6 }} /></label>
            <div><div className="lbl">Gửi tới</div>
              <Segmented id="na" value={audience} onChange={setAudience} options={[{ id: 'all', label: 'Mọi người' }, { id: 'plus', label: 'Chỉ Mori+' }]} /></div>
            <button className="btn primary" disabled={busy || !title.trim() || !body.trim()} onClick={post}>{kind === 'push' ? <><BellRing size={16} /> Gửi ngay</> : <><Megaphone size={16} /> Đăng ngay</>}</button>
            <div className="tiny">{kind === 'push' ? 'Đến cả khi Mori đang đóng (app 0.18 trở lên). Lần gửi đầu, Google hỏi lại tài khoản để cho phép gửi.' : 'Thẻ hiện khi người dùng mở Mori, đóng được.'}</div>
          </div>
        </Card>
        <Card className="span-5" index={1}>
          <CardHead title="Đang hiện trong app" />
          <div className="phone">
            <div className="notch" />
            <div className="clock">{new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' })}</div>
            {(showing || title) ? (
              <div className="note"><b>{(title || showing?.title) ?? ''}</b><div style={{ opacity: 0.85, marginTop: 4 }}>{(body || showing?.body) ?? ''}</div>
                <div className="tiny" style={{ color: 'rgba(255,255,255,.7)', marginTop: 6 }}>{title ? 'Xem trước' : showing?.audience === 'plus' ? 'Chỉ Mori+' : 'Mọi người'}</div></div>
            ) : <div className="note">Không có thông báo nào đang hiện.</div>}
          </div>
          {showing && <button className="btn danger" style={{ marginTop: 14, width: '100%' }} onClick={async () => { if (await confirm({ title: 'Gỡ thông báo?', text: 'Thẻ biến mất khỏi app ngay.', ok: 'Gỡ', danger: true })) removeNotice(c).then(() => toast('Đã gỡ')) }}><X size={15} /> Gỡ thông báo</button>}
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Đã đăng" sub={`${live.notices.length} thông báo`} />
        {live.notices.map((x) => (
          <div key={x.id} className="list-item" style={{ fontSize: 13.5 }}>
            <div style={{ flex: 1, minWidth: 0 }}><b>{x.title}</b><div className="tiny" style={{ overflowWrap: 'anywhere' }}>{x.body}</div></div>
            <span className="badge info">{x.kind === 'push' ? 'Đẩy' : 'Trong app'}</span>
            <span className="badge muted">{x.audience === 'plus' ? 'Mori+' : 'Mọi người'}</span>
            <span className="tiny" style={{ whiteSpace: 'nowrap' }}>{x.postedAt ? dateTime(x.postedAt) : '—'}</span>
            {x.kind === 'push' ? <span className="badge ok">Đã gửi</span> : <span className={`badge ${x.removedAt ? 'muted' : showing?.id === x.id ? 'ok' : 'muted'}`}>{showing?.id === x.id ? 'Đang hiện' : x.removedAt ? 'Đã gỡ' : 'Đã thay'}</span>}
          </div>
        ))}
        {!live.notices.length && <Empty>Chưa đăng thông báo nào.</Empty>}
      </Card>
    </div>
  )
}
