import { screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Level, Stats, Week } from '@/api/stats'
import { boxingFact } from '@/test/fixtures'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'
import { area, idleAreas, stats, total, week } from '@/test/stats'

const show = (changes: Partial<Stats> = {}) => {
  mockApi({ 'GET /api/stats': { body: { ...stats, ...changes } } })
  renderApp('/app/stats')
}
const loaded = () => screen.findByText('Semana del 21 al 27 de diciembre')
const section = (heading: string) =>
  within(screen.getByRole('heading', { name: heading }).closest('section')!)
const texts = (items: HTMLElement[]) => items.map((item) => item.textContent)

test('opens with one figure per day, which says in words what it shows', async () => {
  show()
  await loaded()

  const figures = within(screen.getByRole('list', { name: 'Tu semana, día a día' }))
  expect(figures.getAllByRole('img').map((figure) => figure.getAttribute('aria-label'))).toEqual([
    'Lunes: sin carga',
    'Martes: tren superior, mucha carga; piernas, algo de carga; cuerpo entero, mucha carga',
    'Miércoles: sin carga',
    'Jueves: tren superior, algo de carga; piernas, mucha carga; cuerpo entero, mucha carga',
    'Viernes: todavía no ha llegado',
    'Sábado: todavía no ha llegado',
    'Domingo: todavía no ha llegado',
  ])
})

test('sums the week up in three numbers', async () => {
  show()
  await loaded()

  expect(texts(within(screen.getByRole('list', { name: 'Resumen' })).getAllByRole('listitem'))).toEqual(
    ['4 h 05entrenadas', '4 de 5del plan', '2días fuertes'],
  )
})

const areas = (upper: Level[], lower: Level[], whole: Level[] = []): Week['areas'] => [
  area('UPPER_BODY_IMPACT', ...upper),
  area('SYSTEMIC', ...whole),
  area('LOWER_BODY', ...lower),
]

test.each([
  ['Semana de piernas', areas(['hard'], ['hard', 'hard'])],
  ['Semana de tren superior', areas(['hard'], ['moderate', 'moderate'])],
  ['Semana de tren superior y piernas', areas(['hard'], ['', 'hard'])],
  ['Semana de cuerpo entero', areas([], [], ['hard'])],
  ['Ningún día fuerte por ahora', areas(['moderate'], [])],
])('names the week after what it hit most: %s', async (heading, hit) => {
  show({ week: { ...week, areas: hit } })
  await loaded()

  expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(heading)
})

test('draws the hours of each day, and says them with how much was hard', async () => {
  show()
  await loaded()

  expect(
    section('Horas por día').getByRole('img', {
      name: 'Lunes, 1 h; martes, 2 h 15, de ellas 1 h en rojo; jueves, 50 min, todo en rojo',
    }),
  ).toBeDefined()
  expect(
    section('Horas por día').getByText('En rojo, los entrenos duros o a tope'),
  ).toBeDefined()
  for (const hours of ['1 h', '2 h 15', '50 min']) {
    expect(section('Horas por día').getByText(hours)).toBeDefined()
  }
})

test('compares the last five weeks, oldest first', async () => {
  const weeks = [
    total('2026-12-21', 245),
    total('2026-12-14', 540),
    total('2026-12-07', 465),
    total('2026-11-30', 390),
    total('2026-11-23', 405),
    total('2026-11-16', 60),
  ]
  show({ weeks })
  await loaded()

  const bars = within(screen.getByRole('list', { name: 'Horas de tus últimas semanas' }))
  expect(texts(bars.getAllByRole('listitem'))).toEqual([
    '6 h 45hace 4',
    '6 h 30hace 3',
    '7 h 45hace 2',
    '9 hpasada',
    '4 h 05esta',
  ])
})

test('keeps every earlier week with its Plan and the changes accepted', async () => {
  show({
    weeks: [
      total('2026-12-21', 245),
      total('2026-12-14', 540, { completed: 8, planned: 8, accepted: 1, decided: 2 }),
      total('2026-12-07', 0, { completed: 0, planned: 0 }),
    ],
  })
  await loaded()

  const earlier = screen.getByText('Semanas anteriores, una a una').closest('details')!
  expect(texts(within(earlier).getAllByRole('listitem', { hidden: true }))).toEqual([
    'Del 14 al 20 de diciembre9 h · 8 de 8 del plan · aceptaste 1 de 2 cambios propuestos',
    'Del 7 al 13 de diciembre0 h · nada en el plan',
  ])
})

test('the first week has nothing to compare with', async () => {
  show()
  await loaded()

  expect(screen.queryByRole('heading', { name: 'Tus últimas semanas' })).toBeNull()
  expect(screen.queryByText('Semanas anteriores, una a una')).toBeNull()
})

test('says how many proposed changes were accepted, once one was decided', async () => {
  show({ weeks: [total('2026-12-21', 245, { accepted: 1, decided: 2 })] })
  await loaded()

  expect(screen.getByText('Aceptaste 1 de 2 cambios propuestos.')).toBeDefined()
})

test('a week with nothing logged has no chart of hours, and no changes to count', async () => {
  show({
    week: { ...week, areas: idleAreas, sessions: [] },
    weeks: [total('2026-12-21', 0, { completed: 0, planned: 0 })],
  })
  await loaded()

  expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(
    'Aún no has registrado nada esta semana',
  )
  expect(screen.queryByRole('heading', { name: 'Horas por día' })).toBeNull()
  expect(screen.queryByText(/cambios? propuestos?/)).toBeNull()
  expect(screen.getByText('nada en el plan')).toBeDefined()
})

test('leads to the week that comes', async () => {
  show()
  await loaded()

  const href = (name: string) => screen.getByRole('link', { name }).getAttribute('href')
  expect(href('Ver y editar la semana')).toBe('/app/plan/edit')
  expect(href('Qué deporte va primero')).toBe('/app/priority')
})

test('shows no effort or load number', async () => {
  show()
  await loaded()

  expect(document.querySelector('main')!.textContent).not.toMatch(/esfuerzo|carga \d|effort|load/i)
})

test('says the week is incomplete while a Session is not logged', async () => {
  show({
    missing: [{ ...boxingFact, date: '2026-12-24' }],
  })
  await loaded()

  expect(screen.getByText(/Te falta registrar algún entreno/)).toBeDefined()
  expect(screen.getByRole('link', { name: 'Registrarlo' }).getAttribute('href')).toBe(
    '/app/sessions/thu-boxing/2026-12-24',
  )
})

test('with no Plan yet it leads to writing one', async () => {
  show({ week: null, weeks: [] })

  expect(await screen.findByText('Todavía no has escrito tu semana.')).toBeDefined()
  expect(screen.getByRole('heading', { level: 1, name: 'Mi semana' })).toBeDefined()
})

test('shows why it could not be read', async () => {
  mockApi({ 'GET /api/stats': { status: 500, body: { detail: 'Broken.' } } })
  renderApp('/app/stats')

  expect((await screen.findByRole('alert')).textContent).toBe('Broken.')
})
