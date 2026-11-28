import { Activity, CalendarCheck, ClipboardList, Database, Headphones, Images, ShieldAlert, UserPlus, Users } from 'lucide-react'
import { ago, dec, num, pct, weekday } from '../../api'
import type { PageProps } from '../../App'
import { useLiveState } from '../../backend/liveStore'
import { content, health } from '../../backend/liveDerive'
import { REASONS, summarize, type LiveReport, type LiveUser } from '../../backend/liveMetrics'
import { Bars, Trend } from '../../ui/charts'
import { Avatar, Capsules, Card, CardHead, Donut, Empty, Kpi, Loading, CHART } from '../../ui/kit'

export const LIVE_DEF = {
  active: 'Số tài khoản có ngày hôm nay trong danh sách ngày mở app (app ghi mỗi ngày một lần khi đã đăng nhập, từ bản 0.18).',
  wau: 'Số tài khoản có ít nhất một ngày mở app trong 7 ngày gần nhất, tính cả hôm nay.',
  mau: 'Số tài khoản có ít nhất một ngày mở app trong 30 ngày gần nhất, tính cả hôm nay.',
  profiles: 'Số hồ sơ users/{uid} trong Firestore. Từ bản 0.18 mọi tài khoản đã đăng nhập đều có hồ sơ; bản cũ hơn chỉ tạo khi dùng Bạn bè hoặc nhãn Mori+.',
  retention: 'Trong các tài khoản tạo hồ sơ trong 35 ngày qua và đã đủ N ngày, tỉ lệ mở app đúng ngày thứ N sau ngày tạo.',
}

/** The live picture for a page: null until the first full read; every change on a phone renders the page again. */
export function useLive(): [{ users: LiveUser[]; reports: LiveReport[]; at: number } | null, () => void, string] {
  const s = useLiveState()
  return [s.ready ? s : null, () => {}, s.error]
}

export function LiveError({ err }: { err: string }) {
  return <Card className="span-12"><Empty><ShieldAlert size={26} />Không đọc được Firestore: {err}<div className="tiny">Kiểm tra luật Firestore đã đăng và tài khoản này có trong admins.</div></Empty></Card>
}

