import { fireEvent, screen, waitFor } from '@testing-library/react'
import { QueryClient } from '@tanstack/react-query'
import { afterEach, expect, test, vi } from 'vitest'
import type { Editor, ExerciseFields } from '@/api/plan'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const row = (name: string, sets = '4'): ExerciseFields => ({
  name,
  region: 'LOWER_BODY',
  sets,
  intensityKind: 'PERCENT',
  intensity: '80.0',
})

const empty: Editor = {
  base: '2026-12-14T00:00:00',
  sessions: [
    { id: 'thu-full-body', label: 'Thursday 17:00 · Gym · Full Body' },
    { id: 'fri-boxing', label: 'Friday 09:00 · Boxing' },
  ],
  choices: [
    { value: 'fixed:Boxing', label: 'Fixed · Boxing' },
    { value: 'type:3:Gym:Full Body', label: 'Non-fixed · Gym · Full Body' },
  ],
  days: [
    { value: 'THURSDAY', label: 'Thursday' },
    { value: 'FRIDAY', label: 'Friday' },
  ],
  regions: [
    { value: 'LOWER_BODY', label: 'Lower body' },
    { value: 'UPPER_BODY', label: 'Upper body' },
  ],
  intensityKinds: [
    { value: 'RIR', label: 'RIR (reps in reserve)' },
    { value: 'PERCENT', label: '% 1RM' },
  ],
  form: { session: '', choice: '', day: '', time: '', minutes: '', exercises: [] },
}

const gym: Editor = {
  ...empty,
  form: {
    session: 'thu-full-body',
    choice: 'type:3:Gym:Full Body',
    day: 'THURSDAY',
    time: '17:00',
    minutes: '75',
    exercises: [row('Back squat'), row('Deadlift', '3'), row('Lunge', '2')],
  },
}

const EDIT = '/api/plan/edit'
const GYM = `GET ${EDIT}?session=thu-full-body`
const gymPage = '/app/plan/edit?session=thu-full-body'

afterEach(() => void vi.restoreAllMocks())

const field = (label: string | RegExp, index = 0) =>
  screen.getAllByLabelText<HTMLInputElement>(label)[index]
const fill = (label: string | RegExp, value: string, index = 0) =>
  fireEvent.change(field(label, index), { target: { value } })
const values = (label: string) =>
  screen.queryAllByLabelText<HTMLInputElement>(label).map((input) => input.value)
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const opened = () => screen.findByRole('button', { name: 'Save Session' })

test('opens an empty form beside the recurring Sessions', async () => {
  mockApi({ [`GET ${EDIT}`]: { body: empty } })
  renderApp('/app/plan/edit')

  await opened()
  expect(screen.getByRole('heading', { level: 1, name: 'Recurring Plan' })).toBeDefined()
  expect(
    screen.getByText(
      'Changes take effect immediately when you save or remove a Session. Sessions that have already started keep the Plan that was in force at their start.',
    ),
  ).toBeDefined()
  expect(screen.getByRole('link', { name: '← This week' }).getAttribute('href')).toBe('/app/plan')
  expect(
    screen.getByRole('link', { name: 'Thursday 17:00 · Gym · Full Body' }).getAttribute('href'),
  ).toBe('/app/plan/edit?session=thu-full-body')
  expect(screen.getByRole('heading', { level: 2, name: 'Add Session' })).toBeDefined()
  expect(field('Session kind').value).toBe('')
  expect(screen.getByRole('option', { name: 'Choose a kind' })).toBeDefined()
  expect(screen.getByRole('option', { name: 'Choose a day' })).toBeDefined()
  expect(screen.getByRole('button', { name: 'Add exercise' })).toBeDefined()
  expect(screen.queryByRole('button', { name: 'Remove Session' })).toBeNull()
})

test('says when there are no recurring Sessions yet', async () => {
  mockApi({ [`GET ${EDIT}`]: { body: { ...empty, base: '', sessions: [] } } })
  renderApp('/app/plan/edit')

  expect(await screen.findByText('No recurring Sessions yet.')).toBeDefined()
})

test('shows the stored Session and hides the Prescription of a Fixed one', async () => {
  mockApi({ [GYM]: { body: gym } })
  renderApp(gymPage)

  await opened()
  expect(screen.getByRole('heading', { level: 2, name: 'Edit Session' })).toBeDefined()
  expect(
    screen.getByRole('link', { name: /Thursday 17:00/ }).getAttribute('aria-current'),
  ).toBe('page')
  expect(field('Session kind').value).toBe('type:3:Gym:Full Body')
  expect(field('Day').value).toBe('THURSDAY')
  expect(field(/Start time/).value).toBe('17:00')
  expect(field('Duration (minutes)').value).toBe('75')
  expect(values('Exercise name')).toEqual(['Back squat', 'Deadlift', 'Lunge'])
  expect(values('Intensity value')).toEqual(['80.0', '80.0', '80.0'])

  fill('Session kind', 'fixed:Boxing')
  expect(screen.queryByRole('heading', { name: 'Prescription' })).toBeNull()
  fill('Session kind', 'type:3:Gym:Full Body')
  expect(values('Exercise name')).toEqual(['Back squat', 'Deadlift', 'Lunge'])
})

test('adds and removes exercises without saving, each row keeping its own input', async () => {
  const calls = mockApi({ [GYM]: { body: gym } })
  renderApp(gymPage)
  await opened()
  fill('Duration (minutes)', 'wrong')
  const lunge = field('Exercise name', 2)

  click('Remove exercise 2')
  expect(values('Exercise name')).toEqual(['Back squat', 'Lunge'])
  expect(values('Sets')).toEqual(['4', '2'])
  expect(field('Exercise name', 1)).toBe(lunge)
  expect(screen.queryByRole('button', { name: 'Remove exercise 3' })).toBeNull()

  click('Add exercise')
  expect(values('Exercise name')).toEqual(['Back squat', 'Lunge', ''])
  expect(screen.getByRole('group', { name: 'Exercise 3' })).toBeDefined()
  expect(field('Duration (minutes)').value).toBe('wrong')
  expect(calls).toHaveLength(1)
})

