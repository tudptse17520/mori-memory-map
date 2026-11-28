import { AnimatePresence, motion } from 'motion/react'
import {
  Activity, BadgeCheck, Bell, BookOpenCheck, ChartColumnBig, ClipboardList, Crown, FlaskConical, Gift, Headphones, Images,
  LayoutGrid, LockKeyhole, LogOut, Megaphone, Menu, Moon, MoreHorizontal, PanelLeftClose, Plug, Rocket, Search, Settings, ShieldAlert,
  Sun, UsersRound, Wallet,
} from 'lucide-react'
import { ComponentType, lazy, ReactNode, Suspense, useCallback, useEffect, useState } from 'react'
import { ago, api, HOSTED, login, logout, mode, onSessionLost, setMode, token, useData } from './api'
import { currentUser, liveConfig } from './backend/live'
import { Avatar, Loading, Segmented, UiProvider } from './ui/kit'
import { CommandPalette } from './shell/CommandPalette'

export type Page = 'overview' | 'analytics' | 'tasks' | 'users' | 'support' | 'announcements' | 'privacy' | 'moderation' | 'content'
  | 'plus' | 'finance' | 'billing' | 'features' | 'releases' | 'team' | 'audit' | 'integrations' | 'system' | 'settings'
export type Go = (page: Page, param?: string) => void
export type PageProps = { go: Go; param?: string }

const load = (f: () => Promise<{ default: ComponentType<PageProps> }>) => lazy(f)
type Def = { id: Page; label: string; short: string; icon: ReactNode; group: string; count?: 'reports' | 'tickets' | 'privacy' | 'tasks'; C: ComponentType<PageProps> }
export const PAGES: Def[] = [
  { id: 'overview', label: 'Tổng quan', short: 'Tổng quan', icon: <LayoutGrid size={18} />, group: 'Bảng điều khiển', C: load(() => import('./pages/Overview')) },
  { id: 'analytics', label: 'Phân tích', short: 'Phân tích', icon: <ChartColumnBig size={18} />, group: 'Bảng điều khiển', C: load(() => import('./pages/Analytics')) },
  { id: 'tasks', label: 'Việc cần làm', short: 'Việc', icon: <ClipboardList size={18} />, group: 'Bảng điều khiển', count: 'tasks', C: load(() => import('./pages/Tasks')) },
  { id: 'users', label: 'Người dùng', short: 'Người dùng', icon: <UsersRound size={18} />, group: 'Người dùng', C: load(() => import('./pages/Users')) },
  { id: 'support', label: 'Hỗ trợ', short: 'Hỗ trợ', icon: <Headphones size={18} />, group: 'Người dùng', count: 'tickets', C: load(() => import('./pages/Support')) },
  { id: 'announcements', label: 'Thông báo', short: 'Thông báo', icon: <Megaphone size={18} />, group: 'Người dùng', C: load(() => import('./pages/Announcements')) },
  { id: 'privacy', label: 'Quyền riêng tư', short: 'Riêng tư', icon: <LockKeyhole size={18} />, group: 'Người dùng', count: 'privacy', C: load(() => import('./pages/Privacy')) },
  { id: 'moderation', label: 'Kiểm duyệt', short: 'Duyệt', icon: <ShieldAlert size={18} />, group: 'Nội dung', count: 'reports', C: load(() => import('./pages/Moderation')) },
  { id: 'content', label: 'Ký ức & nơi chốn', short: 'Ký ức', icon: <Images size={18} />, group: 'Nội dung', C: load(() => import('./pages/Content')) },
  { id: 'plus', label: 'Mori+', short: 'Mori+', icon: <Crown size={18} />, group: 'Kinh doanh', C: load(() => import('./pages/Plus')) },
  { id: 'finance', label: 'Doanh thu', short: 'Doanh thu', icon: <Wallet size={18} />, group: 'Kinh doanh', C: load(() => import('./pages/Finance')) },
  { id: 'billing', label: 'Giá & khuyến mãi', short: 'Khuyến mãi', icon: <Gift size={18} />, group: 'Kinh doanh', C: load(() => import('./pages/Billing')) },
  { id: 'features', label: 'Tính năng & thử nghiệm', short: 'Tính năng', icon: <FlaskConical size={18} />, group: 'Sản phẩm', C: load(() => import('./pages/Features')) },
  { id: 'releases', label: 'Phát hành', short: 'Phát hành', icon: <Rocket size={18} />, group: 'Sản phẩm', C: load(() => import('./pages/Releases')) },
  { id: 'team', label: 'Đội ngũ & quyền', short: 'Đội ngũ', icon: <BadgeCheck size={18} />, group: 'Hệ thống', C: load(() => import('./pages/Team')) },
  { id: 'audit', label: 'Nhật ký', short: 'Nhật ký', icon: <BookOpenCheck size={18} />, group: 'Hệ thống', C: load(() => import('./pages/Audit')) },
  { id: 'integrations', label: 'Tích hợp', short: 'Tích hợp', icon: <Plug size={18} />, group: 'Hệ thống', C: load(() => import('./pages/Integrations')) },
  { id: 'system', label: 'Sức khoẻ hệ thống', short: 'Hệ thống', icon: <Activity size={18} />, group: 'Hệ thống', C: load(() => import('./pages/System')) },
  { id: 'settings', label: 'Cài đặt', short: 'Cài đặt', icon: <Settings size={18} />, group: 'Hệ thống', C: load(() => import('./pages/Settings')) },
]
const TABS: Page[] = ['overview', 'users', 'moderation', 'finance']

