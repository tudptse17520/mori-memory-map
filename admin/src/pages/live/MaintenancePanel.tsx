import { Clock3, Construction } from 'lucide-react'
import { useEffect, useId, useState } from 'react'
import { readLocalDate, readMaintenanceWindow, windowStatus, type MaintenanceKind } from '../../backend/maintenance'
import type { Control, ControlPatch } from '../../backend/live'
import { Card, CardHead, useUi } from '../../ui/kit'
import { MaintenanceDateTimePicker } from './MaintenanceDateTimePicker'

const durations = [15, 30, 60, 120]
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' })
const number = (n: number) => String(n).padStart(2, '0')

export function MaintenancePanel({ control, busy, save }: {
  control: Control
  busy: boolean
  save: (patch: ControlPatch, action: string, target: string, success: string) => Promise<boolean>
}) {
  const id = useId()
  const { confirm, toast } = useUi()
  const [now, setNow] = useState(Date.now)
  const [kind, setKind] = useState<MaintenanceKind>('maintenance')
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const [duration, setDuration] = useState(30)
  const [msg, setMsg] = useState(control.maintenanceMessage)
  const window = control.maintenanceWindow
  const status = windowStatus(control.maintenance, window, now)
  useEffect(() => { setMsg(control.maintenanceMessage) }, [control.maintenanceMessage])
  useEffect(() => {
    setNow(Date.now())
    if (!window) return
    const timer = setInterval(() => {
      const time = Date.now()
      setNow(time)
      if (time >= window.endsAt) clearInterval(timer)
    }, 1000)
    return () => clearInterval(timer)
  }, [window])

  const left = Math.ceil(Math.max(0, (status === 'scheduled' ? window?.startsAt ?? now : window?.endsAt ?? now) - now) / 1000)
  const startsAt = start ? readLocalDate(start) : Date.now()
  const endsAt = end ? readLocalDate(end) : startsAt + duration * 60_000
  const invalid = Boolean((start || end) && (!Number.isFinite(startsAt) || !Number.isFinite(endsAt) || endsAt <= startsAt || (start && startsAt + 60_000 <= now)))

  async function schedule() {
    const writtenAt = Date.now()
    const begins = start ? readLocalDate(start) : writtenAt
    const chosen = readMaintenanceWindow({ startsAt: begins, endsAt: end ? readLocalDate(end) : begins + duration * 60_000, kind })
    if (!chosen || chosen.endsAt <= writtenAt || (start && begins + 60_000 <= writtenAt)) {
      toast('Chọn giờ bắt đầu và kết thúc hợp lệ.')
      return
    }
    const title = kind === 'upgrade' ? 'nâng cấp' : 'bảo trì'
    if (!await confirm({ title: begins > writtenAt ? 'Lên lịch ' + title + '?' : 'Bắt đầu ' + title + '?',
      text: `Từ ${date.format(begins)} đến ${date.format(chosen.endsAt)}. Mori sẽ tự mở lại khi hết giờ.`, ok: 'Áp dụng', danger: true })) return
    if (chosen.endsAt <= Date.now()) { toast('Giờ kết thúc đã qua. Hãy chọn lại.'); return }
    await save({ maintenance: false, maintenanceWindow: chosen, maintenanceMessage: msg.trim() },
      'đã đặt lịch ' + title, `${date.format(begins)} → ${date.format(chosen.endsAt)}`, 'Đã lưu lịch')
  }

  return <Card className="span-6 maintenance-card">
    <CardHead title={<><Construction size={16} /> Lịch bảo trì</>} />
    <div className="maintenance-status" data-status={status}>
      <Clock3 size={20} aria-hidden />
      <div>
        <b>{status === 'active' ? (window?.kind === 'upgrade' ? 'Đang nâng cấp' : 'Đang bảo trì') :
          status === 'scheduled' ? 'Đã lên lịch' : status === 'manual' ? 'Bảo trì đến khi tắt' : 'Mori đang hoạt động'}</b>
        {window && (status === 'active' || status === 'scheduled') && <>
          <div className="tiny">{date.format(window.startsAt)} → {date.format(window.endsAt)}</div>
          <div className="maintenance-digits">
            <span className="tiny">{status === 'scheduled' ? 'Bắt đầu sau' : 'Mở lại sau'}</span>
            <time>{number(Math.floor(left / 3600))}:{number(Math.floor(left / 60) % 60)}:{number(left % 60)}</time>
          </div>
        </>}
      </div>
    </div>
    <form className="maintenance-form" onSubmit={event => { event.preventDefault(); void schedule() }}>
      <label htmlFor={id + '-kind'}><span id={id + '-kind-label'}>Chế độ</span>
        <select id={id + '-kind'} aria-labelledby={id + '-kind-label'} className="field" value={kind}
          onChange={e => setKind(e.target.value as MaintenanceKind)}>
          <option value="maintenance">Bảo trì</option><option value="upgrade">Nâng cấp</option>
        </select>
      </label>
      <div className="maintenance-dates">
        <MaintenanceDateTimePicker label="Bắt đầu" value={start} automatic="Ngay sau khi lưu"
          earliest={() => Date.now()} suggested={() => Date.now() + 10 * 60_000} onChange={setStart} />
        <MaintenanceDateTimePicker label="Kết thúc" value={end} automatic={'Sau ' + duration + ' phút'}
          earliest={() => Math.max(Date.now(), start ? readLocalDate(start) + 1 : 0)}
          suggested={() => (start ? readLocalDate(start) : Date.now()) + duration * 60_000} onChange={setEnd} />
      </div>
      {!end && <div className="maintenance-presets" role="group" aria-label="Thời lượng">
        {durations.map(minutes => <button type="button" key={minutes} className="btn glass-btn"
          aria-pressed={duration === minutes} onClick={() => setDuration(minutes)}>{minutes} phút</button>)}
      </div>}
      {invalid && <div className="maintenance-error" role="alert">Giờ bắt đầu phải còn hiệu lực và trước giờ kết thúc.</div>}
      <label htmlFor={id + '-msg'}>Lời nhắn trên điện thoại
        <textarea id={id + '-msg'} className="field" rows={2} maxLength={300} value={msg}
          onChange={e => setMsg(e.target.value)} placeholder="Ví dụ: Mori đang nâng cấp đồng bộ." />
      </label>
      <div className="maintenance-actions">
        <button type="submit" className="btn primary" disabled={busy || invalid}>{start ? 'Lưu lịch' : 'Bắt đầu ngay'}</button>
        {status !== 'idle' && <button type="button" className="btn glass-btn" disabled={busy} onClick={async () => {
          const action = status === 'scheduled' ? 'Hủy lịch' : 'Kết thúc bảo trì'
          if (await confirm({ title: action + '?', text: 'Mori sẽ hoạt động bình thường.', ok: action }))
            await save({ maintenance: false, maintenanceWindow: null }, status === 'scheduled' ? 'đã hủy lịch bảo trì' : 'đã kết thúc bảo trì', 'app', 'Đã cập nhật')
        }}>{status === 'scheduled' ? 'Hủy lịch' : 'Kết thúc'}</button>}
        {msg.trim() !== control.maintenanceMessage && status !== 'idle' && <button type="button" className="btn glass-btn" disabled={busy}
          onClick={() => save({ maintenanceMessage: msg.trim() }, 'đã đổi lời nhắn bảo trì', 'app', 'Đã lưu lời nhắn')}>Lưu lời nhắn</button>}
      </div>
    </form>
  </Card>
}
