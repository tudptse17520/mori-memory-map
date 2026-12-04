import { Megaphone, Rocket, Smartphone } from 'lucide-react'
import { useState } from 'react'
import { ago } from '../../api'
import type { PageProps } from '../../App'
import { saveControl, type ControlPatch } from '../../backend/live'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Loading, PageHead, Segmented, Switch, useUi } from '../../ui/kit'

import { MaintenancePanel } from './MaintenancePanel'

// The features the app lets the admin pause: Mori+ (AppControl.flagOf) and the others (CoreFeatureFlags).
export const FLAGS: { key: string; name: string; group: string }[] = [
  { key: 'world3d', name: 'Thế giới ký ức 3D', group: 'Bản đồ' }, { key: 'droneFlight', name: 'Bay qua ký ức', group: 'Bản đồ' },
  { key: 'trips', name: 'Chuyến đi tự động', group: 'Bản đồ' }, { key: 'artMap', name: 'Bản đồ nghệ thuật', group: 'Bản đồ' },
  { key: 'passport', name: 'Hộ chiếu', group: 'Bản đồ' }, { key: 'constellation', name: 'Chòm sao ký ức', group: 'Bản đồ' },
  { key: 'capsules', name: 'Hộp thời gian', group: 'Ký ức' }, { key: 'jar', name: 'Lọ đom đóm', group: 'Ký ức' },
  { key: 'liveLocation', name: 'Vị trí trực tiếp', group: 'Bạn bè' },
  { key: 'drops', name: 'Lời nhắn địa điểm', group: 'Bạn bè' }, { key: 'crossings', name: 'Dấu chân giao nhau', group: 'Bạn bè' },
  { key: 'duo', name: 'Bản đồ đôi', group: 'Bạn bè' }, { key: 'flames', name: 'Ngọn lửa chuỗi ngày', group: 'Niềm vui' },
  { key: 'look', name: 'Giao diện của bạn', group: 'Niềm vui' },
  { key: 'cameraStudio', name: 'Trang trí camera', group: 'Niềm vui' },
  // Not Mori+ (owner 2026-12-03: Admin follows every app feature): the keys match CoreFeatureFlags in the app.
  { key: 'groupChats', name: 'Chat nhóm', group: 'Bạn bè · mọi người' },
  { key: 'moriTap', name: 'Mori Tap (kết bạn NFC)', group: 'Bạn bè · mọi người' },
]
/** Switches that are not Mori+ (the Mori+ page counts only the others). */
export const CORE_FLAG_KEYS = ['groupChats', 'moriTap']
export const PLUS_FLAGS = FLAGS.filter((f) => !CORE_FLAG_KEYS.includes(f.key))
export const VERSIONS = [{ code: 0, label: 'Không bắt buộc' }, { code: 15, label: '0.15.0' }, { code: 16, label: '0.16.2' }, { code: 17, label: '0.17.0' }, { code: 18, label: '0.18.0' },
  { code: 54, label: '0.19.35' }, { code: 59, label: '0.19.40' }, { code: 61, label: '0.19.42' }, { code: 63, label: '0.19.44' }, { code: 64, label: '0.19.45' }, { code: 65, label: '0.19.46' }, { code: 66, label: '0.19.47' }, { code: 67, label: '0.19.48' }, { code: 68, label: '0.19.49' }, { code: 69, label: '0.19.50' }, { code: 70, label: '0.19.51' }, { code: 71, label: '0.19.52' }, { code: 72, label: '0.19.53' }, { code: 73, label: '0.19.54' }, { code: 74, label: '0.19.55' }, { code: 75, label: '0.19.56' }, { code: 76, label: '0.19.57' }, { code: 77, label: '0.19.58' }, { code: 78, label: '0.19.59' }, { code: 79, label: '0.19.60' }, { code: 80, label: '0.19.61' }, { code: 81, label: '0.19.62' }, { code: 82, label: '0.19.63' }, { code: 83, label: '0.19.64' }, { code: 84, label: '0.19.65' }, { code: 85, label: '0.19.66' }, { code: 86, label: '0.19.67' }]

