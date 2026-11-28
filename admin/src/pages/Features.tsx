import { motion } from 'motion/react'
import { FlaskConical, Pause, Play, Trophy } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { api, date, dec, num, pct, useData } from '../api'
import type { PageProps } from '../App'
import { Card, CardHead, Info, PageHead, Loading, Segmented, Switch, useUi } from '../ui/kit'

type Flag = { key: string; name: string; on: boolean; rollout: number; plusOnly: boolean; desc: string }
type Exp = { key: string; name: string; status: 'running' | 'paused' | 'done'; started: number; metric: string; variants: { name: string; users: number; conversions: number }[]; winner?: number }

/** Two-proportion z-test, two-sided: is B's rate different from A's? */
export function zTest(a: { users: number; conversions: number }, b: { users: number; conversions: number }) {
  const p1 = a.conversions / a.users, p2 = b.conversions / b.users
  const p = (a.conversions + b.conversions) / (a.users + b.users)
  const se = Math.sqrt(p * (1 - p) * (1 / a.users + 1 / b.users))
  const z = se ? (p2 - p1) / se : 0
  const phi = (x: number) => 0.5 * (1 + erf(x / Math.SQRT2))
  return { p1, p2, z, pValue: 2 * (1 - phi(Math.abs(z))), uplift: p1 ? (p2 - p1) / p1 : 0 }
}
function erf(x: number) {
  // Abramowitz and Stegun 7.1.26, error below 1.5e-7.
  const s = Math.sign(x); x = Math.abs(x)
  const t = 1 / (1 + 0.3275911 * x)
  const y = 1 - ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x)
  return s * y
}

function Rollout({ flag, onCommit }: { flag: Flag; onCommit: (v: number) => void }) {
  const [v, setV] = useState(flag.rollout)
  const moving = useRef(false)
  useEffect(() => { if (!moving.current) setV(flag.rollout) }, [flag.rollout])
  const commit = () => { if (!moving.current) return; moving.current = false; if (v !== flag.rollout) onCommit(v) }
  return (
    <div className="row" style={{ flex: '1 1 160px' }}>
      <input type="range" min={0} max={100} step={5} value={v} disabled={!flag.on} aria-label={`Tỉ lệ phát hành ${flag.name}`}
        onChange={(e) => { moving.current = true; setV(Number(e.target.value)) }} onPointerUp={commit} onKeyUp={commit} onBlur={commit} />
      <b className="num" style={{ width: 44, textAlign: 'right', fontSize: 13 }}>{v}%</b>
    </div>
  )
}