// "Dữ liệu thật" (hosted, Firestore): the pages that have a real source today, and what they show.
const LIVE: Record<Page, ComponentType<PageProps>> = {
  overview: lazy(() => import('./pages/live/LiveOverview')),
  analytics: lazy(() => import('./pages/live/LiveAnalytics')),
  tasks: lazy(() => import('./pages/live/LiveTasks')),
  users: lazy(() => import('./pages/live/LiveUsers')),
  support: lazy(() => import('./pages/live/LiveSupport')),
  announcements: lazy(() => import('./pages/live/LiveAnnouncements')),
  privacy: lazy(() => import('./pages/live/LivePrivacy')),
  moderation: lazy(() => import('./pages/live/LiveModeration')),
  content: lazy(() => import('./pages/live/LiveContent')),
  plus: lazy(() => import('./pages/live/LiveMoney').then((m) => ({ default: m.LivePlus }))),
  finance: lazy(() => import('./pages/live/LiveMoney').then((m) => ({ default: m.LiveFinance }))),
  billing: lazy(() => import('./pages/live/LiveMoney').then((m) => ({ default: m.LiveBilling }))),
  features: lazy(() => import('./pages/live/LiveControl')),
  releases: lazy(() => import('./pages/live/LiveReleases')),
  team: lazy(() => import('./pages/live/LiveTeam')),
  audit: lazy(() => import('./pages/live/LiveAudit')),
  integrations: lazy(() => import('./pages/live/LiveIntegrations')),
  system: lazy(() => import('./pages/live/LiveSystem')),
  settings: lazy(() => import('./pages/live/LiveSettings')),
}
const LIVE_LABEL: Partial<Record<Page, string>> = { features: 'Điều khiển app' }
const LIVE_TABS: Page[] = ['overview', 'users', 'support', 'features']

function useStored<T extends string>(key: string, initial: T): [T, (v: T) => void] {
  const [v, setV] = useState<T>(() => { try { return (localStorage.getItem(key) as T) ?? initial } catch { return initial } })
  return [v, (x: T) => { setV(x); try { localStorage.setItem(key, x) } catch { /* ignore */ } }]
}

