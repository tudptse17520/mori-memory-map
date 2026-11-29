import { motion } from 'motion/react'
import { Construction, Rocket, ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { ago, api, date, dec, pct, useData } from '../api'
import type { PageProps } from '../App'
import type { Release, Share } from '../types'
import { Card, CardHead, Donut, CHART, Info, Loading, PageHead, Switch, useUi } from '../ui/kit'

type Data = { releases: Release[]; minVersion: string; maintenance: boolean; versions: Share[] }

export default function Releases(_: PageProps) {
  const [d, reload] = useData<Data>('/api/releases')
  const [minV, setMinV] = useState<string | null>(null)
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const post = async (body: unknown, msg: string) => { await api('/api/releases', { body }); reload(); toast(msg) }
  const base = d.versions.reduce((s, v) => s + v.count, 0)
  const below = (v: string) => d.versions.filter((x) => cmp(x.name, v) < 0).reduce((s, x) => s + x.count, 0)
  const valid = minV !== null && /^\d+\.\d+\.\d+$/.test(minV)
  return (
    <div className="page">
      <PageHead title="Phát hành" sub="Các bản app, tỉ lệ người dùng mỗi bản, buộc cập nhật và bảo trì" />
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Các bản phát hành" sub="Mới nhất ở trên" />
          <div style={{ position: 'relative', paddingLeft: 22 }}>
            <div style={{ position: 'absolute', left: 7, top: 8, bottom: 8, width: 2, background: 'var(--line)' }} />
            {d.releases.slice().sort((a, b) => b.code - a.code).map((r, i) => (
              <motion.div key={r.version} initial={{ opacity: 0, x: -10 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: i * 0.06 }} style={{ position: 'relative', padding: '4px 0 18px' }}>
                <span style={{ position: 'absolute', left: -21, top: 8, width: 14, height: 14, borderRadius: 7, background: r.status === 'planned' ? 'var(--track)' : 'var(--gold-grad)', boxShadow: '0 0 0 4px var(--glass-strong)' }} />
                <div className="between" style={{ flexWrap: 'wrap' }}>
                  <div><b style={{ fontFamily: 'var(--display)', fontSize: 17 }}>Mori {r.version}</b> <span className="tiny">mã {r.code}</span>
                    <div className="tiny">{r.status === 'planned' ? `Dự kiến ${date(r.at)} (${ago(r.at)})` : `Phát hành ${date(r.at)} · ${ago(r.at)}`}</div></div>
                  <span className={`badge ${r.status === 'planned' ? 'muted' : r.status === 'rolling' ? 'warn' : 'ok'}`}>{r.status === 'planned' ? 'Đang chuẩn bị' : r.status === 'rolling' ? 'Đang phát hành dần' : 'Đã phát hành'}</span>
                </div>
                <div style={{ fontSize: 13, margin: '6px 0' }}>{r.note}</div>
                <div className="row" style={{ flexWrap: 'wrap', gap: 14, fontSize: 12.5 }}>
                  {r.crashFree != null && <span className="row" style={{ gap: 4 }}><ShieldCheck size={13} /> Không lỗi <b className="num">{dec(r.crashFree, 2)}%</b></span>}
                  {r.anr != null && <span>ANR <b className="num">{dec(r.anr, 2)}%</b> <Info text="ANR: tỉ lệ phiên app bị treo không phản hồi quá 5 giây. Google Play cảnh báo khi vượt 0,47%." /></span>}
                  <span className="row" style={{ gap: 8, flex: '1 1 220px' }}>Phát hành
                    <input type="range" min={0} max={100} step={5} defaultValue={r.rollout} aria-label={`Tỉ lệ phát hành ${r.version}`}
                      onPointerUp={(e) => post({ version: r.version, rollout: Number((e.target as HTMLInputElement).value) }, `Đã đặt ${r.version}`)}
                      onKeyUp={(e) => post({ version: r.version, rollout: Number((e.target as HTMLInputElement).value) }, `Đã đặt ${r.version}`)} />
                    <b className="num">{r.rollout}%</b></span>
                </div>
              </motion.div>
            ))}
          </div>
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Bản đang dùng" sub="Người dùng tháng theo phiên bản" />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 12 }}>
            <Donut data={d.versions.map((v, i) => ({ name: v.name, value: v.count, color: CHART[i] }))} center={<div><b className="num" style={{ fontSize: 20 }}>{pct(d.versions[0]?.share ?? 0, 0)}</b><div className="tiny">{d.versions[0]?.name}</div></div>} />
            {d.versions.map((v, i) => <div key={v.name} className="between" style={{ width: '100%', fontSize: 13 }}><span><i style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 3, background: CHART[i], marginRight: 8 }} />{v.name}</span><span className="num"><b>{v.count}</b> · {pct(v.share)}</span></div>)}
          </div>
        </Card>
      </div>
      <div className="grid">
        <Card className="span-6">
          <CardHead title={<><Rocket size={16} /> Buộc cập nhật</>} sub="Bản thấp hơn sẽ được yêu cầu cập nhật trước khi dùng tiếp" />
          <div className="row">
            <input className="field" value={minV ?? d.minVersion} onChange={(e) => setMinV(e.target.value.trim())} aria-label="Phiên bản tối thiểu" />
            <button className="btn primary" disabled={!valid || minV === d.minVersion} onClick={async () => {
              const n = below(minV!)
              if (await confirm({ title: `Buộc cập nhật lên ${minV}?`, text: `${n} người dùng tháng (${pct(n / Math.max(1, base))}) đang dùng bản thấp hơn và sẽ phải cập nhật.`, ok: 'Áp dụng', danger: n > 0 })) post({ minVersion: minV }, 'Đã đổi phiên bản tối thiểu').then(() => setMinV(null))
            }}>Áp dụng</button>
          </div>
          <div className="tiny" style={{ marginTop: 8 }}>Hiện tại: {d.minVersion}. {valid ? `${below(minV!)} người sẽ bị yêu cầu cập nhật.` : minV ? 'Định dạng: số.số.số (VD 0.16.2)' : ''}</div>
        </Card>
        <Card className="span-6" index={1}>
          <CardHead title={<><Construction size={16} /> Chế độ bảo trì</>} sub="Người dùng thấy thông báo bảo trì; ký ức trên máy vẫn còn" />
          <div className="between">
            <div><b>{d.maintenance ? 'Đang bảo trì' : 'App hoạt động bình thường'}</b><div className="tiny">Đồng hồ Mori Admin cũng bật tắt được mục này.</div></div>
            <Switch on={d.maintenance} label="Chế độ bảo trì" onChange={async (v) => { if (await confirm({ title: v ? 'Bật bảo trì?' : 'Tắt bảo trì?', text: v ? 'Mọi người sẽ thấy thông báo bảo trì khi mở Mori.' : 'Mori sẽ mở lại bình thường cho mọi người.', ok: v ? 'Bật' : 'Tắt', danger: v })) post({ maintenance: v }, v ? 'Đã bật bảo trì' : 'Đã tắt bảo trì') }} />
          </div>
        </Card>
      </div>
    </div>
  )
}

function cmp(a: string, b: string) {
  const x = a.split('.').map(Number), y = b.split('.').map(Number)
  for (let i = 0; i < 3; i++) if ((x[i] ?? 0) !== (y[i] ?? 0)) return (x[i] ?? 0) - (y[i] ?? 0)
  return 0
}
