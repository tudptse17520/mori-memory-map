import { Banknote, Download, Receipt, RotateCcw, Store, Wallet } from 'lucide-react'
import { useState } from 'react'
import { api, dateTime, download, num, pct, useData, vnd, vndShort } from '../api'
import type { PageProps } from '../App'
import type { Defs, Kpis } from '../types'
import { Bars } from '../ui/charts'
import { Card, CardHead, Info, Kpi, Loading, PageHead, RANGES, Ring, Segmented, useUi } from '../ui/kit'

type Pay = { id: string; user: string; userName: string; plan: string; amount: number; at: number; status: 'paid' | 'refunded' | 'failed'; method: string; promo: string | null }
type Data = { range: number; fee: number; kpi: Kpis; money: { gross: number; refunds: number; fee: number; net: number; count: number; failed: number }
  definitions: Defs; daily: { t: number; revenue: number; refunds: number }[]; counts: Record<string, number>; payments: Pay[] }

export default function Finance({ go }: PageProps) {
  const [range, setRange] = useState(30)
  const [status, setStatus] = useState<'all' | 'paid' | 'refunded' | 'failed'>('all')
  const [d, reload] = useData<Data>(`/api/finance?range=${range}&status=${status}`)
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const m = d.money, def = d.definitions
  const kept = m.gross ? m.net / m.gross : 0
  const refund = async (p: Pay) => {
    if (!(await confirm({ title: `Hoàn ${vnd(p.amount)} cho ${p.userName}?`, text: 'Ghi nhận khoản hoàn tiền (dữ liệu mẫu, không chuyển tiền thật). Hoàn tiền thật làm trên Google Play Console.', ok: 'Ghi nhận hoàn tiền', danger: true }))) return
    await api(`/api/payments/${p.id}/refund`, { method: 'POST' }); reload(); toast('Đã ghi nhận hoàn tiền')
  }
  return (
    <div className="page">
      <PageHead title="Doanh thu" sub={`Thanh toán Mori+ qua Google Play · ${range} ngày gần nhất · dữ liệu mẫu`}>
        <button className="btn glass-btn" onClick={() => download('/api/export/payments.csv', 'mori-thanh-toan.csv').then(() => toast('Đã tải CSV thanh toán'))}><Download size={16} /> Xuất CSV</button>
        <Segmented id="fin-range" value={range} onChange={setRange} options={RANGES} />
      </PageHead>
      <div className="grid">
        <Kpi index={0} icon={<Banknote size={18} />} label="Doanh thu gộp" def={def.gross} value={m.gross} format={vnd} delta={d.kpi.gross.change} hint={`${m.count} khoản thành công`} />
        <Kpi index={1} icon={<RotateCcw size={18} />} label="Hoàn tiền" def={def.refunds} value={m.refunds} format={vnd} hint={`${pct(m.refunds / Math.max(1, m.gross))} doanh thu gộp`} />
        <Kpi index={2} icon={<Store size={18} />} label="Phí Google Play" def={def.fee} value={m.fee} format={vnd} hint={`${pct(d.fee, 0)} của (gộp − hoàn)`} />
        <Kpi index={3} gold icon={<Wallet size={18} />} label="Doanh thu ròng" def={def.net} value={m.net} format={vnd} delta={d.kpi.net.change} hint={`MRR hiện tại ${vndShort(d.kpi.mrr.value ?? 0)}`} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Doanh thu gộp mỗi ngày" sub="Cột vàng: hôm nay" def={def.gross} />
          <Bars data={d.daily} dataKey="revenue" name="Doanh thu" format={vnd} height={270} />
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Ai giữ bao nhiêu" sub="Trên mỗi 100 ₫ doanh thu gộp" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 14 }}>
            <Ring value={kept} size={160} stroke={16} color="url(#ringBlue)" label={<div><div className="big num">{pct(kept, 0)}</div><div className="tiny">về Mori</div></div>} />
            <div className="grid" style={{ gap: 8, width: '100%' }}>
              {[['Mori', m.net], ['Google Play', m.fee], ['Hoàn tiền', m.refunds]].map(([a, b]) => (
                <div key={a as string} className="span-4 glass" style={{ padding: 10, borderRadius: 14, textAlign: 'center' }}><div className="num" style={{ fontWeight: 700 }}>{vndShort(b as number)}</div><div className="tiny">{a}</div></div>
              ))}
            </div>
          </div>
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Thanh toán" sub={`${m.failed} khoản lỗi trong kỳ (thẻ bị từ chối, Google Play tự thử lại)`}>
          <Segmented id="fin-status" value={status} onChange={setStatus} options={[{ id: 'all', label: 'Tất cả', n: d.counts.all }, { id: 'paid', label: 'Đã trả', n: d.counts.paid }, { id: 'refunded', label: 'Đã hoàn', n: d.counts.refunded }, { id: 'failed', label: 'Lỗi', n: d.counts.failed }]} />
        </CardHead>
        <div className="table-wrap"><table className="table">
          <thead><tr><th>Mã</th><th>Người dùng</th><th>Gói</th><th>Thời điểm</th><th>Khuyến mãi</th><th className="r">Số tiền <Info text="Giá niêm yết của gói; khuyến mãi được Google Play trừ trước khi tính phí." /></th><th>Trạng thái</th><th /></tr></thead>
          <tbody>{d.payments.map((p) => (
            <tr key={p.id}>
              <td className="num tiny">{p.id}</td>
              <td><button className="btn sm ghost" style={{ padding: 0 }} onClick={() => go('users', p.user)}>{p.userName}</button></td>
              <td>{p.plan}</td><td><span className="tiny">{dateTime(p.at)}</span></td>
              <td>{p.promo ? <span className="badge info">{p.promo}</span> : <span className="tiny">—</span>}</td>
              <td className="r num"><b>{vnd(p.amount)}</b></td>
              <td><span className={`badge ${p.status === 'paid' ? 'ok' : p.status === 'refunded' ? 'warn' : 'bad'}`}><span className="dot" />{p.status === 'paid' ? 'Đã trả' : p.status === 'refunded' ? 'Đã hoàn' : 'Lỗi'}</span></td>
              <td>{p.status === 'paid' && <button className="btn sm glass-btn" onClick={() => refund(p)}><Receipt size={13} /> Hoàn</button>}</td>
            </tr>
          ))}</tbody>
        </table></div>
        <div className="tiny" style={{ marginTop: 10 }}>Hiện {num(d.payments.length)} khoản gần nhất. Xuất CSV để có toàn bộ.</div>
      </Card>
    </div>
  )
}
