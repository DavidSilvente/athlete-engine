import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Occurrence } from '@/api/types'
import {
  boxing,
  exchange,
  fewerSets,
  fullBody,
  home,
  lessWeight,
  loggedBoxing,
} from '@/test/fixtures'
import { mockApi, mockLocation } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const api = (occurrence: Occurrence) => `/api/sessions/${occurrence.sessionId}/${occurrence.date}`
const page = (occurrence: Occurrence, step = '') =>
  `/app/sessions/${occurrence.sessionId}/${occurrence.date}${step}`

const show = async (occurrence: Occurrence, step = '', routes = {}) => {
  const calls = mockApi({ [`GET ${api(occurrence)}`]: { body: occurrence }, ...routes })
  renderApp(page(occurrence, step))
  await screen.findByRole('heading', { level: 1 })
  return calls
}
const title = () => screen.getByRole('heading', { level: 1 }).textContent
const click = (name: string | RegExp) => fireEvent.click(screen.getByRole('button', { name }))
const pick = (name: string | RegExp) => fireEvent.click(screen.getByRole('radio', { name }))
const checked = (name: string | RegExp) =>
  (screen.getByRole('radio', { name }) as HTMLInputElement).checked
const rows = (name: string) =>
  within(screen.getByRole('list', { name }))
    .getAllByRole('listitem')
    .map((row) => row.textContent!.replaceAll('\u00a0', ' '))
const skipped = (occurrence: Occurrence): Occurrence => ({
  ...occurrence,
  status: 'skipped',
  canLog: false,
  canSkip: false,
  removeSetChoices: [],
})

// Before

test('before training, says what to do in plain words', async () => {
  await show(fullBody)

  expect(title()).toBe('Full Body')
  expect(screen.getByText('Jueves 17 de diciembre, 17:00 · 75 min')).toBeDefined()
  expect(rows('Lo que toca')).toEqual([
    'Back squat4 series al 80 % de tu máximo',
    'Romanian deadlift3 series guardándote 2 reps',
  ])
  expect(screen.queryByRole('button', { name: 'Guardar' })).toBeNull()
})

test.each([
  [0, '3 series hasta el fallo'],
  [1, '3 series guardándote 1 rep'],
])('%i reps in reserve read "%s"', async (reserve, dose) => {
  await show({
    ...fullBody,
    prescription: [{ name: 'Press', sets: 3, percent: null, reserve }],
  })

  expect(rows('Lo que toca')).toEqual([`Press${dose}`])
})

test('warns with the figure when a zone has taken a lot, and lets the Athlete decide', async () => {
  const signal = { axis: 'LOWER_BODY', recent: 2, previous: 2, sustained: true } as const
  await show({ ...fullBody, accumulation: [signal] })

  expect(screen.getByRole('heading', { name: 'Tus piernas ya llevan lo suyo' })).toBeDefined()
  expect(
    screen.getByText('2 entrenos duros en los 7 días antes de este, y otros 2 en los 7 anteriores.'),
  ).toBeDefined()
  expect(
    screen.getByText('Puedes entrenar igual. Si quieres aflojar, quita una serie.'),
  ).toBeDefined()
  expect(screen.getByRole('img', { name: 'piernas, mucha carga' })).toBeDefined()
})

test('several loaded zones share one warning', async () => {
  await show({
    ...fullBody,
    removeSetChoices: [],
    accumulation: [
      { axis: 'UPPER_BODY_IMPACT', recent: 1, previous: 0, sustained: false },
      { axis: 'SYSTEMIC', recent: 3, previous: 1, sustained: false },
    ],
  })

  expect(screen.getByRole('heading', { name: 'Ya llevas mucho encima' })).toBeDefined()
  expect(
    screen.getByText('Tren superior: 1 entreno duro en los 7 días antes de este.'),
  ).toBeDefined()
  expect(
    screen.getByText('Cuerpo entero: 3 entrenos duros en los 7 días antes de este.'),
  ).toBeDefined()
  expect(screen.getByText('Puedes entrenar igual.')).toBeDefined()
})

test('says how it differs from the week the Athlete wrote', async () => {
  await show({ ...fullBody, reduced: true, eased: true, exchangedFrom: 'Gym · Upper' })

  expect(screen.getByText('En tu semana era Upper. Lo cambiaste.')).toBeDefined()
  expect(screen.getByText('Va más suave que en tu semana, como elegiste.')).toBeDefined()
  expect(screen.getByText('Le has quitado una serie, solo por esta vez.')).toBeDefined()
})