function useRoute(): [Page, string | undefined, Go] {
  const read = () => {
    const [p, param] = location.hash.slice(1).split('/')
    return [(PAGES.find((x) => x.id === p)?.id ?? 'overview') as Page, param ? decodeURIComponent(param) : undefined] as const
  }
  const [state, setState] = useState(read)
  useEffect(() => {
    // A new page starts at the top; a new item on the same page (a ticket, a user) keeps the place.
    let last = read()[0]
    const on = () => { const next = read(); setState(next); if (next[0] !== last) scrollTo({ top: 0 }); last = next[0] }
    addEventListener('hashchange', on)
    return () => removeEventListener('hashchange', on)
  }, [])
  return [state[0], state[1], (p, param) => { location.hash = param ? `${p}/${encodeURIComponent(param)}` : p }]
}

function Backdrop() {
  return <div className="backdrop" aria-hidden><div className="orb a" /><div className="orb b" /><div className="orb c" /></div>
}

function Login({ onDone }: { onDone: () => void }) {
  const [digits, setDigits] = useState(['', '', '', '', '', ''])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const submit = async (code: string) => {
    setBusy(true); setError('')
    try { await login(code); onDone() } catch (e) {
      setError(e instanceof Error && e.message.includes('1 phút') ? e.message : 'Mã không đúng. Xem mã trong cửa sổ lệnh đang chạy Mori Admin.')
      setDigits(['', '', '', '', '', '']); setTimeout(() => document.getElementById('c0')?.focus(), 30)
    }
    setBusy(false)
  }
  const set = (i: number, v: string) => {
    const d = v.replace(/\D/g, '')
    const next = [...digits]
    if (d.length > 1) d.slice(0, 6).split('').forEach((c, k) => { if (i + k < 6) next[i + k] = c }); else next[i] = d
    setDigits(next)
    if (d) (document.getElementById(`c${Math.min(5, i + d.length)}`) as HTMLInputElement | null)?.focus()
    if (next.every(Boolean)) submit(next.join(''))
  }
  return (
    <div className="login">
      <motion.div className="glass box" initial={{ opacity: 0, y: 24, scale: 0.96 }} animate={{ opacity: 1, y: 0, scale: 1 }} transition={{ type: 'spring', stiffness: 200, damping: 22 }}>
        <motion.img src="/mori-plus.png" alt="Mori+" initial={{ rotateY: 180, scale: 0.6 }} animate={{ rotateY: 0, scale: 1 }} transition={{ type: 'spring', stiffness: 120, damping: 14, delay: 0.1 }} />
        <h1>Mori Admin</h1>
        <div className="muted" style={{ fontSize: 14 }}>Nhập mã truy cập 6 số hiện trong cửa sổ lệnh trên laptop.</div>
        <div className="code">
          {digits.map((d, i) => (
            <input key={i} id={`c${i}`} inputMode="numeric" autoComplete="one-time-code" maxLength={6} value={d} aria-label={`Số thứ ${i + 1}`}
              onChange={(e) => set(i, e.target.value)} onKeyDown={(e) => { if (e.key === 'Backspace' && !d && i > 0) (document.getElementById(`c${i - 1}`) as HTMLInputElement)?.focus() }}
              disabled={busy} autoFocus={i === 0} />
          ))}
        </div>
        <AnimatePresence>{error && <motion.div initial={{ opacity: 0, x: -6 }} animate={{ opacity: 1, x: [0, -6, 6, -4, 4, 0] }} exit={{ opacity: 0 }} style={{ color: 'var(--bad)', fontSize: 13 }}>{error}</motion.div>}</AnimatePresence>
        <div className="tiny" style={{ marginTop: 16 }}>Dữ liệu mẫu · không có thông tin thật của người dùng</div>
      </motion.div>
    </div>
  )
}

