import { fireEvent, render, screen, within } from '@testing-library/react'
import { Link, MemoryRouter } from 'react-router'
import { afterEach, expect, test } from 'vitest'
import App from '@/App'
import { basename } from '@/basename'
import type { Plan, PlanSession } from '@/api/plan'
import { boxingFact, fullBodyFact } from '@/test/fixtures'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const boxing: PlanSession = { ...boxingFact, fixed: true, change: '', prescription: [] }
const fullBody: PlanSession = {
  ...fullBodyFact,
  fixed: false,
  change: '',
  prescription: [
    { name: 'Back squat', sets: 4, percent: 80, reserve: null },
    { name: 'Romanian deadlift', sets: 3, percent: null, reserve: 2 },
  ],
}

const dates = ['14', '15', '16', '17', '18', '19', '20'].map((day) => `2026-12-${day}`)

/** The week of Thursday 17 December, with `sessions` on their days. */
const planOf = (...sessions: PlanSession[]): Plan => ({
  today: '2026-12-17',
  days: dates.map((date) => ({
    date,
    sessions: sessions.filter((session) => session.date === date),
  })),
})

const open = (...sessions: PlanSession[]) => {
  mockApi({ 'GET /api/plan': { body: planOf(...sessions) } })
  renderApp('/app/plan')
}

const scrolled: string[] = []
Element.prototype.scrollIntoView = function (this: Element) {
  scrolled.push(this.id)
}
afterEach(() => void (scrolled.length = 0))

const day = async (name: string) =>
  (await screen.findByRole('heading', { level: 2, name })).closest('section')!

test('shows each day with its date as anchor, today marked and an empty day as rest', async () => {
  open(boxing, fullBody)

  const wednesday = await day('Miércoles 16 de diciembre')
  expect(wednesday.id).toBe('2026-12-16')
  expect(wednesday.getAttribute('aria-current')).toBeNull()
  expect(within(wednesday).getByText('Descanso')).toBeDefined()
  const thursday = await day('Jueves 17 de diciembre')
  expect(thursday.id).toBe('2026-12-17')
  expect(thursday.getAttribute('aria-current')).toBe('date')
  expect(within(thursday).getByText('Hoy')).toBeDefined()
  expect(within(thursday).queryByText('Descanso')).toBeNull()
  expect(screen.getByRole('heading', { level: 1, name: 'Tu semana' })).toBeDefined()
  expect(screen.getByText('Del 14 al 20 de diciembre')).toBeDefined()
  expect(scrolled).toEqual([])
})

test('leads to each Session, with its time, and its exercises one tap away', async () => {
  open(boxing, fullBody)

  const fixed = await screen.findByRole('link', { name: /Boxing/ })
  expect(fixed.getAttribute('href')).toBe('/app/sessions/thu-boxing/2026-12-17')
  expect(fixed.textContent).toContain('9:00 · 60 min · a hora fija')
  const gym = screen.getByRole('link', { name: /Full Body/ })
  expect(gym.getAttribute('href')).toBe('/app/sessions/thu-full-body/2026-12-17')
  expect(gym.textContent).toContain('17:00 · 75 min')
  expect(gym.textContent).not.toContain('a hora fija')
  expect(screen.getAllByText('Ver los ejercicios')).toHaveLength(1)
  const squat = screen.getByText('Back squat').closest('li')!
  expect(squat.textContent).toMatch(/4 series al 80\s% de tu máximo/)
})

test.each<[string, Partial<PlanSession>, string]>([
  ['how a logged one was', { status: 'logged', effort: 9, minutes: 50 }, 'A tope'],
  ['a log without effort', { status: 'logged' }, 'A medias'],
  ['one not done', { status: 'skipped' }, 'No hecho'],
  ['a change to decide', { change: 'proposed' }, 'Por decidir'],
  ['an accepted change', { change: 'changed' }, 'Cambiado'],
  ['one of a past day with no log', { date: '2026-12-15' }, 'Sin apuntar'],
])('says %s', async (_, facts, word) => {
  open({ ...fullBody, ...facts })

  const session = await screen.findByRole('link', { name: /Full Body/ })
  expect(within(session).getByText(word)).toBeDefined()
  expect(session.textContent).toContain(`17:00 · ${facts.minutes ?? 75} min`)
  expect(document.body.textContent).not.toMatch(/effort|esfuerzo|load/)
})

test('an Unplanned session leads to its own screen', async () => {
  open({
    ...boxing,
    sessionId: null,
    time: '11:00',
    title: 'Boxing · Sparring',
    status: 'logged',
    effort: 7,
    fixed: false,
  })

  const sparring = await screen.findByRole('link', { name: /Sparring/ })
  expect(sparring.getAttribute('href')).toBe('/app/sessions/unplanned/2026-12-17/11:00')
  expect(within(sparring).getByText('Duro')).toBeDefined()
})

test('leads back, to the recurring week and to another Session', async () => {
  open()

  await day('Miércoles 16 de diciembre')
  const href = (name: string) => screen.getByRole('link', { name }).getAttribute('href')
  expect(href('Volver')).toBe('/app/')
  expect(href('Editar mi semana tipo')).toBe('/app/plan/edit')
  expect(href('He entrenado otra cosa')).toBe('/app/sessions/unplanned')
})

test('scrolls to the day of the address, also when navigating within the app', async () => {
  mockApi({ 'GET /api/plan': { body: planOf() } })
  render(
    <MemoryRouter basename={basename} initialEntries={['/app/plan#2026-12-17']}>
      <App />
      <Link to="/plan#2026-12-16">Jump</Link>
    </MemoryRouter>,
  )

  await day('Jueves 17 de diciembre')
  expect(scrolled).toEqual(['2026-12-17'])
  fireEvent.click(screen.getByRole('link', { name: 'Jump' }))
  expect(scrolled).toEqual(['2026-12-17', '2026-12-16'])
})

test('says when the week cannot be shown', async () => {
  mockApi({ 'GET /api/plan': { status: 500 } })
  renderApp('/app/plan')

  expect((await screen.findByRole('alert')).textContent).toBe('Algo ha fallado. Prueba otra vez.')
})