test('a Session to log first is a link, since nothing can be proposed until then', async () => {
  await show({
    ...fullBody,
    missingLogs: [{ sessionId: 'thu-boxing', date: '2026-12-17' }],
  })

  expect(
    screen.getByText('Te falta apuntar un entreno. Hasta entonces no puedo avisarte si este choca.'),
  ).toBeDefined()
  expect(screen.getByRole('link', { name: 'Apuntarlo' }).getAttribute('href')).toBe(
    '/app/sessions/thu-boxing/2026-12-17',
  )
})

test('removes one set of the exercise picked, and goes back to the Session', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = await show(fullBody, '', {
    [`POST ${api(fullBody)}/remove-set`]: {
      body: { ...fullBody, reduced: true, removeSetChoices: [] },
    },
  })

  fireEvent.click(screen.getByRole('link', { name: 'Quitar una serie' }))
  expect(title()).toBe('¿De dónde quitas una serie?')
  expect(checked('Back squat: de 4 series a 3')).toBe(true)
  pick('Romanian deadlift: de 3 series a 2')
  click('Quitar la serie')

  expect(
    await screen.findByText('Le has quitado una serie, solo por esta vez.'),
  ).toBeDefined()
  expect(title()).toBe('Full Body')
  expect(screen.queryByRole('link', { name: 'Quitar una serie' })).toBeNull()
  const sent = calls.find(({ route }) => route.startsWith('POST'))!
  expect(sent.body).toEqual({ exercise: 'opaque-deadlift' })
  expect(sent.headers.get('X-XSRF-TOKEN')).toBe('token-1')
})

test('the screen to remove a set has nothing to offer once one is gone', async () => {
  await show({ ...fullBody, reduced: true, removeSetChoices: [] }, '/remove-set')

  expect(title()).toBe('Full Body')
})

test('skips a Session to come, and the skip can be undone', async () => {
  const calls = await show(fullBody, '', {
    'GET /api/home': { body: home },
    [`POST ${api(fullBody)}/skip`]: { body: skipped(fullBody) },
    [`POST ${api(fullBody)}/undo-skip`]: { body: fullBody },
  })

  click('No lo voy a hacer')

  expect(await screen.findByRole('heading', { name: 'Vale, sin Full Body' })).toBeDefined()
  expect(
    screen.getByText('Tu cuerpo no suma nada por este entreno. En Mi semana saldrá como no hecho.'),
  ).toBeDefined()
  expect(screen.getByRole('link', { name: 'Volver a Hoy' }).getAttribute('href')).toBe('/app/')

  click('Deshacer')

  expect(await screen.findByRole('list', { name: 'Lo que toca' })).toBeDefined()
  expect(calls.filter(({ route }) => route.startsWith('POST')).map(({ route }) => route)).toEqual([
    `POST ${api(fullBody)}/skip`,
    `POST ${api(fullBody)}/undo-skip`,
  ])
})

// After

test('logging takes a tap on what it was and how it felt, and paints the figure', async () => {
  const calls = await show(boxing, '', { [`POST ${api(boxing)}/log`]: { body: loggedBoxing } })

  expect(title()).toBe('¿Qué tal Boxing?')
  expect(screen.getByRole('img', { name: 'sin carga' })).toBeDefined()
  pick('Conditioning')
  pick(/^Duro/)
  expect(
    screen.getByRole('img', {
      name: 'tren superior, algo de carga; piernas, mucha carga; cuerpo entero, mucha carga',
    }),
  ).toBeDefined()
  pick(/^Normal/)
  expect(
    screen.getByRole('img', { name: 'piernas, algo de carga; cuerpo entero, algo de carga' }),
  ).toBeDefined()
  pick(/^A tope/)
  click('5 minutos menos')
  click('5 minutos menos')
  click('5 minutos más')
  expect(screen.getByText('55 min')).toBeDefined()
  click('Guardar')

  expect(await screen.findByText('Conditioning · 60 min, a tope')).toBeDefined()
  expect(calls[1].body).toEqual({ effort: 9, minutes: 55, sessionType: 'Conditioning' })
})

test.each([
  [/^Suave/, 3],
  [/^Normal/, 5],
  [/^Duro/, 7],
  [/^A tope/, 9],
])('%s saves the effort the engine reads', async (word, effort) => {
  const started = { ...fullBody, canLog: true }
  const calls = await show(started, '', {
    [`POST ${api(fullBody)}/log`]: { body: { ...started, status: 'logged', canLog: false } },
  })
  expect(screen.queryByRole('group', { name: '¿Qué has hecho?' })).toBeNull()

  pick(word)
  click('Guardar')

  await waitFor(() => expect(calls[1]?.body).toEqual({ effort, minutes: 75 }))
})

