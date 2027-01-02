import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { UnplannedOptions, UnplannedSession } from '@/api/unplanned'
import { fullBody, fullBodyFact, home, lessWeight } from '@/test/fixtures'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const path = '/api/sessions/unplanned'
const sparringDemand = { upperBodyImpact: 'HIGH', lowerBody: 'MEDIUM', systemic: 'HIGH' } as const
const options: UnplannedOptions = {
  date: '2026-12-17',
  time: '09:45',
  sessionTypes: [
    {
      value: 'Boxing:Sparring',
      label: 'Boxing · Sparring',
      discipline: 'Boxing',
      name: 'Sparring',
      demand: sparringDemand,
    },
    {
      value: 'Gym:Upper',
      label: 'Gym · Upper',
      discipline: 'Gym',
      name: 'Upper',
      demand: { upperBodyImpact: 'HIGH', lowerBody: 'LOW', systemic: 'MEDIUM' },
    },
  ],
  disciplines: ['Boxing', 'Gym'],
}
const match: UnplannedSession = {
  date: '2026-12-17',
  time: '08:00',
  minutes: 90,
  effort: 8,
  sessionType: 'Football:Match',
  title: 'Football · Match',
  demand: { upperBodyImpact: 'LOW', lowerBody: 'HIGH', systemic: 'MEDIUM' },
}
const sparring: UnplannedSession = {
  ...match,
  sessionType: 'Boxing:Sparring',
  title: 'Boxing · Sparring',
  demand: sparringDemand,
}
const matchPath = `${path}/2026-12-17/08:00`
const quiet = { ...home, missing: [] }

const open = async (step = '', routes = {}) => {
  const calls = mockApi({
    'GET /api/home': { body: quiet },
    [`GET ${path}`]: { body: options },
    ...routes,
  })
  renderApp(`/app/sessions/unplanned${step}`)
  await screen.findByRole('heading', { level: 1 })
  return calls
}
const sent = (calls: ReturnType<typeof mockApi>) =>
  calls.filter(({ route }) => route.startsWith('POST'))
const title = () => screen.getByRole('heading', { level: 1 }).textContent
const field = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const fill = (label: string, value: string) => fireEvent.change(field(label), { target: { value } })
const pick = (name: string | RegExp) => fireEvent.click(screen.getByRole('radio', { name }))
const checked = (name: string | RegExp) =>
  (screen.getByRole('radio', { name }) as HTMLInputElement).checked
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }))

// Logging

test('offers the Session types by Discipline and starts now', async () => {
  await open()
  await screen.findByRole('button', { name: 'Guardar' })

  expect(title()).toBe('¿Qué has entrenado?')
  const gym = within(screen.getByRole('group', { name: 'Gym' }))
  expect(gym.getAllByRole('radio')).toHaveLength(1)
  expect(gym.getByRole('radio', { name: 'Gym · Upper' })).toBeDefined()
  expect(field('Día').value).toBe('2026-12-17')
  expect(field('Hora de inicio').value).toBe('09:45')
  expect(screen.getByText('60 min')).toBeDefined()
})

test('logs it with taps, paints the figure and shows what it did', async () => {
  const calls = await open('', {
    [`POST ${path}`]: { body: options },
    [`GET ${matchPath}`]: { body: { ...sparring, effort: 7, minutes: 65 } },
  })
  await screen.findByRole('button', { name: 'Guardar' })

  pick('Boxing · Sparring')
  pick(/^Duro/)
  expect(
    screen.getByRole('img', {
      name: 'tren superior, mucha carga; piernas, algo de carga; cuerpo entero, mucha carga',
    }),
  ).toBeDefined()
  fill('Hora de inicio', '08:00')
  click('5 minutos más')
  click('Guardar')

  expect(
    await screen.findByRole('heading', { level: 1, name: 'Te has cargado el tren superior' }),
  ).toBeDefined()
  expect(screen.getByText('Sparring · 65 min, duro')).toBeDefined()
  expect(sent(calls)[0].body).toEqual({
    date: '2026-12-17',
    time: '08:00',
    effort: 7,
    minutes: 65,
    sessionType: 'Boxing:Sparring',
  })
})