function HostedLogin({ onDone }: { onDone: () => void }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [uid, setUid] = useState('')
  const live = !!liveConfig()
  const google = async () => {
    setBusy(true); setError('')
    try {
      const l = await import('./backend/live')
      await l.signIn()
      if (!(await l.isAdmin())) {
        setUid(l.currentUser()?.uid ?? '')
        await l.signOutLive()
        setError('Tài khoản này chưa có quyền quản trị. Thêm mã dưới đây vào bộ sưu tập admins trong Firebase Console, rồi đăng nhập lại.')
      }
      else { setMode('live'); onDone() }
    } catch (e) {
      const m = String((e as Error)?.message ?? e)
      setError(m.includes('popup-closed') || m.includes('cancelled-popup') ? 'Cửa sổ đăng nhập đã đóng trước khi xong. Bấm lại và chọn tài khoản Google.'
        : m.includes('popup') || m.includes('operation-not-supported') ? 'Trình duyệt chặn cửa sổ đăng nhập. Trên điện thoại hãy mở trang bằng Chrome hoặc Safari (không mở bên trong Zalo, Facebook, Messenger), rồi bấm lại.'
        : 'Không đăng nhập được: ' + m)
    }
    setBusy(false)
  }
  return (
    <div className="login">
      <motion.div className="glass box" initial={{ opacity: 0, y: 24, scale: 0.96 }} animate={{ opacity: 1, y: 0, scale: 1 }} transition={{ type: 'spring', stiffness: 200, damping: 22 }}>
        <motion.img src="/mori-plus.png" alt="Mori+" initial={{ rotateY: 180, scale: 0.6 }} animate={{ rotateY: 0, scale: 1 }} transition={{ type: 'spring', stiffness: 120, damping: 14, delay: 0.1 }} />
        <h1>Mori Admin</h1>
        <div className="muted" style={{ fontSize: 14, marginBottom: 22 }}>Quản lý Mori ở mọi nơi.</div>
        <div className="stack">
          {live ? <button className="btn primary" style={{ height: 48 }} disabled={busy} onClick={google}>{busy ? 'Đang đăng nhập…' : 'Đăng nhập bằng Google'}</button>
            : <div className="tiny">Trang này chưa được cấu hình Firebase.</div>}
        </div>
        <AnimatePresence>{error && <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} style={{ color: 'var(--bad)', fontSize: 13, marginTop: 14 }}>{error}</motion.div>}</AnimatePresence>
        {uid && (
          <div className="row" style={{ marginTop: 12, justifyContent: 'center' }}>
            <code className="num" style={{ padding: '8px 12px', borderRadius: 10, background: 'var(--track)', fontSize: 12.5, wordBreak: 'break-all' }}>{uid}</code>
            <button className="btn sm glass-btn" onClick={() => navigator.clipboard?.writeText(uid)}>Chép</button>
          </div>
        )}
        <div className="tiny" style={{ marginTop: 16 }}>Chỉ tài khoản quản trị mới vào được.</div>
      </motion.div>
    </div>
  )
}

type Live = { online: { count: number; people: { id: string; name: string; plus: boolean }[] }; counts: Record<string, number>; label?: string }
type Note = { id: string; kind: string; at: number; title: string; text: string; link: Page; severity: string }

function Notifications({ go, onClose }: { go: Go; onClose: () => void }) {
  const [d] = useData<{ items: Note[] }>('/api/notifications')
  const [tab, setTab] = useState('all')
  const items = (d?.items ?? []).filter((n) => tab === 'all' || n.kind === tab)
  const n = (k: string) => (d?.items ?? []).filter((x) => k === 'all' || x.kind === k).length
  return (
    <motion.div className="glass popover" initial={{ opacity: 0, y: -8, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: -6 }} role="dialog" aria-label="Thông báo">
      <div className="between" style={{ marginBottom: 10 }}><b style={{ fontFamily: 'var(--display)', fontSize: 16 }}>Thông báo</b><span className="tiny">{n('all')} việc cần chú ý</span></div>
      <Segmented id="notes" value={tab} onChange={setTab} options={[{ id: 'all', label: 'Tất cả', n: n('all') }, { id: 'report', label: 'Báo cáo', n: n('report') }, { id: 'ticket', label: 'Hỗ trợ', n: n('ticket') }, { id: 'privacy', label: 'Riêng tư', n: n('privacy') }, { id: 'system', label: 'Hệ thống', n: n('system') }]} />
      <div style={{ marginTop: 8 }}>
        {items.map((x) => (
          <button key={x.id} className="list-item" style={{ width: '100%', border: 0, borderTop: '1px solid var(--line)', background: 'transparent', textAlign: 'left', cursor: 'pointer' }}
            onClick={() => { onClose(); go(x.link) }}>
            <span className={`badge ${x.severity === 'high' ? 'bad' : x.severity === 'medium' ? 'warn' : 'muted'}`}><span className="dot" /></span>
            <div style={{ flex: 1, minWidth: 0 }}><div style={{ fontSize: 13, fontWeight: 600 }}>{x.title}</div><div className="tiny">{x.text}</div></div>
            <span className="tiny" style={{ whiteSpace: 'nowrap' }}>{ago(x.at)}</span>
          </button>
        ))}
        {items.length === 0 && <div className="muted" style={{ padding: 20, textAlign: 'center', fontSize: 13 }}>Không có gì cần xử lý.</div>}
      </div>
    </motion.div>
  )
}

