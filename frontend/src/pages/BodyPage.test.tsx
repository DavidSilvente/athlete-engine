import { fireEvent, screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Axis, Cell, Done, Stats } from '@/api/stats'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const hard: Cell = { effort: '7', level: 'hard' }
const some: Cell = { effort: '7', level: 'moderate' }
const none: Cell = { effort: '', level: '' }

const area = (axis: Axis, ...cells: Cell[]) => ({
  name: axis,
  axis,
  cells: [...cells, ...Array<Cell>(7 - cells.length).fill(none)],
  hard: 0,
  moderate: 0,
})

const sessions: Done[] = [
  { date: '2026-12-21', title: 'Boxing · Technique', minutes: 60, effort: 5 },
  { date: '2026-12-22', title: 'Boxing · Sparring', minutes: 60, effort: 7 },
  { date: '2026-12-22', title: 'Gym · Upper', minutes: 75, effort: 3 },
  { date: '2026-12-24', title: 'Boxing · Conditioning', minutes: 50, effort: 8 },
]

// Monday technique, Tuesday sparring and upper body, Thursday conditioning.
const week = {
  range: '',
  monday: '2026-12-21',
  today: '2026-12-24',
  days: [],
  areas: [
    area('UPPER_BODY_IMPACT', none, hard, none, some),
    area('SYSTEMIC', none, hard, none, hard),
    area('LOWER_BODY', none, some, none, hard),
  ],
  sessions,
  hardThreshold: 7,
  hardNote: '',
  training: {},
} as unknown as NonNullable<Stats['week']>

const show = (changes: Partial<typeof week> = {}, logFirst: Stats['logFirst'] = null) => {
  const body: Stats = { logFirst, alerts: [], week: { ...week, ...changes }, earlier: [] }
  mockApi({ 'GET /api/stats': { body } })
  renderApp('/app/body')
}
const title = () => screen.getByRole('heading', { level: 1 }).textContent
const rows = () =>
  within(screen.getByRole('list', { name: 'Detalle' }))
    .getAllByRole('listitem')
    .map((row) => [...row.children].map((part) => part.textContent))
const pick = (name: RegExp) => fireEvent.click(screen.getByRole('radio', { name }))

test('opens on the whole week, with the strongest load of each zone', async () => {
  show()

  expect(await screen.findByText('Esta semana, hasta el jueves')).toBeDefined()
  expect(title()).toBe('Martes y jueves, tus días fuertes')
  const load = 'tren superior, mucha carga; piernas, mucha carga; cuerpo entero, mucha carga'
  expect(screen.getByRole('img', { name: `Por delante: ${load}` })).toBeDefined()
  expect(screen.getByRole('img', { name: `Por detrás: ${load}` })).toBeDefined()
  expect(rows()).toEqual([
    ['Tren superior', 'Martes', '1 día fuerte'],
    ['Piernas', 'Jueves', '1 día fuerte'],
    ['Cuerpo entero', 'Martes y jueves', '2 días fuertes'],
  ])
})

test('picking a day shows that day on the figure and what was done', async () => {
  show()
  await screen.findByText('Esta semana, hasta el jueves')

  pick(/^Martes/)

  expect(title()).toBe('Martes, tren superior')
  expect(
    screen.getByRole('img', {
      name: 'Por delante: tren superior, mucha carga; piernas, algo de carga; cuerpo entero, mucha carga',
    }),
  ).toBeDefined()
  expect(rows()).toEqual([
    ['Boxing · Sparring', 'Duro', '60 min'],
    ['Gym · Upper', 'Suave', '75 min'],
  ])

  pick(/^Toda la semana junta$/)

  expect(title()).toBe('Martes y jueves, tus días fuertes')
})

