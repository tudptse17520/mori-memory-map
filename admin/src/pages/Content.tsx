import { Camera, FileText, HardDrive, Mic, Video } from 'lucide-react'
import { dec, num, pct, useData } from '../api'
import type { PageProps } from '../App'
import type { Province } from '../types'
import { Bars } from '../ui/charts'
import { Avatar, BarList, Card, CardHead, Donut, Kpi, Loading, PageHead } from '../ui/kit'

type Data = { total: number; photos: number; videos: number; voice: number; notes: number; storageMb: number; perUser: number
  top: { id: string; name: string; memories: number; streak: number }[]; daily: { t: number; memories: number }[]; provinces: Province[] }

export default function Content({ go }: PageProps) {
  const [d] = useData<Data>('/api/content')
  if (!d) return <Loading />
  const types = [
    { name: 'Ảnh', value: d.photos, color: 'var(--c1)' }, { name: 'Video', value: d.videos, color: 'var(--c2)' },
    { name: 'Lời kể (Mori+)', value: d.voice, color: 'var(--c3)' }, { name: 'Ghi chú', value: d.notes, color: 'var(--c5)' },
  ]
  return (
    <div className="page">
      <PageHead title="Ký ức & nơi chốn" sub="Số lượng và loại ký ức, dung lượng và nơi người dùng lưu nhiều nhất. Không mở nội dung ký ức." />
      <div className="grid">
        <Kpi index={0} icon={<Camera size={18} />} label="Tổng ký ức" value={d.total} hint={`${dec(d.perUser)} ký ức/người`} />
        <Kpi index={1} icon={<Video size={18} />} label="Video" value={d.videos} hint={`${pct(d.videos / d.total)} tổng ký ức`} />
        <Kpi index={2} gold icon={<Mic size={18} />} label="Lời kể" value={d.voice} hint="Chỉ người có Mori+" />
        <Kpi index={3} icon={<HardDrive size={18} />} label="Dung lượng đám mây" value={Math.round(d.storageMb)} format={(n) => (n >= 1024 ? `${dec(n / 1024)} GB` : `${num(n)} MB`)} hint={`${num((d.storageMb * 1024) / Math.max(1, d.total))} KB mỗi ký ức (ảnh bìa nhỏ và thông tin)`} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Ký ức mới mỗi ngày" sub="30 ngày · cột vàng: hôm nay" />
          <Bars data={d.daily} dataKey="memories" name="Ký ức" color="var(--c2)" height={260} />
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Loại ký ức" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 14 }}>
            <Donut data={types} center={<div><b className="num" style={{ fontSize: 20 }}>{num(d.total)}</b><div className="tiny">ký ức</div></div>} />
            <div style={{ width: '100%' }}>{types.map((t) => (
              <div key={t.name} className="between" style={{ padding: '5px 0', fontSize: 13 }}>
                <span><i style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 3, background: t.color, marginRight: 8 }} />{t.name}</span>
                <span className="num"><b>{num(t.value)}</b> <span className="tiny">{pct(t.value / d.total)}</span></span>
              </div>
            ))}</div>
          </div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-7">
          <CardHead title="Ký ức theo tỉnh thành" sub="Theo nơi người dùng đăng ký" />
          <BarList rows={d.provinces.slice().sort((a, b) => b.memories - a.memories).map((p) => ({ name: p.name, value: p.memories }))} />
        </Card>
        <Card className="span-5" index={1}>
          <CardHead title="Người lưu nhiều nhất" sub="Chạm để mở hồ sơ" />
          {d.top.map((u, i) => (
            <button key={u.id} className="list-item" onClick={() => go('users', u.id)} style={{ width: '100%', border: 0, borderTop: i ? '1px solid var(--line)' : 0, background: 'transparent', cursor: 'pointer', textAlign: 'left' }}>
              <span className="num tiny" style={{ width: 18 }}>{i + 1}</span><Avatar name={u.name} size="sm" />
              <span style={{ flex: 1, fontSize: 13.5, fontWeight: 600 }}>{u.name}</span>
              <span className="tiny">chuỗi dài nhất {u.streak}</span><b className="num">{num(u.memories)}</b>
            </button>
          ))}
          <div className="tiny" style={{ marginTop: 10 }}><FileText size={12} /> Chỉ số đếm, không xem nội dung.</div>
        </Card>
      </div>
    </div>
  )
}
