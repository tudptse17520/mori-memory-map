import { motion } from 'motion/react'
import { ArrowUpRight, CalendarDays, Crown, HeartPulse, ImagePlus, Megaphone, ShieldAlert, Sparkles, UserPlus, Users, Wallet } from 'lucide-react'
import { useMemo, useState } from 'react'
import { ago, dec, num, pct, useData, vnd, vndShort, weekday } from '../api'
import type { PageProps } from '../App'
import type { Audit, Day, Defs, Health, Kpis, Province, Release, Task, User } from '../types'
import { Trend } from '../ui/charts'
import { Avatar, BarList, Calendar, Capsules, Card, CardHead, Donut, Info, keyOf, Kpi, Loading, RANGES, Ring, Segmented } from '../ui/kit'

type Data = {
  range: number; kpi: Kpis; definitions: Defs; counts: Record<string, number>; series: Day[]; goal: { label: string; value: number; target: number }
  newest: User[]; online: { count: number; people: { id: string; name: string; plus: boolean }[] }
  funnel: { step: string; value: number }[]; retention: { day: number; value: number; base: number }[]; provinces: Province[]
  activity: Audit[]; releases: Release[]; tasks: Task[]; health: Health
  plus: { byPlan: { plan: string; count: number; mrr: number; price: number }[]; trials: number; badgeShown: number; trialConversion: number }
}

function greeting() {
  const h = new Date().getHours()
  return h < 11 ? 'Chào buổi sáng' : h < 13 ? 'Chào buổi trưa' : h < 18 ? 'Chào buổi chiều' : 'Chào buổi tối'
}

