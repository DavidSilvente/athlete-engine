import { screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Stats } from '@/api/stats'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const empty = { effort: '', level: '' } as const

const week: NonNullable<Stats['week']> = {
  range: 'Week of Mon 21 Dec · up to Thu 24 Dec',
  monday: '2026-12-21',
  today: '2026-12-24',
  sessions: [],
  days: ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'].map(
    (name) => ({ letter: name[0], name }),
  ),
  areas: [
    {
      name: 'Systemic',
      axis: 'SYSTEMIC',
      cells: [
        { effort: '9', level: 'hard' },
        { effort: '6', level: 'moderate' },
        empty,
        empty,
        empty,
        empty,
        empty,
      ],
      hard: 1,
      moderate: 2,
    },
  ],
  hardThreshold: 7,
  hardNote: 'Hard = effort 7 or more on a Session type rated High on that area.',
  training: {
    load: '240',
    lastWeek: 'vs 1,905 last week',
    trendLabel: 'Last 2 weeks: 1905, 240',
    heights: [100, 13],
    disciplines: [{ name: 'Boxing', load: '240', share: 100 }],
    adherence: '1 of 4',
    adherencePercent: '25%',
    acceptance: '1 of 2',
    acceptancePercent: '50%',
  },
}

const stats: Stats = {
  logFirst: null,
  alerts: [
    {
      line: 'Cut volume: Thu 24 Dec Gym · Full Body',
      reason: 'The engine’s reason.',
      sessionId: 'thu-full-body',
      date: '2026-12-24',
    },
  ],
  week,
  earlier: [
    {
      monday: 'Mon 14 Dec',
      adherence: '4 of 8 completed (50%)',
      acceptance: 'No Adjustments decided',
      load: '1,905',
    },
  ],
}

const show = (body: Stats) => {
  mockApi({ 'GET /api/stats': { body } })
  renderApp('/app/stats')
}
const section = (heading: string) =>
  within(screen.getByRole('heading', { name: heading }).closest('section')!)

test('shows the week it covers and leads back to this week', async () => {
  show(stats)

  expect(await screen.findByText(week.range)).toBeDefined()
  expect(screen.getByRole('heading', { level: 1, name: 'Weekly stats' })).toBeDefined()
  expect(screen.getByRole('link', { name: '← This week' }).getAttribute('href')).toBe('/app/plan')
})

test('watches out for each pending Adjustment, linking to its occurrence', async () => {
  show(stats)
  await screen.findByText(week.range)

  const care = section('Watch out today')
  expect(care.getByText('Cut volume: Thu 24 Dec Gym · Full Body')).toBeDefined()
  expect(care.getByText('The engine’s reason.')).toBeDefined()
  expect(care.getByRole('link', { name: 'Decide on the Session' }).getAttribute('href')).toBe(
    '/app/sessions/thu-full-body/2026-12-24',
  )
  expect(care.queryByText(/Nothing to watch out for/)).toBeNull()
})

test('asks for the missing log first, linking to it only when it can be logged', async () => {
  const logFirst = {
    title: 'Log first',
    line: '1 Session to log before the engine proposes anything',
    action: 'Log it',
    sessionId: 'thu-boxing',
    date: '2026-12-17',
  }
  show({ ...stats, alerts: [], logFirst })

  expect(await screen.findByText(logFirst.line)).toBeDefined()
  expect(screen.getByText('Log first')).toBeDefined()
  expect(screen.getByRole('link', { name: 'Log it' }).getAttribute('href')).toBe(
    '/app/sessions/thu-boxing/2026-12-17',
  )
})

test('offers no link for a Missing log with no occurrence to open', async () => {
  const logFirst = { title: 'Log first', line: 'x', action: 'Log it', sessionId: null, date: null }
  show({ ...stats, alerts: [], logFirst })

  expect(await screen.findByText('Log first')).toBeDefined()
  expect(screen.queryByRole('link', { name: 'Log it' })).toBeNull()
})

test('says there is nothing to watch out for', async () => {
  show({ ...stats, alerts: [] })

  expect(
    await screen.findByText(
      'Nothing to watch out for: no Adjustments proposed for the next 24 h.',
    ),
  ).toBeDefined()
})

