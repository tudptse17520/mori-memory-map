import { BadgeCheck, Crown, Hourglass, TrendingDown, Users, Wallet } from 'lucide-react'
import { ago, date, day, num, pct, useData, vnd, vndShort } from '../api'
import type { PageProps } from '../App'
import type { Defs, Kpis, User } from '../types'
import { Bars } from '../ui/charts'
import { Avatar, Card, CardHead, Donut, Kpi, Loading, PageHead, Ring } from '../ui/kit'

type Data = { prices: Record<string, number>; months: { t: number; mrr: number; subscribers: number; paying: number; gross: number; net: number }[]
  byPlan: { plan: string; price: number; count: number; mrr: number }[]; badgeShown: number; trials: number; trialConversion: number
  kpi: Kpis; definitions: Defs; recent: User[]; cancelled: User[]; note: string }

export default function Plus({ go }: PageProps) {
  const [d] = useData<Data>('/api/plus')
  if (!d) return <Loading />
  const k = d.kpi, def = d.definitions
  const subs = k.subscribers.value ?? 0
  return (
    <div className="page">
      <PageHead title="Mori+" sub={d.note} />
      <Card className="span-12 hero">
        <div className="between" style={{ position: 'relative', zIndex: 1, flexWrap: 'wrap', gap: 20 }}>
          <div className="row" style={{ gap: 18 }}>
            <img src="/mori-plus.png" alt="" style={{ width: 84, height: 84, borderRadius: 26, boxShadow: '0 16px 32px -14px rgba(0,0,0,.5)' }} />
            <div>
              <span className="badge plus"><Crown size={13} /> Mori+</span>
              <h2 style={{ marginTop: 10 }}>{vnd(k.mrr.value ?? 0)} <em>/ tháng</em></h2>
              <p>ARR {vnd(k.arr.value ?? 0)} · {k.paying.value} người trả tiền · {k.trials.value} đang dùng thử</p>
            </div>
          </div>
          <div className="row" style={{ gap: 28, flexWrap: 'wrap' }}>
            {d.byPlan.map((p) => <div key={p.plan}><div className="big num" style={{ color: '#fff' }}>{p.count}</div><div className="tiny">gói {p.plan} · {vnd(p.price)}</div></div>)}
          </div>
        </div>
      </Card>
      <div className="grid">
        <Kpi index={0} gold icon={<Users size={18} />} label="Gói đang hoạt động" value={subs} hint={`${pct(k.conversion.value ?? 0)} tổng tài khoản`} def={def.conversion} />
        <Kpi index={1} gold icon={<Wallet size={18} />} label="ARPPU" def={def.arppu} value={k.arppu.value} format={vnd} hint="Mỗi người trả tiền / tháng" />
        <Kpi index={2} gold icon={<Crown size={18} />} label="LTV ước tính" def={def.ltv} value={k.ltv.value} format={vnd} hint="Giá trị trọn đời" />
        <Kpi index={3} icon={<TrendingDown size={18} />} label="Rời bỏ 30 ngày" def={def.churn} value={Math.round((k.churn.value ?? 0) * 1000) / 10} format={(n) => n.toLocaleString('vi-VN') + '%'} invert hint={`${k.churn.cancels} huỷ / ${k.churn.base} gói đầu kỳ`} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="MRR 12 tháng" sub="Mỗi cột là MRR ở cuối mỗi khoảng 30 ngày · cột vàng: hiện tại" def={def.mrr} />
          <Bars data={d.months.map((m) => ({ t: m.t, mrr: m.mrr }))} dataKey="mrr" name="MRR" format={vnd} color="var(--c3)" label={(t) => day(t)} height={260} />
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Gói đang hoạt động" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 12 }}>
            <Donut data={d.byPlan.map((p, i) => ({ name: p.plan, value: p.count, color: i ? 'var(--c3)' : 'var(--c1)' }))} center={<div><b className="num" style={{ fontSize: 22 }}>{subs}</b><div className="tiny">gói</div></div>} />
            {d.byPlan.map((p, i) => <div key={p.plan} className="between" style={{ width: '100%', fontSize: 13 }}><span><i style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 3, background: i ? 'var(--c3)' : 'var(--c1)', marginRight: 8 }} />Gói {p.plan}</span><span className="num"><b>{p.count}</b> · MRR {vndShort(p.mrr)}</span></div>)}
          </div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-4">
          <CardHead title="Dùng thử 7 ngày" sub="Tỉ lệ trả tiền sau khi hết dùng thử" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 8 }}>
            <Ring value={d.trialConversion} size={150} stroke={14} label={<div><div className="big num">{pct(d.trialConversion, 0)}</div><div className="tiny">chuyển đổi</div></div>} />
            <div className="tiny"><Hourglass size={12} /> {d.trials} người đang dùng thử</div>
          </div>
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Nhãn Mori+" sub="Người cho bạn bè thấy nhãn (bật trong Cài đặt app)" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 8 }}>
            <Ring value={d.badgeShown / Math.max(1, subs)} size={150} stroke={14} label={<div><div className="big num">{pct(d.badgeShown / Math.max(1, subs), 0)}</div><div className="tiny">{d.badgeShown} người</div></div>} />
            <div className="tiny"><BadgeCheck size={12} /> {subs - d.badgeShown} người đang ẩn nhãn</div>
          </div>
        </Card>
        <Card className="span-4" index={2}>
          <CardHead title="Huỷ gần đây" />
          {d.cancelled.map((u) => (
            <button key={u.id} className="list-item" onClick={() => go('users', u.id)} style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', background: 'transparent', cursor: 'pointer', textAlign: 'left' }}>
              <Avatar name={u.name} size="sm" /><span style={{ flex: 1, fontSize: 13 }}>{u.name}<div className="tiny">Gói {u.plus?.plan} · từ {u.plus && date(u.plus.since)}</div></span>
              <span className="tiny">{u.plus?.cancelled && ago(u.plus.cancelled)}</span>
            </button>
          ))}
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Thuê bao mới nhất" />
        <div className="table-wrap"><table className="table">
          <thead><tr><th>Người dùng</th><th>Gói</th><th>Bắt đầu</th><th>Trạng thái</th><th className="r">Ký ức</th><th>Tỉnh thành</th></tr></thead>
          <tbody>{d.recent.map((u) => (
            <tr key={u.id} className="click" onClick={() => go('users', u.id)}>
              <td><div className="row"><Avatar name={u.name} gold={!!u.plus?.active} size="sm" /><b>{u.name}</b></div></td>
              <td>{u.plus?.plan}</td><td>{u.plus && date(u.plus.since)} <span className="tiny">({u.plus && ago(u.plus.since)})</span></td>
              <td>{u.plus?.active ? (u.plus.trial ? <span className="badge info">Dùng thử</span> : <span className="badge ok">Đang trả tiền</span>) : <span className="badge muted">Đã huỷ</span>}</td>
              <td className="r num">{num(u.memories)}</td><td>{u.province}</td>
            </tr>
          ))}</tbody>
        </table></div>
      </Card>
    </div>
  )
}
