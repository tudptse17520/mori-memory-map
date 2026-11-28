import { AnimatePresence, motion } from 'motion/react'
import { Check, Lock, RotateCcw, ShieldCheck, X } from 'lucide-react'
import { useState } from 'react'
import { ago, dateTime } from '../../api'
import type { PageProps } from '../../App'
import { decideReport } from '../../backend/live'
import { REASONS, type LiveReport } from '../../backend/liveMetrics'
import { Card, Empty, Loading, PageHead, Segmented, useUi } from '../../ui/kit'
import { LiveError, useLive } from './LiveOverview'

const COVERS = ['linear-gradient(135deg,#2546d6,#39d0bf)', 'linear-gradient(135deg,#7c5cf0,#ef6f5c)', 'linear-gradient(135deg,#12a594,#e2a63b)', 'linear-gradient(135deg,#0b2233,#5aa7e8)']

export default function LiveModeration({ go }: PageProps) {
  const [d, , err] = useLive()
  const [tab, setTab] = useState<LiveReport['status']>('open')
  const { toast } = useUi()
  if (err) return <div className="page"><LiveError err={err} /></div>
  if (!d) return <Loading />
  const name = (uid: string) => d.users.find((u) => u.uid === uid)?.name ?? 'Người dùng ' + uid.slice(0, 6)
  const list = d.reports.filter((r) => r.status === tab)
  const n = (s: string) => d.reports.filter((r) => r.status === s).length
  const set = async (r: LiveReport, status: LiveReport['status']) => {
    try { await decideReport(r.id, status); toast(status === 'resolved' ? 'Đã xử lý' : status === 'dismissed' ? 'Đã bỏ qua' : 'Đã mở lại') } catch (e) { toast('Không lưu được: ' + (e as Error).message) }
  }
  return (
    <div className="page">
      <PageHead title="Kiểm duyệt" sub="Báo cáo thật người dùng gửi từ app. Nội dung bị báo cáo không được mở ở đây." />
      <Card className="span-12">
        <Segmented id="lm" value={tab} onChange={setTab} options={[{ id: 'open', label: 'Chờ xử lý', n: n('open') }, { id: 'resolved', label: 'Đã xử lý', n: n('resolved') }, { id: 'dismissed', label: 'Đã bỏ qua', n: n('dismissed') }]} />
      </Card>
      <div className="grid">
        <AnimatePresence mode="popLayout">
          {list.map((r, i) => (
            <motion.section key={r.id} layout className="glass card span-3" style={{ padding: 12 }} initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, x: 40 }} transition={{ type: 'spring', stiffness: 300, damping: 28, delay: Math.min(i, 10) * 0.03 }}>
              <div className="shot" style={{ background: COVERS[i % COVERS.length] }}>
                <div className="veil" />
                <div className="lock"><Lock size={20} />{r.shareId ? 'Ký ức được chia sẻ' : 'Hồ sơ'}<span style={{ opacity: 0.8, fontWeight: 500 }}>Riêng tư · không mở</span></div>
              </div>
              <div style={{ padding: '12px 4px 4px' }}>
                <div className="between"><b style={{ fontSize: 15 }}>{REASONS[r.reason] ?? r.reason}</b><span className="tiny">{ago(r.createdAt)}</span></div>
                <div className="tiny" style={{ marginTop: 6, lineHeight: 1.6 }}>
                  Người báo cáo: <button className="btn sm ghost" style={{ height: 'auto', padding: 0 }} onClick={() => go('users', r.reporterUid)}>{name(r.reporterUid)}</button><br />
                  Bị báo cáo: <button className="btn sm ghost" style={{ height: 'auto', padding: 0 }} onClick={() => go('users', r.targetUid)}>{name(r.targetUid)}</button>
                  {r.handledAt && <><br />Quyết định {dateTime(r.handledAt)}</>}
                </div>
                <div className="row" style={{ marginTop: 12, gap: 6 }}>
                  {r.status === 'open' ? (<>
                    <button className="btn sm glass-btn" style={{ flex: 1 }} onClick={() => set(r, 'dismissed')}><X size={14} /> Bỏ qua</button>
                    <button className="btn sm primary" style={{ flex: 1 }} onClick={() => set(r, 'resolved')}><Check size={14} /> Xử lý</button>
                  </>) : <button className="btn sm glass-btn" style={{ flex: 1 }} onClick={() => set(r, 'open')}><RotateCcw size={14} /> Mở lại</button>}
                </div>
              </div>
            </motion.section>
          ))}
        </AnimatePresence>
      </div>
      {!list.length && <Card className="span-12"><Empty><ShieldCheck size={28} />Không có báo cáo nào ở đây.</Empty></Card>}
    </div>
  )
}
