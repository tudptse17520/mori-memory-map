import { motion } from 'motion/react'
import { ArrowRight, Headphones, LogOut, Moon, Search, ShieldAlert, User } from 'lucide-react'
import { ReactNode, useEffect, useMemo, useRef, useState } from 'react'
import { api } from '../api'
import type { Go, Page } from '../App'
import { PAGES } from '../App'

type Hit = { key: string; group: string; icon: ReactNode; label: string; hint?: string; run: () => void }
type Found = { users: { id: string; name: string; province: string }[]; reports: { id: string; reason: string }[]; tickets: { id: string; subject: string; userName: string }[] }

/** Ctrl K / "/": jump to any page, find people, reports and tickets, or run a quick action. */
export function CommandPalette({ go, onClose, toggleTheme, signOut }: { go: Go; onClose: () => void; toggleTheme: () => void; signOut: () => void }) {
  const [q, setQ] = useState('')
  const [sel, setSel] = useState(0)
  const [found, setFound] = useState<Found | null>(null)
  const list = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (q.trim().length < 2) { setFound(null); return }
    const id = setTimeout(() => api<Found>(`/api/search?q=${encodeURIComponent(q.trim())}`).then(setFound).catch(() => {}), 140)
    return () => clearTimeout(id)
  }, [q])
  const hits = useMemo<Hit[]>(() => {
    const t = q.trim().toLowerCase()
    const close = (f: () => void) => () => { onClose(); f() }
    const pages = PAGES.filter((p) => !t || p.label.toLowerCase().includes(t) || p.group.toLowerCase().includes(t))
      .map((p) => ({ key: 'p' + p.id, group: 'Trang', icon: p.icon, label: p.label, hint: p.group, run: close(() => go(p.id as Page)) }))
    const actions: Hit[] = [
      { key: 'a-theme', group: 'Lệnh', icon: <Moon size={18} />, label: 'Đổi giao diện sáng / tối', run: close(toggleTheme) },
      { key: 'a-ann', group: 'Lệnh', icon: <ArrowRight size={18} />, label: 'Soạn thông báo mới', run: close(() => go('announcements')) },
      { key: 'a-csv', group: 'Lệnh', icon: <ArrowRight size={18} />, label: 'Xuất danh sách người dùng (CSV)', run: close(() => go('users', 'export')) },
      { key: 'a-out', group: 'Lệnh', icon: <LogOut size={18} />, label: 'Đăng xuất', run: close(signOut) },
    ].filter((a) => !t || a.label.toLowerCase().includes(t))
    const people = (found?.users ?? []).map((u) => ({ key: 'u' + u.id, group: 'Người dùng', icon: <User size={18} />, label: u.name, hint: `${u.id} · ${u.province}`, run: close(() => go('users', u.id)) }))
    const reports = (found?.reports ?? []).map((r) => ({ key: 'r' + r.id, group: 'Báo cáo', icon: <ShieldAlert size={18} />, label: r.reason, hint: r.id, run: close(() => go('moderation')) }))
    const tickets = (found?.tickets ?? []).map((x) => ({ key: 't' + x.id, group: 'Hỗ trợ', icon: <Headphones size={18} />, label: x.subject, hint: `${x.id} · ${x.userName}`, run: close(() => go('support', x.id)) }))
    return [...people, ...pages, ...reports, ...tickets, ...actions]
  }, [q, found, go, onClose, toggleTheme, signOut])
  useEffect(() => setSel(0), [q, found])
  useEffect(() => { list.current?.querySelector('.sel')?.scrollIntoView({ block: 'nearest' }) }, [sel])
  const onKey = (e: React.KeyboardEvent) => {
    if (e.key === 'Escape') onClose()
    if (e.key === 'ArrowDown') { e.preventDefault(); setSel((s) => Math.min(hits.length - 1, s + 1)) }
    if (e.key === 'ArrowUp') { e.preventDefault(); setSel((s) => Math.max(0, s - 1)) }
    if (e.key === 'Enter') hits[sel]?.run()
  }
  let lastGroup = ''
  return (
    <>
      <motion.div className="scrim" style={{ zIndex: 60 }} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} onClick={onClose} />
      <motion.div className="glass palette" role="dialog" aria-label="Bảng lệnh" initial={{ opacity: 0, y: -12, x: '-50%', scale: 0.98 }} animate={{ opacity: 1, y: 0, x: '-50%', scale: 1 }} exit={{ opacity: 0, y: -8, x: '-50%' }}>
        <div className="row" style={{ paddingLeft: 18 }}>
          <Search size={18} className="muted" />
          <input autoFocus placeholder="Tìm người dùng, báo cáo, phiếu hỗ trợ, trang, lệnh…" value={q} onChange={(e) => setQ(e.target.value)} onKeyDown={onKey} aria-label="Tìm kiếm" />
        </div>
        <div className="results" ref={list} role="listbox">
          {hits.map((h, i) => {
            const head = h.group !== lastGroup ? <div className="group">{h.group}</div> : null
            lastGroup = h.group
            return (
              <div key={h.key}>
                {head}
                <button className={`opt ${i === sel ? 'sel' : ''}`} role="option" aria-selected={i === sel} onMouseEnter={() => setSel(i)} onClick={h.run}>
                  {h.icon}<span>{h.label}</span>{h.hint && <small>{h.hint}</small>}
                </button>
              </div>
            )
          })}
          {hits.length === 0 && <div className="muted" style={{ padding: 20, textAlign: 'center' }}>Không tìm thấy gì.</div>}
        </div>
        <div className="tiny" style={{ padding: '10px 16px', borderTop: '1px solid var(--line)', display: 'flex', gap: 14 }}>
          <span><kbd>↑</kbd> <kbd>↓</kbd> chọn</span><span><kbd>Enter</kbd> mở</span><span><kbd>Esc</kbd> đóng</span>
        </div>
      </motion.div>
    </>
  )
}