export default function LiveOverview({ go }: PageProps) {
  const live = useLiveState()
  const [d, , err] = useLive()
  if (err) return <div className="page"><LiveError err={err} /></div>
  if (!d) return <Loading />
  const s = summarize(d.users, d.reports)
  const newest = [...d.users].filter((u) => u.createdAt).sort((a, b) => b.createdAt! - a.createdAt!).slice(0, 7)
  return (
    <div className="page">
      <div className="grid">
        <Card className="span-12 hero">
          <div style={{ position: 'relative', zIndex: 1, display: 'grid', gap: 16 }}>
            <div className="between" style={{ alignItems: 'flex-start', gap: 16 }}>
              <div>
                <span className="badge" style={{ background: 'rgba(255,255,255,.14)', color: '#fff' }}><Database size={13} /> Dữ liệu thật · Cloud Firestore</span>
                <h2 style={{ marginTop: 14 }}>Hôm nay <em>{s.activeToday} người</em> đã mở Mori</h2>
                <p>{weekday(Date.now())}. {s.profiles} hồ sơ, {s.mau} người mở app trong 30 ngày, {s.openReports} báo cáo chờ xử lý. Thay đổi mới nhất {ago(d.at)}.</p>
              </div>
              <span className="badge" style={{ background: 'rgba(63,213,154,.18)', color: '#bff5dc' }}><span className="pulse" /> Trực tiếp</span>
            </div>
            <div className="hero-stats">
              <div><b className="num">{s.activeToday}</b><span>mở app hôm nay</span></div>
              <div><b className="num">{s.wau}</b><span>trong 7 ngày</span></div>
              <div><b className="num">{s.signups30}</b><span>hồ sơ mới 30 ngày</span></div>
              <div><b className="num">{s.openReports}</b><span>báo cáo chờ</span></div>
            </div>
          </div>
        </Card>
      </div>
      <div className="grid">
        <Kpi index={0} icon={<CalendarCheck size={18} />} label="Mở app hôm nay" def={LIVE_DEF.active} value={s.activeToday} hint={`${s.reporting} tài khoản đã gửi ngày mở app`} />
        <Kpi index={1} icon={<Users size={18} />} label="MAU" def={LIVE_DEF.mau} value={s.mau} hint={`WAU ${s.wau} · gắn bó ${s.mau ? pct(s.series.reduce((a, x) => a + x.dau, 0) / 30 / s.mau) : '—'}`} />
        <Kpi index={2} icon={<UserPlus size={18} />} label="Hồ sơ" def={LIVE_DEF.profiles} value={s.profiles} hint={`${s.signups30} mới trong 30 ngày`} onClick={() => go('users')} />
        <Kpi index={3} icon={<ShieldAlert size={18} />} label="Báo cáo chờ" value={s.openReports} hint={`${d.reports.length} báo cáo tất cả`} onClick={() => go('moderation')} />
      </div>
      <div className="grid">
        {(() => {
          const h = health(Object.values(live.signals)).total
          const c = content(Object.values(live.signals))
          return <>
            <Kpi index={4} icon={<Activity size={18} />} label="Phiên không lỗi" value={h.crashFree == null ? null : Math.round(h.crashFree * 10000) / 100} format={(n) => dec(n, 2) + '%'} hint={`${num(h.sessions)} lần mở · 30 ngày`} onClick={() => go('system')} />
            <Kpi index={5} icon={<Headphones size={18} />} label="Phiếu mới" value={live.tickets.filter((t) => t.status === 'open').length} hint={`${live.tickets.length} phiếu tất cả`} onClick={() => go('support')} />
            <Kpi index={6} icon={<Images size={18} />} label="Ký ức" value={c.memories} hint={`của ${c.people} người đã gửi`} onClick={() => go('content')} />
            <Kpi index={7} icon={<ClipboardList size={18} />} label="Việc chưa xong" value={live.tasks.filter((t) => !t.done).length} hint={`${live.tasks.filter((t) => !t.done && t.due != null && t.due < Date.now()).length} quá hạn`} onClick={() => go('tasks')} />
          </>
        })()}
      </div>
      <div className="grid">
        <Card className="span-8" index={1}>
          <CardHead title="Người mở app mỗi ngày" sub="30 ngày, từ ngày mở app các tài khoản gửi lên" def={LIVE_DEF.active} />
          {s.reporting ? <Trend data={s.series} keys={[{ key: 'dau', name: 'Mở app', color: 'var(--c1)' }]} /> : <Empty>Chưa có ngày mở app nào. App bản 0.18 trở lên mới gửi.</Empty>}
        </Card>
        <Card className="span-4" index={2}>
          <CardHead title="Quay lại" sub="Ngày thứ N sau khi tạo hồ sơ" def={LIVE_DEF.retention} />
          <Capsules data={s.retention.map((r, i) => ({ label: `N${r.day}`, value: Math.round(r.value * 1000) / 10, hl: i === 0 }))} format={(n) => dec(n) + '%'} always max={100} />
          <div className="tiny" style={{ marginTop: 8 }}>Cơ sở: {s.retention.map((r) => `N${r.day} ${r.base}`).join(' · ')} tài khoản</div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Hồ sơ mới mỗi ngày" sub="Theo thời điểm tạo hồ sơ" />
          <Bars data={s.series} dataKey="signups" name="Hồ sơ mới" />
        </Card>
        <Card className="span-3" index={1}>
          <CardHead title="Lý do báo cáo" />
          {s.reasons.length ? (
            <div style={{ display: 'grid', justifyItems: 'center', gap: 10 }}>
              <Donut size={140} stroke={18} data={s.reasons.map((r, i) => ({ name: r.reason, value: r.count, color: CHART[i] }))} center={<b className="num" style={{ fontSize: 20 }}>{d.reports.length}</b>} />
              {s.reasons.map((r, i) => <div key={r.reason} className="between" style={{ width: '100%', fontSize: 12.5 }}><span><i style={{ display: 'inline-block', width: 9, height: 9, borderRadius: 3, background: CHART[i], marginRight: 7 }} />{REASONS[r.reason] ?? r.reason}</span><b className="num">{r.count}</b></div>)}
            </div>
          ) : <Empty>Chưa có báo cáo.</Empty>}
        </Card>
        <Card className="span-3" index={2}>
          <CardHead title="Hồ sơ mới nhất" />
          {newest.map((u) => (
            <button key={u.uid} className="list-item" onClick={() => go('users', u.uid)} style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', background: 'transparent', cursor: 'pointer', textAlign: 'left' }}>
              <Avatar name={u.name} gold={u.plusBadge} size="sm" /><span style={{ flex: 1, fontSize: 13 }}>{u.name}</span><span className="tiny">{ago(u.createdAt)}</span>
            </button>
          ))}
          {!newest.length && <Empty>Chưa có hồ sơ.</Empty>}
        </Card>
      </div>
      <div className="tiny">{num(s.profiles)} hồ sơ được đọc trực tiếp từ Firestore. Ký ức, ảnh, vị trí, tin nhắn và bạn bè không được đọc.</div>
    </div>
  )
}
