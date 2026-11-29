import { CalendarCheck, Download, Smartphone, UserPlus, Users } from 'lucide-react'
import { dec, num, pct, saveCsv } from '../../api'
import type { PageProps } from '../../App'
import { androidName, cohorts, LANGS, shares, weekdays } from '../../backend/liveDerive'
import { addDays, summarize } from '../../backend/liveMetrics'
import { useLiveState } from '../../backend/liveStore'
import { Bars, Trend } from '../../ui/charts'
import { BarList, Capsules, Card, CardHead, Empty, heatColor, Kpi, Loading, PageHead, useUi } from '../../ui/kit'
import { Coverage, ShareCard } from './common'
import { LIVE_DEF, LiveError } from './LiveOverview'

export default function LiveAnalytics(_: PageProps) {
  const live = useLiveState()
  const { toast } = useUi()
  if (live.error) return <div className="page"><LiveError err={live.error} /></div>
  if (!live.ready) return <Loading />
  const s = summarize(live.users, live.reports)
  const sig = Object.values(live.signals)
  const total = live.users.length
  const withDevice = sig.filter((x) => x.device)
  const dauAvg = s.series.reduce((a, x) => a + x.dau, 0) / 30
  const week = weekdays(live.users)
  const coh = cohorts(live.users)
  const provinces = shares(sig.map((x) => x.province))
  const answered = sig.filter((x) => x.province).length
  return (
    <div className="page">
      <PageHead title="Phân tích" sub={`30 ngày đến hôm nay · ${num(total)} hồ sơ`}>
        <button className="btn glass-btn" onClick={() => { saveCsv('mori-phan-tich.csv', [['Ngày', 'Mở app', 'Hồ sơ mới'], ...s.series.map((x) => [new Date(x.t).toISOString().slice(0, 10), x.dau, x.signups])]); toast('Đã tải CSV') }}><Download size={15} /> Xuất CSV</button>
      </PageHead>
      <div className="grid">
        <Kpi index={0} icon={<Users size={18} />} label="MAU" def={LIVE_DEF.mau} value={s.mau} hint={`WAU ${s.wau} · DAU hôm nay ${s.activeToday}`} />
        <Kpi index={1} icon={<CalendarCheck size={18} />} label="DAU trung bình" value={Math.round(dauAvg * 10) / 10} format={(n) => dec(n)} hint={`Độ gắn bó ${s.mau ? pct(dauAvg / s.mau) : '—'}`} />
        <Kpi index={2} icon={<UserPlus size={18} />} label="Hồ sơ mới" value={s.signups30} hint={`${dec(s.signups30 / 30)} mỗi ngày`} />
        <Kpi index={3} icon={<Smartphone size={18} />} label="Đã gửi thiết bị" value={withDevice.length} hint={`trên ${total} hồ sơ`} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Người mở app mỗi ngày" sub="30 ngày" def={LIVE_DEF.active} />
          {s.reporting ? <Trend data={s.series} keys={[{ key: 'dau', name: 'Mở app', color: 'var(--c1)' }]} /> : <Empty>Chưa có ngày mở app nào.</Empty>}
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Quay lại" sub="Ngày thứ N sau khi tạo hồ sơ" def={LIVE_DEF.retention} />
          <Capsules data={s.retention.map((r, i) => ({ label: `N${r.day}`, value: Math.round(r.value * 1000) / 10, hl: i === 0 }))} format={(n) => dec(n) + '%'} always max={100} />
          <div className="tiny" style={{ marginTop: 8 }}>Cơ sở: {s.retention.map((r) => `N${r.day} ${r.base}`).join(' · ')}</div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Hồ sơ mới mỗi ngày" />
          <Bars data={s.series} dataKey="signups" name="Hồ sơ mới" />
        </Card>
        <Card className="span-6" index={1}>
          <CardHead title="Ngày trong tuần" sub="Lượt mở app 4 tuần qua theo thứ" />
          <Capsules data={week.map((w) => ({ label: w.label, value: w.value, hl: w.value === Math.max(...week.map((x) => x.value)) && w.value > 0 }))} always />
        </Card>
      </div>
      <div className="grid">
        <Card className="span-12">
          <CardHead title="Nhóm theo tuần tạo hồ sơ" sub="Tỉ lệ có mở app ở tuần 0, 1, 2… sau khi tạo" />
          {coh.length ? (
            <div className="table-wrap"><table className="table">
              <thead><tr><th>Tuần</th><th className="r">Người</th>{[0, 1, 2, 3, 4].map((i) => <th key={i} className="r">T{i}</th>)}</tr></thead>
              <tbody>{coh.map((c) => (
                <tr key={c.week}><td className="num">{c.week}</td><td className="r num">{c.size}</td>
                  {c.weeks.map((v, i) => <td key={i} className="r"><span className="num" style={{ display: 'inline-block', minWidth: 46, padding: '3px 6px', borderRadius: 8, background: v == null ? 'transparent' : heatColor(v), color: v != null && v > 0.5 ? '#fff' : 'var(--ink)' }}>{v == null ? '' : pct(v, 0)}</span></td>)}</tr>
              ))}</tbody>
            </table></div>
          ) : <Empty>Chưa có hồ sơ mới trong 35 ngày.</Empty>}
        </Card>
      </div>
      <div className="grid">
        <ShareCard title="Thiết bị" rows={shares(withDevice.map((x) => x.device!.model))} base={withDevice.length} total={total} />
        <ShareCard title="Android" rows={shares(withDevice.map((x) => androidName(x.device!.android)))} base={withDevice.length} total={total} index={1} />
        <ShareCard title="Phiên bản app" rows={shares(withDevice.map((x) => x.device!.appVersion || `mã ${x.device!.appCode}`))} base={withDevice.length} total={total} index={2} />
        <ShareCard title="Ngôn ngữ" rows={shares(withDevice.map((x) => LANGS[x.device!.lang] ?? x.device!.lang))} base={withDevice.length} total={total} index={3} />
      </div>
      <div className="grid">
        <Card className="span-12">
          <CardHead title="Tỉnh thành" sub="Người dùng tự chọn trong Sửa hồ sơ" />
          {provinces.length ? <BarList rows={provinces.map((p) => ({ name: p.name, value: p.count }))} /> : <Empty>Chưa ai chọn tỉnh thành.</Empty>}
          <Coverage n={answered} total={total} what="đã chọn" />
        </Card>
      </div>
      <div className="tiny">Số liệu từ hồ sơ và signals của từng người. {num(total - withDevice.length)} hồ sơ chưa gửi thiết bị (app cũ hơn 0.18 hoặc chưa mở lại). Ngày bắt đầu {addDays(s.today, -29)}.</div>
    </div>
  )
}
