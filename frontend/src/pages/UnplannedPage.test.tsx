import { QueryClient } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { expect, test, vi } from 'vitest'
import App from '@/App'
import { basename } from '@/basename'
import type { UnplannedOptions } from '@/api/unplanned'
import { mockApi } from '@/test/mockApi'

const path = '/api/sessions/unplanned'
const options: UnplannedOptions = {
  date: '2026-12-20',
  time: '09:45',
  sessionTypes: [{ value: 'Boxing:Sparring', label: 'Boxing · Sparring' }],
  disciplines: ['Boxing', 'Gym'],
}

function Path() {
  return <output data-testid="path">{useLocation().pathname}</output>
}

async function open() {
  render(
    <MemoryRouter basename={basename} initialEntries={['/app/sessions/unplanned']}>
      <App />
      <Path />
    </MemoryRouter>,
  )
  await screen.findByRole('button', { name: 'Save' })
}

const field = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const fill = (label: string, value: string) => fireEvent.change(field(label), { target: { value } })
const effort = (value: number) => screen.getByRole('radio', { name: String(value) })
const save = () => fireEvent.click(screen.getByRole('button', { name: 'Save' }))

function footballMatch() {
  fill('Started at', '08:00')
  fill('Minutes', '90')
  fireEvent.click(effort(8))
  fill('Discipline', 'Football')
  fill('Name', 'Match')
  fill('Systemic', 'MEDIUM')
  fill('Lower body', 'HIGH')
  fill('Upper body / impact', 'LOW')
}

test('starts now and explains what each Demand axis does', async () => {
  mockApi({ [`GET ${path}`]: { body: options } })
  await open()

  expect(screen.getByRole('heading', { level: 1, name: 'Log an Unplanned session' })).toBeDefined()
  expect(
    screen.getByText("A Session that wasn't in the Plan still counts toward your recent load."),
  ).toBeDefined()
  expect(screen.getByRole('link', { name: '← This week' }).getAttribute('href')).toBe('/app/plan')
  expect(field('Date').value).toBe('2026-12-20')
  expect(field('Started at').value).toBe('09:45')
  expect(field('Minutes').value).toBe('')
  expect(screen.getByText('0 is rest, 10 is maximal.')).toBeDefined()
  expect(
    [...(field('Session type') as unknown as HTMLSelectElement).options].map((o) => o.text),
  ).toEqual(['A new one, defined below', 'Boxing · Sparring'])
  const listed = [...document.querySelectorAll(`#${field('Discipline').getAttribute('list')} option`)]
  expect(listed.map((option) => option.getAttribute('value'))).toEqual(['Boxing', 'Gym'])
  expect(
    screen.getByText(/How hard this kind of Session is on each area\./),
  ).toBeDefined()
  for (const hint of [/^Whole-body fatigue\./, /^Legs\./, /^Arms, shoulders and blows taken\./]) {
    expect(screen.getByText(hint)).toBeDefined()
  }
})

test('logging a new Session type sends it, makes the cache stale and goes to the Plan', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const invalidate = vi.spyOn(QueryClient.prototype, 'invalidateQueries')
  const calls = mockApi({
    [`GET ${path}`]: { body: options },
    [`POST ${path}`]: { body: options },
  })
  await open()

  footballMatch()
  save()

  await waitFor(() => expect(screen.getByTestId('path').textContent).toBe('/plan'))
  const sent = calls.find((call) => call.route === `POST ${path}`)!
  expect(sent.body).toEqual({
    date: '2026-12-20',
    time: '08:00',
    effort: 8,
    minutes: 90,
    newSessionType: {
      discipline: 'Football',
      name: 'Match',
      systemic: 'MEDIUM',
      lowerBody: 'HIGH',
      upperBodyImpact: 'LOW',
    },
  })
  expect(sent.headers.get('X-XSRF-TOKEN')).toBe('token-1')
  // Every cached query: Home, the occurrences, the priority and the Plan all may change.
  expect(invalidate).toHaveBeenCalledExactlyOnceWith()
  invalidate.mockRestore()
})

test('an existing Session type is sent by its value', async () => {
  const calls = mockApi({
    [`GET ${path}`]: { body: options },
    [`POST ${path}`]: { body: options },
  })
  await open()

  fill('Minutes', '60')
  fireEvent.click(effort(5))
  fill('Session type', 'Boxing:Sparring')
  save()

  await waitFor(() => expect(calls.length).toBeGreaterThan(1))
  expect(calls[1].body).toEqual({
    date: '2026-12-20',
    time: '09:45',
    effort: 5,
    minutes: 60,
    sessionType: 'Boxing:Sparring',
  })
})

test.each([
  [400, 'Choose a listed Session type or define a new one, not both.'],
  [409, 'Football · Match on 2026-12-20 at 08:00 has not started yet'],
])('a %i shows the detail and keeps everything entered', async (status, detail) => {
  const calls = mockApi({
    [`GET ${path}`]: { body: options },
    [`POST ${path}`]: { status, body: { detail } },
  })
  await open()

  footballMatch()
  fill('Date', '2026-12-19')
  fill('Session type', 'Boxing:Sparring')
  save()

  expect((await screen.findByRole('alert')).textContent).toBe(detail)
  expect(screen.getByTestId('path').textContent).toBe('/sessions/unplanned')
  expect(field('Date').value).toBe('2026-12-19')
  expect(field('Started at').value).toBe('08:00')
  expect(field('Minutes').value).toBe('90')
  expect((effort(8) as HTMLInputElement).checked).toBe(true)
  expect(field('Session type').value).toBe('Boxing:Sparring')
  expect(field('Discipline').value).toBe('Football')
  expect(field('Name').value).toBe('Match')
  expect(field('Lower body').value).toBe('HIGH')
  expect(calls).toHaveLength(2)
})
