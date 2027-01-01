import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Occurrence } from '@/api/types'
import { boxing, cutVolume, home, upper } from '@/test/fixtures'
import { mockApi, mockLocation } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const path = '/api/sessions/thu-boxing/2026-12-17'
const page = '/app/sessions/thu-boxing/2026-12-17'
const started: Occurrence = { ...boxing, canLog: true, missingLogs: [] }
const logged: Occurrence = {
  ...started,
  status: 'logged',
  logged: 'effort 8, 60 min, Boxing · Conditioning · load 480',
  canLog: false,
  canSkip: false,
}
const skipped: Occurrence = { ...logged, status: 'skipped', logged: null }

const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const fill = (label: string | RegExp, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } })
const chooseEffort = (effort: number) =>
  fireEvent.click(screen.getByRole('radio', { name: String(effort) }))
const logIt = () => screen.findByRole('button', { name: 'Save' })

test('shows the Session and what to log first', async () => {
  mockApi({ [`GET ${path}`]: { body: boxing } })
  renderApp(page)

  expect(await screen.findByRole('heading', { level: 1, name: 'Boxing' })).toBeDefined()
  expect(screen.getByText('Thu 17 Dec · 09:00 · 60 min · Fixed')).toBeDefined()
  expect(screen.getByRole('link', { name: '← Home' }).getAttribute('href')).toBe('/app/')
  expect(screen.getByText('Log first')).toBeDefined()
  expect(screen.getByText('Tue 15 Dec 09:00 Boxing: effort and Session type')).toBeDefined()
  expect(screen.getByRole('link', { name: 'Log it' }).getAttribute('href')).toBe(
    '/app/sessions/tue-boxing/2026-12-15',
  )
  expect(screen.queryByText('No Adjustments for the next 24 h.')).toBeNull()
  expect(screen.getByRole('heading', { name: 'Log it after training' })).toBeDefined()
  expect(screen.getByText('You can log it once it starts.')).toBeDefined()
  expect(screen.getByRole('button', { name: "I won't do it" })).toBeDefined()
  expect(screen.queryByRole('button', { name: 'Save' })).toBeNull()
})

test('shows the evidence before a Session that has not started', async () => {
  mockApi({ 'GET /api/sessions/sat-upper/2026-12-19': { body: upper } })
  renderApp('/app/sessions/sat-upper/2026-12-19')

  expect(await screen.findByRole('heading', { name: 'Before this Session' })).toBeDefined()
  expect(screen.getByText('Upper body / impact')).toBeDefined()
  expect(
    screen.getByText('2 hard Sessions logged in the 7 days before this Session.', { exact: false }),
  ).toBeDefined()
  expect(
    screen.getByText('This pattern continued: 2 in the 7 days before that.', { exact: false }),
  ).toBeDefined()
})

test.each([
  ['For this Session', { forThis: [cutVolume], other: [] }, 'Other Adjustments in the next 24 h'],
  ['Other Adjustments in the next 24 h', { forThis: [], other: [cutVolume] }, 'For this Session'],
])('only the group with Adjustments shows: %s', async (shown, adjustments, omitted) => {
  mockApi({ [`GET ${path}`]: { body: { ...started, adjustments } } })
  renderApp(page)

  expect(await screen.findByRole('heading', { name: shown })).toBeDefined()
  expect(screen.queryByRole('heading', { name: omitted })).toBeNull()
})

test('a Session to log first without an occurrence offers no action on it', async () => {
  const missingLogs = [{ ...boxing.missingLogs[0], sessionId: null, date: null }]
  mockApi({ [`GET ${path}`]: { body: { ...boxing, missingLogs } } })
  renderApp(page)

  await screen.findByText('Log first')
  expect(screen.queryByRole('link', { name: 'Log it' })).toBeNull()
  expect(screen.queryByRole('button', { name: "I didn't do it" })).toBeNull()
})

