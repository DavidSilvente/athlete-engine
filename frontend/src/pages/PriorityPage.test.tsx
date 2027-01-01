import { fireEvent, screen, waitFor } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Priority } from '@/api/priority'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const unranked: Priority = {
  disciplines: [
    { discipline: 'Boxing', rank: null },
    { discipline: 'Gym', rank: null },
  ],
}
const ranked: Priority = {
  disciplines: [
    { discipline: 'Gym', rank: 1 },
    { discipline: 'Boxing', rank: 2 },
  ],
}

const select = (label: string) => screen.getByLabelText(label) as HTMLSelectElement
const choose = (label: string, value: string) =>
  fireEvent.change(select(label), { target: { value } })
const save = () => fireEvent.click(screen.getByRole('button', { name: 'Save' }))
const loaded = () => screen.findByRole('button', { name: 'Save' })
const disciplines = () =>
  [...document.querySelectorAll('label')].map((label) => label.textContent)

test("shows the Athlete's Disciplines, unranked to start with", async () => {
  mockApi({ 'GET /api/priority': { body: unranked } })
  renderApp('/app/priority')
  await loaded()

  expect(screen.getByRole('heading', { level: 1, name: 'Discipline priority' })).toBeDefined()
  expect(screen.getByText(/^Rank your Disciplines, 1 highest\./).textContent).toBe(
    'Rank your Disciplines, 1 highest. When load is high, a Session of a lower-ranked Discipline ' +
      'needs a higher effort to count as hard for a higher-ranked one. An unranked Discipline ' +
      'outranks none and is outranked by none.',
  )
  expect(screen.getByRole('link', { name: '← Home' }).getAttribute('href')).toBe('/app/')
  expect(disciplines()).toEqual(['Boxing', 'Gym'])
  expect(select('Boxing').value).toBe('')
  expect([...select('Boxing').options].map((option) => option.textContent)).toEqual([
    'Unranked',
    '1',
    '2',
  ])
})

test('saving sends every Discipline with its rank and shows the saved state', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({
    'GET /api/priority': [{ body: unranked }, { body: ranked }],
    'POST /api/priority': { body: ranked },
  })
  renderApp('/app/priority')
  await loaded()

  choose('Gym', '1')
  choose('Boxing', '2')
  save()

  await waitFor(() => expect(disciplines()).toEqual(['Gym', 'Boxing']))
  expect(select('Gym').value).toBe('1')
  expect(select('Boxing').value).toBe('2')
  expect(calls[1].body).toEqual({
    disciplines: [
      { discipline: 'Boxing', rank: 2 },
      { discipline: 'Gym', rank: 1 },
    ],
  })
  expect(calls[1].headers.get('X-XSRF-TOKEN')).toBe('token-1')
})

test('unranking a Discipline sends no rank for it', async () => {
  const calls = mockApi({
    'GET /api/priority': { body: ranked },
    'POST /api/priority': { body: ranked },
  })
  renderApp('/app/priority')
  await loaded()

  choose('Gym', '')
  save()

  await waitFor(() => expect(calls.length).toBeGreaterThan(1))
  expect(calls[1].body).toEqual({
    disciplines: [
      { discipline: 'Gym', rank: null },
      { discipline: 'Boxing', rank: 2 },
    ],
  })
})

test('a refused ranking shows the detail and keeps what was entered', async () => {
  const detail = 'Give each ranked Discipline its own rank.'
  mockApi({
    'GET /api/priority': { body: unranked },
    'POST /api/priority': { status: 400, body: { detail } },
  })
  renderApp('/app/priority')
  await loaded()

  choose('Boxing', '1')
  choose('Gym', '1')
  save()

  expect((await screen.findByRole('alert')).textContent).toBe(detail)
  expect(select('Boxing').value).toBe('1')
  expect(select('Gym').value).toBe('1')
})
