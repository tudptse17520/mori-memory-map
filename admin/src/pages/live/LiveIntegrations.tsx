import { ExternalLink } from 'lucide-react'
import type { PageProps } from '../../App'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Loading, PageHead } from '../../ui/kit'

type Item = { name: string; what: string; state: 'on' | 'off'; note: string; link?: string }

export default function LiveIntegrations({ go }: PageProps) {
  const live = useLiveState()
  if (!live.ready) return <Loading />
  const items: Item[] = [
    { name: 'Firebase Authentication', what: 'Đăng nhập Google trong app và trên trang này', state: 'on', note: 'Đang dùng', link: 'https://console.firebase.google.com/' },
    { name: 'Cloud Firestore', what: 'Hồ sơ, báo cáo, phiếu hỗ trợ, điều khiển app', state: live.error ? 'off' : 'on', note: live.error ? 'Lỗi kết nối' : 'Đang nhận trực tiếp' },
    { name: 'Firebase Hosting', what: 'Trang Mori Admin này', state: 'on', note: location.host },
    { name: 'Firebase Crashlytics', what: 'Báo lỗi chi tiết từ app bản phát hành', state: 'on', note: 'Từ app 0.18', link: 'https://console.firebase.google.com/' },
    { name: 'Mori Admin trên đồng hồ', what: 'Wear OS, liên kết bằng mã', state: live.watches.length ? 'on' : 'off', note: live.watches.length ? `${live.watches.length} đồng hồ` : 'Chưa liên kết' },
    { name: 'Google Play Billing', what: 'Bán Mori+ và đếm doanh thu thật', state: 'off', note: 'Chưa nối' },
    { name: 'Firebase Cloud Messaging', what: 'Thông báo đẩy khi app đang đóng', state: 'off', note: 'Chưa nối' },
  ]
  return (
    <div className="page">
      <PageHead title="Tích hợp" sub="Các dịch vụ Mori đang dùng và chưa dùng" />
      <div className="grid">
        {items.map((x, i) => (
          <Card key={x.name} className="span-4" index={i}>
            <CardHead title={x.name} sub={x.what} />
            <div className="between">
              <span className={`badge ${x.state === 'on' ? 'ok' : 'muted'}`}><span className="dot" /> {x.note}</span>
              {x.link && <a className="btn sm glass-btn" href={x.link} target="_blank" rel="noreferrer" style={{ textDecoration: 'none' }}><ExternalLink size={13} /> Mở</a>}
              {x.name.includes('đồng hồ') && <button className="btn sm glass-btn" onClick={() => go('team')}>Liên kết</button>}
            </div>
          </Card>
        ))}
      </div>
    </div>
  )
}
