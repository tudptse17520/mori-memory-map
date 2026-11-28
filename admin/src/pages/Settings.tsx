import { Save } from 'lucide-react'
import { ReactNode, useEffect, useState } from 'react'
import { api, useData } from '../api'
import type { PageProps } from '../App'
import { Card, CardHead, Loading, PageHead, Switch, useUi } from '../ui/kit'

type S = Record<string, string | number | boolean>

function Row({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <div className="set-row">
      <div className="lab"><b style={{ fontSize: 13.5 }}>{label}</b>{hint && <div className="tiny">{hint}</div>}</div>
      <div className="ctl">{children}</div>
    </div>
  )
}

export default function Settings(_: PageProps) {
  const [d, reload] = useData<{ settings: S }>('/api/config')
  const [s, setS] = useState<S | null>(null)
  const [err, setErr] = useState('')
  const { toast } = useUi()
  useEffect(() => { if (d) setS(d.settings) }, [d])
  if (!d || !s) return <Loading />
  const dirty = JSON.stringify(s) !== JSON.stringify(d.settings)
  const set = (k: string, v: string | number | boolean) => setS({ ...s, [k]: v })
  const sw = (k: string, label: string) => <Switch on={!!s[k]} label={label} onChange={(v) => set(k, v)} />
  const numIn = (k: string, unit: string, min = 0, max = 10000) => (
    <div className="row"><input type="number" className="field" style={{ width: 110 }} min={min} max={max} value={Number(s[k])} onChange={(e) => set(k, Number(e.target.value))} aria-label={k} /><span className="tiny">{unit}</span></div>
  )
  const txt = (k: string, ph: string) => <input className="field" value={String(s[k] ?? '')} placeholder={ph} onChange={(e) => set(k, e.target.value)} aria-label={k} />
  const save = async () => {
    setErr('')
    try { await api('/api/config', { body: s }); reload(); toast('Đã lưu cài đặt') } catch (e) { setErr((e as Error).message) }
  }
  return (
    <div className="page">
      <PageHead title="Cài đặt" sub="Cấu hình app Mori và trang quản trị">
        {dirty && <button className="btn glass-btn" onClick={() => setS(d.settings)}>Huỷ thay đổi</button>}
        <button className="btn primary" disabled={!dirty} onClick={save}><Save size={16} /> Lưu</button>
      </PageHead>
      {err && <div className="glass card" style={{ color: 'var(--bad)' }}>{err}</div>}
      <div className="grid">
        <Card className="span-6">
          <CardHead title="Chung" />
          <Row label="Tên app">{txt('appName', 'Mori')}</Row>
          <Row label="Ngôn ngữ mặc định"><select className="field" value={String(s.defaultLang)} onChange={(e) => set('defaultLang', e.target.value)}><option value="vi">Tiếng Việt</option><option value="en">English</option></select></Row>
          <Row label="Cho phép đăng ký mới" hint="Tắt để tạm dừng đăng ký">{sw('signupOpen', 'Cho phép đăng ký')}</Row>
          <Row label="Chỉ đăng ký bằng lời mời">{sw('inviteOnly', 'Chỉ lời mời')}</Row>
          <Row label="Tuổi tối thiểu" hint="Theo chính sách cửa hàng ứng dụng">{numIn('minAge', 'tuổi', 13, 21)}</Row>
        </Card>
        <Card className="span-6" index={1}>
          <CardHead title="Ký ức" />
          <Row label="Ảnh tối đa mỗi ký ức">{numIn('maxPhotosPerMemory', 'ảnh', 1, 30)}</Row>
          <Row label="Độ dài video tối đa">{numIn('maxVideoSeconds', 'giây', 5, 300)}</Row>
          <Row label="Giới hạn ký ức gói miễn phí" hint="0 = không giới hạn">{numIn('freeMemoriesLimit', 'ký ức', 0, 100000)}</Row>
          <Row label="Giữ dữ liệu sau khi xoá tài khoản" hint="Rồi xoá hẳn">{numIn('dataRetentionDays', 'ngày', 0, 90)}</Row>
          <Row label="Báo cáo lỗi tự động" hint="Cần ghi vào chính sách quyền riêng tư trước khi bật">{sw('crashReports', 'Báo cáo lỗi')}</Row>
        </Card>
        <Card className="span-6" index={2}>
          <CardHead title="Bảo mật trang quản trị" />
          <Row label="Phiên đăng nhập tối đa">{numIn('sessionMinutes', 'phút', 5, 720)}</Row>
          <Row label="Bắt buộc xác minh 2 bước" hint="Áp dụng khi nối đăng nhập Google">{sw('require2fa', 'Bắt buộc 2 bước')}</Row>
          <Row label="Chỉ cho phép IP trong danh sách">{sw('ipAllowlist', 'Danh sách IP')}</Row>
          <div className="tiny" style={{ marginTop: 10 }}>Hiện tại: mã 6 số mới mỗi lần chạy, khoá 1 phút sau 5 lần nhập sai, phiên hết hạn sau 12 giờ.</div>
        </Card>
        <Card className="span-6" index={3}>
          <CardHead title="Đường dẫn pháp lý" sub="Phải bắt đầu bằng https://" />
          <Row label="Trang hỗ trợ">{txt('supportUrl', 'https://…')}</Row>
          <Row label="Chính sách quyền riêng tư">{txt('privacyUrl', 'https://…')}</Row>
          <Row label="Điều khoản sử dụng">{txt('termsUrl', 'https://…')}</Row>
        </Card>
      </div>
    </div>
  )
}
