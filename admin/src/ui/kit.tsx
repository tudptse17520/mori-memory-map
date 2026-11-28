import { AnimatePresence, motion, useInView, useReducedMotion } from 'motion/react'
import { Check, ChevronLeft, ChevronRight, Info as InfoIcon, X } from 'lucide-react'
import { createContext, ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { initials, num } from '../api'

/** A glass card that rises into place, in turn ([index] staggers the entrance). */
export function Card({ className = '', index = 0, children, onClick }: { className?: string; index?: number; children: ReactNode; onClick?: () => void }) {
  const reduce = useReducedMotion()
  return (
    <motion.section className={`glass card ${className}`} onClick={onClick}
      initial={reduce ? false : { opacity: 0, y: 16, scale: 0.985 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      transition={{ type: 'spring', stiffness: 260, damping: 28, delay: reduce ? 0 : Math.min(index, 12) * 0.04 }}
      whileHover={onClick ? { y: -3 } : undefined}>
      {children}
    </motion.section>
  )
}

export function CardHead({ title, sub, def, children }: { title: ReactNode; sub?: ReactNode; def?: string; children?: ReactNode }) {
  return (
    <div className="card-head">
      <div><h3>{title}{def && <Info text={def} />}</h3>{sub && <div className="sub">{sub}</div>}</div>
      {children && <div className="row" style={{ flexWrap: 'wrap' }}>{children}</div>}
    </div>
  )
}

export function PageHead({ title, sub, children }: { title: string; sub?: ReactNode; children?: ReactNode }) {
  return (
    <motion.div className="page-head" initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.3 }}>
      <div><h1>{title}</h1>{sub && <p>{sub}</p>}</div>
      {children && <div className="head-actions">{children}</div>}
    </motion.div>
  )
}

/** A number whose digits roll into place like an odometer the first time it is seen, and on every change. */
export function Odometer({ value, format = num }: { value: number; format?: (n: number) => string }) {
  const ref = useRef<HTMLSpanElement>(null)
  const seen = useInView(ref, { once: true })
  const reduce = useReducedMotion()
  const text = format(value)
  const show = seen || reduce
  return (
    <span ref={ref} className="odo num" aria-label={text}>
      {text.split('').map((ch, i) => {
        if (ch < '0' || ch > '9') return <span key={i} aria-hidden>{ch === ' ' ? ' ' : ch}</span>
        const d = show ? Number(ch) : 0
        return (
          <span key={i} className="col" aria-hidden>
            <span style={{ transform: `translateY(${-d * 1.1}em)`, transitionDelay: `${(text.length - i) * 40}ms` }}>
              {'0123456789'.split('').map((n) => <i key={n}>{n}</i>)}
            </span>
          </span>
        )
      })}
    </span>
  )
}

export function Delta({ value, invert = false, suffix = '' }: { value: number | null | undefined; invert?: boolean; suffix?: string }) {
  if (value == null || !Number.isFinite(value)) return <span className="delta flat">mới</span>
  const up = value > 0.0005, down = value < -0.0005
  const good = invert ? down : up
  const cls = !up && !down ? 'flat' : good ? 'up' : 'down'
  return <span className={`delta ${cls}`}>{up ? '▲' : down ? '▼' : '•'} {(Math.abs(value) * 100).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}%{suffix}</span>
}

/** "i" with a metric's written definition on hover or focus. */
// The tip is placed in the viewport (fixed, clamped to the edges), so it never widens the page on a phone. Hover or
// focus opens it on a laptop; a tap opens it on a phone and a tap anywhere else closes it.
export function Info({ text }: { text: string }) {
  const ref = useRef<HTMLButtonElement>(null)
  const [at, setAt] = useState<{ left: number; top: number; below: boolean } | null>(null)
  const open = () => {
    const r = ref.current?.getBoundingClientRect()
    if (!r) return
    const w = Math.min(270, innerWidth - 24)
    const left = Math.max(12, Math.min(innerWidth - w - 12, r.left + r.width / 2 - w / 2))
    const below = r.top < 140
    setAt({ left, top: below ? r.bottom + 8 : r.top - 8, below })
  }
  useEffect(() => {
    if (!at) return
    const close = (e: Event) => { if (!(e.target instanceof Node && ref.current?.contains(e.target))) setAt(null) }
    addEventListener('scroll', close, true); addEventListener('pointerdown', close); addEventListener('resize', close)
    return () => { removeEventListener('scroll', close, true); removeEventListener('pointerdown', close); removeEventListener('resize', close) }
  }, [at])
  return (
    <button type="button" ref={ref} className="infotip" aria-label={text} aria-expanded={!!at}
      onMouseEnter={open} onMouseLeave={() => setAt(null)} onFocus={open} onBlur={() => setAt(null)}
      onClick={(e) => { e.stopPropagation(); if (at) setAt(null); else open() }}>
      <InfoIcon size={14} />
      {at && createPortal(
        <span className="tip" role="tooltip" style={{ left: at.left, top: at.top, width: Math.min(270, innerWidth - 24), transform: at.below ? undefined : 'translateY(-100%)' }}>{text}</span>,
        document.body)}
    </button>
  )
}

export function Kpi({ icon, label, value, format, delta, invert, hint, def, gold, spark, index = 0, onClick }: {
  icon: ReactNode; label: string; value: number | null; format?: (n: number) => string; delta?: number | null; invert?: boolean
  hint?: ReactNode; def?: string; gold?: boolean; spark?: number[]; index?: number; onClick?: () => void
}) {
  return (
    <Card className="span-3 kpi" index={index} onClick={onClick}>
      <div className="top">
        <span className={`chip-icon ${gold ? 'gold' : ''}`}>{icon}</span>
        {delta !== undefined && <Delta value={delta} invert={invert} />}
      </div>
      <div className="value">{value == null ? '—' : <Odometer value={value} format={format} />}</div>
      <div className="label">{label}{def && <Info text={def} />}</div>
      {hint && <div className="hint">{hint}</div>}
      {spark && spark.length > 1 && <div style={{ marginTop: 'auto', paddingTop: 6 }}><Spark values={spark} color={gold ? '#d99b2b' : 'var(--c1)'} /></div>}
    </Card>
  )
}

export function Spark({ values, color = 'var(--c1)', height = 36 }: { values: number[]; color?: string; height?: number }) {
  const w = 200
  const min = Math.min(...values), max = Math.max(...values)
  const pts = values.map((v, i) => [(i / Math.max(1, values.length - 1)) * w, height - 3 - ((v - min) / Math.max(1e-9, max - min)) * (height - 8)])
  const d = pts.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)},${y.toFixed(1)}`).join(' ')
  const id = useMemo(() => 'sp' + Math.random().toString(36).slice(2, 8), [])
  return (
    <svg viewBox={`0 0 ${w} ${height}`} width="100%" height={height} preserveAspectRatio="none" aria-hidden>
      <defs><linearGradient id={id} x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor={color} stopOpacity="0.28" /><stop offset="1" stopColor={color} stopOpacity="0" /></linearGradient></defs>
      <path d={`${d} L${w},${height} L0,${height} Z`} fill={`url(#${id})`} />
      <motion.path d={d} fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" vectorEffect="non-scaling-stroke"
        initial={{ pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.1, ease: 'easeOut' }} />
    </svg>
  )
}