test('saving waits for what it was, how it felt and when', async () => {
  const calls = await open()
  await screen.findByRole('button', { name: 'Guardar' })
  const alert = () => screen.getByRole('alert').textContent

  click('Guardar')
  expect(alert()).toBe('Dime qué has hecho y cómo ha sido.')
  pick('Gym · Upper')
  expect(alert()).toBe('Dime cómo ha sido.')
  pick(/^Suave/)
  fill('Hora de inicio', '')
  expect(alert()).toBe('Dime cuándo ha sido.')
  expect(sent(calls)).toHaveLength(0)
})

test('a Session that is not listed is named and painted once, and comes back picked', async () => {
  const calls = await open('', { [`POST ${path}`]: { body: options } })
  await screen.findByRole('button', { name: 'Guardar' })

  click('Es otra cosa')
  const dialog = within(screen.getByRole('dialog', { name: '¿Qué entreno es?' }))
  fireEvent.click(dialog.getByRole('button', { name: 'Guardar entreno' }))
  expect(dialog.getByRole('alert').textContent).toBe(
    'Ponle nombre y deporte, y dime cuánto te exige.',
  )
  fill('Nombre', ' Partido ')
  fill('Deporte', 'Pádel')
  pick('Tren superior y golpes: medio')
  pick('Piernas: mucho')
  pick('Cuerpo entero: poco')
  expect(
    dialog.getByRole('img', { name: 'tren superior, algo de carga; piernas, mucha carga' }),
  ).toBeDefined()
  fireEvent.click(dialog.getByRole('button', { name: 'Guardar entreno' }))

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(checked('Pádel · Partido')).toBe(true)
  pick(/^Normal/)
  click('Guardar')

  await waitFor(() => expect(sent(calls)).toHaveLength(1))
  expect(sent(calls)[0].body).toEqual({
    date: '2026-12-17',
    time: '09:45',
    effort: 5,
    minutes: 60,
    newSessionType: {
      discipline: 'Pádel',
      name: 'Partido',
      upperBodyImpact: 'MEDIUM',
      lowerBody: 'HIGH',
      systemic: 'LOW',
    },
  })
})

test('a Session that is already listed is not defined again', async () => {
  await open()
  await screen.findByRole('button', { name: 'Guardar' })

  click('Es otra cosa')
  fill('Nombre', 'sparring')
  fill('Deporte', 'boxing')
  pick('Tren superior y golpes: medio')
  pick('Piernas: mucho')
  pick('Cuerpo entero: poco')
  click('Guardar entreno')

  expect(screen.getByRole('alert').textContent).toBe('Ese entreno ya está en la lista.')
})

test('a Discipline typed another way is the one already there', async () => {
  await open()
  await screen.findByRole('button', { name: 'Guardar' })

  click('Es otra cosa')
  fill('Nombre', 'Manoplas')
  fill('Deporte', 'boxing')
  pick('Tren superior y golpes: mucho')
  pick('Piernas: medio')
  click('Guardar entreno')
  expect(screen.getByRole('alert').textContent).toBe('Dime cuánto te exige, zona por zona.')
  pick('Cuerpo entero: poco')
  click('Guardar entreno')

  const boxing = within(screen.getByRole('group', { name: 'Boxing' }))
  expect(boxing.getByRole('radio', { name: 'Boxing · Manoplas' })).toBeDefined()
})

test('leaving the new Session keeps what the form had', async () => {
  await open()
  await screen.findByRole('button', { name: 'Guardar' })
  pick('Gym · Upper')
  pick(/^Duro/)

  click('Es otra cosa')
  click('Volver')

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(checked('Gym · Upper')).toBe(true)
  expect(checked(/^Duro/)).toBe(true)
})

test.each([
  [409, 'Ese entreno todavía no ha empezado.'],
  [400, 'No se ha podido guardar. Quizá ya apuntaste otro entreno a esa hora.'],
])('a %i says why in words and keeps what was entered', async (status, text) => {
  await open('', { [`POST ${path}`]: { status, body: { detail: 'English' } } })
  await screen.findByRole('button', { name: 'Guardar' })

  pick('Gym · Upper')
  pick(/^Duro/)
  fill('Día', '2026-12-16')
  click('Guardar')

  expect((await screen.findByRole('alert')).textContent).toBe(text)
  expect(checked('Gym · Upper')).toBe(true)
  expect(field('Día').value).toBe('2026-12-16')
})

// One of them

const one = '/2026-12-17/08:00'
const shown = { [`GET ${matchPath}`]: { body: match } }

