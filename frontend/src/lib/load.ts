// What the week's areas say about the body, and how to say it in words.
import type { Area, Axis, Level, Week } from '@/api/stats'
import type { Load } from '@/components/BodyFigure'
import { daysBetween } from './time'

export const weekdays = [
  { name: 'Lunes', letter: 'L' },
  { name: 'Martes', letter: 'M' },
  { name: 'Miércoles', letter: 'X' },
  { name: 'Jueves', letter: 'J' },
  { name: 'Viernes', letter: 'V' },
  { name: 'Sábado', letter: 'S' },
  { name: 'Domingo', letter: 'D' },
]

export const zones: { zone: keyof Load; axis: Axis; name: string }[] = [
  { zone: 'upper', axis: 'UPPER_BODY_IMPACT', name: 'Tren superior' },
  { zone: 'lower', axis: 'LOWER_BODY', name: 'Piernas' },
  { zone: 'whole', axis: 'SYSTEMIC', name: 'Cuerpo entero' },
]

const levelText: Record<Level, string> = { hard: 'mucha carga', moderate: 'algo de carga', '': '' }

const strongest = (levels: Level[]): Level =>
  levels.includes('hard') ? 'hard' : levels.includes('moderate') ? 'moderate' : ''

/** The strongest load each zone took on `days`, as indices from Monday. */
export function loadOn(areas: Area[], days: number[]): Load {
  const levelOf = (axis: Axis) => {
    const levels = areas.find((area) => area.axis === axis)?.levels ?? []
    return strongest(days.map((day) => levels[day] ?? ''))
  }
  return Object.fromEntries(zones.map(({ zone, axis }) => [zone, levelOf(axis)])) as Load
}

export const allDays = weekdays.map((_, day) => day)

/** The days, from Monday, when some of `areas` took that load. */
export const daysAt = (level: Level, areas: Area[]) =>
  allDays.filter((day) => areas.some(({ levels }) => levels[day] === level))

/** The index of the last day the week covers, from Monday. */
export const todayOf = ({ monday, today }: Week) => daysBetween(monday, today)

/** What the figure of a day shows, in words. */
export const describeDay = (week: Week, day: number) =>
  `${weekdays[day].name}: ${day > todayOf(week) ? 'todavía no ha llegado' : describe(loadOn(week.areas, [day]))}`

/** E.g. "tren superior, mucha carga; piernas, algo de carga", or "sin carga". */
export const describe = (load: Load) =>
  zones
    .filter(({ zone }) => load[zone])
    .map(({ zone, name }) => `${name.toLowerCase()}, ${levelText[load[zone]]}`)
    .join('; ') || 'sin carga'

const list = new Intl.ListFormat('es')
export const capitalised = (text: string) => text.charAt(0).toUpperCase() + text.slice(1)

/** E.g. "Martes y jueves". */
export const dayList = (days: number[]) =>
  capitalised(list.format(days.map((day) => weekdays[day].name.toLowerCase())))

/** The zones a day hit hard, e.g. "tren superior y piernas"; the whole body only when alone. */
export function hardZones(load: Load) {
  const hard = zones.filter(({ zone }) => load[zone] === 'hard')
  const parts = hard.filter(({ zone }) => zone !== 'whole')
  return list.format((parts.length > 0 ? parts : hard).map(({ name }) => name.toLowerCase()))
}
