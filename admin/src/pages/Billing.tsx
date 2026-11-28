import { Plus, Tag } from 'lucide-react'
import { useState } from 'react'
import { api, date, num, pct, useData, vnd } from '../api'
import type { PageProps } from '../App'
import { Card, CardHead, Loading, PageHead, Segmented, Switch, useUi } from '../ui/kit'

type Promo = { code: string; discount: number; plan: string; limit: number; active: boolean; expires: number; created: number; used: number }
type Data = { promos: Promo[]; prices: Record<string, number>; fee: number }

export default function Billing(_: PageProps) {
  const [d, reload] = useData<Data>('/api/billing')
  const [code, setCode] = useState('')
  const [discount, setDiscount] = useState(20)
  const [plan, setPlan] = useState('Năm')
  const [limit, setLimit] = useState(100)
  const [days, setDays] = useState(30)
  const [err, setErr] = useState('')
  const { toast } = useUi()
  if (!d) return <Loading />
  const create = async () => {
    setErr('')
    try { await api('/api/billing/promos', { body: { code, discount, plan, limit, days } }); setCode(''); reload(); toast('Đã tạo mã khuyến mãi') } catch (e) { setErr((e as Error).message) }
  }
  const yearlyPerMonth = d.prices['Năm'] / 12
  const saving = 1 - yearlyPerMonth / d.prices['Tháng']
  return (
    <div className="page">
      <PageHead title="Giá & khuyến mãi" sub="Giá gói Mori+ và mã giảm giá. Giá thật đặt trên Google Play Console." />
      <div className="grid">
        {Object.entries(d.prices).map(([p, v], i) => {
          const fee = v * d.fee
          return (
            <Card key={p} className={`span-6 ${i ? '' : ''}`} index={i}>
              <div className="between"><span className={`badge ${i ? 'plus' : 'info'}`}>Gói {p}</span>{i === 1 && <span className="badge ok">Tiết kiệm {pct(saving, 0)}</span>}</div>
              <div className="big num" style={{ marginTop: 14, fontSize: 34 }}>{vnd(v)}</div>
              <div className="tiny">{p === 'Năm' ? `≈ ${vnd(yearlyPerMonth)} / tháng` : 'mỗi tháng'}</div>
              <div className="stack" style={{ marginTop: 14, fontSize: 13 }}>
                <div className="between"><span className="muted">Phí Google Play ({pct(d.fee, 0)})</span><b className="num">− {vnd(fee)}</b></div>
                <div className="between"><span className="muted">Mori nhận mỗi lần thanh toán</span><b className="num">{vnd(v - fee)}</b></div>
              </div>
            </Card>
          )
        })}
      </div>
      <div className="grid">
        <Card className="span-4">
          <CardHead title="Tạo mã khuyến mãi" />
          <div className="stack" style={{ gap: 12 }}>
            <div><label className="lbl" htmlFor="pc">Mã (4–20 chữ in hoa hoặc số)</label><input id="pc" className="field" value={code} onChange={(e) => setCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ''))} maxLength={20} placeholder="VD: HE2027" /></div>
            <div><label className="lbl">Giảm {discount}% · còn {vnd(d.prices[plan] * (1 - discount / 100))}</label><input type="range" min={5} max={90} step={5} value={discount} onChange={(e) => setDiscount(Number(e.target.value))} aria-label="Phần trăm giảm" /></div>
            <div><label className="lbl">Gói</label><Segmented id="pc-plan" value={plan} onChange={setPlan} options={[{ id: 'Tháng', label: 'Tháng' }, { id: 'Năm', label: 'Năm' }]} /></div>
            <div className="form-grid" style={{ gridTemplateColumns: '1fr 1fr' }}>
              <div><label className="lbl" htmlFor="pl">Số lượt</label><input id="pl" type="number" min={1} className="field" value={limit} onChange={(e) => setLimit(Number(e.target.value))} /></div>
              <div><label className="lbl" htmlFor="pd">Hiệu lực (ngày)</label><input id="pd" type="number" min={1} max={365} className="field" value={days} onChange={(e) => setDays(Number(e.target.value))} /></div>
            </div>
            {err && <div style={{ color: 'var(--bad)', fontSize: 13 }}>{err}</div>}
            <button className="btn primary" disabled={code.length < 4} onClick={create}><Plus size={16} /> Tạo mã</button>
          </div>
        </Card>
        <Card className="span-8" index={1}>
          <CardHead title="Mã khuyến mãi" sub="Lượt dùng đếm từ các khoản thanh toán có mã" />
          <div className="table-wrap"><table className="table">
            <thead><tr><th>Mã</th><th>Giảm</th><th>Gói</th><th className="r">Đã dùng</th><th>Hết hạn</th><th>Bật</th></tr></thead>
            <tbody>{d.promos.map((p) => (
              <tr key={p.code}>
                <td><span className="row" style={{ gap: 6 }}><Tag size={14} /><b className="num">{p.code}</b></span><div className="tiny">tạo {date(p.created)}</div></td>
                <td><span className="badge info">−{p.discount}%</span></td><td>{p.plan}</td>
                <td className="r num">{num(p.used)} / {num(p.limit)}<div style={{ height: 5, borderRadius: 3, background: 'var(--track)', marginTop: 4 }}><div style={{ width: `${Math.min(100, (p.used / p.limit) * 100)}%`, height: '100%', borderRadius: 3, background: 'var(--c1)' }} /></div></td>
                <td><span className={`tiny`} style={{ color: p.expires < Date.now() ? 'var(--bad)' : undefined }}>{date(p.expires)}</span></td>
                <td><Switch on={p.active} label={`Bật mã ${p.code}`} onChange={async (v) => { await api('/api/billing/promos', { body: { code: p.code, active: v } }); reload(); toast(v ? 'Đã bật mã' : 'Đã tắt mã') }} /></td>
              </tr>
            ))}</tbody>
          </table></div>
        </Card>
      </div>
    </div>
  )
}
