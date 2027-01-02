/** E.g. "45 min", "8 h" or "6 h 45". */
export function duration(minutes: number) {
  if (minutes > 0 && minutes < 60) return `${minutes} min`
  const rest = minutes % 60
  return `${Math.floor(minutes / 60)} h${rest ? ` ${String(rest).padStart(2, '0')}` : ''}`
}

const dayMillis = 86_400_000

/** Both are ISO dates, which parse as midnight UTC. */
export const daysBetween = (from: string, to: string) =>
  (Date.parse(to) - Date.parse(from)) / dayMillis

const day = new Intl.DateTimeFormat('es', { day: 'numeric', timeZone: 'UTC' })
const dayAndMonth = new Intl.DateTimeFormat('es', { day: 'numeric', month: 'long', timeZone: 'UTC' })

/** The week from `monday`, e.g. "del 21 al 27 de diciembre". */
export function weekRange(monday: string) {
  const first = new Date(monday)
  const last = new Date(first.getTime() + 6 * dayMillis)
  const from = first.getUTCMonth() === last.getUTCMonth() ? day : dayAndMonth
  return `del ${from.format(first)} al ${dayAndMonth.format(last)}`
}

const weekday = new Intl.DateTimeFormat('es', { weekday: 'long', timeZone: 'UTC' })

/** E.g. "jueves". */
export const weekdayOf = (date: string) => weekday.format(new Date(date))

/** E.g. "Jueves 17 de diciembre". */
export const fullDay = (date: string) =>
  capitalised(`${weekdayOf(date)} ${dayAndMonth.format(new Date(date))}`)

/** E.g. "hoy", "ayer", "el domingo" or, a week away or more, "el jueves 24". */
export function relativeDay(today: string, date: string) {
  const away = daysBetween(today, date)
  if (away === 0) return 'hoy'
  if (away === 1) return 'mañana'
  if (away === -1) return 'ayer'
  const name = `el ${weekdayOf(date)}`
  return Math.abs(away) < 7 ? name : `${name} ${day.format(new Date(date))}`
}

/** E.g. "9:00" for "09:00". */
export const clock = (time: string) => time.replace(/^0/, '')

export const capitalised = (text: string) => text.charAt(0).toUpperCase() + text.slice(1)