export function Segmented<T extends string | number>({ options, value, onChange, id }: {
  options: { id: T; label: ReactNode; n?: number }[]; value: T; onChange: (v: T) => void; id: string
}) {
  return (
    <div className="seg" role="tablist">
      {options.map((o) => (
        <button key={String(o.id)} role="tab" aria-selected={o.id === value} className={o.id === value ? 'on' : ''} onClick={() => onChange(o.id)}>
          {o.id === value && <motion.span layoutId={`seg-${id}`} className="thumb" transition={{ type: 'spring', stiffness: 420, damping: 34 }} />}
          <span>{o.label}</span>{o.n !== undefined && <span className="n num">{o.n}</span>}
        </button>
      ))}
    </div>
  )
}

export const RANGES = [{ id: 7, label: '7 ngày' }, { id: 30, label: '30 ngày' }, { id: 90, label: '90 ngày' }]

/** Rounded vertical bars (a "capsule" each); the highlighted ones are gold, values show on hover or always. */
export function Capsules({ data, format = num, height = 170, always = false, max: ceiling }: { data: { label: string; value: number; hl?: boolean }[]; format?: (n: number) => string; height?: number; always?: boolean; max?: number }) {
  const max = ceiling ?? Math.max(1, ...data.map((d) => d.value))
  const [hover, setHover] = useState<number | null>(null)
  return (
    <div className="capsules" style={{ height }} onMouseLeave={() => setHover(null)}>
      {data.map((d, i) => (
        <div key={i} className={`capsule ${d.hl ? 'hl' : ''}`} onMouseEnter={() => setHover(i)}>
          <span className={`val ${hover === i || (always && !d.hl) ? '' : d.hl ? '' : 'ghost'}`} style={{ visibility: hover === i || d.hl || always ? 'visible' : 'hidden' }}>{format(d.value)}</span>
          <div className="well">
            <motion.div className="fill" initial={{ height: 0 }} animate={{ height: `${(d.value / max) * 100}%` }} transition={{ type: 'spring', stiffness: 120, damping: 20, delay: i * 0.03 }} />
          </div>
          <span className="lab">{d.label}</span>
        </div>
      ))}
    </div>
  )
}

