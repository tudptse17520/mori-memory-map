import { Copy, Link2, ShieldCheck, Unlink, Watch } from 'lucide-react'
import { useState } from 'react'
import type { PageProps } from '../../App'
import { currentUser, linkWatch, unlinkWatch } from '../../backend/live'
import { useLiveState } from '../../backend/liveStore'
import { ago } from '../../api'
import { Avatar, Card, CardHead, Loading, PageHead, useUi } from '../../ui/kit'
import { useLive } from './LiveOverview'

export default function LiveTeam(_: PageProps) {
  const live = useLiveState()
  const [code, setCode] = useState('')
  const [linking, setLinking] = useState(false)
  const [linkError, setLinkError] = useState('')
  const [d] = useLive()
  const { toast, confirm } = useUi()
  if (!live.ready) return <Loading />
  const { admins, watches } = live
  const me = currentUser()
  const name = (uid: string) => d?.users.find((u) => u.uid === uid)?.name ?? (uid === me?.uid ? me.displayName ?? 'Bạn' : 'Quản trị viên')
  return (
    <div className="page">
      <PageHead title="Đội ngũ & quyền" sub="Ai được vào trang quản trị với dữ liệu thật" />
      <div className="grid">
        <Card className="span-7">
          <CardHead title={<><Watch size={16} /> Liên kết đồng hồ</>} sub="Mở Mori Admin trên đồng hồ, gõ mã 6 ký tự đồng hồ hiện. Liên kết một lần, dùng ở mọi nơi." />
          <form className="row" style={{ flexWrap: 'wrap' }} onSubmit={async (e) => {
            e.preventDefault(); setLinking(true); setLinkError('')
            try { const model = await linkWatch(code); setCode(''); toast(`Đã liên kết ${model}`) } catch (err) { setLinkError((err as Error).message) }
            setLinking(false)
          }}>
            <input className="field num" style={{ flex: '1 1 180px', fontSize: 22, letterSpacing: 6, textTransform: 'uppercase', textAlign: 'center' }} maxLength={7}
              value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} placeholder="K7M 24Q" aria-label="Mã trên đồng hồ" autoComplete="off" />
            <button className="btn primary" disabled={linking || code.replace(/[^A-Za-z0-9]/g, '').length !== 6}><Link2 size={16} /> Liên kết</button>
          </form>
          {linkError && <div style={{ color: 'var(--bad)', fontSize: 13, marginTop: 8 }}>{linkError}</div>}
          <div style={{ marginTop: 12 }}>
            {watches.map((w) => (
              <div key={w.uid} className="list-item">
                <span className="chip-icon"><Watch size={18} /></span>
                <div style={{ flex: 1, minWidth: 0 }}><b>{w.model}</b><div className="tiny">Liên kết {ago(w.linkedAt)}</div></div>
                <button className="btn sm danger" onClick={async () => { if (await confirm({ title: `Gỡ liên kết ${w.model}?`, text: 'Đồng hồ sẽ không đọc được dữ liệu thật nữa cho tới khi liên kết lại.', ok: 'Gỡ liên kết', danger: true })) { await unlinkWatch(w); toast('Đã gỡ liên kết') } }}><Unlink size={14} /> Gỡ</button>
              </div>
            ))}
            {!watches.length && <div className="tiny">Chưa có đồng hồ nào được liên kết.</div>}
          </div>
        </Card>
        <Card className="span-5" index={1}>
          <CardHead title="Quyền của đồng hồ" />
          <div className="tiny" style={{ lineHeight: 1.7 }}>Đồng hồ đã liên kết xem số liệu, xử lý báo cáo và đặt lịch, gia hạn hoặc kết thúc bảo trì. Các thao tác quản trị được ghi vào Nhật ký. Mất đồng hồ thì bấm Gỡ.</div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-7">
          <CardHead title="Quản trị viên" sub={`${admins.length} tài khoản trong admins`} />
          {admins.map((uid) => (
            <div key={uid} className="list-item"><Avatar name={name(uid)} gold={uid === me?.uid} />
              <div style={{ flex: 1, minWidth: 0 }}><b>{name(uid)}</b>{uid === me?.uid && <span className="badge plus" style={{ marginLeft: 6 }}>Bạn</span>}<div className="tiny num" style={{ overflowWrap: 'anywhere' }}>{uid}</div></div>
              <span className="badge ok" title="Toàn quyền đọc"><ShieldCheck size={12} /><span className="hide-xs">Toàn quyền đọc</span></span></div>
          ))}
        </Card>
        <Card className="span-5" index={1}>
          <CardHead title="Thêm quản trị viên" />
          <ol style={{ margin: 0, paddingLeft: 18, fontSize: 13, lineHeight: 1.8 }}>
            <li>Người đó mở trang này và đăng nhập Google một lần (trang sẽ báo chưa có quyền).</li>
            <li>Lấy mã tài khoản của họ trong Firebase Console → Authentication.</li>
            <li>Firebase Console → Firestore → bộ sưu tập <b>admins</b> → Thêm tài liệu, mã tài liệu = mã tài khoản, một trường bất kỳ.</li>
          </ol>
          <p className="tiny">Luật Firestore không cho app hay trang này tự thêm quản trị viên, nên chỉ chủ dự án làm được.</p>
          {me && <button className="btn glass-btn" onClick={() => { navigator.clipboard?.writeText(me.uid); toast('Đã chép mã tài khoản của bạn') }}><Copy size={15} /> Chép mã tài khoản của tôi</button>}
        </Card>
      </div>
    </div>
  )
}
