import { AnimatePresence, motion } from 'motion/react'
import { Check, Clock, EyeOff, Lock, RotateCcw, ShieldAlert, ShieldCheck, X } from 'lucide-react'
import { useState } from 'react'
import { ago, api, dec, useData } from '../api'
import type { PageProps } from '../App'
import type { Defs, Report } from '../types'
import { Card, CardHead, Empty, Kpi, Loading, PageHead, Segmented, useUi } from '../ui/kit'

const SEV = { high: ['bad', 'Nghiêm trọng'], medium: ['warn', 'Vừa'], low: ['muted', 'Nhẹ'] } as const
// A soft abstract cover per report instead of the reported picture, which the admin never opens.
const COVERS = ['linear-gradient(135deg,#2546d6,#39d0bf)', 'linear-gradient(135deg,#7c5cf0,#ef6f5c)', 'linear-gradient(135deg,#12a594,#e2a63b)',
  'linear-gradient(135deg,#0b2233,#5aa7e8)', 'linear-gradient(135deg,#ef6f5c,#f2c463)', 'linear-gradient(135deg,#164a5c,#a58bff)']

export default function Moderation({ go }: PageProps) {
  const [d, reload] = useData<{ reports: Report[]; avgResolutionH: number; definitions: Defs }>('/api/reports')
  const [tab, setTab] = useState<'open' | 'resolved' | 'dismissed'>('open')
  const [sev, setSev] = useState<'all' | 'high' | 'medium' | 'low'>('all')
  const [picked, setPicked] = useState<string[]>([])
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const list = d.reports.filter((r) => r.status === tab && (sev === 'all' || r.severity === sev))
  const n = (s: string) => d.reports.filter((r) => r.status === s).length
  const set = async (r: Report, status: Report['status'], disableUser = false) => {
    await api(`/api/reports/${r.id}`, { body: { status, disableUser } }); reload()
    toast(status === 'resolved' ? (disableUser ? 'Đã xử lý và khoá tài khoản' : 'Đã xử lý') : status === 'dismissed' ? 'Đã bỏ qua' : 'Đã mở lại')
  }
  const bulk = async (status: 'resolved' | 'dismissed') => {
    if (!(await confirm({ title: `${status === 'resolved' ? 'Xử lý' : 'Bỏ qua'} ${picked.length} báo cáo?`, ok: 'Đồng ý' }))) return
    await api('/api/reports/bulk', { body: { ids: picked, status } }); setPicked([]); reload(); toast(`Đã cập nhật ${picked.length} báo cáo`)
  }
  const highOpen = d.reports.filter((r) => r.status === 'open' && r.severity === 'high').length
  return (
    <div className="page">
      <PageHead title="Kiểm duyệt" sub="Mỗi báo cáo được xem xét trước khi xử lý. Ảnh và ký ức riêng tư không được mở ở đây.">
        {tab === 'open' && list.length > 0 && <button className="btn glass-btn" onClick={() => setPicked(picked.length === list.length ? [] : list.map((r) => r.id))}>{picked.length === list.length ? 'Bỏ chọn' : 'Chọn tất cả'}</button>}
        {picked.length > 0 && <>
          <button className="btn glass-btn" onClick={() => bulk('dismissed')}><X size={15} /> Bỏ qua {picked.length}</button>
          <button className="btn primary" onClick={() => bulk('resolved')}><Check size={15} /> Xử lý {picked.length}</button>
        </>}
      </PageHead>
      <div className="grid">
        <Kpi index={0} icon={<ShieldAlert size={18} />} label="Đang chờ" value={n('open')} hint={`${highOpen} nghiêm trọng`} />
        <Kpi index={1} icon={<Clock size={18} />} label="Thời gian xử lý TB" def={d.definitions.resolution} value={Math.round(d.avgResolutionH * 10) / 10} format={(x) => `${dec(x)} giờ`} hint="Từ lúc nhận tới lúc quyết định" />
        <Kpi index={2} icon={<ShieldCheck size={18} />} label="Đã xử lý" value={n('resolved')} hint={`${dec((n('resolved') / Math.max(1, n('resolved') + n('dismissed'))) * 100, 0)}% số đã quyết định`} />
        <Kpi index={3} icon={<EyeOff size={18} />} label="Đã bỏ qua" value={n('dismissed')} hint="Không vi phạm" />
      </div>
      <Card className="span-12">
        <div className="between" style={{ flexWrap: 'wrap', gap: 12 }}>
          <Segmented id="mod" value={tab} onChange={(v) => { setTab(v); setPicked([]) }} options={[{ id: 'open', label: 'Chờ xử lý', n: n('open') }, { id: 'resolved', label: 'Đã xử lý', n: n('resolved') }, { id: 'dismissed', label: 'Đã bỏ qua', n: n('dismissed') }]} />
          <Segmented id="sev" value={sev} onChange={setSev} options={[{ id: 'all', label: 'Mọi mức' }, { id: 'high', label: 'Nghiêm trọng' }, { id: 'medium', label: 'Vừa' }, { id: 'low', label: 'Nhẹ' }]} />
        </div>
      </Card>
      <div className="grid">
        <AnimatePresence mode="popLayout">
          {list.map((r, i) => {
            const on = picked.includes(r.id)
            return (
              <motion.section key={r.id} layout className="glass card span-3" style={{ padding: 12, outline: on ? '2px solid var(--sapphire)' : undefined }}
                initial={{ opacity: 0, y: 14, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, scale: 0.94, x: 40 }}
                transition={{ type: 'spring', stiffness: 300, damping: 28, delay: Math.min(i, 10) * 0.03 }}>
                <div className="shot" style={{ background: COVERS[Number(r.id.slice(2)) % COVERS.length] }}>
                  <div className="veil" />
                  <span className={`badge ${SEV[r.severity][0]} corner`} style={{ background: 'rgba(255,255,255,.9)' }}><span className="dot" />{SEV[r.severity][1]}</span>
                  {r.status === 'open' && <input type="checkbox" className="sel-box" checked={on} aria-label={`Chọn ${r.id}`} onChange={() => setPicked(on ? picked.filter((x) => x !== r.id) : [...picked, r.id])} />}
                  <div className="lock"><Lock size={20} />{r.kind}<span style={{ opacity: 0.8, fontWeight: 500 }}>Riêng tư · không mở</span></div>
                </div>
                <div style={{ padding: '12px 4px 4px' }}>
                  <div className="between"><b style={{ fontSize: 15 }}>{r.reason}</b><span className="tiny">{ago(r.at)}</span></div>
                  <div className="tiny" style={{ marginTop: 6, lineHeight: 1.6 }}>
                    Người báo cáo: <button className="btn sm ghost" style={{ height: 'auto', padding: 0 }} onClick={() => go('users', r.from)}>{r.fromName}</button><br />
                    Bị báo cáo: <button className="btn sm ghost" style={{ height: 'auto', padding: 0 }} onClick={() => go('users', r.about)}>{r.aboutName}</button>
                    {r.aboutReports && r.aboutReports > 1 ? <span className="badge warn" style={{ marginLeft: 6 }}>{r.aboutReports} lần</span> : null}
                  </div>
                  <div className="row" style={{ marginTop: 12, gap: 6 }}>
                    {r.status === 'open' ? (
                      <>
                        <button className="btn sm glass-btn" style={{ flex: 1 }} onClick={() => set(r, 'dismissed')}><X size={14} /> Bỏ qua</button>
                        <button className="btn sm primary" style={{ flex: 1 }} onClick={() => set(r, 'resolved')}><Check size={14} /> Xử lý</button>
                      </>
                    ) : (
                      <button className="btn sm glass-btn" style={{ flex: 1 }} onClick={() => set(r, 'open')}><RotateCcw size={14} /> Mở lại</button>
                    )}
                  </div>
                  {r.status === 'open' && r.severity !== 'low' && (
                    <button className="btn sm danger" style={{ width: '100%', marginTop: 6 }}
                      onClick={async () => { if (await confirm({ title: `Xử lý và khoá ${r.aboutName}?`, text: 'Báo cáo được đánh dấu đã xử lý và tài khoản bị báo cáo bị khoá.', ok: 'Xử lý và khoá', danger: true })) set(r, 'resolved', true) }}>
                      <Lock size={14} /> Xử lý và khoá tài khoản
                    </button>
                  )}
                </div>
              </motion.section>
            )
          })}
        </AnimatePresence>
      </div>
      {list.length === 0 && <Card className="span-12"><Empty><ShieldCheck size={28} />Không còn báo cáo nào ở đây.</Empty></Card>}
      <Card className="span-12"><CardHead title="Quy tắc kiểm duyệt" /><div className="tiny" style={{ lineHeight: 1.7 }}>
        Nghiêm trọng (bạo lực, giả mạo, lộ thông tin cá nhân): xử lý trong 24 giờ, cân nhắc khoá tài khoản. Vừa (quấy rối, nội dung không phù hợp): trong 48 giờ. Nhẹ (spam): trong 72 giờ.
        Mọi quyết định được ghi vào Nhật ký. Người bị báo cáo nhiều lần được đánh dấu để xem lại.
      </div></Card>
    </div>
  )
}