test('shows the exercises and the notes about changes', async () => {
  const changed: Occurrence = {
    ...boxing,
    fixed: false,
    change: 'Adjusted: an accepted Adjustment changed the planned Prescription',
    reduced: true,
    adjustmentsNotShown: true,
    missingLogs: [],
    exercises: [{ name: 'Back squat', dose: '3 × 80% 1RM' }],
  }
  mockApi({ [`GET ${path}`]: { body: changed } })
  renderApp(page)

  expect(await screen.findByText(changed.change!)).toBeDefined()
  expect(screen.getByText('Adjusted: You removed one set for this Session only.')).toBeDefined()
  expect(
    screen.getByText('Adjustments are not shown for occurrences before last week'),
  ).toBeDefined()
  expect(screen.getByText('3 × 80% 1RM')).toBeDefined()
  expect(screen.getByText('No Adjustments for the next 24 h.')).toBeDefined()
})

test.each([
  [logged, 'Logged: effort 8, 60 min, Boxing · Conditioning · load 480'],
  [skipped, 'Skipped'],
])('a $status occurrence says so and offers no log', async (occurrence, text) => {
  mockApi({ [`GET ${path}`]: { body: occurrence } })
  renderApp(page)

  expect(await screen.findByText(text)).toBeDefined()
  expect(screen.queryByRole('button', { name: 'Save' })).toBeNull()
  expect(screen.queryByRole('button', { name: /do it$/ })).toBeNull()
})

test('an unknown occurrence shows the detail', async () => {
  const detail = 'thu-boxing has no occurrence on 2026-12-18'
  mockApi({
    'GET /api/sessions/thu-boxing/2026-12-18': { status: 404, body: { detail } },
  })
  renderApp('/app/sessions/thu-boxing/2026-12-18')

  expect(await screen.findByRole('heading', { name: 'Not found' })).toBeDefined()
  expect(screen.getByText(detail)).toBeDefined()
})

test('logging sends the request with the token and shows the answer', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({
    [`GET ${path}`]: { body: started },
    [`POST ${path}/log`]: { body: logged },
  })
  renderApp(page)
  await logIt()
  expect((screen.getByLabelText('Minutes') as HTMLInputElement).value).toBe('60')
  expect(screen.getByText('0 is rest, 10 is maximal.')).toBeDefined()

  chooseEffort(8)
  fill('Session type', 'Conditioning')
  click('Save')

  expect(await screen.findByText(`Logged: ${logged.logged}`)).toBeDefined()
  const sent = calls.find((call) => call.route === `POST ${path}/log`)!
  expect(sent.body).toEqual({ effort: 8, minutes: 60, sessionType: 'Conditioning' })
  expect(sent.headers.get('X-XSRF-TOKEN')).toBe('token-1')
  expect(calls.filter((call) => call.route === `GET ${path}`)).toHaveLength(1)
})

test('logging can define a new Session type', async () => {
  const calls = mockApi({
    [`GET ${path}`]: { body: started },
    [`POST ${path}/log`]: { body: logged },
  })
  renderApp(page)
  await logIt()

  chooseEffort(8)
  fill('Name', 'Pads')
  fill('Systemic', 'HIGH')
  fill('Lower body', 'MEDIUM')
  fill('Upper body / impact', 'HIGH')
  click('Save')

  await screen.findByText(`Logged: ${logged.logged}`)
  expect(calls[1].body).toEqual({
    effort: 8,
    minutes: 60,
    newSessionType: { name: 'Pads', systemic: 'HIGH', lowerBody: 'MEDIUM', upperBodyImpact: 'HIGH' },
  })
})

