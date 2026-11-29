import { Download, Smartphone, UserPlus, Users } from 'lucide-react'
import { useState } from 'react'
import { date, dec, download, num, pct, useData } from '../api'
import type { PageProps } from '../App'
import type { Day, Defs, Kpis, Province, Share } from '../types'
import { Bars, Trend } from '../ui/charts'
import { BarList, Capsules, Card, CardHead, CHART, Donut, heatColor, Kpi, Loading, PageHead, RANGES, Segmented, useUi } from '../ui/kit'

type Data = {
  range: number; kpi: Kpis; series: Day[]; previous: Day[]; retention: { day: number; value: number; base: number }[]
  cohorts: { week: number; size: number; row: number[] }[]; heatmap: number[][]; funnel: { step: string; value: number }[]
  breakdowns: { base: number; devices: Share[]; platforms: Share[]; versions: Share[]; sources: Share[]; langs: Share[]; provinces: Province[] }
  definitions: Defs
}
const DOW = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN']

function ShareDonut({ title, rows, base, sub }: { title: string; rows: Share[]; base: number; sub: string }) {
  // A row already called "Khác" joins the remainder, so the legend never lists it twice.
  const named = rows.filter((r) => r.name !== 'Khác')
  const top = named.slice(0, 5)
  const rest = named.slice(5).reduce((s, r) => s + r.count, 0) + rows.filter((r) => r.name === 'Khác').reduce((s, r) => s + r.count, 0)
  const data = [...top.map((r, i) => ({ name: r.name, value: r.count, color: CHART[i] })), ...(rest ? [{ name: 'Khác', value: rest, color: 'var(--ink3)' }] : [])]
  return (
    <Card className="span-3">
      <CardHead title={title} sub={sub} />
      <div style={{ display: 'grid', justifyItems: 'center', gap: 12 }}>
        <Donut data={data} size={140} stroke={18} center={<div><b className="num" style={{ fontSize: 18 }}>{num(base)}</b><div className="tiny">người</div></div>} />
        <div style={{ width: '100%' }}>
          {data.map((r) => (
            <div key={r.name} className="between" style={{ fontSize: 12.5, padding: '4px 0' }}>
              <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}><i style={{ display: 'inline-block', width: 9, height: 9, borderRadius: 3, background: r.color, marginRight: 7 }} />{r.name}</span>
              <b className="num">{pct(r.value / Math.max(1, base))}</b>
            </div>
          ))}
        </div>
      </div>
    </Card>
  )
}

