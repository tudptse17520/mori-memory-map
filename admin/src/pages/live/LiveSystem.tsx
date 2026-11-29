import { doc, getDoc } from 'firebase/firestore'
import { Activity, AlertTriangle, Database, ExternalLink, Gauge, Smartphone, Watch } from 'lucide-react'
import { useEffect, useState } from 'react'
import { ago, dec, num } from '../../api'
import type { PageProps } from '../../App'
import { currentUser, database } from '../../backend/live'
import { health } from '../../backend/liveDerive'
import { useLiveState } from '../../backend/liveStore'
import { Bars, Trend } from '../../ui/charts'
import { Card, CardHead, Empty, Kpi, Loading, PageHead } from '../../ui/kit'
import { HEALTH_DEF } from './LiveReleases'

/** Round trip to Firestore from this browser: now, then every 5 minutes while the tab is shown (one read each). */
function useLatency(): number | null {
  const [ms, setMs] = useState<number | null>(null)
  useEffect(() => {
    let alive = true
    const ping = async () => {
      const t = performance.now()
      try { await getDoc(doc(database(), 'config', 'app')); if (alive) setMs(Math.round(performance.now() - t)) } catch { if (alive) setMs(null) }
    }
    ping()
    const id = setInterval(() => { if (document.visibilityState === 'visible') ping() }, 5 * 60_000)
    return () => { alive = false; clearInterval(id) }
  }, [])
  return ms
}

export default function LiveSystem(_: PageProps) {
  const live = useLiveState()
  const latency = useLatency()
  if (!live.ready) return <Loading />
  const h = health(Object.values(live.signals))
  // Days without any opens have no rate; they are left out of the line rather than drawn as 0 %.
  const trend = h.days.filter((d) => d.crashFree != null).map((d) => ({ t: d.t, crashFree: Math.round(d.crashFree! * 10000) / 100 }))
  const opens = h.days.map((d) => ({ t: d.t, sessions: d.sessions }))
  const any = h.total.sessions > 0
  return (
    <div className="page">
      <PageHead title="Sức khoẻ hệ thống" sub={live.error ? 'Mất kết nối Firestore' : 'Đang nhận dữ liệu trực tiếp'}>
        <span className={`badge ${live.error ? 'bad' : 'ok'}`}><span className="dot" /> {live.error ? 'Lỗi kết nối' : 'Hoạt động bình thường'}</span>
      </PageHead>
      <div className="grid">
        <Kpi index={0} icon={<Activity size={18} />} label="Phiên không lỗi" def={HEALTH_DEF.crashFree} value={h.total.crashFree == null ? null : Math.round(h.total.crashFree * 10000) / 100} format={(n) => dec(n, 2) + '%'} hint="30 ngày, mọi bản" />
        <Kpi index={1} icon={<AlertTriangle size={18} />} label="ANR" def={HEALTH_DEF.anr} value={h.total.anrRate == null ? null : Math.round(h.total.anrRate * 10000) / 100} format={(n) => dec(n, 2) + '%'} invert hint={`${h.total.anrs} lần treo`} />
        <Kpi index={2} icon={<Smartphone size={18} />} label="Lần mở app" value={h.total.sessions} hint={`${h.total.crashes} lần lỗi · 30 ngày`} />
        <Kpi index={3} icon={<Gauge size={18} />} label="Firestore" value={latency} format={(n) => `${num(n)} ms`} hint="độ trễ từ trình duyệt này" />
      </div>
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Phiên không lỗi mỗi ngày" def={HEALTH_DEF.crashFree} />
          {any ? <Trend data={trend} keys={[{ key: 'crashFree', name: 'Không lỗi (%)', color: 'var(--c2)' }]} format={(n) => dec(n, 2) + '%'} /> : <Empty>Chưa có số liệu. Cần app 0.18 trở lên.</Empty>}
        </Card>
        <Card className="span-6" index={1}>
          <CardHead title="Lần mở app mỗi ngày" />
          {any ? <Bars data={opens} dataKey="sessions" name="Lần mở" /> : <Empty>Chưa có số liệu.</Empty>}
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Kết nối" />
        {[
          [<Database size={16} />, 'Cloud Firestore', live.error ? 'Lỗi: ' + live.error : `Đang nghe ${num(live.users.length)} hồ sơ, ${num(live.reports.length)} báo cáo, ${num(live.tickets.length)} phiếu`, !live.error, `thay đổi mới nhất ${ago(live.at)}`],
          [<Activity size={16} />, 'Firebase Authentication', currentUser()?.email ?? 'Đã đăng nhập', true, 'Google'],
          [<Watch size={16} />, 'Đồng hồ đã liên kết', `${live.watches.length} đồng hồ`, true, live.watches[0] ? live.watches.map((w) => w.model).join(', ') : 'chưa có'],
          [<AlertTriangle size={16} />, 'Firebase Crashlytics', 'Báo lỗi chi tiết của bản phát hành', true, 'xem trong Firebase Console'],
        ].map(([icon, name, text, ok, extra], i) => (
          <div key={i} className="list-item" style={{ fontSize: 13.5 }}>
            <span className="chip-icon">{icon}</span>
            <div style={{ flex: 1, minWidth: 0 }}><b>{name}</b><div className="tiny" style={{ overflowWrap: 'anywhere' }}>{text}</div></div>
            <span className="tiny hide-xs">{extra}</span>
            <span className={`badge ${ok ? 'ok' : 'bad'}`}>{ok ? 'Ổn' : 'Lỗi'}</span>
          </div>
        ))}
        <a className="btn sm glass-btn" style={{ marginTop: 12, textDecoration: 'none' }} href="https://console.firebase.google.com/" target="_blank" rel="noreferrer"><ExternalLink size={14} /> Mở Firebase Console</a>
      </Card>
    </div>
  )
}