export default function LiveControl(_: PageProps) {
  const live = useLiveState()
  const c = live.ready ? live.control : null
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [audience, setAudience] = useState<'all' | 'plus'>('all')
  const [busy, setBusy] = useState(false)
  const { toast, confirm } = useUi()
  if (!c) return <Loading />
  const save = async (next: ControlPatch, what: string, target: string, ok: string) => {
    setBusy(true)
    try { await saveControl(next, what, target); toast(ok); return true }
    catch (e) { toast('Không lưu được: ' + (e as Error).message); return false }
    finally { setBusy(false) }
  }
  const off = FLAGS.filter((f) => c.flags[f.key] === false).length
  return (
    <div className="page">
      <PageHead title="Điều khiển app" sub={`Mọi điện thoại đang mở Mori nhận thay đổi trong vài giây · ${c.updatedAt ? 'thay đổi lần cuối ' + ago(c.updatedAt) : 'chưa thay đổi lần nào'}`} />
      <div className="grid">
        <MaintenancePanel control={c} busy={busy} save={save} />
        <Card className="span-6" index={1}>
          <CardHead title={<><Rocket size={16} /> Buộc cập nhật</>} sub="Bản thấp hơn phải cập nhật trên Google Play trước khi dùng tiếp" />
          <div className="choices" role="radiogroup" aria-label="Bản thấp nhất được dùng">
            {VERSIONS.map((v) => (
              <button key={v.code} role="radio" aria-checked={c.minVersionCode === v.code} className={`btn ${c.minVersionCode === v.code ? 'primary' : 'glass-btn'}`} disabled={busy}
                onClick={async () => { if (v.code === c.minVersionCode) return
                  if (await confirm({ title: v.code ? `Buộc cập nhật lên ${v.label}?` : 'Bỏ buộc cập nhật?', text: v.code ? 'Ai đang dùng bản thấp hơn sẽ thấy màn "Cần cập nhật Mori".' : 'Mọi bản đều dùng được.', ok: 'Áp dụng', danger: v.code > 0 }))
                    save({ minVersionCode: v.code }, v.code ? `đã buộc cập nhật lên ${v.label}` : 'đã bỏ buộc cập nhật', 'app', 'Đã áp dụng') }}>{v.label}</button>
            ))}
          </div>
          <div className="tiny" style={{ marginTop: 10 }}>Hiện tại: {VERSIONS.find((v) => v.code === c.minVersionCode)?.label ?? `mã ${c.minVersionCode}`}. Chỉ chọn bản đã có trên Google Play.</div>
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title={<><Smartphone size={16} /> Tính năng</>} sub={`${FLAGS.length - off}/${FLAGS.length} đang mở · tắt một tính năng thì trong app hiện "Tạm dừng" và không mở được`} />
        <div className="grid" style={{ gap: 10 }}>
          {FLAGS.map((f) => {
            const on = c.flags[f.key] !== false
            return (
              <div key={f.key} className="span-4 glass between" style={{ padding: '12px 14px', borderRadius: 16 }}>
                <div><b style={{ fontSize: 13.5 }}>{f.name}</b><div className="tiny">{f.group}</div></div>
                <Switch on={on} disabled={busy} label={f.name} onChange={(v) => { void save({ flags: { [f.key]: v } }, v ? 'đã mở tính năng' : 'đã tạm dừng tính năng', f.key, v ? `Đã mở ${f.name}` : `Đã tạm dừng ${f.name}`) }} />
              </div>
            )
          })}
        </div>
      </Card>
      <div className="grid">
        <Card className="span-7">
          <CardHead title={<><Megaphone size={16} /> Thông báo trong app</>} sub="Một thẻ nổi ở đầu màn hình; người dùng đóng được, đóng rồi không hiện lại" />
          <div className="stack">
            <div><label className="lbl" htmlFor="at">Tiêu đề <span className="tiny">({title.length}/80)</span></label><input id="at" className="field" maxLength={80} value={title} onChange={(e) => setTitle(e.target.value)} /></div>
            <div><label className="lbl" htmlFor="ab">Nội dung <span className="tiny">({body.length}/300)</span></label><textarea id="ab" className="field" rows={3} maxLength={300} value={body} onChange={(e) => setBody(e.target.value)} /></div>
            <div className="between" style={{ flexWrap: 'wrap', gap: 10 }}>
              <Segmented id="aud" value={audience} onChange={setAudience} options={[{ id: 'all', label: 'Mọi người' }, { id: 'plus', label: 'Chỉ Mori+' }]} />
              <button className="btn primary" disabled={busy || !title.trim() || !body.trim()} onClick={async () => {
                if (!(await confirm({ title: 'Đăng thông báo?', text: `"${title.trim()}" sẽ hiện ngay trên app của ${audience === 'plus' ? 'người dùng Mori+' : 'mọi người'} đang mở Mori.`, ok: 'Đăng' }))) return
                const id = 'an' + Date.now().toString(36)
                if (await save({ announcement: { id, title: title.trim(), body: body.trim(), audience, active: true } }, 'đã đăng thông báo', title.trim(), 'Đã đăng thông báo')) {
                  setTitle(''); setBody('')
                }
              }}><Megaphone size={15} /> Đăng ngay</button>
            </div>
          </div>
        </Card>
        <Card className="span-5" index={1}>
          <CardHead title="Đang hiển thị" />
          {c.announcement?.active ? (
            <div className="stack">
              <div className="glass" style={{ padding: 14, borderRadius: 18 }}><b>{c.announcement.title}</b><div className="tiny" style={{ marginTop: 4 }}>{c.announcement.body}</div></div>
              <div className="tiny">Gửi tới: {c.announcement.audience === 'plus' ? 'người dùng Mori+' : 'mọi người'}</div>
              <button className="btn danger" disabled={busy} onClick={() => save({ announcement: { ...c.announcement!, active: false } }, 'đã gỡ thông báo', c.announcement!.title, 'Đã gỡ thông báo')}>Gỡ thông báo</button>
            </div>
          ) : <div className="tiny">Chưa có thông báo nào đang hiện.</div>}
        </Card>
      </div>
    </div>
  )
}