test('shows where the week hit as a table that says in text what colour says', async () => {
  show(stats)
  await screen.findByText(week.range)

  const grid = section('Where the week hit')
  const table = grid.getByRole('table', {
    name: 'Hard and moderate Sessions per area and day this week',
  })
  expect(
    within(table)
      .getAllByRole('columnheader')
      .map((header) => header.getAttribute('abbr') ?? header.textContent),
  ).toEqual(['Area', ...week.days.map((day) => day.name), 'Hard Sessions', 'Moderate Sessions'])
  const row = within(table).getByRole('row', { name: /Systemic/ })
  expect(within(row).getByRole('rowheader').textContent).toBe('Systemic')
  expect(
    within(row)
      .getAllByRole('cell')
      .map((cell) => cell.textContent),
  ).toEqual(['9 hard', '6 moderate', '', '', '', '', '', '1', '2'])
  expect(
    grid.getByText(
      'Each row is a body area, each column a day. A coloured cell means a Session that day loaded that area; the number is its effort (0–10).',
    ),
  ).toBeDefined()
  expect(grid.getByText('Hard: effort 7+ on an area rated High')).toBeDefined()
  expect(grid.getByText('Moderate: lighter load on that area')).toBeDefined()
  expect(grid.getByText(week.hardNote)).toBeDefined()
})

test('shows how much was trained, the trend also in words', async () => {
  show(stats)
  await screen.findByText(week.range)

  const trained = section('How much you trained')
  expect(trained.getByRole('img', { name: 'Last 2 weeks: 1905, 240' })).toBeDefined()
  for (const text of [
    'Load so far',
    'vs 1,905 last week',
    'Boxing',
    'Adherence',
    '1 of 4',
    '25%',
    'Adjustments accepted',
    '1 of 2',
    '50%',
    'Load = effort (0–10) × minutes.',
    'Adherence counts the Sessions planned so far: started, or skipped beforehand. The acceptance rate counts the Adjustments you accepted or rejected.',
  ]) {
    expect(trained.getByText(text)).toBeDefined()
  }
  expect(trained.getAllByText('240')).toHaveLength(2)
})

test('says when nothing was planned or decided, and compares with no earlier week', async () => {
  const training = {
    ...week.training,
    lastWeek: null,
    adherence: null,
    adherencePercent: null,
    acceptance: null,
    acceptancePercent: null,
  }
  show({ ...stats, week: { ...week, training }, earlier: [] })
  await screen.findByText(week.range)

  expect(screen.getByText('Nothing planned so far')).toBeDefined()
  expect(screen.getByText('No Adjustments decided')).toBeDefined()
  expect(screen.queryByText(/last week/)).toBeNull()
  expect(screen.queryByText(/%$/)).toBeNull()
  expect(screen.queryByRole('heading', { name: 'Earlier weeks' })).toBeNull()
})

test('lists the earlier weeks', async () => {
  show(stats)
  await screen.findByText(week.range)

  const earlier = section('Earlier weeks')
  expect(earlier.getByRole('heading', { name: 'Week of Mon 14 Dec' })).toBeDefined()
  expect(earlier.getByRole('article').textContent).toBe(
    'Week of Mon 14 DecAdherence: 4 of 8 completed (50%)Acceptance rate: No Adjustments decidedLoad: 1,905',
  )
})

test('says nothing is planned yet when there is no week', async () => {
  show({ logFirst: null, alerts: [], week: null, earlier: [] })

  expect(await screen.findByText('Nothing planned yet.')).toBeDefined()
  for (const heading of ['Where the week hit', 'How much you trained', 'Earlier weeks']) {
    expect(screen.queryByRole('heading', { name: heading })).toBeNull()
  }
})

test('shows why the stats could not be read', async () => {
  mockApi({ 'GET /api/stats': { status: 500, body: { detail: 'Broken.' } } })
  renderApp('/app/stats')

  expect((await screen.findByRole('alert')).textContent).toBe('Broken.')
})