test('saving waits until the Athlete has said what it was and how it felt', async () => {
  const calls = await show(boxing)

  click('Guardar')
  expect((await screen.findByRole('alert')).textContent).toBe(
    'Dime qué has hecho y cómo ha sido.',
  )

  pick('Sparring')
  click('Guardar')
  expect(screen.getByRole('alert').textContent).toBe('Dime cómo ha sido.')
  expect(calls).toHaveLength(1)

  pick(/^Suave/)
  expect(screen.queryByRole('alert')).toBeNull()
})

test('the exercises stay at hand while training', async () => {
  await show({ ...fullBody, canLog: true })

  expect(screen.getByText('Ver los ejercicios')).toBeDefined()
  expect(rows('Lo que toca')[0]).toBe('Back squat4 series al 80 % de tu máximo')
})

test('logging can define a Session type that is not listed', async () => {
  const calls = await show(boxing, '', { [`POST ${api(boxing)}/log`]: { body: loggedBoxing } })

  click('Es otra cosa')
  const change = (label: string, value: string) =>
    fireEvent.change(screen.getByLabelText(label), { target: { value } })
  click('Guardar entreno')
  expect(screen.getByRole('alert').textContent).toBe('Ponle nombre y dime cuánto te exige.')
  expect(screen.queryByLabelText('Deporte')).toBeNull()
  change('Nombre', 'Manoplas')
  pick('Tren superior y golpes: mucho')
  pick('Piernas: medio')
  pick('Cuerpo entero: poco')
  click('Guardar entreno')
  expect(checked('Manoplas')).toBe(true)
  pick(/^Duro/)
  expect(
    screen.getByRole('img', { name: 'tren superior, mucha carga; piernas, algo de carga' }),
  ).toBeDefined()
  click('Guardar')

  await waitFor(() =>
    expect(calls[1]?.body).toEqual({
      effort: 7,
      minutes: 60,
      newSessionType: {
        name: 'Manoplas',
        systemic: 'LOW',
        lowerBody: 'MEDIUM',
        upperBodyImpact: 'HIGH',
      },
    }),
  )
})

test('a log the server refuses says so and keeps what was entered', async () => {
  await show(boxing, '', { [`POST ${api(boxing)}/log`]: { status: 400, body: { detail: 'No.' } } })

  pick('Sparring')
  pick(/^Duro/)
  click('5 minutos más')
  click('Guardar')

  expect((await screen.findByRole('alert')).textContent).toBe(
    'No se ha podido guardar. Revisa lo que has puesto.',
  )
  expect(checked('Sparring')).toBe(true)
  expect(checked(/^Duro/)).toBe(true)
  expect(screen.getByText('65 min')).toBeDefined()
})

test('a log made meanwhile on another device shows instead of the form', async () => {
  await show(boxing, '', {
    [`GET ${api(boxing)}`]: [{ body: boxing }, { body: loggedBoxing }],
    [`POST ${api(boxing)}/log`]: { status: 409, body: { detail: 'already logged' } },
  })

  pick('Sparring')
  pick(/^Duro/)
  click('Guardar')

  expect(await screen.findByText('Conditioning · 60 min, a tope')).toBeDefined()
  expect(screen.getByRole('alert').textContent).toBe(
    'Esto ha cambiado mientras lo mirabas. Ya lo tienes al día.',
  )
})

test('a started Session can be left as not done', async () => {
  const calls = await show(boxing, '', { [`POST ${api(boxing)}/skip`]: { body: skipped(boxing) } })

  click('No lo he hecho')

  expect(await screen.findByRole('heading', { name: 'Vale, sin Boxing' })).toBeDefined()
  expect(calls[1].route).toBe(`POST ${api(boxing)}/skip`)
})

// Result

test.each([
  ['Conditioning', 8, 'Te has cargado las piernas'],
  ['Sparring', 7, 'Te has cargado el tren superior'],
  ['Technique', 5, 'Un entreno sin mucha carga'],
])('%s at effort %i: "%s"', async (sessionType, effort, heading) => {
  await show({ ...loggedBoxing, log: { effort, minutes: 60, sessionType } })

  expect(title()).toBe(heading)
  expect(screen.getByRole('img', { name: /^Por delante: / })).toBeDefined()
  expect(screen.getByRole('img', { name: /^Por detrás: / })).toBeDefined()
  expect(screen.getByRole('link', { name: 'Corregir' }).getAttribute('href')).toBe(
    page(boxing, '/correct'),
  )
})

