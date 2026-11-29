import { ArrowDown, Download, Flame, Gift, Lock, MapPin, RotateCcw, Search, Smartphone, StickyNote, Unlock } from 'lucide-react'
import { useEffect, useState } from 'react'
import { ago, api, date, dateTime, dec, download, num, useData, vnd } from '../api'
import type { PageProps } from '../App'
import type { Audit, Report, User } from '../types'
import { Avatar, Capsules, Card, CardHead, Drawer, Empty, Loading, PageHead, Segmented, useUi } from '../ui/kit'

type List = { total: number; page: number; pageSize: number; users: User[]; counts: Record<string, number> }
type Detail = { user: User; notes: { at: number; who: string; text: string }[]; days: { t: number; active: number; memories: number }[]
  reports: Report[]; tickets: { id: string; subject: string; status: string; at: number }[]
  payments: { id: string; plan: string; amount: number; at: number; status: string }[]; audit: Audit[] }

const FILTERS = [
  { id: 'all', label: 'Tất cả' }, { id: 'active', label: 'Hoạt động 7 ngày' }, { id: 'new', label: 'Mới 7 ngày' }, { id: 'plus', label: 'Mori+' },
  { id: 'inactive', label: 'Vắng 30 ngày' }, { id: 'reported', label: 'Bị báo cáo' }, { id: 'disabled', label: 'Bị khoá' },
]
const SORTS = [{ id: 'lastSeen', label: 'Mở app gần nhất' }, { id: 'joined', label: 'Mới đăng ký' }, { id: 'memories', label: 'Nhiều ký ức' }, { id: 'streak', label: 'Chuỗi dài' }, { id: 'name', label: 'Tên A–Z' }]