test('a Session that is not Fixed asks for no Session type', async () => {
  const calls = mockApi({
    [`GET ${path}`]: { body: { ...started, fixed: false, sessionTypes: [] } },
    [`POST ${path}/log`]: { body: logged },
  })
  renderApp(page)
  await logIt()
  expect(screen.queryByLabelText('Session type')).toBeNull()

  chooseEffort(0)
  fill('Minutes', '45')
  click('Save')

  await screen.findByText(`Logged: ${logged.logged}`)
  expect(calls[1].body).toEqual({ effort: 0, minutes: 45 })
})

test('a 400 shows the detail and keeps what the Athlete entered', async () => {
  const detail = 'Choose an effort on the CR-10 scale, from 0 to 10.'
  const calls = mockApi({
    [`GET ${path}`]: { body: started },
    [`POST ${path}/log`]: { status: 400, body: { detail } },
  })
  renderApp(page)
  await logIt()

  chooseEffort(7)
  fill('Minutes', '45')
  fill('Name', 'Pads')
  fill('Systemic', 'LOW')
  click('Save')

  expect((await screen.findByRole('alert')).textContent).toBe(detail)
  expect((screen.getByRole('radio', { name: '7' }) as HTMLInputElement).checked).toBe(true)
  expect((screen.getByLabelText('Minutes') as HTMLInputElement).value).toBe('45')
  expect((screen.getByLabelText('Name') as HTMLInputElement).value).toBe('Pads')
  expect((screen.getByLabelText('Systemic') as HTMLSelectElement).value).toBe('LOW')
  expect(calls.filter((call) => call.route === `GET ${path}`)).toHaveLength(1)
})

test('a 409 shows the detail and refetches the occurrence', async () => {
  const detail = 'thu-boxing on 2026-12-17 is already logged'
  mockApi({
    [`GET ${path}`]: [{ body: started }, { body: logged }],
    [`POST ${path}/log`]: { status: 409, body: { detail } },
  })
  renderApp(page)
  await logIt()

  chooseEffort(8)
  click('Save')

  expect(await screen.findByText(`Logged: ${logged.logged}`)).toBeDefined()
  expect(screen.getByRole('alert').textContent).toBe(detail)
})

test.each([
  ['I didn\'t do it', started],
  ['I won\'t do it', { ...boxing, missingLogs: [] }],
])('"%s" skips the occurrence', async (name, occurrence) => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({
    [`GET ${path}`]: { body: occurrence },
    [`POST ${path}/skip`]: { body: skipped },
  })
  renderApp(page)
  await screen.findByRole('button', { name })

  click(name)

  expect(await screen.findByText('Skipped')).toBeDefined()
  expect(calls[1]).toMatchObject({ route: `POST ${path}/skip`, body: undefined })
  expect(calls[1].headers.get('X-XSRF-TOKEN')).toBe('token-1')
})

test('skipping a Session to log first stays on the page and refetches it', async () => {
  const other = '/api/sessions/tue-boxing/2026-12-15'
  const calls = mockApi({
    [`GET ${path}`]: [{ body: boxing }, { body: { ...boxing, missingLogs: [] } }],
    [`POST ${other}/skip`]: {
      body: { ...skipped, sessionId: 'tue-boxing', date: '2026-12-15', title: 'Tuesday' },
    },
  })
  renderApp(page)
  await screen.findByText('Log first')

  const missing = screen.getByText(/effort and Session type/).closest('article')!
  fireEvent.click(within(missing).getByRole('button', { name: "I didn't do it" }))

  await waitFor(() => expect(screen.queryByText('Log first')).toBeNull())
  expect(screen.getByRole('heading', { level: 1, name: 'Boxing' })).toBeDefined()
  expect(calls[1].route).toBe(`POST ${other}/skip`)
})

