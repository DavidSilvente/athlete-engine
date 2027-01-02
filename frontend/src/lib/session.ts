// How the screens name a Session, its doses and its address.
import type { Dose } from '@/api/types'

/** E.g. "Sparring" for "Boxing · Sparring": the names are the Athlete's own (ADR 0010). */
export const shortTitle = (title: string | null) =>
  title === null ? 'Un entreno' : title.slice(title.indexOf(' · ') + 1).replace(/^· /, '')

export const sessionPath = (
  { sessionId, date }: { sessionId: string; date: string },
  step: '' | '/correct' | '/remove-set' = '',
) => `/sessions/${encodeURIComponent(sessionId)}/${date}${step}`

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
