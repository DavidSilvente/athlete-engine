// What the week's areas say about the body, and how to say it in words.
import type { Area, Axis, Level, Week } from '@/api/stats'
import type { Demand, Home } from '@/api/types'
import type { Load } from '@/components/BodyFigure'
import { feltHard } from './effort'
import { capitalised, daysBetween } from './time'

/** Monday to Sunday; `code` is how the API names them. */
export const weekdays = [
  { code: 'MONDAY', name: 'Lunes', letter: 'L' },
  { code: 'TUESDAY', name: 'Martes', letter: 'M' },
  { code: 'WEDNESDAY', name: 'Miércoles', letter: 'X' },
  { code: 'THURSDAY', name: 'Jueves', letter: 'J' },
  { code: 'FRIDAY', name: 'Viernes', letter: 'V' },
  { code: 'SATURDAY', name: 'Sábado', letter: 'S' },
  { code: 'SUNDAY', name: 'Domingo', letter: 'D' },
]

type Zone = {
  zone: keyof Load
  axis: Axis
  demand: keyof Demand
  name: string
  /** The name inside a sentence. */
  the: string
}

export const zones: Zone[] = [
  {
    zone: 'upper',
    axis: 'UPPER_BODY_IMPACT',
    demand: 'upperBodyImpact',
    name: 'Tren superior',
    the: 'el tren superior',
  },
  { zone: 'lower', axis: 'LOWER_BODY', demand: 'lowerBody', name: 'Piernas', the: 'las piernas' },
  { zone: 'whole', axis: 'SYSTEMIC', demand: 'systemic', name: 'Cuerpo entero', the: 'todo el cuerpo' },
]

const loadFrom = (levelOf: (zone: Zone) => Level) =>
  Object.fromEntries(zones.map((zone) => [zone.zone, levelOf(zone)])) as Load

/** What a Session of this demand does to the body at that effort, as Logbook#loadLevel has it. */
export function loadOf(demand: Partial<Demand> | null | undefined, effort: number | null): Load {
  const hard = effort !== null && feltHard(effort)
  return loadFrom(({ demand: axis }) => {
    if (effort === null) return ''
    const level = demand?.[axis]
    if (level === 'HIGH') return hard ? 'hard' : 'moderate'
    return level === 'MEDIUM' && hard ? 'moderate' : ''
  })
}

/** What the last days left on the body. */
export const recentLoad = (recent: Home['recent']) =>
  loadFrom(({ axis }) => recent.find((area) => area.axis === axis)?.level ?? '')

/** The axes alone, all with a lot of load. */
export const loadedOn = (axes: Axis[]) =>
  loadFrom(({ axis }) => (axes.includes(axis) ? 'hard' : ''))

export const levelText: Record<Level, string> = { hard: 'mucha carga', moderate: 'algo de carga', '': 'sin carga' }

const strongest = (levels: Level[]): Level =>
  levels.includes('hard') ? 'hard' : levels.includes('moderate') ? 'moderate' : ''

/** The strongest load each zone took on `days`, as indices from Monday. */
export function loadOn(areas: Area[], days: number[]): Load {
  const levelOf = (axis: Axis) => {
    const levels = areas.find((area) => area.axis === axis)?.levels ?? []
    return strongest(days.map((day) => levels[day] ?? ''))
  }
  return loadFrom(({ axis }) => levelOf(axis))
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

/** E.g. "Martes y jueves". */
export const dayList = (days: number[]) =>
  capitalised(list.format(days.map((day) => weekdays[day].name.toLowerCase())))

/** The zones hit hard, e.g. "tren superior y piernas"; the whole body only when alone. */
export function hardZones(load: Load, as: 'name' | 'the' = 'name') {
  const hard = zones.filter(({ zone }) => load[zone] === 'hard')
  const parts = hard.filter(({ zone }) => zone !== 'whole')
  return list.format((parts.length > 0 ? parts : hard).map((zone) => zone[as].toLowerCase()))
}
