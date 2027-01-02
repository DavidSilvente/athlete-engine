import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Home } from '@/api/types'
import { boxing, boxingFact, fullBodyFact, home } from '@/test/fixtures'
import { mockApi, mockLocation } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const show = async (changes: Partial<Home> = {}) => {
  mockApi({ 'GET /api/home': { body: { ...home, ...changes } } })
  renderApp()
  await screen.findByRole('heading', { level: 1 })
}
const title = () => screen.getByRole('heading', { level: 1 }).textContent
const href = (name: RegExp | string) => screen.getByRole('link', { name }).getAttribute('href')
const zone = (name: string) =>
  [...screen.getByText(name).closest('li')!.children].map((part) => part.textContent)

test('opens on the body: each zone with its load of the last days and the Session behind it', async () => {
  await show()

  expect(screen.getByText('Jueves 17 de diciembre')).toBeDefined()
  expect(title()).toBe('Así llega tu cuerpo a hoy')
  expect(
    screen.getByRole('img', {
      name: 'tren superior, mucha carga; piernas, algo de carga; cuerpo entero, mucha carga',
    }),
  ).toBeDefined()
  expect(zone('Tren superior')).toEqual(['Tren superior', 'Mucha carga', 'Sparring del martes'])
  expect(zone('Piernas')).toEqual(['Piernas', 'Algo de carga', 'Sparring del martes'])
})

test.each([
  ['2026-12-17', 'Sparring de hoy'],
  ['2026-12-16', 'Sparring de ayer'],
])('a load of %s reads "%s"', async (date, cause) => {
  const session = { date, title: 'Boxing · Sparring' }
  await show({ recent: [{ axis: 'LOWER_BODY', level: 'hard', session }] })

  expect(zone('Piernas')).toEqual(['Piernas', 'Mucha carga', cause])
})

test('a zone nothing loaded says so', async () => {
  await show({ recent: [{ axis: 'LOWER_BODY', level: '', session: null }] })

  expect(zone('Piernas')).toEqual(['Piernas', 'Sin carga'])
})

test('asks how the Session that is over went, and says what comes later', async () => {
  await show()

  expect(screen.getByRole('heading', { name: 'Boxing, 9:00' })).toBeDefined()
  expect(screen.getByText('Ya ha terminado. ¿Qué tal ha ido?')).toBeDefined()
  expect(href('Contar cómo ha ido')).toBe('/app/sessions/thu-boxing/2026-12-17')
  const later = screen.getByRole('link', { name: /^Luego: Full Body/ })
  expect(later.textContent).toContain('17:00 · 75 min')
  expect(later.getAttribute('href')).toBe('/app/sessions/thu-full-body/2026-12-17')
})

test('a Session still going is not said to be over', async () => {
  await show({ now: '2026-12-17T09:20' })

  expect(screen.getByText('Ya ha empezado. Cuando acabes, cuéntalo aquí.')).toBeDefined()
})

test('a Session of another day to log says which day it was', async () => {
  await show({ missing: [{ ...boxingFact, date: '2026-12-16' }] })

  expect(screen.getByRole('heading', { name: 'Boxing, ayer a las 9:00' })).toBeDefined()
})

test('several Sessions to log come first, each with its two answers', async () => {
  await show({
    missing: [
      { ...boxingFact, date: '2026-12-16' },
      { ...fullBodyFact, date: '2026-12-16' },
    ],
  })

  expect(title()).toBe('Te faltan dos entrenos por apuntar')
  expect(screen.queryByRole('img')).toBeNull()
  const missing = within(screen.getByRole('heading', { name: 'Full Body' }).closest('section')!)
  expect(missing.getByText('Ayer, 17:00 · 75 min')).toBeDefined()
  expect(missing.getByRole('link', { name: 'Contar cómo fue' }).getAttribute('href')).toBe(
    '/app/sessions/thu-full-body/2026-12-16',
  )
  expect(missing.getByRole('button', { name: 'No lo hice' })).toBeDefined()
})

test('"No lo hice" skips that Session and opens it, where it can be undone', async () => {
  const calls = mockApi({
    'GET /api/home': { body: { ...home, missing: [boxingFact, fullBodyFact] } },
    'POST /api/sessions/thu-boxing/2026-12-17/skip': {
      body: { ...boxing, status: 'skipped', canLog: false, canSkip: false },
    },
    'GET /api/sessions/thu-boxing/2026-12-17': {
      body: { ...boxing, status: 'skipped', canLog: false, canSkip: false },
    },
  })
  renderApp()
  const missing = (await screen.findByRole('heading', { name: 'Boxing' })).closest('section')!

  fireEvent.click(within(missing).getByRole('button', { name: 'No lo hice' }))

  expect(await screen.findByRole('button', { name: 'Deshacer' })).toBeDefined()
  expect(calls[1].route).toBe('POST /api/sessions/thu-boxing/2026-12-17/skip')
})