/** A donut with its total (or [center]) in the middle. */
export function Donut({ data, size = 170, stroke = 22, center }: { data: { name: string; value: number; color: string }[]; size?: number; stroke?: number; center?: ReactNode }) {
  const total = data.reduce((s, d) => s + d.value, 0) || 1
  const r = (size - stroke) / 2, c = 2 * Math.PI * r
  let offset = 0
  const gap = data.length > 1 ? 3 : 0
  return (
    <div style={{ position: 'relative', width: size, height: size, flex: 'none' }}>
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} style={{ transform: 'rotate(-90deg)' }} aria-hidden>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--track)" strokeWidth={stroke} />
        {data.map((d, i) => {
          const len = Math.max(0, (d.value / total) * c - gap)
          const el = (
            <motion.circle key={d.name} cx={size / 2} cy={size / 2} r={r} fill="none" stroke={d.color} strokeWidth={stroke} strokeLinecap="round"
              strokeDasharray={`${len} ${c}`} initial={{ strokeDashoffset: c }} animate={{ strokeDashoffset: -offset }}
              transition={{ duration: 1.1, ease: [0.16, 1, 0.3, 1], delay: i * 0.08 }} />
          )
          offset += (d.value / total) * c
          return el
        })}
      </svg>
      <div style={{ position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', textAlign: 'center' }}>{center}</div>
    </div>
  )
}