function Shell({ onSignOut }: { onSignOut: () => void }) {
  const [page, param, go] = useRoute()
  const [theme, setTheme] = useStored<'light' | 'dark'>('mori-admin-theme', 'light')
  const [rail, setRail] = useStored<'0' | '1'>('mori-admin-rail', '0')
  const [palette, setPalette] = useState(false)
  const [notes, setNotes] = useState(false)
  const [more, setMore] = useState(false)
  const [live, setLive] = useState<Live | null>(null)
  useEffect(() => { document.documentElement.dataset.theme = theme }, [theme])
  useEffect(() => {
    let alive = true
    const tick = () => api<Live>('/api/live').then((l) => alive && setLive(l)).catch(() => {})
    tick()
    // Real data: the counters follow every change the listeners bring; the demo and the laptop are asked every 8 s.
    let off = () => {}
    if (mode() === 'live') import('./backend/liveStore').then((m) => { if (alive) off = m.subscribeLive(tick) })
    const id = mode() === 'live' ? 0 : setInterval(tick, 8000)
    return () => { alive = false; clearInterval(id); off() }
  }, [page])
  useEffect(() => {
    const on = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') { e.preventDefault(); setPalette((p) => !p) }
      if (e.key === '/' && !/input|textarea|select/i.test((e.target as HTMLElement).tagName)) { e.preventDefault(); setPalette(true) }
    }
    addEventListener('keydown', on)
    return () => removeEventListener('keydown', on)
  }, [])
  const counts = live?.counts ?? {}
  const total = (counts.reports ?? 0) + (counts.tickets ?? 0) + (counts.privacy ?? 0)
  const isLive = mode() === 'live'
  const meName = isLive ? currentUser()?.displayName ?? 'Quản trị viên' : 'Chủ sở hữu'
  const pages = isLive ? PAGES.map((p) => ({ ...p, label: LIVE_LABEL[p.id] ?? p.label, short: LIVE_LABEL[p.id] ? 'Điều khiển' : p.short })) : PAGES
  const tabs = isLive ? LIVE_TABS : TABS
  const current = pages.find((p) => p.id === page) ?? pages[0]
  const groups = [...new Set(pages.map((p) => p.group))]
  const toggleTheme = useCallback(() => setTheme(theme === 'light' ? 'dark' : 'light'), [theme, setTheme])
  const Current = (isLive ? LIVE[current.id] : undefined) ?? current.C
  useEffect(() => { document.title = `${current.label} · Mori Admin` }, [current])

  return (
    <>
      <Backdrop />
      <div className={`shell ${rail === '1' ? 'rail' : ''}`}>
        <aside className="glass sidebar" aria-label="Điều hướng chính">
          <div className="brand"><img src="/mori-plus.png" alt="" /><div><b>Mori Admin</b><small>Bảng quản trị · Mori+</small></div></div>
          {groups.map((g) => (
            <div key={g}>
              <div className="nav-label">{g}</div>
              {pages.filter((p) => p.group === g).map((p) => {
                const n = p.count ? counts[p.count] ?? 0 : 0
                return (
                  <button key={p.id} className={`nav-item ${page === p.id ? 'active' : ''}`} onClick={() => go(p.id)} aria-current={page === p.id ? 'page' : undefined} title={p.label}>
                    {page === p.id && <motion.span layoutId="nav-pill" className="pill" transition={{ type: 'spring', stiffness: 420, damping: 34 }} />}
                    {p.icon}<span>{p.label}</span>
                    {n > 0 && <span className={`count ${p.count === 'reports' ? 'alert' : ''}`}>{n}</span>}
                    {n > 0 && <span className="dot" />}
                  </button>
                )
              })}
            </div>
          ))}
          <div className="side-foot">
            <div className="plan">
              <div className="between"><b style={{ color: 'var(--ink)' }}>{isLive ? 'Trực tiếp' : 'Dữ liệu mẫu'}</b><span className="row" style={{ gap: 6 }}>{isLive && <span className="pulse" />}{isLive ? 'Firestore' : 'Laptop'}</span></div>
              <div className="tiny" style={{ marginTop: 4 }}>{isLive ? 'Thay đổi trong app hiện ngay' : 'Không có thông tin thật của ai'}</div>
            </div>
            <button className="nav-item" onClick={() => setRail(rail === '1' ? '0' : '1')} title={rail === '1' ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'}>
              {rail === '1' ? <Menu size={18} /> : <PanelLeftClose size={18} />}<span>Thu gọn</span>
            </button>
            <button className="nav-item" onClick={() => { logout(); onSignOut() }} title="Đăng xuất"><LogOut size={18} /><span>Đăng xuất</span></button>
          </div>
        </aside>
        <main className="main">
          <header className="glass topbar">
            <button className="search" onClick={() => { setNotes(false); setMore(false); setPalette(true) }} aria-label="Tìm kiếm và lệnh"><Search size={17} /><span>Tìm người dùng, báo cáo, phiếu, trang…</span><kbd>Ctrl K</kbd></button>
            <div className="top-actions">
              {live && (
                <div className="live" title={live.label ? 'Tài khoản đã mở Mori hôm nay' : 'Người có hoạt động trong 5 phút gần nhất'}>
                  <span className="pulse" /><b className="num">{live.online.count}</b><span className="lbl">{live.label ?? 'đang online'}</span>
                  <span className="stackav who">{live.online.people.slice(0, 4).map((p) => <Avatar key={p.id} name={p.name} gold={p.plus} />)}</span>
                </div>
              )}
              <button className="iris" aria-label="Mở bảng lệnh" title="Bảng lệnh (Ctrl K)" onClick={() => setPalette(true)} />
              <button className="icon-btn" aria-label={`Thông báo, ${total} việc`} aria-expanded={notes} onClick={() => { setMore(false); setNotes((v) => !v) }}>
                <Bell size={18} />{total > 0 && <span className="badge-dot">{total}</span>}
              </button>
              <button className="icon-btn" aria-label={theme === 'light' ? 'Giao diện Đại dương (tối)' : 'Giao diện Ngọc trai (sáng)'} onClick={toggleTheme}>
                <AnimatePresence mode="wait" initial={false}>
                  <motion.span key={theme} initial={{ rotate: -90, opacity: 0 }} animate={{ rotate: 0, opacity: 1 }} exit={{ rotate: 90, opacity: 0 }} transition={{ duration: 0.2 }} style={{ display: 'grid' }}>
                    {theme === 'light' ? <Moon size={18} /> : <Sun size={18} />}
                  </motion.span>
                </AnimatePresence>
              </button>
              <button className="me" onClick={() => go(isLive ? 'settings' : 'team')}><Avatar name={meName} gold /><div className="me-text"><b>{meName}</b><small>{isLive ? 'Quản trị viên' : 'Toàn quyền'}</small></div></button>
              <AnimatePresence>{notes && <Notifications go={go} onClose={() => setNotes(false)} />}</AnimatePresence>
            </div>
          </header>
          <AnimatePresence mode="wait">
            <motion.div key={page} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }} transition={{ duration: 0.2 }}>
              <Suspense fallback={<Loading />}><Current go={go} param={param} /></Suspense>
            </motion.div>
          </AnimatePresence>
        </main>
      </div>
      <AnimatePresence>
        {more && (
          <>
            <motion.div className="scrim" style={{ zIndex: 29 }} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} onClick={() => setMore(false)} />
            <motion.nav className="glass sheet" initial={{ y: 40, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: 30, opacity: 0 }} transition={{ type: 'spring', stiffness: 380, damping: 32 }} aria-label="Tất cả trang">
              {groups.map((g) => (
                <div key={g}>
                  <div className="nav-label">{g}</div>
                  {pages.filter((p) => p.group === g && !tabs.includes(p.id)).map((p) => (
                    <button key={p.id} className={`nav-item ${page === p.id ? 'active' : ''}`} onClick={() => { setMore(false); go(p.id) }}>
                      {page === p.id && <span className="pill" />}{p.icon}<span>{p.label}</span>
                      {p.count && (counts[p.count] ?? 0) > 0 && <span className="count">{counts[p.count]}</span>}
                    </button>
                  ))}
                </div>
              ))}
              <button className="nav-item" onClick={() => { logout(); onSignOut() }}><LogOut size={18} /><span>Đăng xuất</span></button>
            </motion.nav>
          </>
        )}
      </AnimatePresence>
      <nav className="glass tabbar" aria-label="Điều hướng nhanh">
        {pages.filter((p) => tabs.includes(p.id)).map((p) => (
          <button key={p.id} className={`tab ${page === p.id ? 'active' : ''}`} onClick={() => { setMore(false); go(p.id) }}>
            {page === p.id && <motion.span layoutId="tab-pill" className="pill" transition={{ type: 'spring', stiffness: 420, damping: 34 }} />}
            {p.icon}<span>{p.short}</span>
          </button>
        ))}
        <button className={`tab ${!tabs.includes(current.id) ? 'active' : ''}`} aria-expanded={more} onClick={() => { setNotes(false); setMore((m) => !m) }}>
          {!tabs.includes(current.id) && <motion.span layoutId="tab-pill" className="pill" transition={{ type: 'spring', stiffness: 420, damping: 34 }} />}
          <MoreHorizontal size={18} /><span>Thêm</span>
        </button>
      </nav>
      <AnimatePresence>{palette && <CommandPalette go={go} onClose={() => setPalette(false)} toggleTheme={toggleTheme} signOut={() => { logout(); onSignOut() }} />}</AnimatePresence>
    </>
  )
}

export default function App() {
  // Hosted: Google sign-in only; a kept Firebase session of an admin opens the console again by itself.
  const [signedIn, setSignedIn] = useState(() => (HOSTED ? false : !!token()))
  // Live: Firebase keeps the Google session; open the console again only for an admin.
  useEffect(() => {
    if (!HOSTED || !liveConfig()) return
    let off = () => {}
    import('./backend/live').then((l) => {
      off = l.watchAuth(async (u) => { if (u && (await l.isAdmin())) { setMode('live'); setSignedIn(true) } else if (!u) setSignedIn(false) })
    })
    return () => off()
  }, [])
  useEffect(() => { onSessionLost(() => setSignedIn(false)) }, [])
  useEffect(() => {
    try { document.documentElement.dataset.theme = localStorage.getItem('mori-admin-theme') ?? 'light' } catch { /* ignore */ }
  }, [])
  return (
    <UiProvider>
      {signedIn ? <Shell onSignOut={() => setSignedIn(false)} /> : <><Backdrop />{HOSTED ? <HostedLogin onDone={() => setSignedIn(true)} /> : <Login onDone={() => setSignedIn(true)} />}</>}
    </UiProvider>
  )
}
