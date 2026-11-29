export type MaintenanceKind = 'maintenance' | 'upgrade'
export type MaintenanceWindow = { startsAt: number; endsAt: number; kind: MaintenanceKind }

export function readMaintenanceWindow(raw: unknown): MaintenanceWindow | null {
  if (!raw || typeof raw !== 'object') return null
  const { startsAt, endsAt, kind } = raw as MaintenanceWindow
  return Number.isSafeInteger(startsAt) && Number.isSafeInteger(endsAt) &&
    startsAt >= 0 && endsAt > startsAt && endsAt <= 253_402_300_799_999 &&
    (kind === 'maintenance' || kind === 'upgrade') ? { startsAt, endsAt, kind } : null
}

export function windowStatus(manual: boolean, window: MaintenanceWindow | null, now: number) {
  if (manual) return 'manual'
  if (!window || now >= window.endsAt) return 'idle'
  return now < window.startsAt ? 'scheduled' : 'active'
}

export function localDateValue(time: number) {
  const date = new Date(time)
  const digit = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${digit(date.getMonth() + 1)}-${digit(date.getDate())}T${digit(date.getHours())}:${digit(date.getMinutes())}`
}

export function readLocalDate(value: string) {
  const time = +new Date(value)
  return Number.isFinite(time) && localDateValue(time) === value ? time : NaN
}
