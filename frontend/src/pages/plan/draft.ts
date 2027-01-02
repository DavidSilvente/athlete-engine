// A Session of the recurring week as it is being entered, and what it still lacks.
import type { Choice, ExerciseFields, PlanForm } from '@/api/plan'

/** `key` tells the rows apart on the screen. */
export type Row = ExerciseFields & { key: number }

export type Draft = Omit<PlanForm, 'session' | 'exercises'> & { rows: Row[] }

/** A number as it is written in Spanish, e.g. "67,5" for the "67.5" of the API. */
const written = (number: string) => number.replace(/\.0+$/, '').replace('.', ',')
const sent = (number: string) => number.trim().replace(',', '.')

export const draftOf = (form: PlanForm, day: string): Draft => ({
  choice: form.choice,
  day: form.day || day,
  time: form.time,
  minutes: form.minutes,
  rows: form.exercises.map((row, key) => ({ ...row, key, intensity: written(row.intensity) })),
})

export const newRow = (key: number): Row => ({
  key,
  name: '',
  region: '',
  sets: '3',
  intensityKind: '',
  intensity: '',
})

/** What is sent to save it; a Fixed Session has no exercises. */
export const formOf = (draft: Draft, choice: Choice): Omit<PlanForm, 'session'> => ({
  choice: draft.choice,
  day: draft.day,
  time: draft.time,
  minutes: draft.minutes.trim(),
  exercises:
    choice.name === null
      ? []
      : draft.rows.map(({ name, region, sets, intensityKind, intensity }) => ({
          name: name.trim(),
          region,
          sets,
          intensityKind,
          intensity: sent(intensity),
        })),
})

/** What is missing or wrong, and the `row` it is in, if any. */
export type Lack = { text: string; row?: number }

const whole = /^\d+$/

export function lackOf(draft: Draft, choice: Choice | undefined): Lack | null {
  if (!choice) return { text: 'Dime qué entreno es.' }
  if (!draft.day) return { text: 'Elige el día.' }
  if (!draft.time) return { text: 'Pon la hora a la que empieza.' }
  const minutes = draft.minutes.trim()
  if (!whole.test(minutes) || Number(minutes) < 1) {
    return { text: 'Pon cuántos minutos dura, sin decimales.' }
  }
  if (choice.name === null) return null
  if (draft.rows.length === 0) return { text: 'Añade al menos un ejercicio.' }
  for (const [position, row] of draft.rows.entries()) {
    const text = lackOfRow(row, position)
    if (text) return { text, row: row.key }
  }
  return null
}

function lackOfRow({ name: entered, region, intensityKind, intensity }: Row, position: number) {
  const name = entered.trim()
  if (!name) return `Ponle nombre al ejercicio ${position + 1}.`
  if (!region) return `Dime qué trabaja ${name}: tren superior o piernas.`
  if (!intensityKind) return `Dime cómo eliges el peso de ${name}.`
  if (intensityKind === 'RIR') {
    return whole.test(intensity.trim())
      ? ''
      : `Pon cuántas repeticiones te guardas en ${name}, sin decimales.`
  }
  const percent = /^\d+(\.\d+)?$/.test(sent(intensity)) ? Number(sent(intensity)) : 0
  return percent >= 1 && percent <= 100 ? '' : `Pon el porcentaje de ${name}, de 1 a 100.`
}
