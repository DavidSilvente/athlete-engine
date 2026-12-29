import { screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import { home } from '@/test/fixtures'
import { mockApi, mockLocation } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const href = (name: RegExp) => screen.getByRole('link', { name }).getAttribute('href')
const section = (heading: string) =>
  within(screen.getByRole('heading', { name: heading }).closest('section')!)

test('Home greets and links the waiting decision to its occurrence', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()

  expect(await screen.findByRole('heading', { level: 1, name: home.greeting })).toBeDefined()
  expect(screen.getByRole('heading', { name: 'Log first' })).toBeDefined()
  expect(screen.getByText('1 Session to log before the engine proposes anything')).toBeDefined()
  expect(href(/^Log it$/)).toBe('/app/sessions/tue-boxing/2026-12-15')
  expect(href(/Open the current pages/)).toBe('/')
})

test('Home shows today and coming up, each Session linking to its occurrence', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()
  await screen.findByRole('heading', { name: 'Coming up' })

  const logged = section('Today').getByRole('link', { name: /Gym · Full Body/ })
  expect(logged.getAttribute('href')).toBe('/app/sessions/thu-full-body/2026-12-17')
  expect(logged.textContent).toContain('07:00 · effort 7, 55 min, Gym · Full Body · load 385')
  expect(logged.textContent).toContain('Logged')
  expect(logged.textContent).not.toContain('Back squat')

  const planned = section('Today').getByRole('link', { name: /Boxing/ })
  expect(planned.textContent).toContain('19:00 · 60 min')
  expect(planned.textContent).toContain('Planned')

  const coming = section('Coming up').getByRole('link', { name: /Boxing/ })
  expect(coming.getAttribute('href')).toBe('/app/sessions/fri-boxing/2026-12-18')
  expect(coming.textContent).toContain('Fri 18 Dec · 19:00 · 60 min')
  expect(coming.textContent).toContain('Proposal')
  expect(section('Coming up').getByText('Football · Match')).toBeDefined()
  expect(section('Coming up').getByText(/11:00 · 90 min · effort 8 · load 720/)).toBeDefined()
})

test('Home shows the exercises of a Session not yet logged', async () => {
  const [logged, planned] = home.today.sessions
  const sessions = [{ ...planned, exercises: logged.exercises }]
  mockApi({ 'GET /api/home': { body: { ...home, today: { ...home.today, sessions } } } })
  renderApp()

  expect(await screen.findByText('Back squat')).toBeDefined()
  expect(screen.getByText('4 × 80% 1RM')).toBeDefined()
})

test('Home shows a rest day, and no decision or coming up when there is none', async () => {
  const empty = { ...home, decision: null, coming: [], today: { ...home.today, sessions: [] } }
  mockApi({ 'GET /api/home': { body: empty } })
  renderApp()

  expect(await screen.findByText('Rest')).toBeDefined()
  expect(screen.queryByRole('heading', { name: 'Log first' })).toBeNull()
  expect(screen.queryByRole('heading', { name: 'Coming up' })).toBeNull()
})

test.each([401, 403])('Home sends the Athlete to sign in on a %i', async (status) => {
  const assign = mockLocation()
  mockApi({ 'GET /api/home': { status } })
  renderApp()

  await screen.findByRole('alert')
  expect(assign).toHaveBeenCalledWith('/login')
})
