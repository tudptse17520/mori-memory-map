import { Bell, Database, KeyRound, Mail, Map, RefreshCw, Store, Watch } from 'lucide-react'
import { ReactNode } from 'react'
import { ago, api, useData } from '../api'
import type { PageProps } from '../App'
import { Card, Loading, PageHead, useUi } from '../ui/kit'

type Integration = { key: string; name: string; desc: string; status: 'connected' | 'off' | 'error'; lastSync: number | null }
const ICONS: Record<string, ReactNode> = { firebaseAuth: <KeyRound size={20} />, firestore: <Database size={20} />, vietmap: <Map size={20} />, play: <Store size={20} />, fcm: <Bell size={20} />, email: <Mail size={20} />, watch: <Watch size={20} /> }
const NEXT: Record<string, string> = {
  play: 'Cần tài khoản dịch vụ Google Play Console (chủ sở hữu tạo) để đọc thanh toán và đánh giá thật.',
  fcm: 'Cần bật Firebase Cloud Messaging và thêm quyền thông báo trong app để gửi thông báo đẩy.',
  email: 'Cần một hộp thư hỗ trợ và dịch vụ gửi email (chủ sở hữu chọn).',
}

export default function Integrations(_: PageProps) {
  const [d, reload] = useData<{ integrations: Integration[] }>('/api/integrations')
  const { toast } = useUi()
  if (!d) return <Loading />
  return (
    <div className="page">
      <PageHead title="Tích hợp" sub="Các dịch vụ Mori dùng và trạng thái kết nối" />
      <div className="grid">
        {d.integrations.map((x, i) => (
          <Card key={x.key} className="span-4" index={i}>
            <div className="between">
              <span className="chip-icon" style={{ width: 46, height: 46, borderRadius: 14 }}>{ICONS[x.key]}</span>
              <span className={`badge ${x.status === 'connected' ? 'ok' : x.status === 'error' ? 'bad' : 'muted'}`}><span className="dot" />{x.status === 'connected' ? 'Đã kết nối' : x.status === 'error' ? 'Lỗi' : 'Chưa kết nối'}</span>
            </div>
            <h3 style={{ fontSize: 16, marginTop: 14 }}>{x.name}</h3>
            <div className="tiny" style={{ marginTop: 4, minHeight: 34 }}>{x.desc}</div>
            {x.status === 'connected'
              ? <div className="between" style={{ marginTop: 12 }}><span className="tiny">Đồng bộ {ago(x.lastSync)}</span><button className="btn sm glass-btn" onClick={async () => { await api('/api/integrations', { body: { key: x.key, sync: true } }); reload(); toast('Đã đồng bộ lại') }}><RefreshCw size={13} /> Đồng bộ</button></div>
              : <div className="tiny" style={{ marginTop: 12, padding: 10, borderRadius: 12, background: 'var(--track)' }}>{NEXT[x.key] ?? 'Chưa cấu hình.'}</div>}
          </Card>
        ))}
      </div>
    </div>
  )
}
