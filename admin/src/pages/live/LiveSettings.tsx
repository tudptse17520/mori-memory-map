import { Copy, ExternalLink, LogOut, Moon, Sun } from 'lucide-react'
import { useState } from 'react'
import type { PageProps } from '../../App'
import { setMode } from '../../api'
import { currentUser, signOutLive } from '../../backend/live'
import { Card, CardHead, PageHead, useUi } from '../../ui/kit'

export default function LiveSettings(_: PageProps) {
  const me = currentUser()
  const { toast } = useUi()
  const [theme, setTheme] = useState(() => document.documentElement.dataset.theme ?? 'light')
  const flip = () => {
    const next = theme === 'light' ? 'dark' : 'light'
    document.documentElement.dataset.theme = next
    try { localStorage.setItem('mori-admin-theme', next) } catch { /* ignore */ }
    setTheme(next)
  }
  return (
    <div className="page">
      <PageHead title="Cài đặt" sub="Tài khoản và trang quản trị" />
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Tài khoản" />
          <div className="set-row"><div className="lab"><b>Email</b></div><div className="ctl">{me?.email ?? '—'}</div></div>
          <div className="set-row"><div className="lab"><b>Mã tài khoản</b><div className="tiny" style={{ overflowWrap: 'anywhere' }}>{me?.uid}</div></div>
            <div className="ctl"><button className="btn sm glass-btn" onClick={() => { navigator.clipboard?.writeText(me?.uid ?? ''); toast('Đã chép') }}><Copy size={13} /> Chép</button></div></div>
          <div className="set-row"><div className="lab"><b>Đăng xuất</b><div className="tiny">Trên máy này</div></div>
            <div className="ctl"><button className="btn sm danger" onClick={async () => { await signOutLive(); setMode(null); location.reload() }}><LogOut size={13} /> Đăng xuất</button></div></div>
        </Card>
        <Card className="span-6" index={1}>
          <CardHead title="Giao diện" />
          <div className="set-row"><div className="lab"><b>{theme === 'light' ? 'Ngọc trai (sáng)' : 'Đại dương (tối)'}</b></div>
            <div className="ctl"><button className="btn sm glass-btn" onClick={flip}>{theme === 'light' ? <Moon size={13} /> : <Sun size={13} />} Đổi</button></div></div>
          <div className="set-row"><div className="lab"><b>Firebase Console</b><div className="tiny">Người dùng, luật, báo lỗi Crashlytics</div></div>
            <div className="ctl"><a className="btn sm glass-btn" href="https://console.firebase.google.com/" target="_blank" rel="noreferrer" style={{ textDecoration: 'none' }}><ExternalLink size={13} /> Mở</a></div></div>
          <div className="set-row"><div className="lab"><b>Google Play Console</b><div className="tiny">Phát hành và đánh giá</div></div>
            <div className="ctl"><a className="btn sm glass-btn" href="https://play.google.com/console" target="_blank" rel="noreferrer" style={{ textDecoration: 'none' }}><ExternalLink size={13} /> Mở</a></div></div>
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Trang này đọc gì" />
        <p className="tiny" style={{ lineHeight: 1.7, margin: 0 }}>Hồ sơ (tên, ngày tạo, ngày mở app, nhãn Mori+), thiết bị và số ký ức do app gửi, báo cáo, phiếu hỗ trợ, điều khiển app và nhật ký. Không đọc ký ức, ảnh, ghi chú, vị trí, tin nhắn hay danh sách bạn bè. Chỉ tài khoản có trong admins mới vào được.</p>
      </Card>
    </div>
  )
}
