import { render, screen, within } from '@testing-library/react'
import { fireEvent } from '@testing-library/react'
import { Link, MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import App from '@/App'
import { basename } from '@/basename'
import type { Plan } from '@/api/plan'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const plan: Plan = {
  today: '2026-12-17',
  days: [
    { date: '2026-12-16', label: 'Wed 16 Dec', sessions: [], unplanned: [] },
    {
      date: '2026-12-17',
      label: 'Thu 17 Dec',
      sessions: [
        {
          sessionId: 'thu-boxing',
          date: '2026-12-17',
          time: '09:00',
          minutes: 60,
          title: 'Boxing',
          badge: 'BO',
          fixed: true,
          status: '',
          chip: 'Planned',
          logged: null,
          exercises: [],
        },
        {
          sessionId: 'thu-full-body',
          date: '2026-12-17',
          time: '17:00',
          minutes: 75,
          title: 'Gym · Full Body',
          badge: 'GY',
          fixed: false,
          status: 'Logged',
          chip: 'Logged',
          logged: 'effort 6, 75 min, Gym · Full Body · load 450',
          exercises: [{ name: 'Back squat', dose: '4 × 80% 1RM' }],
        },
      ],
      unplanned: [
        { time: '11:00', title: 'Boxing · Sparring', minutes: 90, logged: 'effort 8 · load 720' },
      ],
    },
  ],
}

const scrolled: string[] = []
Element.prototype.scrollIntoView = function (this: Element) {
  scrolled.push(this.id)
}
afterEach(() => {
  scrolled.length = 0
  vi.restoreAllMocks()
})

const day = async (label: string) =>
  (await screen.findByRole('heading', { level: 2, name: label })).closest('section')!

test('shows each day with its date as anchor, today marked and an empty day as Rest', async () => {
  mockApi({ 'GET /api/plan': { body: plan } })
  renderApp('/app/plan')

  const wednesday = await day('Wed 16 Dec')
  expect(wednesday.id).toBe('2026-12-16')
  expect(wednesday.getAttribute('aria-current')).toBeNull()
  expect(within(wednesday).getByText('Rest')).toBeDefined()
  const thursday = await day('Thu 17 Dec')
  expect(thursday.id).toBe('2026-12-17')
  expect(thursday.getAttribute('aria-current')).toBe('date')
  expect(within(thursday).getByText('Today')).toBeDefined()
  expect(screen.getByRole('heading', { level: 1, name: 'This week' })).toBeDefined()
  expect(scrolled).toEqual([])
})

test('shows each Session, Fixed or with its Prescription, even once logged', async () => {
  mockApi({ 'GET /api/plan': { body: plan } })
  renderApp('/app/plan')

  const boxing = await screen.findByRole('link', { name: /Boxing.*09:00/ })
  expect(boxing.getAttribute('href')).toBe('/app/sessions/thu-boxing/2026-12-17')
  expect(boxing.textContent).toContain('09:00 · 60 min · Fixed')
  const gym = screen.getByRole('link', { name: /Gym · Full Body/ })
  expect(gym.getAttribute('href')).toBe('/app/sessions/thu-full-body/2026-12-17')
  expect(within(gym).getByText('Logged')).toBeDefined()
  expect(gym.textContent).toContain('effort 6, 75 min')
  expect(within(gym).getByText('4 × 80% 1RM')).toBeDefined()
  expect(gym.textContent).not.toContain('Fixed')
  expect(screen.getByText('11:00 · 90 min · effort 8 · load 720')).toBeDefined()
  expect(screen.getByText('Unplanned')).toBeDefined()
})

test('links back and to the other flows', async () => {
  mockApi({ 'GET /api/plan': { body: plan } })
  renderApp('/app/plan')

  await day('Wed 16 Dec')
  const href = (name: string) => screen.getByRole('link', { name }).getAttribute('href')
  expect(href('← Today')).toBe('/app/')
  expect(href('Edit recurring Plan')).toBe('/app/plan/edit')
  expect(href('Weekly stats')).toBe('/app/stats')
  expect(href('Log an Unplanned session')).toBe('/app/sessions/unplanned')
})

test('scrolls to the day of the address, also when navigating within the app', async () => {
  mockApi({ 'GET /api/plan': { body: plan } })
  render(
    <MemoryRouter basename={basename} initialEntries={['/app/plan#2026-12-17']}>
      <App />
      <Link to="/plan#2026-12-16">Jump</Link>
    </MemoryRouter>,
  )

  await day('Thu 17 Dec')
  expect(scrolled).toEqual(['2026-12-17'])
  fireEvent.click(screen.getByRole('link', { name: 'Jump' }))
  expect(scrolled).toEqual(['2026-12-17', '2026-12-16'])
})

test('says why the Plan cannot be shown', async () => {
  mockApi({ 'GET /api/plan': { status: 500 } })
  renderApp('/app/plan')

  expect((await screen.findByRole('alert')).textContent).toBe('Something went wrong. Try again.')
})
