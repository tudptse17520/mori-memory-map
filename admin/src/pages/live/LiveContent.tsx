import { Camera, HardDrive, Mic, Video } from 'lucide-react'
import { dec, num, pct } from '../../api'
import type { PageProps } from '../../App'
import { content, size } from '../../backend/liveDerive'
import { useLiveState } from '../../backend/liveStore'
import { Avatar, BarList, Card, CardHead, CHART, Donut, Empty, Kpi, Loading, PageHead } from '../../ui/kit'
import { Coverage } from './common'


export default function LiveContent({ go }: PageProps) {
  const live = useLiveState()
  if (!live.ready) return <Loading />
  const sig = Object.values(live.signals)
  const t = content(sig)
  const total = live.users.length
  const types = [
    { name: 'Ảnh', value: t.photos, color: CHART[0] }, { name: 'Video', value: t.videos, color: CHART[1] },
    { name: 'Lời kể (Mori+)', value: t.voice, color: CHART[2] }, { name: 'Có ghi chú', value: t.notes, color: CHART[4] },
  ]
  const byProvince = new Map<string, number>()
  for (const s of sig) if (s.stats && s.province) byProvince.set(s.province, (byProvince.get(s.province) ?? 0) + s.stats.memories)
  const top = sig.filter((s) => s.stats).sort((a, b) => b.stats!.memories - a.stats!.memories).slice(0, 10)
  const name = (uid: string) => live.users.find((u) => u.uid === uid)
  return (
    <div className="page">
      <PageHead title="Ký ức & nơi chốn" sub="Chỉ số đếm do app gửi. Không mở ký ức, ảnh, ghi chú hay vị trí của ai." />
      <div className="grid">
        <Kpi index={0} icon={<Camera size={18} />} label="Tổng ký ức" value={t.memories} hint={t.people ? `${dec(t.memories / t.people)} mỗi người · ${num(t.photos)} ảnh` : 'chưa có'} />
        <Kpi index={1} icon={<Video size={18} />} label="Video" value={t.videos} hint={t.memories ? `${pct(t.videos / t.memories)} số ký ức` : '—'} />
        <Kpi index={2} icon={<Mic size={18} />} label="Lời kể" gold value={t.voice} hint="Tính năng Mori+" />
        <Kpi index={3} icon={<HardDrive size={18} />} label="Dung lượng trên máy" value={t.storageKb} format={size} hint={t.memories ? `${size(Math.round(t.storageKb / t.memories))} mỗi ký ức` : '—'} />
      </div>
      <div className="grid">
        <Card className="span-4">
          <CardHead title="Loại ký ức" />
          {t.memories ? (
            <div style={{ display: 'grid', justifyItems: 'center', gap: 12 }}>
              <Donut data={types} size={150} stroke={20} center={<div><b className="num" style={{ fontSize: 20 }}>{num(t.memories)}</b><div className="tiny">ký ức</div></div>} />
              <div style={{ width: '100%' }}>{types.map((r) => <div key={r.name} className="between" style={{ fontSize: 12.5, padding: '4px 0' }}><span><i style={{ display: 'inline-block', width: 9, height: 9, borderRadius: 3, background: r.color, marginRight: 7 }} />{r.name}</span><b className="num">{num(r.value)}</b></div>)}</div>
            </div>
          ) : <Empty>Chưa có số liệu.</Empty>}
          <Coverage n={t.people} total={total} />
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Theo nơi chốn" />
          {[['Có vị trí', t.places], ['Viên nang thời gian', t.capsules], ['Có ghi chú', t.notes]].map(([k, v]) => (
            <div key={k as string} className="bar-row"><span>{k}</span><div className="track"><i style={{ width: t.memories ? `${(Number(v) / t.memories) * 100}%` : 0 }} /></div><b className="num">{num(Number(v))}</b></div>
          ))}
          <div className="tiny" style={{ marginTop: 8 }}>Phần trăm trên tổng {num(t.memories)} ký ức.</div>
        </Card>
        <Card className="span-4" index={2}>
          <CardHead title="Ký ức theo tỉnh thành" sub="Theo tỉnh người dùng chọn" />
          {byProvince.size ? <BarList rows={[...byProvince.entries()].sort((a, b) => b[1] - a[1]).map(([n, v]) => ({ name: n, value: v }))} /> : <Empty>Chưa ai chọn tỉnh thành.</Empty>}
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Người lưu nhiều nhất" sub="Chạm để mở hồ sơ" />
        {top.map((s, i) => {
          const u = name(s.uid)
          return (
            <button key={s.uid} className="list-item" onClick={() => go('users', s.uid)} style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', background: 'transparent', cursor: 'pointer', textAlign: 'left' }}>
              <span className="tiny num" style={{ width: 18 }}>{i + 1}</span><Avatar name={u?.name ?? 'Mori'} gold={u?.plusBadge} size="sm" />
              <span style={{ flex: 1, fontSize: 13.5 }}>{u?.name ?? s.uid.slice(0, 8)}</span>
              <span className="tiny hide-xs">{num(s.stats!.photos)} ảnh · {num(s.stats!.videos)} video</span>
              <b className="num">{num(s.stats!.memories)}</b>
            </button>
          )
        })}
        {!top.length && <Empty>Chưa ai gửi số ký ức. Cần app 0.18 trở lên.</Empty>}
      </Card>
    </div>
  )
}
