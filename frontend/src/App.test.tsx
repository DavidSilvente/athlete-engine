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

  expect(await screen.findByText(home.greeting)).toBeDefined()
  expect(screen.getByRole('heading', { name: 'Log first' })).toBeDefined()
  expect(screen.getByText('1 Session to log before the engine proposes anything')).toBeDefined()
  expect(href(/^Log it$/)).toBe('/app/sessions/tue-boxing/2026-12-15')
})

test('Home headlines the next Session, linking to it', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()

  const heading = await screen.findByRole('heading', { level: 1, name: home.next!.headline })
  expect(within(heading).getByRole('link').getAttribute('href')).toBe(
    '/app/sessions/thu-full-body/2026-12-17',
  )
})

test('Home says when nothing is planned ahead', async () => {
  mockApi({ 'GET /api/home': { body: { ...home, next: null } } })
  renderApp()

  expect(
    await screen.findByRole('heading', { level: 1, name: 'Nothing planned ahead' }),
  ).toBeDefined()
})

test('Home links each day of the week to the Plan, marking today and what was logged', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()

  const week = within(await screen.findByRole('navigation', { name: 'Days of this week' }))
  const [thursday, friday] = week.getAllByRole('link')
  expect(thursday.getAttribute('href')).toBe('/app/plan#2026-12-17')
  expect(thursday.getAttribute('aria-current')).toBe('date')
  expect(thursday.textContent).toContain('Boxing, Fixed, logged;')
  expect(thursday.textContent).toContain('Gym · Full Body, prescribed, not logged;')
  expect(friday.getAttribute('aria-current')).toBeNull()
  expect(friday.textContent).toContain('Football · Match, Unplanned, logged;')
})

test('Home ends with the adherence of the week and the links to the other screens', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()

  expect(await screen.findByText('adherence 1 of 4')).toBeDefined()
  expect(href(/^Full week$/)).toBe('/app/plan')
  expect(href(/^Log Unplanned$/)).toBe('/app/sessions/unplanned')
  expect(href(/^Stats$/)).toBe('/app/stats')
  expect(href(/^Edit Plan$/)).toBe('/app/plan/edit')
  expect(href(/^Priority$/)).toBe('/app/priority')
})

test('Home shows today and coming up, each Session linking to its occurrence', async () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()
  await screen.findByRole('heading', { name: 'Coming up' })

  const logged = section('Today').getByRole('link', { name: /Boxing/ })
  expect(logged.getAttribute('href')).toBe('/app/sessions/thu-boxing/2026-12-17')
  expect(logged.textContent).toContain(
    '09:00 · effort 8, 60 min, Boxing · Conditioning · load 480',
  )
  expect(logged.textContent).toContain('Logged')

  const planned = section('Today').getByRole('link', { name: /Gym · Full Body/ })
  expect(planned.getAttribute('href')).toBe('/app/sessions/thu-full-body/2026-12-17')
  expect(planned.textContent).toContain('17:00 · 75 min')
  expect(planned.textContent).toContain('Planned')

  const coming = section('Coming up').getByRole('link', { name: /Boxing/ })
  expect(coming.getAttribute('href')).toBe('/app/sessions/fri-boxing/2026-12-18')
  expect(coming.textContent).toContain('Fri 18 Dec · 09:00 · 60 min')
  expect(coming.textContent).toContain('Proposal')
  expect(section('Coming up').getByText('Football · Match')).toBeDefined()
  expect(section('Coming up').getByText(/11:00 · 90 min · effort 8 · load 720/)).toBeDefined()
})

test('Home shows the exercises of a Session only while it is not logged', async () => {
  const [logged, planned] = home.today.sessions
  const sessions = [{ ...logged, exercises: [{ name: 'Bench press', dose: '3 × RIR 2' }] }, planned]
  mockApi({ 'GET /api/home': { body: { ...home, today: { ...home.today, sessions } } } })
  renderApp()

  expect(await screen.findByText('Back squat')).toBeDefined()
  expect(screen.getByText('4 × 80% 1RM')).toBeDefined()
  expect(screen.queryByText('Bench press')).toBeNull()
})

test('a waiting decision with no occurrence to open offers no link', async () => {
  const decision = { ...home.decision!, sessionId: null, date: null }
  mockApi({ 'GET /api/home': { body: { ...home, decision } } })
  renderApp()

  expect(await screen.findByRole('heading', { name: 'Log first' })).toBeDefined()
  expect(screen.queryByRole('link', { name: 'Log it' })).toBeNull()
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