test('each day says in words what its figure shows, and the days to come cannot be picked', async () => {
  show()
  await screen.findByText('Esta semana, hasta el jueves')

  const days = within(screen.getByRole('radiogroup', { name: 'Elige un día' }))
    .getAllByRole('radio')
    .map((day) => [day.getAttribute('aria-label'), (day as HTMLInputElement).disabled])
  expect(days.slice(0, 7)).toEqual([
    ['Lunes: sin carga', false],
    ['Martes: tren superior, mucha carga; piernas, algo de carga; cuerpo entero, mucha carga', false],
    ['Miércoles: sin carga', false],
    ['Jueves: tren superior, algo de carga; piernas, mucha carga; cuerpo entero, mucha carga', false],
    ['Viernes: todavía no ha llegado', true],
    ['Sábado: todavía no ha llegado', true],
    ['Domingo: todavía no ha llegado', true],
  ])
})

test('a light day and a day with nothing logged say so', async () => {
  show()
  await screen.findByText('Esta semana, hasta el jueves')

  pick(/^Lunes/)
  expect(title()).toBe('Lunes, sin mucha carga')
  expect(rows()).toEqual([['Boxing · Technique', 'Normal', '60 min']])

  pick(/^Miércoles/)
  expect(title()).toBe('Miércoles, nada registrado')
  expect(screen.queryByRole('list', { name: 'Detalle' })).toBeNull()
})

test.each([
  [[hard, none, hard, none], 'Lunes, piernas'],
  [[none, hard, none, none], 'Lunes, cuerpo entero'],
])('names a hard day after the zones it hit (%#)', async ([lower, whole], expected) => {
  show({
    areas: [area('UPPER_BODY_IMPACT'), area('SYSTEMIC', whole), area('LOWER_BODY', lower)],
  })
  await screen.findByText('Esta semana, hasta el jueves')

  pick(/^Lunes/)

  expect(title()).toBe(expected)
})

test('a week with one hard day, none, or nothing logged', async () => {
  const idle = [area('UPPER_BODY_IMPACT'), area('SYSTEMIC')]
  show({ areas: [...idle, area('LOWER_BODY', hard)] })
  expect(await screen.findByText('El lunes, tu día fuerte')).toBeDefined()
})

test('a week with no hard day keeps the zones it loaded a little', async () => {
  const idle = [area('UPPER_BODY_IMPACT'), area('SYSTEMIC')]
  show({ areas: [...idle, area('LOWER_BODY', some)] })

  expect(await screen.findByText('Ningún día fuerte por ahora')).toBeDefined()
  expect(rows()).toEqual([
    ['Tren superior', '', 'Sin carga'],
    ['Piernas', 'Lunes', 'Algo de carga'],
    ['Cuerpo entero', '', 'Sin carga'],
  ])
})

test('a week with nothing logged says so', async () => {
  show({
    sessions: [],
    areas: [area('UPPER_BODY_IMPACT'), area('SYSTEMIC'), area('LOWER_BODY')],
  })

  expect(await screen.findByText('Aún no has registrado nada esta semana')).toBeDefined()
})

test('says the figure is incomplete while a Session is not logged', async () => {
  const logFirst = { title: '', line: '', action: '', sessionId: 'thu-boxing', date: '2026-12-24' }
  show({}, logFirst)

  expect(await screen.findByText(/Te falta registrar algún entreno/)).toBeDefined()
  expect(screen.getByRole('link', { name: 'Registrarlo' }).getAttribute('href')).toBe(
    '/app/sessions/thu-boxing/2026-12-24',
  )
})

test('offers no link when the missing Session cannot be opened', async () => {
  show({}, { title: '', line: '', action: '', sessionId: null, date: null })

  expect(await screen.findByText(/Te falta registrar algún entreno/)).toBeDefined()
  expect(screen.queryByRole('link', { name: 'Registrarlo' })).toBeNull()
})

test('with no Plan yet it leads to writing one', async () => {
  mockApi({ 'GET /api/stats': { body: { logFirst: null, alerts: [], week: null, earlier: [] } } })
  renderApp('/app/body')

  expect(await screen.findByText('Todavía no has escrito tu semana.')).toBeDefined()
  expect(screen.getByRole('link', { name: 'Escribir mi semana' }).getAttribute('href')).toBe(
    '/app/plan/edit',
  )
})

test('shows why it could not be read', async () => {
  mockApi({ 'GET /api/stats': { status: 500, body: { detail: 'Broken.' } } })
  renderApp('/app/body')

  expect((await screen.findByRole('alert')).textContent).toBe('Broken.')
})