export default function Features(_: PageProps) {
  const [d, reload] = useData<{ flags: Flag[]; experiments: Exp[] }>('/api/flags')
  const [filter, setFilter] = useState<'all' | 'plus' | 'free' | 'off'>('all')
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const flag = async (key: string, body: Partial<Flag>, msg: string) => { await api('/api/flags', { body: { key, ...body } }); reload(); toast(msg) }
  const exp = async (key: string, body: unknown, msg: string) => { await api(`/api/experiments/${key}`, { body }); reload(); toast(msg) }
  const flags = d.flags.filter((f) => filter === 'all' || (filter === 'plus' ? f.plusOnly : filter === 'free' ? !f.plusOnly : !f.on))
  return (
    <div className="page">
      <PageHead title="Tính năng & thử nghiệm" sub="Bật tắt tính năng, phát hành dần theo tỉ lệ người dùng, và thử nghiệm A/B" />
      <Card className="span-12">
        <CardHead title="Cờ tính năng" sub={`${d.flags.filter((f) => f.on).length}/${d.flags.length} đang bật · tỉ lệ = phần người dùng đủ điều kiện được nhận`}>
          <Segmented id="ff" value={filter} onChange={setFilter} options={[{ id: 'all', label: 'Tất cả', n: d.flags.length }, { id: 'plus', label: 'Mori+', n: d.flags.filter((f) => f.plusOnly).length }, { id: 'free', label: 'Miễn phí', n: d.flags.filter((f) => !f.plusOnly).length }, { id: 'off', label: 'Đang tắt', n: d.flags.filter((f) => !f.on).length }]} />
        </CardHead>
        <div className="grid" style={{ gap: 12 }}>
          {flags.map((f, i) => (
            <motion.div key={f.key} className="span-6 glass" style={{ padding: 16, borderRadius: 20 }} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: i * 0.03 }}>
              <div className="between">
                <div style={{ minWidth: 0 }}><b style={{ fontSize: 14 }}>{f.name}</b> {f.plusOnly && <span className="badge plus" style={{ marginLeft: 4 }}>Mori+</span>}<div className="tiny">{f.desc}</div><div className="tiny num" style={{ opacity: 0.7 }}>{f.key}</div></div>
                <Switch on={f.on} label={f.name} onChange={async (v) => { if (v || await confirm({ title: `Tắt "${f.name}"?`, text: 'Tính năng sẽ ẩn với mọi người ở lần mở app tiếp theo.', ok: 'Tắt', danger: true })) flag(f.key, { on: v }, v ? 'Đã bật' : 'Đã tắt') }} />
              </div>
              <div className="row" style={{ marginTop: 12 }}><span className="tiny" style={{ width: 60 }}>Phát hành</span><Rollout flag={f} onCommit={(v) => flag(f.key, { rollout: v }, `Đã đặt ${v}%`)} /></div>
            </motion.div>
          ))}
        </div>
      </Card>
      <div className="grid">
        {d.experiments.map((e, i) => {
          const [a, b] = e.variants
          const t = zTest(a, b)
          const sig = t.pValue < 0.05
          return (
            <Card key={e.key} className="span-4" index={i}>
              <CardHead title={<><FlaskConical size={16} /> {e.name}</>} sub={`Đo: ${e.metric} · từ ${date(e.started)}`}>
                <span className={`badge ${e.status === 'running' ? 'ok' : e.status === 'paused' ? 'warn' : 'muted'}`}>{e.status === 'running' ? 'Đang chạy' : e.status === 'paused' ? 'Tạm dừng' : 'Đã xong'}</span>
              </CardHead>
              {e.variants.map((v, k) => {
                const rate = v.conversions / v.users
                return (
                  <div key={v.name} style={{ padding: '8px 0' }}>
                    <div className="between" style={{ fontSize: 13 }}><span>{v.name} {e.winner === k && <Trophy size={13} color="var(--gold)" />}</span><span className="num"><b>{pct(rate)}</b> <span className="tiny">{num(v.conversions)}/{num(v.users)}</span></span></div>
                    <div style={{ height: 10, borderRadius: 5, background: 'var(--track)', marginTop: 6, overflow: 'hidden' }}>
                      <motion.div style={{ height: '100%', borderRadius: 5, background: k ? 'linear-gradient(90deg, var(--c2), var(--c1))' : 'var(--ink3)' }} initial={{ width: 0 }} animate={{ width: `${rate * 100}%` }} transition={{ duration: 0.9 }} />
                    </div>
                  </div>
                )
              })}
              <div className="glass" style={{ padding: 12, borderRadius: 14, marginTop: 10, fontSize: 12.5 }}>
                <div className="between"><span>B so với A</span><b className="num" style={{ color: t.uplift >= 0 ? 'var(--good)' : 'var(--bad)' }}>{t.uplift >= 0 ? '+' : ''}{pct(t.uplift)}</b></div>
                <div className="between"><span className="row" style={{ gap: 4 }}>Giá trị p <Info text="Kiểm định z hai tỉ lệ, hai phía. p < 0,05 nghĩa là chênh lệch khó do may rủi (tin cậy 95%)." /></span><b className="num">{dec(t.pValue, 3)}</b></div>
                <div style={{ marginTop: 6 }}>{sig ? <span className="badge ok">Có ý nghĩa thống kê (95%)</span> : <span className="badge warn">Chưa đủ chắc chắn, cần thêm người</span>}</div>
              </div>
              <div className="row" style={{ marginTop: 12, flexWrap: 'wrap' }}>
                {e.status === 'running' && <button className="btn sm glass-btn" onClick={() => exp(e.key, { status: 'paused' }, 'Đã tạm dừng')}><Pause size={13} /> Tạm dừng</button>}
                {e.status === 'paused' && <button className="btn sm glass-btn" onClick={() => exp(e.key, { status: 'running' }, 'Đã chạy lại')}><Play size={13} /> Chạy lại</button>}
                {e.status !== 'done' && <button className="btn sm primary" onClick={async () => { const w = t.p2 >= t.p1 ? 1 : 0; if (await confirm({ title: `Chọn "${e.variants[w].name}" thắng?`, text: sig ? 'Kết quả có ý nghĩa thống kê.' : 'Lưu ý: kết quả chưa đủ chắc chắn.', ok: 'Chọn' })) exp(e.key, { winner: w }, 'Đã chọn phương án thắng') }}><Trophy size={13} /> Chọn bên tốt hơn</button>}
              </div>
            </Card>
          )
        })}
      </div>
    </div>
  )
}