test('Home is fetched again after a write', async () => {
  const calls = mockApi({
    'GET /api/home': { body: home },
    [`GET ${path}`]: { body: started },
    [`POST ${path}/skip`]: { body: skipped },
  })
  renderApp()
  await screen.findByRole('heading', { name: 'Coming up' })
  const homeCalls = () => calls.filter((call) => call.route === 'GET /api/home').length

  fireEvent.click(screen.getByRole('link', { name: /Boxing.*Logged/ }))
  await screen.findByRole('button', { name: "I didn't do it" })
  click("I didn't do it")
  await screen.findByText('Skipped')
  fireEvent.click(screen.getByRole('link', { name: '← Home' }))

  await screen.findByRole('heading', { name: 'Coming up' })
  await waitFor(() => expect(homeCalls()).toBe(2))
})

test.each([401, 403])('a write answered %i sends the Athlete to sign in', async (status) => {
  const assign = mockLocation()
  mockApi({
    [`GET ${path}`]: { body: started },
    [`POST ${path}/skip`]: { status },
  })
  renderApp(page)
  await screen.findByRole('button', { name: "I didn't do it" })

  click("I didn't do it")

  await waitFor(() => expect(assign).toHaveBeenCalledWith('/login'))
})

const backSquat = 'opaque-back-squat'
const reducible: Occurrence = {
  ...boxing,
  fixed: false,
  missingLogs: [],
  exercises: [{ name: 'Back squat', dose: '4 × 80% 1RM' }],
  removeSetChoices: [{ exercise: backSquat, name: 'Back squat', dose: '4 × 80% 1RM' }],
}
const exchange = {
  ...cutVolume,
  key: { ...cutVolume.key, lever: 'EXCHANGE' },
  label: 'Exchange',
  occurrences: ['Fri 18 Dec Boxing', 'Sat 19 Dec Gym · Upper'],
  reason: 'Another reason',
  proposed: [{ name: 'Bench press', dose: '3 × RIR 2' }],
  comparison: [],
}
const proposed: Occurrence = {
  ...started,
  adjustments: { forThis: [cutVolume], other: [exchange] },
}
const card = (label: string) =>
  within(screen.getByRole('heading', { name: label }).closest('article')!)

test('removes one set, sending the exercise', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({
    [`GET ${path}`]: { body: reducible },
    [`POST ${path}/remove-set`]: {
      body: { ...reducible, reduced: true, removeSetChoices: [] },
    },
  })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Remove one set' })
  expect(
    screen.getByText(
      'Choose one exercise for this Session only. Your recurring Plan stays the same.',
    ),
  ).toBeDefined()

  click('Back squat · 4 × 80% 1RM − 1 set')

  expect(
    await screen.findByText('Adjusted: You removed one set for this Session only.'),
  ).toBeDefined()
  expect(screen.queryByRole('heading', { name: 'Remove one set' })).toBeNull()
  expect(calls[1].body).toEqual({ exercise: backSquat })
  expect(calls[1].headers.get('X-XSRF-TOKEN')).toBe('token-1')
})

test('shows the Adjustments for this Session and the others', async () => {
  mockApi({ [`GET ${path}`]: { body: proposed } })
  renderApp(page)
  await screen.findByRole('heading', { name: 'For this Session' })

  expect(screen.getByRole('heading', { name: 'Other Adjustments in the next 24 h' })).toBeDefined()
  expect(screen.getByText('Decide the proposed change')).toBeDefined()
  expect(card('Cut volume').getByText('Thu 17 Dec Gym · Full Body')).toBeDefined()
  expect(card('Cut volume').getByText(cutVolume.reason)).toBeDefined()
  expect(
    card('Cut volume').getByRole('row', { name: 'Back squat 4 × 80% 1RM 3 × 80% 1RM' }),
  ).toBeDefined()
  expect(card('Exchange').getByText('Fri 18 Dec Boxing ⇄ Sat 19 Dec Gym · Upper')).toBeDefined()
  expect(card('Exchange').getByText('Bench press')).toBeDefined()
  expect(card('Exchange').queryByRole('table')).toBeNull()
  expect((card('Exchange').getByLabelText('Why not? (optional)') as HTMLInputElement).maxLength).toBe(
    500,
  )
})