test('a Session hard only on the whole body says so', async () => {
  const demand = { upperBodyImpact: 'LOW', lowerBody: 'LOW', systemic: 'HIGH' } as const
  await show({
    ...fullBody,
    status: 'logged',
    demand,
    log: { effort: 7, minutes: 75, sessionType: null },
  })

  expect(title()).toBe('Te has cargado todo el cuerpo')
  expect(screen.getByText('Full Body · 75 min, duro')).toBeDefined()
})

// Choosing

const choosing: Occurrence = {
  ...loggedBoxing,
  adjustments: { forThis: [], other: [exchange, lessWeight] },
}

test('after logging, offers every way out and shows what each leaves', async () => {
  await show(choosing)

  expect(screen.getByRole('heading', { name: 'Vienen otra vez piernas' })).toBeDefined()
  expect(screen.getByRole('group', { name: '¿Qué hacemos con Full Body?' })).toBeDefined()
  expect(checked(/^Cambiarlo por el del sábado/)).toBe(true)
  expect(rows('Así queda')).toEqual([
    'Jueves, 17:00Full Body Upper',
    'Sábado, 10:00Upper Full Body',
  ])

  pick(/^Hacerlo con menos peso/)

  expect(rows('Así queda')).toEqual([
    'Back squatde tu máximo75 % 67,5 %',
    'Romanian deadliftreps que te guardas2 4',
  ])
  expect(screen.getByRole('button', { name: 'Hacerlo con menos peso' })).toBeDefined()
})

test('fewer sets show only the exercises that change', async () => {
  await show({ ...fullBody, adjustments: { forThis: [fewerSets], other: [lessWeight] } })

  expect(checked(/^Hacer menos series/)).toBe(true)
  expect(rows('Así queda')).toEqual(['Back squatseries4 3'])
})

test('accepting sends the key, then asks only about what is left', async () => {
  const calls = await show(choosing, '', {
    [`POST ${api(boxing)}/adjustments/accept`]: [
      { body: { ...choosing, adjustments: { forThis: [], other: [lessWeight] } } },
      { body: loggedBoxing },
    ],
  })

  click('Hacer el cambio')

  expect(
    await screen.findByRole('heading', { name: 'Tu cuerpo entero viene cargado' }),
  ).toBeDefined()
  expect(screen.queryByRole('radio', { name: /^Cambiarlo/ })).toBeNull()
  click('Hacerlo con menos peso')

  await waitFor(() => expect(screen.queryByRole('group')).toBeNull())
  expect(calls.slice(1).map(({ body }) => body)).toEqual([
    { key: exchange.key },
    { key: lessWeight.key },
  ])
})

test('leaving it as it is turns down everything proposed for that Session, fallbacks too', async () => {
  const left = (...other: Occurrence['adjustments']['other']) => ({
    body: { ...loggedBoxing, adjustments: { forThis: [], other } },
  })
  const calls = await show(choosing, '', {
    // Turning down the exchange makes its rule fall back to fewer sets.
    [`POST ${api(boxing)}/adjustments/reject`]: [left(fewerSets, lessWeight), left(lessWeight), left()],
  })

  pick(/^Dejarlo como está/)
  pick('Me encuentro bien')
  fireEvent.change(screen.getByLabelText('Con tus palabras'), { target: { value: ' He dormido ' } })
  click('Dejarlo como está')

  await waitFor(() => expect(screen.queryByRole('group')).toBeNull())
  const reason = 'Me encuentro bien: He dormido'
  expect(calls.slice(1).map(({ body }) => body)).toEqual([
    { key: exchange.key, reason },
    { key: fewerSets.key, reason },
    { key: lessWeight.key, reason },
  ])
})

test('leaving it without a reason sends none', async () => {
  const calls = await show(
    { ...loggedBoxing, adjustments: { forThis: [], other: [lessWeight] } },
    '',
    { [`POST ${api(boxing)}/adjustments/reject`]: { body: loggedBoxing } },
  )

  pick(/^Dejarlo como está/)
  click('Dejarlo como está')

  await waitFor(() => expect(calls[1]?.body).toEqual({ key: lessWeight.key }))
})

