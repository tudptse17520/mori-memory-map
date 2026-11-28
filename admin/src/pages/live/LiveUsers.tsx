import { Download, Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { ago, date, num, saveCsv } from '../../api'
import type { PageProps } from '../../App'
import { addDays, dayKey, REASONS } from '../../backend/liveMetrics'
import { Avatar, Card, CardHead, Drawer, Empty, Loading, PageHead, Segmented, useUi } from '../../ui/kit'
import { LiveError, useLive } from './LiveOverview'
import { useLiveState } from '../../backend/liveStore'
import { androidName, size } from '../../backend/liveDerive'

export default function LiveUsers({ go, param }: PageProps) {
  const liveSignals = useLiveState().signals
  const [d, , err] = useLive()
  const [q, setQ] = useState('')
  const [filter, setFilter] = useState<'all' | 'today' | 'week' | 'quiet' | 'plus'>('all')
  const { toast } = useUi()
  const today = dayKey(Date.now())
  const last = (days: string[]) => days.at(-1) ?? null
  const rows = useMemo(() => {
    if (!d) return []
    const week = addDays(today, -6), month = addDays(today, -29)
    return d.users.filter((u) => {
      if (q && !u.name.toLowerCase().includes(q.toLowerCase()) && !u.uid.toLowerCase().startsWith(q.toLowerCase())) return false
      const l = last(u.activeDays)
      if (filter === 'today') return l === today
      if (filter === 'week') return !!l && l >= week
      if (filter === 'quiet') return !l || l < month
      if (filter === 'plus') return u.plusBadge
      return true
    }).sort((a, b) => (last(b.activeDays) ?? '').localeCompare(last(a.activeDays) ?? '') || (b.createdAt ?? 0) - (a.createdAt ?? 0))
  }, [d, q, filter, today])
  if (err) return <div className="page"><LiveError err={err} /></div>
  if (!d) return <Loading />
  const sig = (uid: string) => liveSignals[uid]
  const n = (f: typeof filter) => d.users.filter((u) => {
    const l = last(u.activeDays)
    return f === 'all' || (f === 'today' ? l === today : f === 'week' ? !!l && l >= addDays(today, -6) : f === 'quiet' ? !l || l < addDays(today, -29) : u.plusBadge)
  }).length
  const open = param ? d.users.find((u) => u.uid === param) : undefined
  return (
    <div className="page">
      <PageHead title="Người dùng" sub={`${num(d.users.length)} hồ sơ thật trong Firestore`}>
        <button className="btn glass-btn" onClick={() => { saveCsv('mori-ho-so.csv', [['Mã', 'Tên', 'Tạo hồ sơ', 'Ngày mở app gần nhất', 'Số ngày mở app (30)', 'Hiện nhãn Mori+', 'Thiết bị', 'Android (API)', 'Phiên bản', 'Tỉnh thành', 'Ký ức'],
          ...d.users.map((u) => { const s = liveSignals[u.uid]; return [u.uid, u.name, u.createdAt ? new Date(u.createdAt).toISOString() : '', last(u.activeDays) ?? '', u.activeDays.filter((k) => k >= addDays(today, -29)).length, u.plusBadge ? 'có' : '',
            s?.device?.model ?? '', s?.device?.android ?? '', s?.device?.appVersion ?? '', s?.province ?? '', s?.stats?.memories ?? ''] })]); toast('Đã tải CSV') }}><Download size={16} /> Xuất CSV</button>
      </PageHead>
      <Card className="span-12">
        <div className="between" style={{ flexWrap: 'wrap', gap: 12, marginBottom: 12 }}>
          <Segmented id="lu" value={filter} onChange={setFilter} options={[{ id: 'all', label: 'Tất cả', n: n('all') }, { id: 'today', label: 'Hôm nay', n: n('today') }, { id: 'week', label: '7 ngày', n: n('week') }, { id: 'quiet', label: 'Vắng 30 ngày', n: n('quiet') }, { id: 'plus', label: 'Nhãn Mori+', n: n('plus') }]} />
          <label className="search" style={{ height: 40, maxWidth: 300 }}><Search size={16} /><input aria-label="Tìm" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tên hoặc mã" style={{ border: 0, outline: 'none', background: 'transparent', flex: 1, minWidth: 0 }} /></label>
        </div>
        <div className="table-wrap"><table className="table">
          <thead><tr><th>Người dùng</th><th className="hide-sm">Tạo hồ sơ</th><th className="hide-sm">Thiết bị</th><th>Mở gần nhất</th><th className="r" title="Số ngày đã mở app trong 30 ngày qua">Ngày mở / 30</th></tr></thead>
          <tbody>{rows.map((u) => (
            <tr key={u.uid} className="click" onClick={() => go('users', u.uid)}>
              <td><div className="row"><Avatar name={u.name} gold={u.plusBadge} /><div style={{ minWidth: 0 }}><b>{u.name}</b>{u.plusBadge && <span className="badge plus" style={{ marginLeft: 6 }}>Mori+</span>}<div className="tiny num">{u.uid.slice(0, 10)}…</div></div></div></td>
              <td className="hide-sm"><span className="tiny">{u.createdAt ? date(u.createdAt) : '—'}</span></td>
              <td className="hide-sm"><span className="tiny">{sig(u.uid)?.device ? `${sig(u.uid)!.device!.model} · ${sig(u.uid)!.device!.appVersion}` : '—'}</span></td>
              <td>{last(u.activeDays) ? <span className={`badge ${last(u.activeDays) === today ? 'ok' : 'muted'}`}>{last(u.activeDays) === today ? 'Hôm nay' : last(u.activeDays)}</span> : <span className="tiny">chưa có</span>}</td>
              <td className="r num">{u.activeDays.filter((k) => k >= addDays(today, -29)).length}</td>
            </tr>
          ))}</tbody>
        </table></div>
        {!rows.length && <Empty>Không có hồ sơ nào khớp.</Empty>}
      </Card>
      <Drawer open={!!open} onClose={() => go('users')} label="Hồ sơ">
        {open && (
          <div>
            <div className="cover" />
            <div style={{ padding: '0 24px', position: 'relative', zIndex: 1 }}>
              <div className="row" style={{ marginTop: -46, alignItems: 'flex-end', gap: 16 }}>
                <Avatar name={open.name} gold={open.plusBadge} size="xl" />
                <div style={{ paddingBottom: 6 }}><h2 style={{ fontSize: 22 }}>{open.name}</h2><div className="tiny num">{open.uid}</div></div>
              </div>
              <div className="row" style={{ flexWrap: 'wrap', margin: '16px 0' }}>
                <span className="badge muted">Tạo hồ sơ {open.createdAt ? date(open.createdAt) : '—'}</span>
                <span className="badge muted">Cập nhật {ago(open.updatedAt)}</span>
                {open.plusBadge && <span className="badge plus">Hiện nhãn Mori+</span>}
              </div>
              {(() => {
                const s = sig(open.uid)
                if (!s) return <p className="tiny">Chưa gửi thiết bị và số ký ức (cần app 0.18 trở lên).</p>
                const days = Object.entries(s.health).filter(([k]) => k.slice(0, 10) >= addDays(today, -29))
                const opens = days.reduce((a, [, h]) => a + h.s, 0), crashes = days.reduce((a, [, h]) => a + h.c, 0), anrs = days.reduce((a, [, h]) => a + h.a, 0)
                const rows: [string, string][] = [
                  ['Thiết bị', s.device ? s.device.model : '—'], ['Android', s.device ? androidName(s.device.android) : '—'],
                  ['Phiên bản app', s.device ? `${s.device.appVersion} (mã ${s.device.appCode})` : '—'], ['Ngôn ngữ', s.device?.lang === 'en' ? 'English' : s.device ? 'Tiếng Việt' : '—'],
                  ['Tỉnh thành', s.province ?? 'Chưa chọn'],
                  ['Ký ức', s.stats ? `${s.stats.memories} (${s.stats.photos} ảnh, ${s.stats.videos} video, ${s.stats.voice} lời kể)` : '—'],
                  ['Dung lượng trên máy', s.stats ? size(s.stats.storageKb) : '—'],
                  ['30 ngày', `${opens} lần mở · ${crashes} lỗi · ${anrs} treo`], ['Gửi lần cuối', ago(s.updatedAt)],
                ]
                return <div className="stack" style={{ gap: 0, marginBottom: 16 }}>{rows.map(([k, v]) => <div key={k} className="between" style={{ padding: '7px 0', borderTop: '1px solid var(--line)', fontSize: 13 }}><span className="muted">{k}</span><b style={{ textAlign: 'right' }}>{v}</b></div>)}</div>
              })()}
              <CardHead title="35 ngày gần nhất" sub="Ô xanh: ngày đã mở app" />
              <div className="ticks" style={{ height: 34 }}>
                {Array.from({ length: 35 }, (_, i) => addDays(today, i - 34)).map((k) => <i key={k} className={open.activeDays.includes(k) ? 'on' : ''} title={k} />)}
              </div>
              <div className="between tiny" style={{ marginTop: 4 }}><span>{addDays(today, -34)}</span><span>hôm nay</span></div>
              <CardHead title="Báo cáo liên quan" />
              {d.reports.filter((r) => r.targetUid === open.uid || r.reporterUid === open.uid).map((r) => (
                <div key={r.id} className="list-item" style={{ fontSize: 13 }}><span className="badge warn">{REASONS[r.reason] ?? r.reason}</span>
                  <span style={{ flex: 1 }} className="tiny">{r.targetUid === open.uid ? 'bị báo cáo' : 'đã báo cáo người khác'} · {ago(r.createdAt)}</span>
                  <span className="badge muted">{r.status === 'open' ? 'Chờ' : r.status === 'resolved' ? 'Đã xử lý' : 'Bỏ qua'}</span></div>
              ))}
              <p className="tiny" style={{ marginTop: 18 }}>Trang quản trị không đọc ký ức, ảnh, vị trí, tin nhắn hay bạn bè của người dùng.</p>
            </div>
          </div>
        )}
      </Drawer>
    </div>
  )
}