/** A ring that draws itself to [value] (0…1). */
export function Ring({ value, size = 130, stroke = 12, label, color = 'url(#ringGold)' }: { value: number; size?: number; stroke?: number; label?: ReactNode; color?: string }) {
  const r = (size - stroke) / 2, c = 2 * Math.PI * r
  return (
    <div style={{ position: 'relative', width: size, height: size, flex: 'none' }}>
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden>
        <defs>
          <linearGradient id="ringGold" x1="0" x2="1" y1="0" y2="1"><stop offset="0" stopColor="#fff1c9" /><stop offset="0.5" stopColor="#f2c463" /><stop offset="1" stopColor="#b9802a" /></linearGradient>
          <linearGradient id="ringBlue" x1="0" x2="1" y1="0" y2="1"><stop offset="0" stopColor="#39d0bf" /><stop offset="1" stopColor="#2546d6" /></linearGradient>
        </defs>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--track)" strokeWidth={stroke} />
        <motion.circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke={color} strokeWidth={stroke} strokeLinecap="round"
          transform={`rotate(-90 ${size / 2} ${size / 2})`} strokeDasharray={c}
          initial={{ strokeDashoffset: c }} animate={{ strokeDashoffset: c * (1 - Math.max(0, Math.min(1, value))) }}
          transition={{ duration: 1.3, ease: [0.16, 1, 0.3, 1] }} />
      </svg>
      <div style={{ position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', textAlign: 'center' }}>{label}</div>
    </div>
  )
}

export function BarList({ rows, format = num }: { rows: { name: ReactNode; value: number; extra?: ReactNode }[]; format?: (n: number) => string }) {
  const max = Math.max(1, ...rows.map((r) => r.value))
  return (
    <div>
      {rows.map((r, i) => (
        <div key={i} className="bar-row">
          <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{r.name}</span>
          <div className="track"><motion.i initial={{ width: 0 }} animate={{ width: `${(r.value / max) * 100}%` }} transition={{ duration: 0.9, delay: i * 0.04 }} /></div>
          <span className="num" style={{ fontWeight: 650, minWidth: 48, textAlign: 'right' }}>{format(r.value)}{r.extra}</span>
        </div>
      ))}
    </div>
  )
}

export function Switch({ on, onChange, label, disabled }: { on: boolean; onChange: (v: boolean) => void; label: string; disabled?: boolean }) {
  return <button className={`switch ${on ? 'on' : ''}`} role="switch" aria-checked={on} aria-label={label} disabled={disabled} onClick={() => onChange(!on)} />
}

export function Avatar({ name, gold, size = '' }: { name: string; gold?: boolean; size?: '' | 'sm' | 'lg' | 'xl' }) {
  // A stable colour per name, from the chart palette.
  const hues = ['var(--c1), var(--c2)', 'var(--c5), var(--c1)', 'var(--c2), var(--c6)', 'var(--c4), var(--c3)', 'var(--c6), var(--c5)']
  const h = [...name].reduce((s, ch) => s + ch.charCodeAt(0), 0) % hues.length
  return <div className={`avatar ${gold ? 'gold' : ''} ${size}`} style={gold ? undefined : { background: `linear-gradient(135deg, ${hues[h]})` }}>{initials(name)}</div>
}

export function Empty({ children }: { children: ReactNode }) {
  return <div className="muted" style={{ padding: 28, textAlign: 'center', display: 'grid', justifyItems: 'center', gap: 8 }}>{children}</div>
}

export function Skeleton({ h = 120 }: { h?: number }) {
  return <div className="skeleton" style={{ height: h }} />
}

export function Loading() {
  return (
    <div className="grid">
      {[0, 1, 2, 3].map((i) => <div key={i} className="glass card span-3"><Skeleton h={110} /></div>)}
      <div className="glass card span-8"><Skeleton h={260} /></div>
      <div className="glass card span-4"><Skeleton h={260} /></div>
    </div>
  )
}

/** A month calendar; [marks] maps a day key (yyyy-mm-dd) to coloured dots. */
export function Calendar({ marks, selected, onSelect }: { marks: Record<string, string[]>; selected?: string; onSelect?: (key: string) => void }) {
  const [cursor, setCursor] = useState(() => { const d = new Date(); return new Date(d.getFullYear(), d.getMonth(), 1) })
  const todayKey = keyOf(new Date())
  const first = (cursor.getDay() + 6) % 7
  const days: Date[] = []
  for (let i = -first; i < 42 - first; i++) days.push(new Date(cursor.getFullYear(), cursor.getMonth(), 1 + i))
  return (
    <div>
      <div className="between" style={{ marginBottom: 10 }}>
        <b style={{ fontFamily: 'var(--display)', fontSize: 17 }}>{cursor.toLocaleDateString('vi-VN', { month: 'long', year: 'numeric' })}</b>
        <div className="row">
          <button className="icon-btn" style={{ width: 32, height: 32, borderRadius: 10 }} aria-label="Tháng trước" onClick={() => setCursor(new Date(cursor.getFullYear(), cursor.getMonth() - 1, 1))}><ChevronLeft size={16} /></button>
          <button className="icon-btn" style={{ width: 32, height: 32, borderRadius: 10 }} aria-label="Tháng sau" onClick={() => setCursor(new Date(cursor.getFullYear(), cursor.getMonth() + 1, 1))}><ChevronRight size={16} /></button>
        </div>
      </div>
      <div className="cal">
        {['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((d) => <div key={d} className="dow">{d}</div>)}
        {days.map((d) => {
          const k = keyOf(d)
          return (
            <button key={k} className={`d ${d.getMonth() !== cursor.getMonth() ? 'out' : ''} ${k === todayKey ? 'today' : ''} ${k === selected ? 'sel' : ''}`} onClick={() => onSelect?.(k)}>
              {d.getDate()}
              {marks[k] && <span className="marks">{marks[k].slice(0, 3).map((c, i) => <i key={i} style={{ background: c }} />)}</span>}
            </button>
          )
        })}
      </div>
    </div>
  )
}
export const keyOf = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

export function Drawer({ open, onClose, children, label }: { open: boolean; onClose: () => void; children: ReactNode; label: string }) {
  useEffect(() => {
    if (!open) return
    const on = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose() }
    addEventListener('keydown', on)
    return () => removeEventListener('keydown', on)
  }, [open, onClose])
  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div className="scrim" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} onClick={onClose} />
          <motion.aside className="glass drawer" role="dialog" aria-label={label} initial={{ x: 60, opacity: 0 }} animate={{ x: 0, opacity: 1 }} exit={{ x: 60, opacity: 0 }}
            transition={{ type: 'spring', stiffness: 300, damping: 32 }}>
            <button className="icon-btn" aria-label="Đóng" onClick={onClose} style={{ position: 'absolute', top: 14, right: 14, zIndex: 3, background: 'rgba(255,255,255,.2)', color: '#fff', borderColor: 'transparent' }}><X size={18} /></button>
            {children}
          </motion.aside>
        </>
      )}
    </AnimatePresence>
  )
}