test('saves what was entered, then shows the fresh empty form', async () => {
  const invalidate = vi.spyOn(QueryClient.prototype, 'invalidateQueries')
  const calls = mockApi({
    [GYM]: { body: gym },
    [`POST ${EDIT}`]: { body: empty },
    [`GET ${EDIT}`]: { body: { ...empty, base: '2026-12-17T10:30:00' } },
  })
  renderApp(gymPage)
  await opened()
  fill('Exercise name', 'Front squat')
  fill('Body region', 'UPPER_BODY')
  fill('Sets', '2.5')
  fill('Intensity kind', 'RIR')
  fill('Intensity value', '2')
  click('Remove exercise 3')
  click('Remove exercise 2')
  click('Save Session')

  expect(await screen.findByRole('heading', { level: 2, name: 'Add Session' })).toBeDefined()
  expect(calls.find((call) => call.route === `POST ${EDIT}`)?.body).toEqual({
    base: '2026-12-14T00:00:00',
    session: 'thu-full-body',
    choice: 'type:3:Gym:Full Body',
    day: 'THURSDAY',
    time: '17:00',
    minutes: '75',
    exercises: [
      {
        name: 'Front squat',
        region: 'UPPER_BODY',
        sets: '2.5',
        intensityKind: 'RIR',
        intensity: '2',
      },
    ],
  })
  expect(invalidate.mock.calls.map(([filter]) => filter?.queryKey?.[0])).toEqual([
    'plan',
    'home',
    'occurrence',
    'stats',
  ])
})

test('after adding a Session the form is empty again', async () => {
  mockApi({ [`GET ${EDIT}`]: { body: empty }, [`POST ${EDIT}`]: { body: empty } })
  renderApp('/app/plan/edit')
  await opened()
  fill(/Start time/, '09:00')
  click('Save Session')

  await waitFor(() => expect(field(/Start time/).value).toBe(''))
})

test('removes the Session against the displayed version', async () => {
  const calls = mockApi({
    [GYM]: { body: gym },
    [`POST ${EDIT}/remove`]: { body: empty },
    [`GET ${EDIT}`]: { body: empty },
  })
  renderApp(gymPage)
  await opened()
  click('Remove Session')

  expect(await screen.findByRole('heading', { level: 2, name: 'Add Session' })).toBeDefined()
  expect(calls.find((call) => call.route === `POST ${EDIT}/remove`)?.body).toEqual({
    base: '2026-12-14T00:00:00',
    session: 'thu-full-body',
  })
})

test('keeps everything entered when the save is refused as invalid', async () => {
  mockApi({
    [GYM]: { body: gym },
    [`POST ${EDIT}`]: { status: 400, body: { detail: 'Enter sets as a whole number.' } },
  })
  renderApp(gymPage)
  await opened()
  fill('Sets', '2.5')
  click('Save Session')

  expect((await screen.findByRole('alert')).textContent).toBe('Enter sets as a whole number.')
  expect(values('Sets')).toEqual(['2.5', '3', '2'])
  expect(screen.queryByRole('link', { name: /Reload/ })).toBeNull()
})

const stale = { status: 409, body: { detail: 'The Plan has changed. Reload it before saving.' } }

test('after a stale edit keeps the draft and offers to reload the current Session', async () => {
  mockApi({
    [GYM]: [
      { body: gym },
      { body: { ...gym, base: '2026-12-17T10:30:00', form: { ...gym.form, minutes: '44' } } },
    ],
    [`POST ${EDIT}`]: stale,
    [`GET ${EDIT}`]: { body: empty },
  })
  renderApp(gymPage)
  await opened()
  fill('Duration (minutes)', '43')
  click('Save Session')

  const reload = await screen.findByRole('link', { name: 'Reload current Session' })
  expect(screen.getByRole('alert').textContent).toContain(stale.body.detail)
  expect(screen.getByText('Reloading discards this draft.', { exact: false })).toBeDefined()
  expect(field('Duration (minutes)').value).toBe('43')

  fireEvent.click(reload)
  await waitFor(() => expect(field('Duration (minutes)').value).toBe('44'))
  expect(screen.queryByRole('alert')).toBeNull()
})

test('offers to reload the current Plan when the Session has left it', async () => {
  mockApi({
    [GYM]: { body: gym },
    [`POST ${EDIT}`]: stale,
    [`GET ${EDIT}`]: { body: { ...empty, sessions: [empty.sessions[1]] } },
  })
  renderApp(gymPage)
  await opened()
  click('Save Session')

  const reload = await screen.findByRole('link', { name: 'Reload current Plan' })
  expect(screen.queryByRole('link', { name: /Thursday 17:00/ })).toBeNull()
  fireEvent.click(reload)
  expect(await screen.findByRole('heading', { level: 2, name: 'Add Session' })).toBeDefined()
})

test('says when the Session is not in the recurring Plan', async () => {
  const detail = 'This Session is not in the current recurring Plan.'
  mockApi({ [`GET ${EDIT}?session=gone`]: { status: 404, body: { detail } } })
  renderApp('/app/plan/edit?session=gone')

  expect(await screen.findByText(detail)).toBeDefined()
  expect(screen.getByRole('link', { name: '← This week' })).toBeDefined()
})
