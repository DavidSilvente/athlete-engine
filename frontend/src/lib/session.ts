// How the screens name a Session, its doses and its address.
import type { Dose } from '@/api/types'

/** E.g. "Sparring" for "Boxing · Sparring": the names are the Athlete's own (ADR 0010). */
export const shortTitle = (title: string | null) =>
  title === null ? 'Un entreno' : title.slice(title.indexOf(' · ') + 1).replace(/^· /, '')

export const sessionPath = (
  { sessionId, date }: { sessionId: string; date: string },
  step: '' | '/correct' | '/remove-set' = '',
) => `/sessions/${encodeURIComponent(sessionId)}/${date}${step}`

/** An Unplanned session is known by when it started. */
export const unplannedPath = (
  { date, time }: { date: string; time: string },
  step: '' | '/correct' = '',
) => `/sessions/unplanned/${date}/${time}${step}`

/** Why logging an Unplanned session, or moving it, may be refused. */
export const unplannedProblems = {
  400: 'No se ha podido guardar. Quizá ya apuntaste otro entreno a esa hora.',
  409: 'Ese entreno todavía no ha empezado.',
}

/** Whether two names would read as the same one in a list. */
export const sameName = (one: string, other: string) =>
  one.localeCompare(other, 'es', { sensitivity: 'accent' }) === 0

const number = new Intl.NumberFormat('es')

/** E.g. "67,5 %". */
export const percentText = (percent: number) => `${number.format(percent)}\u00a0%`

export const setsText = (sets: number) => (sets === 1 ? '1 serie' : `${sets} series`)

/** E.g. "al 80 % de tu máximo" or "guardándote 2 reps". */
export function intensityText({ percent, reserve }: Dose) {
  if (percent !== null) return `al ${percentText(percent)} de tu máximo`
  if (!reserve) return 'hasta el fallo'
  return `guardándote ${reserve === 1 ? '1 rep' : `${reserve} reps`}`
}