test('a proposal that no longer stands says so and refreshes', async () => {
  await show(choosing, '', {
    [`GET ${api(boxing)}`]: [{ body: choosing }, { body: loggedBoxing }],
    [`POST ${api(boxing)}/adjustments/accept`]: { status: 409, body: { detail: 'no longer' } },
  })

  click('Hacer el cambio')

  await waitFor(() => expect(screen.queryByRole('group')).toBeNull())
  expect(screen.getByRole('alert').textContent).toBe(
    'Esto ha cambiado mientras lo mirabas. Ya lo tienes al día.',
  )
})

test('the Session itself also offers its change, but not that of others', async () => {
  await show({ ...fullBody, adjustments: { forThis: [exchange], other: [] } })
  expect(screen.getByRole('group', { name: '¿Qué hacemos con Full Body?' })).toBeDefined()
})

test('a Session to come does not ask about another one', async () => {
  const friday = { ...fullBody, sessionId: 'sat-upper', date: '2026-12-19', title: 'Gym · Upper' }
  await show({ ...friday, adjustments: { forThis: [], other: [lessWeight] } })

  expect(screen.queryByRole('group')).toBeNull()
})

test('an old log does not ask about what is coming now', async () => {
  await show({ ...choosing, date: '2026-12-14' })

  expect(screen.queryByRole('group')).toBeNull()
})

// Correct

test('correcting starts from what was logged and saves the changes', async () => {
  const calls = await show(loggedBoxing, '/correct', {
    [`POST ${api(boxing)}/correct`]: {
      body: { ...loggedBoxing, log: { effort: 5, minutes: 65, sessionType: 'Technique' } },
    },
  })

  expect(title()).toBe('Corregir Boxing')
  expect(checked('Conditioning')).toBe(true)
  expect(checked(/^A tope/)).toBe(true)
  pick('Technique')
  pick(/^Normal/)
  click('5 minutos más')
  click('Guardar cambios')

  expect(await screen.findByText('Technique · 65 min, normal')).toBeDefined()
  expect(calls[1].body).toEqual({ effort: 5, minutes: 65, sessionType: 'Technique' })
})

test('correcting only the minutes keeps the effort that was logged', async () => {
  const calls = await show(loggedBoxing, '/correct', {
    [`POST ${api(boxing)}/correct`]: { body: loggedBoxing },
  })

  click('5 minutos más')
  click('Guardar cambios')

  await waitFor(() =>
    expect(calls[1]?.body).toEqual({ effort: 8, minutes: 65, sessionType: 'Conditioning' }),
  )
})

test('a logged Session can turn out not to have happened', async () => {
  const calls = await show(loggedBoxing, '/correct', {
    [`POST ${api(boxing)}/not-done`]: { body: skipped(boxing) },
  })

  click('En realidad no lo hice')

  expect(await screen.findByRole('heading', { name: 'Vale, sin Boxing' })).toBeDefined()
  expect(calls[1].route).toBe(`POST ${api(boxing)}/not-done`)
})

test('there is nothing to correct before logging', async () => {
  await show(boxing, '/correct')

  expect(title()).toBe('¿Qué tal Boxing?')
})

// All of them

test('an unknown Session says so and leads back', async () => {
  const unknown = { ...boxing, date: '2026-12-18' }
  await show(unknown, '', { [`GET ${api(unknown)}`]: { status: 404, body: { detail: 'no' } } })

  expect(title()).toBe('No encuentro ese entreno')
  expect(screen.getByRole('link', { name: 'Volver' }).getAttribute('href')).toBe('/app/')
})

test('Hoy is read again after a write', async () => {
  const calls = mockApi({
    'GET /api/home': { body: home },
    [`GET ${api(boxing)}`]: { body: boxing },
    [`POST ${api(boxing)}/skip`]: { body: skipped(boxing) },
  })
  renderApp()
  fireEvent.click(await screen.findByRole('link', { name: 'Contar cómo ha ido' }))
  fireEvent.click(await screen.findByRole('button', { name: 'No lo he hecho' }))
  fireEvent.click(await screen.findByRole('link', { name: 'Volver a Hoy' }))

  await screen.findByText('Así llega tu cuerpo a hoy')
  await waitFor(() =>
    expect(calls.filter(({ route }) => route === 'GET /api/home').length).toBeGreaterThan(1),
  )
})

test.each([401, 403])('a write answered %i sends the Athlete to sign in', async (status) => {
  const assign = mockLocation()
  await show(boxing, '', { [`POST ${api(boxing)}/skip`]: { status } })

  click('No lo he hecho')

  await waitFor(() => expect(assign).toHaveBeenCalledWith('/login'))
})
