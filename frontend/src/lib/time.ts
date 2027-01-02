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
