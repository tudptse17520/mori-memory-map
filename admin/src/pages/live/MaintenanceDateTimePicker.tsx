import { CalendarDays, ChevronLeft, ChevronRight, X } from 'lucide-react'
import { useId, useRef, useState } from 'react'
import { localDateValue, readLocalDate } from '../../backend/maintenance'

const monthLabel = new Intl.DateTimeFormat('vi-VN', { month: 'long', year: 'numeric' })
const fullDate = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'full' })
const shortDate = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short' })
const weekdays = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN']
const dayStamp = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
const monthStamp = (d: Date, offset = 0) => new Date(d.getFullYear(), d.getMonth() + offset, 1).getTime()

export function MaintenanceDateTimePicker({ label, value, automatic, earliest, suggested, onChange }: {
  label: string
  value: string
  automatic: string
  earliest: () => number
  suggested: () => number
  onChange: (value: string) => void
}) {
  const id = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const [minimum, setMinimum] = useState(0)
  const [selected, setSelected] = useState(0)
  const [month, setMonth] = useState(0)
  const [time, setTime] = useState('')
  const first = new Date(month)
  const offset = (first.getDay() + 6) % 7
  const count = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate()
  const chosen = readLocalDate(localDateValue(selected).slice(0, 10) + 'T' + time)
  const valid = Number.isFinite(chosen) && chosen >= minimum
  const current = value ? new Date(readLocalDate(value)) : null

  function open() {
    const min = Math.ceil(earliest() / 60_000) * 60_000
    const initial = new Date(Math.max(min, value ? readLocalDate(value) : suggested()))
    setMinimum(min)
    setMonth(monthStamp(initial))
    setSelected(dayStamp(initial))
    setTime(localDateValue(+initial).slice(11))
    dialog.current?.showModal()
  }

  function finish(next: string) {
    onChange(next)
    dialog.current?.close()
  }

  return <div className="schedule-picker">
    <button type="button" className="schedule-trigger" onClick={open}
      aria-haspopup="dialog" aria-label={'Chọn giờ ' + label.toLowerCase()}>
      <CalendarDays size={20} aria-hidden />
      <span><small>{label}</small><strong>{current ? shortDate.format(current) + ' · ' + value.slice(11) : automatic}</strong></span>
    </button>
    <dialog ref={dialog} className="schedule-dialog" aria-labelledby={id + '-title'}
      onClick={event => { if (event.target === event.currentTarget) event.currentTarget.close() }}
      onKeyDown={event => { if (event.key === 'Enter' && event.target instanceof HTMLInputElement) event.preventDefault() }}>
      <div className="schedule-dialog-body">
        <div className="schedule-heading">
          <h2 id={id + '-title'}>Chọn giờ {label.toLowerCase()}</h2>
          <button type="button" className="schedule-icon" aria-label="Đóng lịch" onClick={() => dialog.current?.close()}><X size={18} /></button>
        </div>
        <div className="schedule-month">
          <button type="button" className="schedule-icon" aria-label="Tháng trước" disabled={month <= monthStamp(new Date(minimum))}
            onClick={() => setMonth(monthStamp(first, -1))}><ChevronLeft size={18} /></button>
          <strong aria-live="polite">{monthLabel.format(first)}</strong>
          <button type="button" className="schedule-icon" aria-label="Tháng sau"
            onClick={() => setMonth(monthStamp(first, 1))}><ChevronRight size={18} /></button>
        </div>
        <div className="schedule-grid" role="group" aria-label="Ngày">
          {weekdays.map(day => <span key={day} aria-hidden>{day}</span>)}
          {Array.from({ length: offset }, (_, i) => <span key={'gap-' + i} aria-hidden />)}
          {Array.from({ length: count }, (_, i) => {
            const day = new Date(first.getFullYear(), first.getMonth(), i + 1)
            return <button key={+day} type="button" aria-label={fullDate.format(day)}
              aria-current={+day === dayStamp(new Date()) ? 'date' : undefined} aria-pressed={+day === selected}
              disabled={+day < dayStamp(new Date(minimum))} onClick={() => setSelected(+day)}>{i + 1}</button>
          })}
        </div>
        <div className="schedule-time">
          <label htmlFor={id + '-time'}><span>Giờ trên thiết bị</span><small>{fullDate.format(selected)}</small></label>
          <input id={id + '-time'} className="field" type="time" value={time} onChange={event => setTime(event.target.value)} />
        </div>
        {!valid && <p className="maintenance-error" role="status">Chọn một ngày và giờ còn hiệu lực.</p>}
        <div className="schedule-footer">
          <button type="button" className="btn glass-btn" onClick={() => finish('')}>Dùng mặc định</button>
          <button type="button" className="btn primary" disabled={!valid} onClick={() => finish(localDateValue(chosen))}>Chọn</button>
        </div>
      </div>
    </dialog>
  </div>
}