test('a skip that fails says so and keeps the Session to log', async () => {
  mockApi({
    'GET /api/home': { body: { ...home, missing: [boxingFact, fullBodyFact] } },
    'POST /api/sessions/thu-boxing/2026-12-17/skip': { status: 500 },
  })
  renderApp()
  const missing = (await screen.findByRole('heading', { name: 'Boxing' })).closest('section')!

  fireEvent.click(within(missing).getByRole('button', { name: 'No lo hice' }))

  expect((await screen.findByRole('alert')).textContent).toBe('Algo ha fallado. Prueba otra vez.')
  expect(screen.getByRole('heading', { name: 'Boxing' })).toBeDefined()
})

test('a log left half done has nothing to open', async () => {
  const incomplete = {
    ...boxingFact,
    sessionId: null,
    minutes: null,
    title: null,
    status: 'incomplete' as const,
  }
  await show({ missing: [incomplete] })

  expect(screen.getByRole('heading', { name: 'Un entreno, 9:00' })).toBeDefined()
  expect(screen.getByText('Está apuntado a medias.')).toBeDefined()
  expect(screen.queryByRole('link', { name: 'Contar cómo ha ido' })).toBeNull()
})

test('with everything logged, a change to decide comes first', async () => {
  await show({ missing: [], pending: [fullBodyFact] })

  expect(screen.getByRole('heading', { name: 'Full Body, 17:00' })).toBeDefined()
  expect(screen.getByText('Choca con lo que ya has hecho. Decide qué hacer con él.')).toBeDefined()
  expect(href('Ver las opciones')).toBe('/app/sessions/thu-full-body/2026-12-17')
  // It is also the next one, so it is not said twice.
  expect(screen.queryByRole('link', { name: /^Luego/ })).toBeNull()
})

test.each([
  ['2026-12-17', 'Full Body, 17:00'],
  ['2026-12-18', 'Full Body, mañana a las 17:00'],
  ['2026-12-20', 'Full Body, el domingo a las 17:00'],
  ['2026-12-29', 'Full Body, el martes 29 a las 17:00'],
])('with nothing to decide, shows the next one: %s', async (date, heading) => {
  await show({ missing: [], next: { ...fullBodyFact, date } })

  expect(screen.getByRole('heading', { name: heading })).toBeDefined()
  expect(href('Ver el entreno')).toBe(`/app/sessions/thu-full-body/${date}`)
})

test('with nothing ahead, offers to write the week', async () => {
  await show({ missing: [], next: null })

  expect(screen.getByText('No tienes nada en las próximas dos semanas.')).toBeDefined()
  expect(href('Escribir mi semana')).toBe('/app/plan/edit')
})

test('lists what was done today in words, and leads to the rest of the week', async () => {
  await show({
    missing: [],
    today: [
      { ...boxingFact, title: 'Boxing · Conditioning', status: 'logged', effort: 8 },
      { ...fullBodyFact, status: 'skipped' },
      { ...boxingFact, sessionId: null, time: '20:00', title: 'Padel · Match', status: 'logged', effort: 5 },
    ],
  })

  const rows = within(screen.getByRole('list', { name: 'Hoy' })).getAllByRole('listitem')
  expect(rows.map((row) => row.textContent)).toEqual([
    'Conditioning60 min · A tope',
    'Full BodyNo hecho',
    'Match60 min · Normal',
  ])
  expect(within(rows[0]).getByRole('link').getAttribute('href')).toBe(
    '/app/sessions/thu-boxing/2026-12-17',
  )
  expect(within(rows[2]).getByRole('link').getAttribute('href')).toBe(
    '/app/sessions/unplanned/2026-12-17/20:00',
  )
  expect(href('He entrenado otra cosa')).toBe('/app/sessions/unplanned')
  expect(href('Ver toda la semana')).toBe('/app/plan')
})

test('no effort number nor engine term reaches the screen', async () => {
  await show({ today: [{ ...boxingFact, status: 'logged', effort: 8 }] })

  expect(document.body.textContent).not.toMatch(/effort|esfuerzo|load|Adjustment|\b8\b/i)
})

test.each([401, 403])('sends the Athlete to sign in on a %i', async (status) => {
  const assign = mockLocation()
  mockApi({ 'GET /api/home': { status } })
  renderApp()

  await screen.findByRole('alert')
  await waitFor(() => expect(assign).toHaveBeenCalledWith('/login'))
})