test.each([
  ['Accept', '', 'accept', { key: cutVolume.key }],
  ['Reject', 'I feel fresh today', 'reject', { key: cutVolume.key, reason: 'I feel fresh today' }],
  ['Reject', '  ', 'reject', { key: cutVolume.key }],
])('%s with reason "%s" sends the key', async (button, reason, action, body) => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({
    [`GET ${path}`]: { body: proposed },
    [`POST ${path}/adjustments/${action}`]: { body: started },
  })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Cut volume' })

  fireEvent.change(card('Cut volume').getByLabelText('Why not? (optional)'), {
    target: { value: reason },
  })
  fireEvent.click(card('Cut volume').getByRole('button', { name: button }))

  expect(await screen.findByText('No Adjustments for the next 24 h.')).toBeDefined()
  expect(calls[1].body).toEqual(body)
  expect(calls[1].headers.get('X-XSRF-TOKEN')).toBe('token-1')
})

test('a 409 on an Adjustment shows the detail and refetches', async () => {
  const detail = 'This Adjustment is no longer proposed'
  mockApi({
    [`GET ${path}`]: [{ body: proposed }, { body: started }],
    [`POST ${path}/adjustments/accept`]: { status: 409, body: { detail } },
  })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Cut volume' })

  fireEvent.click(card('Cut volume').getByRole('button', { name: 'Accept' }))

  expect(await screen.findByText('No Adjustments for the next 24 h.')).toBeDefined()
  expect(screen.getByRole('alert').textContent).toBe(detail)
})

test('a 400 on an Adjustment shows the detail and keeps the reason and the log', async () => {
  const detail = 'an Adjustment changes at least its target'
  mockApi({
    [`GET ${path}`]: { body: proposed },
    [`POST ${path}/adjustments/reject`]: { status: 400, body: { detail } },
  })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Cut volume' })
  chooseEffort(6)
  const why = () => card('Cut volume').getByLabelText('Why not? (optional)') as HTMLInputElement
  fireEvent.change(why(), { target: { value: 'Too tired' } })

  fireEvent.click(card('Cut volume').getByRole('button', { name: 'Reject' }))

  expect((await screen.findByRole('alert')).textContent).toBe(detail)
  expect(why().value).toBe('Too tired')
  expect((screen.getByRole('radio', { name: '6' }) as HTMLInputElement).checked).toBe(true)
})

const stepTitles = () =>
  screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)

test.each([
  [
    'proposals on a future occurrence',
    { ...reducible, adjustments: proposed.adjustments },
    ['Adjustments', 'Remove one set', 'Log it after training'],
  ],
  ['only other proposals', { ...started, adjustments: { forThis: [], other: [exchange] } }, [
    'Adjustments',
    'Log it',
  ]],
  ['no proposals', reducible, ['Remove one set', 'Adjustments', 'Log it after training']],
  ['a started occurrence without proposals', started, ['Log it', 'Adjustments']],
])('orders the steps with %s', async (_, occurrence, titles) => {
  mockApi({ [`GET ${path}`]: { body: occurrence } })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Adjustments' })

  expect(stepTitles()).toEqual(titles)
})

test('what was entered in the log survives deciding the last proposal', async () => {
  mockApi({
    [`GET ${path}`]: { body: proposed },
    [`POST ${path}/adjustments/accept`]: { body: started },
  })
  renderApp(page)
  await screen.findByRole('heading', { name: 'Cut volume' })
  chooseEffort(6)
  fill('Minutes', '45')

  fireEvent.click(card('Cut volume').getByRole('button', { name: 'Accept' }))

  await screen.findByText('No Adjustments for the next 24 h.')
  expect((screen.getByRole('radio', { name: '6' }) as HTMLInputElement).checked).toBe(true)
  expect((screen.getByLabelText('Minutes') as HTMLInputElement).value).toBe('45')
})