export default function Users({ go, param }: PageProps) {
  const [filter, setFilter] = useState('all')
  const [sort, setSort] = useState('lastSeen')
  const [q, setQ] = useState('')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const { toast } = useUi()
  useEffect(() => { const id = setTimeout(() => { setQuery(q); setPage(0) }, 220); return () => clearTimeout(id) }, [q])
  useEffect(() => { setPage(0) }, [filter, sort])
  const [d, reload] = useData<List>(`/api/users?filter=${filter}&sort=${sort}&page=${page}&q=${encodeURIComponent(query)}`)
  const exportCsv = () => download('/api/export/users.csv', 'mori-nguoi-dung.csv').then(() => toast('Đã tải danh sách người dùng (CSV)'))
  useEffect(() => { if (param === 'export') { exportCsv(); go('users') } }, [param]) // eslint-disable-line react-hooks/exhaustive-deps
  const open = param && param !== 'export' ? param : null
  return (
    <div className="page">
      <PageHead title="Người dùng" sub={d ? `${num(d.counts.all)} tài khoản · ${num(d.counts.active)} hoạt động trong 7 ngày · ${num(d.counts.plus)} có Mori+` : 'Đang tải…'}>
        <button className="btn glass-btn" onClick={exportCsv}><Download size={16} /> Xuất CSV</button>
      </PageHead>
      <Card className="span-12">
        <div className="between" style={{ flexWrap: 'wrap', gap: 12, marginBottom: 12 }}>
          <Segmented id="u-filter" value={filter} onChange={setFilter} options={FILTERS.map((f) => ({ ...f, n: d?.counts[f.id] }))} />
          <div className="row" style={{ flexWrap: 'wrap' }}>
            <label className="search" style={{ height: 40, maxWidth: 280 }}><Search size={16} /><input aria-label="Tìm người dùng" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tên, mã, tỉnh, thiết bị…" style={{ border: 0, outline: 'none', background: 'transparent', flex: 1, minWidth: 0 }} /></label>
            <select className="field" style={{ width: 190, height: 40 }} value={sort} onChange={(e) => setSort(e.target.value)} aria-label="Sắp xếp">{SORTS.map((s) => <option key={s.id} value={s.id}>{s.label}</option>)}</select>
          </div>
        </div>
        {!d ? <Loading /> : (
          <>
            <div className="table-wrap">
              <table className="table">
                <thead><tr><th>Người dùng</th><th className="hide-sm">Tỉnh thành</th><th className="r hide-xs">Ký ức</th><th className="r hide-sm">Chuỗi</th><th className="hide-sm">Thiết bị</th><th className="hide-sm">Phiên bản</th><th className="hide-sm"><span className="row" style={{ gap: 4 }}>Mở app <ArrowDown size={12} /></span></th><th>Trạng thái</th></tr></thead>
                <tbody>
                  {d.users.map((u) => (
                    <tr key={u.id} className="click" onClick={() => go('users', u.id)}>
                      <td><div className="row"><Avatar name={u.name} gold={!!u.plus?.active} /><div><div style={{ fontWeight: 600 }}>{u.name} {u.plus?.active && <span className="badge plus" style={{ marginLeft: 4 }}>{u.plus.trial ? 'Thử' : 'Mori+'}</span>}</div><div className="tiny">{u.id} · mở app {ago(u.lastSeen)}<span className="show-xs"> · {num(u.memories)} ký ức</span></div></div></div></td>
                      <td className="hide-sm">{u.province}</td>
                      <td className="r num hide-xs">{num(u.memories)}</td>
                      <td className="r num hide-sm">{u.streak ? <span className="row" style={{ justifyContent: 'flex-end', gap: 4 }}><Flame size={13} color="var(--c4)" />{u.streak}</span> : '—'}</td>
                      <td className="hide-sm"><span className="tiny">{u.device} · {u.platform}</span></td>
                      <td className="hide-sm"><span className={`badge ${u.appVersion === '0.17.0' ? 'ok' : 'muted'}`}>{u.appVersion}</span></td>
                      <td className="hide-sm"><span className="tiny">{ago(u.lastSeen)}</span></td>
                      <td>{u.status === 'disabled' ? <span className="badge bad">Bị khoá</span> : u.reportsAbout ? <span className="badge warn">{u.reportsAbout} báo cáo</span> : <span className="badge ok">Tốt</span>}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {d.users.length === 0 && <Empty>Không có ai khớp bộ lọc.</Empty>}
            <div className="pager">
              <span>{d.total ? `${d.page * d.pageSize + 1}–${Math.min(d.total, (d.page + 1) * d.pageSize)} trong ${num(d.total)}` : '0 kết quả'}</span>
              <div className="row">
                <button className="btn sm glass-btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Trước</button>
                <span className="num">Trang {page + 1}/{Math.max(1, Math.ceil(d.total / d.pageSize))}</span>
                <button className="btn sm glass-btn" disabled={(page + 1) * d.pageSize >= d.total} onClick={() => setPage(page + 1)}>Sau</button>
              </div>
            </div>
          </>
        )}
      </Card>
      <Drawer open={!!open} onClose={() => go('users')} label="Hồ sơ người dùng">{open && <Profile id={open} onChanged={reload} />}</Drawer>
    </div>
  )
}

function Profile({ id, onChanged }: { id: string; onChanged: () => void }) {
  const [d, reload] = useData<Detail>(`/api/users/${id}`)
  const [note, setNote] = useState('')
  const { toast, confirm } = useUi()
  if (!d) return <div style={{ padding: 24 }}><Loading /></div>
  const u = d.user
  const act = async (body: unknown, msg: string) => { await api(`/api/users/${id}`, { body }); reload(); onChanged(); toast(msg) }
  return (
    <div>
      <div className="cover"><div style={{ position: 'absolute', inset: 0, background: 'radial-gradient(circle at 80% 0%, rgba(242,196,99,.4), transparent 55%)' }} /></div>
      <div style={{ padding: '0 24px', position: 'relative', zIndex: 1 }}>
        <div className="row" style={{ marginTop: -46, alignItems: 'flex-end', gap: 16 }}>
          <Avatar name={u.name} gold={!!u.plus?.active} size="xl" />
          <div style={{ paddingBottom: 6, flex: 1, minWidth: 0 }}>
            <h2 style={{ fontSize: 22 }}>{u.name}</h2>
            <div className="tiny row" style={{ gap: 12, flexWrap: 'wrap' }}><span>{u.id}</span><span className="row" style={{ gap: 4 }}><MapPin size={12} />{u.province}</span><span className="row" style={{ gap: 4 }}><Smartphone size={12} />{u.device}</span></div>
          </div>
        </div>
        <div className="row" style={{ flexWrap: 'wrap', margin: '16px 0' }}>
          {u.status === 'disabled' ? <span className="badge bad">Bị khoá</span> : <span className="badge ok"><span className="dot" />Đang hoạt động</span>}
          {u.plus?.active && <span className="badge plus">Mori+ {u.plus.plan}{u.plus.trial ? ' · dùng thử' : ''}</span>}
          {u.plus && !u.plus.active && <span className="badge muted">Đã huỷ Mori+</span>}
          <span className="badge muted">Đăng ký {date(u.joined)}</span><span className="badge muted">Nguồn: {u.source}</span><span className="badge muted">{u.lang === 'vi' ? 'Tiếng Việt' : 'English'}</span>
          {u.syncOn && <span className="badge info">Đồng bộ đám mây</span>}
        </div>
        <div className="grid" style={{ gap: 10 }}>
          {[['Ký ức', num(u.memories)], ['Bạn bè', num(u.friends)], ['Chuỗi hiện tại', `${u.streak} ngày`], ['Chuỗi dài nhất', `${u.bestStreak} ngày`], ['Ngày mở app (30)', `${u.activeDays30}/30`], ['Dung lượng đám mây', `${dec(u.storageMb, 1)} MB`]].map(([a, b]) => (
            <div key={a} className="span-4 glass" style={{ padding: 12, borderRadius: 16 }}><div className="tiny">{a}</div><div className="num" style={{ fontWeight: 700, fontSize: 17, marginTop: 4 }}>{b}</div></div>
          ))}
        </div>
        <h3 style={{ fontSize: 15, margin: '20px 0 10px' }}>30 ngày qua</h3>
        <Capsules height={120} data={d.days.map((x, i) => ({ label: i % 5 === 4 ? new Date(x.t).getDate().toString() : '', value: x.active ? Math.max(0.6, x.memories) : 0, hl: x.memories > 0 }))} format={(n) => (n < 1 ? 'mở app' : `${n} ký ức`)} />
        <div className="tiny">Cột vàng: ngày có lưu ký ức · cột xanh: chỉ mở app · trống: không mở app. Lần cuối mở app {ago(u.lastSeen)} ({u.appVersion}, {u.platform}).</div>

        <h3 style={{ fontSize: 15, margin: '22px 0 8px' }}>Thao tác</h3>
        <div className="row" style={{ flexWrap: 'wrap' }}>
          {u.status === 'active'
            ? <button className="btn danger" onClick={async () => { if (await confirm({ title: `Khoá ${u.name}?`, text: 'Người này sẽ không đăng nhập được cho tới khi mở khoá. Ký ức của họ vẫn giữ nguyên.', ok: 'Khoá tài khoản', danger: true })) act({ status: 'disabled' }, 'Đã khoá tài khoản') }}><Lock size={15} /> Khoá</button>
            : <button className="btn primary" onClick={() => act({ status: 'active' }, 'Đã mở khoá')}><Unlock size={15} /> Mở khoá</button>}
          {!u.plus?.active && <button className="btn gold" onClick={async () => { if (await confirm({ title: 'Tặng 7 ngày Mori+?', text: 'Người này được dùng thử Mori+ 7 ngày, không tính tiền.', ok: 'Tặng' })) act({ grantPlus: true }, 'Đã tặng 7 ngày Mori+') }}><Gift size={15} /> Tặng 7 ngày Mori+</button>}
          {u.streak < u.bestStreak && <button className="btn glass-btn" onClick={async () => { if (await confirm({ title: 'Khôi phục chuỗi ngày?', text: `Đặt lại chuỗi về ${u.bestStreak} ngày (chuỗi dài nhất).`, ok: 'Khôi phục' })) act({ resetStreak: true }, 'Đã khôi phục chuỗi') }}><RotateCcw size={15} /> Khôi phục chuỗi</button>}
        </div>

        <h3 style={{ fontSize: 15, margin: '22px 0 8px' }}>Ghi chú nội bộ</h3>
        <div className="row"><input className="field" value={note} onChange={(e) => setNote(e.target.value)} placeholder="Chỉ đội quản trị thấy" maxLength={500} /><button className="btn primary" disabled={!note.trim()} onClick={() => act({ note }, 'Đã lưu ghi chú').then(() => setNote(''))}><StickyNote size={15} /> Lưu</button></div>
        {d.notes.map((n, i) => <div key={i} className="list-item" style={{ fontSize: 13 }}><div style={{ flex: 1 }}>{n.text}<div className="tiny">{n.who} · {dateTime(n.at)}</div></div></div>)}

        <Section title="Thanh toán Mori+" empty="Chưa có thanh toán.">
          {d.payments.map((p) => <div key={p.id} className="list-item" style={{ fontSize: 13 }}><span style={{ flex: 1 }}>Gói {p.plan} · {dateTime(p.at)}</span><b className="num">{vnd(p.amount)}</b><span className={`badge ${p.status === 'paid' ? 'ok' : p.status === 'refunded' ? 'warn' : 'bad'}`}>{p.status === 'paid' ? 'Đã trả' : p.status === 'refunded' ? 'Đã hoàn' : 'Lỗi'}</span></div>)}
        </Section>
        <Section title="Báo cáo liên quan" empty="Không có báo cáo.">
          {d.reports.map((r) => <div key={r.id} className="list-item" style={{ fontSize: 13 }}><span className={`badge ${r.severity === 'high' ? 'bad' : r.severity === 'medium' ? 'warn' : 'muted'}`}>{r.reason}</span><span style={{ flex: 1 }} className="tiny">{r.from === u.id ? `báo cáo ${r.aboutName}` : `bị ${r.fromName} báo cáo`} · {ago(r.at)}</span><span className="badge muted">{r.status === 'open' ? 'Chờ' : r.status === 'resolved' ? 'Đã xử lý' : 'Bỏ qua'}</span></div>)}
        </Section>
        <Section title="Phiếu hỗ trợ" empty="Không có phiếu.">
          {d.tickets.map((t) => <div key={t.id} className="list-item" style={{ fontSize: 13 }}><span style={{ flex: 1 }}>{t.subject}</span><span className="tiny">{ago(t.at)}</span></div>)}
        </Section>
        <Section title="Nhật ký với người này" empty="Chưa có thao tác nào.">
          {d.audit.map((a, i) => <div key={i} className="list-item" style={{ fontSize: 13 }}><span style={{ flex: 1 }}><b>{a.who}</b> {a.what}</span><span className="tiny">{ago(a.at)}</span></div>)}
        </Section>
        <p className="tiny" style={{ marginTop: 18 }}>Trang quản trị không mở ký ức, ảnh hay vị trí riêng tư của người dùng.</p>
      </div>
    </div>
  )
}

function Section({ title, empty, children }: { title: string; empty: string; children: React.ReactNode[] }) {
  return (
    <div style={{ marginTop: 20 }}>
      <CardHead title={title} />
      {children.length ? children : <div className="tiny">{empty}</div>}
    </div>
  )
}