test('a clash it causes is decided right there', async () => {
  const target = { ...fullBody, adjustments: { forThis: [lessWeight], other: [] } }
  const calls = await open(one, {
    ...shown,
    'GET /api/home': [{ body: { ...quiet, pending: [fullBodyFact] } }, { body: quiet }],
    'GET /api/sessions/thu-full-body/2026-12-17': { body: target },
    'POST /api/sessions/thu-full-body/2026-12-17/adjustments/accept': { body: fullBody },
  })

  expect(await screen.findByRole('group', { name: '¿Qué hacemos con Full Body?' })).toBeDefined()
  expect(title()).toBe('Te has cargado las piernas')
  click('Hacerlo con menos peso')

  await waitFor(() => expect(screen.queryByRole('group')).toBeNull())
  expect(sent(calls)[0].body).toEqual({ key: lessWeight.key })
})

test('correcting it may also change what it was and when', async () => {
  const calls = await open(`${one}/correct`, {
    ...shown,
    [`POST ${matchPath}/correct`]: { body: { ...sparring, time: '07:30', effort: 5 } },
  })
  await screen.findByRole('button', { name: 'Guardar cambios' })

  expect(title()).toBe('Corregir Match')
  expect(checked(/^A tope/)).toBe(true)
  expect(screen.getByText('90 min')).toBeDefined()
  pick('Boxing · Sparring')
  pick(/^Normal/)
  fill('Hora de inicio', '07:30')
  click('Guardar cambios')

  expect(await screen.findByText('Sparring · 90 min, normal')).toBeDefined()
  expect(sent(calls)[0].body).toEqual({
    date: '2026-12-17',
    time: '07:30',
    effort: 5,
    minutes: 90,
    sessionType: 'Boxing:Sparring',
  })
})

test('correcting only the minutes keeps the effort and the Session type', async () => {
  const football = {
    value: 'Football:Match',
    label: 'Football · Match',
    discipline: 'Football',
    name: 'Match',
    demand: match.demand!,
  }
  const calls = await open(`${one}/correct`, {
    ...shown,
    [`GET ${path}`]: { body: { ...options, sessionTypes: [football] } },
    [`POST ${matchPath}/correct`]: { body: match },
  })
  await screen.findByRole('button', { name: 'Guardar cambios' })

  click('5 minutos menos')
  click('Guardar cambios')

  await waitFor(() =>
    expect(sent(calls)[0]?.body).toEqual({
      date: '2026-12-17',
      time: '08:00',
      effort: 8,
      minutes: 85,
      sessionType: 'Football:Match',
    }),
  )
})

test('one that did not happen is removed, and can be brought back', async () => {
  const calls = await open(`${one}/correct`, {
    ...shown,
    [`POST ${matchPath}/remove`]: { body: match },
    [`POST ${path}`]: { body: options },
  })
  await screen.findByRole('button', { name: 'Guardar cambios' })

  click('En realidad no lo hice')

  expect(await screen.findByRole('heading', { name: 'Vale, sin Match' })).toBeDefined()
  expect(screen.getByText('Lo he borrado: tu cuerpo no suma nada por este entreno.')).toBeDefined()

  click('Deshacer')

  expect(await screen.findByText('Match · 90 min, a tope')).toBeDefined()
  expect(sent(calls)[1]).toMatchObject({
    route: `POST ${path}`,
    body: {
      date: '2026-12-17',
      time: '08:00',
      effort: 8,
      minutes: 90,
      sessionType: 'Football:Match',
    },
  })
})

test('the body without it is never the one from before removing it', async () => {
  const loaded = {
    ...quiet,
    recent: [{ axis: 'LOWER_BODY', level: 'hard', session: null }],
  }
  await open(one, {
    ...shown,
    'GET /api/home': [{ body: loaded }, { body: { ...quiet, recent: [] } }],
    [`POST ${matchPath}/remove`]: { body: match },
  })
  fireEvent.click(await screen.findByRole('link', { name: 'Corregir' }))
  fireEvent.click(await screen.findByRole('button', { name: 'En realidad no lo hice' }))

  await screen.findByRole('heading', { name: 'Vale, sin Match' })
  expect(screen.queryByRole('img', { name: 'piernas, mucha carga' })).toBeNull()
  expect(await screen.findByRole('img', { name: 'sin carga' })).toBeDefined()
})

test('one that is not there says so', async () => {
  await open(one, { [`GET ${matchPath}`]: { status: 404, body: { detail: 'No' } } })

  expect(await screen.findByRole('heading', { name: 'No encuentro ese entreno' })).toBeDefined()
})