// Toasts and confirmation dialogs, available to every page.
type Confirm = { title: string; text?: string; ok?: string; danger?: boolean }
const Ui = createContext<{ toast: (msg: string) => void; confirm: (c: Confirm) => Promise<boolean> }>({ toast: () => {}, confirm: async () => false })
export const useUi = () => useContext(Ui)

export function UiProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<{ id: number; msg: string }[]>([])
  const [ask, setAsk] = useState<(Confirm & { resolve: (v: boolean) => void }) | null>(null)
  const toast = useCallback((msg: string) => {
    const id = Date.now() + Math.random()
    setToasts((t) => [...t, { id, msg }])
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 2800)
  }, [])
  const confirm = useCallback((c: Confirm) => new Promise<boolean>((resolve) => setAsk({ ...c, resolve })), [])
  const close = (v: boolean) => { ask?.resolve(v); setAsk(null) }
  return (
    <Ui.Provider value={{ toast, confirm }}>
      {children}
      <div className="toasts" aria-live="polite">
        <AnimatePresence>
          {toasts.map((t) => (
            <motion.div key={t.id} className="toast" initial={{ opacity: 0, y: 16, scale: 0.96 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, x: 40 }}>
              <Check size={16} /> {t.msg}
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
      <AnimatePresence>
        {ask && (
          <>
            <motion.div className="scrim" style={{ zIndex: 60 }} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} onClick={() => close(false)} />
            <motion.div className="glass modal" style={{ zIndex: 61 }} role="alertdialog" aria-label={ask.title}
              initial={{ opacity: 0, scale: 0.94, x: '-50%', y: '-46%' }} animate={{ opacity: 1, scale: 1, x: '-50%', y: '-50%' }} exit={{ opacity: 0, scale: 0.96, x: '-50%', y: '-48%' }}>
              <h3 style={{ fontSize: 19 }}>{ask.title}</h3>
              {ask.text && <p className="muted" style={{ fontSize: 13.5, lineHeight: 1.55 }}>{ask.text}</p>}
              <div className="row" style={{ justifyContent: 'flex-end', marginTop: 18 }}>
                <button className="btn glass-btn" onClick={() => close(false)}>Huỷ</button>
                <button className={`btn ${ask.danger ? 'danger' : 'primary'}`} autoFocus onClick={() => close(true)}>{ask.ok ?? 'Đồng ý'}</button>
              </div>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </Ui.Provider>
  )
}

/** Colour for a 0…1 value on a sapphire scale (heatmaps). */
export function heatColor(v: number) {
  const a = Math.max(0.06, Math.min(1, v))
  return `color-mix(in srgb, var(--c1) ${Math.round(a * 100)}%, var(--track))`
}

export const CHART = ['var(--c1)', 'var(--c2)', 'var(--c3)', 'var(--c4)', 'var(--c5)', 'var(--c6)']
