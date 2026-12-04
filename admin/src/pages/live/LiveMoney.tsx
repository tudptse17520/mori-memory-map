import { BadgeCheck, CreditCard, Crown, PauseCircle, Wallet } from 'lucide-react'
import type { PageProps } from '../../App'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Empty, Kpi, Loading, PageHead } from '../../ui/kit'
import { PLUS_FLAGS } from './LiveControl'

// Mori+, Doanh thu, Giá & khuyến mãi with the real data: Mori+ is not sold through Google Play Billing yet, so there are
// no payments to count. These pages show what is real now and say plainly what fills in once billing is connected.

function Pending({ what }: { what: string }) {
  return (
    <Card className="span-12">
      <Empty><CreditCard size={28} /><b>Chưa có thanh toán thật</b>
        <div className="tiny" style={{ maxWidth: 520, margin: '6px auto 0' }}>Mori+ chưa bán qua Google Play Billing. Khi nối, {what} hiện ở đây từ giao dịch thật, không cần làm gì thêm trên trang này.</div></Empty>
    </Card>
  )
}

export function LivePlus({ go }: PageProps) {
  const live = useLiveState()
  if (!live.ready) return <Loading />
  const badge = live.users.filter((u) => u.plusBadge).length
  const paused = PLUS_FLAGS.filter((f) => live.control.flags[f.key] === false)
  return (
    <div className="page">
      <PageHead title="Mori+" sub="Người dùng Mori+ và các tính năng đang mở" />
      <div className="grid">
        <Kpi index={0} icon={<BadgeCheck size={18} />} label="Hiện nhãn Mori+" gold value={badge} hint="người bật nhãn cho bạn bè thấy" onClick={() => go('users')} />
        <Kpi index={1} icon={<Crown size={18} />} label="Tính năng Mori+" value={PLUS_FLAGS.length - paused.length} hint={`đang mở trên ${PLUS_FLAGS.length}`} onClick={() => go('features')} />
        <Kpi index={2} icon={<PauseCircle size={18} />} label="Đang tạm dừng" value={paused.length} hint={paused.length ? paused.map((p) => p.name).join(', ') : 'không có'} onClick={() => go('features')} />
        <Kpi index={3} icon={<Wallet size={18} />} label="Gói đang trả tiền" value={null} hint="chờ Google Play Billing" />
      </div>
      <Card className="span-12">
        <CardHead title="Tính năng Mori+" sub="Bật tắt ở Điều khiển app" />
        <div className="grid" style={{ gap: 10 }}>
          {PLUS_FLAGS.map((f) => {
            const on = live.control.flags[f.key] !== false
            return <div key={f.key} className="span-4 between" style={{ padding: '10px 14px', borderRadius: 14, background: 'var(--glass-soft)', border: '1px solid var(--line)' }}>
              <span><b style={{ fontSize: 13.5 }}>{f.name}</b><div className="tiny">{f.group}</div></span><span className={`badge ${on ? 'ok' : 'warn'}`}>{on ? 'Đang mở' : 'Tạm dừng'}</span></div>
          })}
        </div>
      </Card>
      <Pending what="số gói, thử miễn phí, gia hạn và huỷ" />
    </div>
  )
}

export function LiveFinance(_: PageProps) {
  return (
    <div className="page">
      <PageHead title="Doanh thu" sub="Thanh toán Mori+ qua Google Play" />
      <Pending what="doanh thu gộp, phí Google Play, hoàn tiền và doanh thu ròng theo ngày" />
    </div>
  )
}

export function LiveBilling(_: PageProps) {
  return (
    <div className="page">
      <PageHead title="Giá & khuyến mãi" sub="Giá gói Mori+ và mã khuyến mãi đặt trên Google Play Console" />
      <Pending what="giá từng gói và lượt dùng mã khuyến mãi" />
    </div>
  )
}