export default function Analytics(_: PageProps) {
  const [range, setRange] = useState(30)
  const [compare, setCompare] = useState(true)
  const [d] = useData<Data>(`/api/analytics?range=${range}`)
  const { toast } = useUi()
  if (!d) return <Loading />
  const k = d.kpi, def = d.definitions
  const hmax = Math.max(1, ...d.heatmap.flat())
  const busiest = d.heatmap.flatMap((row, w) => row.map((v, h) => ({ v, w, h }))).sort((a, b) => b.v - a.v)[0]
  return (
    <div className="page">
      <PageHead title="Phân tích" sub={`Từ ${date(d.series[0].t)} đến hôm nay · so sánh với ${range} ngày liền trước`}>
        <button className="btn glass-btn" onClick={() => download('/api/export/users.csv', 'mori-nguoi-dung.csv').then(() => toast('Đã tải CSV người dùng'))}><Download size={16} /> Xuất CSV</button>
        <button className={`btn ${compare ? 'primary' : 'glass-btn'}`} onClick={() => setCompare(!compare)}>{compare ? 'Đang so sánh kỳ trước' : 'So sánh kỳ trước'}</button>
        <Segmented id="an-range" value={range} onChange={setRange} options={RANGES} />
      </PageHead>
      <div className="grid">
        <Kpi index={0} icon={<Users size={18} />} label="Người hoạt động" def={def.activeUsers} value={k.activeUsers.value} delta={k.activeUsers.change} hint={`Kỳ trước so sánh cùng độ dài`} />
        <Kpi index={1} icon={<Users size={18} />} label="DAU trung bình" def={def.avgDau} value={k.avgDau.value} format={(n) => dec(n)} delta={k.avgDau.change} hint={`Độ gắn bó ${pct(k.stickiness.value ?? 0)}`} />
        <Kpi index={2} icon={<UserPlus size={18} />} label="Đăng ký mới" def={def.signups} value={k.signups.value} delta={k.signups.change} hint={`${dec((k.signups.value ?? 0) / range)} người/ngày`} />
        <Kpi index={3} icon={<Smartphone size={18} />} label="WAU / MAU" def={def.wau + ' ' + def.mau} value={k.wau.value} hint={`MAU ${k.mau.value} · WAU/MAU ${pct((k.wau.value ?? 0) / Math.max(1, k.mau.value ?? 1))}`} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Người hoạt động mỗi ngày" sub={compare ? 'Nét đứt: cùng ngày của kỳ trước' : `${range} ngày`} def={def.dau} />
          <Trend data={d.series} keys={[{ key: 'dau', name: 'Kỳ này', color: 'var(--c1)' }]} previous={compare ? { key: 'dau', values: d.previous.map((x) => x.dau), name: 'Kỳ trước' } : undefined} height={280} />
        </Card>
        <Card className="span-4">
          <CardHead title="Giữ chân theo ngày" sub="Người quay lại đúng ngày thứ N" def={def.retention} />
          <Capsules data={d.retention.map((r, i) => ({ label: `Ngày ${r.day}`, value: Math.round(r.value * 1000) / 10, hl: i === 0 }))} format={(n) => dec(n) + '%'} always height={220} max={100} />
          <div className="tiny" style={{ marginTop: 8 }}>Cơ sở: {d.retention.map((r) => `N${r.day}: ${r.base} người`).join(' · ')}</div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Đăng ký mới mỗi ngày" sub="Cột vàng: hôm nay (chưa hết ngày)" def={def.signups} />
          <Bars data={d.series} dataKey="signups" name="Đăng ký" />
        </Card>
        <Card className="span-6">
          <CardHead title="Ký ức mới mỗi ngày" def={def.memories} />
          <Bars data={d.series} dataKey="memories" name="Ký ức" color="var(--c2)" />
        </Card>
      </div>
      <div className="grid">
        <Card className="span-7">
          <CardHead title="Giữ chân theo tuần đăng ký" sub="Mỗi hàng là nhóm người đăng ký cùng tuần; ô = % còn mở app ở tuần thứ k" />
          <div className="table-wrap">
            <table className="table" style={{ minWidth: 520 }}>
              <thead><tr><th>Tuần</th><th className="r">Người</th>{Array.from({ length: 8 }, (_, i) => <th key={i} className="r">T{i}</th>)}</tr></thead>
              <tbody>
                {d.cohorts.map((c) => (
                  <tr key={c.week}>
                    <td className="num">{date(c.week)}</td><td className="r num">{c.size}</td>
                    {Array.from({ length: 8 }, (_, i) => (
                      <td key={i} className="r num" style={{ padding: 4 }}>
                        {c.row[i] !== undefined && <div style={{ borderRadius: 8, padding: '6px 4px', textAlign: 'center', fontSize: 12, fontWeight: 600, background: heatColor(c.row[i] / 100), color: c.row[i] > 55 ? '#fff' : 'var(--ink)' }}>{c.size ? dec(c.row[i], 0) + '%' : '—'}</div>}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
        <Card className="span-5">
          <CardHead title="Giờ cao điểm" sub={`Lượt người-ngày theo thứ và giờ · đông nhất ${DOW[busiest.w]} ${busiest.h}:00`} />
          <div className="heat" style={{ gridTemplateColumns: '28px repeat(24, 1fr)' }}>
            {d.heatmap.map((row, w) => [
              <div key={'l' + w} className="tiny" style={{ alignSelf: 'center' }}>{DOW[w]}</div>,
              ...row.map((v, h) => <div key={w + '-' + h} className="cell" title={`${DOW[w]} ${h}:00 · ${v}`} style={{ background: heatColor(v / hmax) }} />),
            ])}
          </div>
          <div className="between tiny" style={{ marginTop: 6, paddingLeft: 30 }}><span>0h</span><span>6h</span><span>12h</span><span>18h</span><span>23h</span></div>
        </Card>
      </div>
      <div className="grid">
        <ShareDonut title="Thiết bị" rows={d.breakdowns.devices} base={d.breakdowns.base} sub="Người dùng tháng (MAU)" />
        <ShareDonut title="Android" rows={d.breakdowns.platforms} base={d.breakdowns.base} sub="Người dùng tháng (MAU)" />
        <ShareDonut title="Phiên bản app" rows={d.breakdowns.versions} base={d.breakdowns.base} sub="Người dùng tháng (MAU)" />
        <ShareDonut title="Nguồn đăng ký" rows={d.breakdowns.sources} base={d.breakdowns.sources.reduce((s, x) => s + x.count, 0)} sub="Mọi tài khoản" />
      </div>
      <div className="grid">
        <Card className="span-12">
          <CardHead title="Tỉnh thành" sub="Tài khoản, người hoạt động tháng, ký ức và Mori+ theo nơi đăng ký" />
          <div className="grid" style={{ gap: 18 }}>
            <div className="span-5"><BarList rows={d.breakdowns.provinces.map((p) => ({ name: p.name, value: p.users }))} /></div>
            <div className="span-7 table-wrap">
              <table className="table">
                <thead><tr><th>Tỉnh thành</th><th className="r">Tài khoản</th><th className="r">MAU</th><th className="r">Ký ức</th><th className="r">Mori+</th><th className="r">Tỉ lệ Mori+</th></tr></thead>
                <tbody>{d.breakdowns.provinces.map((p) => (
                  <tr key={p.name}><td>{p.name}</td><td className="r num">{p.users}</td><td className="r num">{p.active}</td><td className="r num">{num(p.memories)}</td><td className="r num">{p.plus}</td><td className="r num">{pct(p.plus / Math.max(1, p.users))}</td></tr>
                ))}</tbody>
              </table>
            </div>
          </div>
        </Card>
      </div>
    </div>
  )
}