export default function Overview({ go }: PageProps) {
  const [range, setRange] = useState(30)
  const [d] = useData<Data>(`/api/overview?range=${range}`)
  const [picked, setPicked] = useState<string | undefined>()
  const marks = useMemo(() => {
    const m: Record<string, string[]> = {}
    const add = (t: number, c: string) => { const k = keyOf(new Date(t)); (m[k] ??= []).push(c) }
    d?.releases.forEach((r) => add(r.at, 'var(--c3)'))
    d?.tasks.filter((t) => !t.done).forEach((t) => add(t.due, 'var(--c1)'))
    d?.health.incidents.forEach((x) => add(x.at, 'var(--bad)'))
    return m
  }, [d])
  if (!d) return <Loading />
  const k = d.kpi, def = d.definitions
  const spark = (key: keyof Day) => d.series.slice(-14).map((x) => x[key] as number)
  const dayItems = picked ? [
    ...d.releases.filter((r) => keyOf(new Date(r.at)) === picked).map((r) => `Phát hành ${r.version}: ${r.note}`),
    ...d.tasks.filter((t) => keyOf(new Date(t.due)) === picked).map((t) => `Việc: ${t.title}`),
    ...d.health.incidents.filter((x) => keyOf(new Date(x.at)) === picked).map((x) => `Sự cố: ${x.title} (${x.minutes} phút)`),
  ] : []
  const openTasks = d.tasks.filter((t) => !t.done)
  const maxFunnel = d.funnel[0].value

  return (
    <div className="page">
      <div className="grid">
        <Card className="span-8 hero">
          <div style={{ position: 'relative', zIndex: 1, display: 'grid', gap: 18 }}>
            <div className="between" style={{ alignItems: 'flex-start', gap: 20 }}>
              <div style={{ minWidth: 0 }}>
                <span className="badge" style={{ background: 'rgba(255,255,255,.14)', color: '#fff' }}><Sparkles size={13} /> {greeting()}, chủ sở hữu</span>
                <h2 style={{ marginTop: 14 }}>Mori đang có <em>{k.activeUsers.value} người</em> hoạt động</h2>
                <p>{weekday(Date.now())}. Trong {range} ngày qua: {num(k.signups.value ?? 0)} người mới, {num(k.memories.value ?? 0)} ký ức được lưu, MRR {vnd(k.mrr.value ?? 0)}.</p>
              </div>
              <div style={{ textAlign: 'right', flex: 'none' }} className="hide-sm">
                <div className="row" style={{ justifyContent: 'flex-end' }}>
                  <span className="stackav">{d.online.people.slice(0, 5).map((p) => <Avatar key={p.id} name={p.name} gold={p.plus} />)}</span>
                </div>
                <div className="tiny" style={{ marginTop: 8 }}><span className="pulse" style={{ display: 'inline-block', marginRight: 6 }} />{d.online.count} người đang online</div>
              </div>
            </div>
            <div className="hero-stats">
              <div><b className="num">{k.dauToday.value}</b><span>người mở app hôm nay</span></div>
              <div><b className="num">{d.series.at(-1)?.memories ?? 0}</b><span>ký ức lưu hôm nay</span></div>
              <div><b className="num">{d.series.at(-1)?.signups ?? 0}</b><span>người đăng ký hôm nay</span></div>
              <div><b className="num">{k.subscribers.value}</b><span>gói Mori+ đang chạy</span></div>
            </div>
            <div className="row" style={{ flexWrap: 'wrap', gap: 10 }}>
              <button className="btn primary" onClick={() => go('moderation')}><ShieldAlert size={16} /> {d.counts.reports} báo cáo chờ</button>
              <button className="btn glass-btn" onClick={() => go('support')}>{d.counts.tickets} phiếu hỗ trợ mới</button>
              <button className="btn glass-btn" onClick={() => go('announcements')}><Megaphone size={16} /> Soạn thông báo</button>
            </div>
          </div>
        </Card>
        <Card className="span-4" index={1}>
          <Calendar marks={marks} selected={picked} onSelect={(x) => setPicked(x === picked ? undefined : x)} />
          <div className="legend" style={{ marginTop: 10 }}>
            <span><i style={{ background: 'var(--c3)' }} />Phát hành</span><span><i style={{ background: 'var(--c1)' }} />Việc</span><span><i style={{ background: 'var(--bad)' }} />Sự cố</span>
          </div>
          {picked && (
            <div style={{ marginTop: 10, fontSize: 12.5 }}>
              {dayItems.length ? dayItems.map((x, i) => <div key={i} className="list-item">{x}</div>) : <div className="tiny">Không có sự kiện ngày này.</div>}
            </div>
          )}
        </Card>
      </div>

      <div className="between" style={{ flexWrap: 'wrap' }}>
        <div className="sample-note"><CalendarDays size={14} /> So sánh với {range} ngày liền trước. Rê chuột lên ⓘ để xem cách tính.</div>
        <Segmented id="ov-range" value={range} onChange={setRange} options={RANGES} />
      </div>

      <div className="grid">
        <Kpi index={0} icon={<Users size={18} />} label="Người hoạt động" def={def.activeUsers} value={k.activeUsers.value} delta={k.activeUsers.change} hint={`DAU hôm nay ${k.dauToday.value} · TB ${dec(k.avgDau.value ?? 0)}/ngày`} spark={spark('dau')} onClick={() => go('analytics')} />
        <Kpi index={1} icon={<UserPlus size={18} />} label="Đăng ký mới" def={def.signups} value={k.signups.value} delta={k.signups.change} hint={`Tổng ${num(k.users.value ?? 0)} tài khoản`} spark={spark('signups')} onClick={() => go('users')} />
        <Kpi index={2} icon={<ImagePlus size={18} />} label="Ký ức mới" def={def.memories} value={k.memories.value} delta={k.memories.change} hint={`${dec((k.memories.value ?? 0) / range)} ký ức/ngày`} spark={spark('memories')} onClick={() => go('content')} />
        <Kpi index={3} gold icon={<Crown size={18} />} label="MRR Mori+" def={def.mrr} value={k.mrr.value} format={vnd} delta={k.mrr.change} hint={`${k.paying.value} người trả tiền · ARR ${vndShort(k.arr.value ?? 0)}`} onClick={() => go('plus')} />
        <Kpi index={4} icon={<HeartPulse size={18} />} label="MAU" def={def.mau} value={k.mau.value} hint={`WAU ${k.wau.value} · gắn bó ${pct(k.stickiness.value ?? 0)}`} />
        <Kpi index={5} icon={<Wallet size={18} />} label="Doanh thu ròng" def={def.net} value={k.net.value} format={vndShort} delta={k.net.change} hint={`Gộp ${vndShort(k.gross.value ?? 0)} · phí Play ${vndShort(k.fee.value ?? 0)}`} onClick={() => go('finance')} />
        <Kpi index={6} gold icon={<Sparkles size={18} />} label="Tỉ lệ có Mori+" def={def.conversion} value={Math.round((k.conversion.value ?? 0) * 1000) / 10} format={(n) => dec(n) + '%'} hint={`${k.subscribers.value} gói · ${k.trials.value} đang dùng thử`} />
        <Kpi index={7} icon={<ShieldAlert size={18} />} label="Việc chờ xử lý" value={d.counts.reports + d.counts.tickets + d.counts.privacy} hint={`${d.counts.reports} báo cáo · ${d.counts.tickets} phiếu · ${d.counts.privacy} yêu cầu dữ liệu`} onClick={() => go('tasks')} />
      </div>

      <div className="grid">
        <Card className="span-8" index={2}>
          <CardHead title="Hoạt động mỗi ngày" sub={`${range} ngày · người hoạt động và ký ức mới`} def={def.dau}>
            <span className="legend"><span><i style={{ background: 'var(--c1)' }} />Người hoạt động</span><span><i style={{ background: 'var(--c2)' }} />Ký ức mới</span></span>
          </CardHead>
          <Trend data={d.series} keys={[{ key: 'dau', name: 'Người hoạt động', color: 'var(--c1)' }, { key: 'memories', name: 'Ký ức mới', color: 'var(--c2)' }]} />
        </Card>
        <Card className="span-4" index={3}>
          <CardHead title="MRR theo gói" sub="Đang trả tiền, hôm nay" def={def.mrr} />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 14 }}>
            <Donut data={d.plus.byPlan.map((p, i) => ({ name: p.plan, value: p.mrr, color: i ? 'var(--c3)' : 'var(--c1)' }))}
              center={<div><div className="big num" style={{ fontSize: 22 }}>{vndShort(k.mrr.value ?? 0)}</div><div className="tiny">MRR</div></div>} />
            <div style={{ width: '100%' }}>
              {d.plus.byPlan.map((p, i) => (
                <div key={p.plan} className="between" style={{ padding: '6px 0', fontSize: 13 }}>
                  <span><i style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 3, background: i ? 'var(--c3)' : 'var(--c1)', marginRight: 8 }} />Gói {p.plan} · {vnd(p.price)}</span>
                  <b className="num">{vnd(p.mrr)}</b>
                </div>
              ))}
              <div className="between tiny" style={{ paddingTop: 6 }}><span>Dùng thử → trả tiền</span><b className="num">{pct(d.plus.trialConversion)}</b></div>
            </div>
          </div>
        </Card>
      </div>

      <div className="grid">
        <Card className="span-4" index={4}>
          <CardHead title="Giữ chân" sub="Tỉ lệ quay lại sau N ngày" def={def.retention} />
          <Capsules data={d.retention.map((r, i) => ({ label: `N${r.day}`, value: Math.round(r.value * 1000) / 10, hl: i === d.retention.length - 1 }))} format={(n) => dec(n) + '%'} always max={100} />
        </Card>
        <Card className="span-4" index={5}>
          <CardHead title="Phễu kích hoạt" sub="Từ tạo tài khoản tới Mori+ (toàn thời gian)" />
          {d.funnel.map((f, i) => (
            <div key={f.step} style={{ padding: '7px 0' }}>
              <div className="between" style={{ fontSize: 13 }}><span>{f.step}</span><span><b className="num">{num(f.value)}</b> <span className="tiny">{pct(f.value / maxFunnel, 0)}</span></span></div>
              <div style={{ height: 8, borderRadius: 4, background: 'var(--track)', marginTop: 6, overflow: 'hidden' }}>
                <motion.div style={{ height: '100%', borderRadius: 4, background: i === d.funnel.length - 1 ? 'var(--gold-grad)' : 'linear-gradient(90deg, var(--c1), var(--c2))' }}
                  initial={{ width: 0 }} animate={{ width: `${(f.value / maxFunnel) * 100}%` }} transition={{ duration: 0.9, delay: i * 0.08 }} />
              </div>
            </div>
          ))}
        </Card>
        <Card className="span-4" index={6}>
          <CardHead title="Mục tiêu tháng" sub={d.goal.label} def={def.mau} />
          <div style={{ display: 'grid', justifyItems: 'center', gap: 10 }}>
            <Ring value={d.goal.value / d.goal.target} size={168} stroke={16} label={<div><div className="big num">{pct(d.goal.value / d.goal.target, 0)}</div><div className="tiny">{d.goal.value} / {d.goal.target} MAU</div></div>} />
            <div className="tiny">Còn {Math.max(0, d.goal.target - d.goal.value)} người để đạt mục tiêu</div>
          </div>
        </Card>
      </div>

      <div className="grid">
        <Card className="span-5" index={7}>
          <CardHead title="Tỉnh thành" sub="Tài khoản theo nơi đăng ký"><button className="btn sm glass-btn" onClick={() => go('content')}>Xem tất cả <ArrowUpRight size={14} /></button></CardHead>
          <BarList rows={d.provinces.map((p) => ({ name: p.name, value: p.users }))} />
        </Card>
        <Card className="span-4" index={8}>
          <CardHead title="Người mới nhất"><button className="btn sm glass-btn" onClick={() => go('users')}>Tất cả</button></CardHead>
          {d.newest.map((u) => (
            <button key={u.id} className="list-item" style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', background: 'transparent', cursor: 'pointer', textAlign: 'left' }} onClick={() => go('users', u.id)}>
              <Avatar name={u.name} gold={!!u.plus?.active} />
              <div style={{ flex: 1, minWidth: 0 }}><div style={{ fontWeight: 600, fontSize: 13.5 }}>{u.name}</div><div className="tiny">{u.province} · {u.source}</div></div>
              <span className="tiny">{ago(u.joined)}</span>
            </button>
          ))}
        </Card>
        <Card className="span-3" index={9}>
          <CardHead title="Hệ thống"><button className="btn sm glass-btn" onClick={() => go('system')}>Chi tiết</button></CardHead>
          {d.health.services.map((s) => (
            <div key={s.key} className="list-item" style={{ fontSize: 13 }}>
              <span className={`badge ${s.state === 'ok' ? 'ok' : 'warn'}`}><span className="dot" /></span>
              <span style={{ flex: 1 }}>{s.name}</span><span className="tiny num">{s.latency} ms</span>
            </div>
          ))}
          <div className="tiny" style={{ marginTop: 8 }}>Phiên không lỗi {dec(d.releases[0].crashFree ?? 0, 2)}% <Info text={def.crashFree} /></div>
        </Card>
      </div>

      <div className="grid">
        <Card className="span-7" index={10}>
          <CardHead title="Hoạt động gần đây" sub="Ai đã làm gì trên trang quản trị"><button className="btn sm glass-btn" onClick={() => go('audit')}>Nhật ký</button></CardHead>
          {d.activity.map((a, i) => (
            <div key={i} className="list-item"><Avatar name={a.who} size="sm" />
              <div style={{ flex: 1, minWidth: 0, fontSize: 13 }}><b>{a.who}</b> {a.what} <span className="tiny">· {a.target}</span></div>
              <span className="tiny">{ago(a.at)}</span>
            </div>
          ))}
        </Card>
        <Card className="span-5" index={11}>
          <CardHead title="Việc cần làm" sub={`${openTasks.length} việc chưa xong`}><button className="btn sm glass-btn" onClick={() => go('tasks')}>Mở</button></CardHead>
          {openTasks.slice(0, 5).map((t) => (
            <div key={t.id} className="list-item" style={{ fontSize: 13 }}>
              <span className="badge info task-tag">{t.tag}</span><span style={{ flex: 1, minWidth: 0 }}>{t.title}</span>
              <span className="tiny" style={{ whiteSpace: 'nowrap', color: t.due < Date.now() ? 'var(--bad)' : undefined }}>{ago(t.due)}</span>
            </div>
          ))}
        </Card>
      </div>
    </div>
  )
}
