import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { QueryClient } from '@tanstack/react-query'
import { afterEach, expect, test, vi } from 'vitest'
import type { Editor, ExerciseFields } from '@/api/plan'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const row = (name: string, changes: Partial<ExerciseFields> = {}): ExerciseFields => ({
  name,
  region: 'LOWER_BODY',
  sets: '4',
  intensityKind: 'PERCENT',
  intensity: '80.0',
  ...changes,
})

const week: Editor = {
  base: '2026-12-14T00:00:00',
  sessions: [
    { id: 'thu-full-body', day: 'THURSDAY', time: '17:00', title: 'Gym · Full Body' },
    { id: 'thu-boxing', day: 'THURSDAY', time: '09:00', title: 'Boxing' },
    { id: 'fri-boxing', day: 'FRIDAY', time: '09:00', title: 'Boxing' },
  ],
  choices: [
    { value: 'fixed:Boxing', discipline: 'Boxing', name: null },
    { value: 'type:6:Boxing:Sparring', discipline: 'Boxing', name: 'Sparring' },
    { value: 'type:3:Gym:Full Body', discipline: 'Gym', name: 'Full Body' },
  ],
  form: { session: '', choice: '', day: '', time: '', minutes: '', exercises: [] },
}

const gym: Editor = {
  ...week,
  form: {
    session: 'thu-full-body',
    choice: 'type:3:Gym:Full Body',
    day: 'THURSDAY',
    time: '17:00',
    minutes: '75',
    exercises: [
      row('Back squat'),
      row('Romanian deadlift', { sets: '3', intensityKind: 'RIR', intensity: '2' }),
      row('Bench press', { region: 'UPPER_BODY', sets: '1', intensity: '67.5' }),
    ],
  },
}

const EDIT = '/api/plan/edit'
const GYM = `GET ${EDIT}?session=thu-full-body`
const gymPage = '/app/plan/edit?session=thu-full-body'

afterEach(() => void vi.restoreAllMocks())

const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label)
const fill = (label: string, value: string) =>
  fireEvent.change(field(label), { target: { value } })
const pick = (name: string) => fireEvent.click(screen.getByRole('radio', { name }))
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const exercises = () =>
  within(screen.getByRole('group', { name: 'Ejercicios' }))
    .getAllByText(/^\d+ series?$/, { selector: 'summary *' })
    .map((sets) => sets.closest('summary')!)
const openExercise = (name: string) =>
  fireEvent.click(exercises().find((summary) => summary.textContent!.includes(name))!)
const weekShown = () => screen.findByRole('heading', { level: 1, name: 'Tu semana tipo' })
const formShown = () => screen.findByRole('button', { name: /^Guardar/ })
const alert = async () => (await screen.findByRole('alert')).textContent

const openGym = async (replies: Parameters<typeof mockApi>[0] = {}) => {
  const calls = mockApi({ [GYM]: { body: gym }, [`GET ${EDIT}`]: { body: week }, ...replies })
  renderApp(gymPage)
  await formShown()
  return calls
}
const openNew = async (replies: Parameters<typeof mockApi>[0] = {}) => {
  const calls = mockApi({ [`GET ${EDIT}`]: { body: week }, ...replies })
  renderApp('/app/plan/edit?day=MONDAY')
  await formShown()
  return calls
}
const sent = (calls: Awaited<ReturnType<typeof openGym>>) =>
  calls.filter(({ route }) => route.startsWith('POST'))

test('shows the recurring week, each day with its Sessions by time', async () => {
  mockApi({ [`GET ${EDIT}`]: { body: week } })
  renderApp('/app/plan/edit')

  await weekShown()
  expect(
    screen.getByText(
      'Se repite cada semana. Si cambias algo, vale desde ahora; lo que ya hiciste no se toca.',
    ),
  ).toBeDefined()
  const days = within(await screen.findByRole('list', { name: 'Tu semana tipo' }))
  const rows = days.getAllByRole('listitem')
  expect(rows).toHaveLength(7)
  expect(rows[0].textContent).toContain('Descanso')
  const thursday = within(rows[3]).getAllByRole('link')
  expect(thursday.map((link) => [link.textContent, link.getAttribute('href')])).toEqual([
    ['Boxing 9:00', '/app/plan/edit?session=thu-boxing'],
    ['Full Body 17:00', '/app/plan/edit?session=thu-full-body'],
    ['+', '/app/plan/edit?day=THURSDAY'],
  ])
  expect(within(rows[3]).getByRole('link', { name: 'Añadir entreno el jueves' })).toBeDefined()
  expect(screen.getByRole('link', { name: 'Volver a Mi semana' }).getAttribute('href')).toBe(
    '/app/stats',
  )
  expect(screen.getByRole('navigation', { name: 'Principal' })).toBeDefined()
})

test('opens a stored Session with its exercises closed but the first', async () => {
  await openGym()

  expect(screen.getByRole('heading', { level: 1, name: 'Full Body' })).toBeDefined()
  expect(
    screen.getByRole('link', { name: 'Volver a Tu semana tipo' }).getAttribute('href'),
  ).toBe('/app/plan/edit')
  expect(field('Día').value).toBe('THURSDAY')
  expect(within(field('Día')).getByRole('option', { name: 'Jueves' })).toBeDefined()
  expect(field('Hora').value).toBe('17:00')
  expect(field('Duración en minutos').value).toBe('75')
  expect(exercises().map((summary) => summary.textContent)).toEqual([
    'Back squat 4 series',
    'Romanian deadlift 3 series',
    'Bench press 1 serie',
  ])
  const opened = () => exercises().map((summary) => summary.closest('details')!.open)
  expect(opened()).toEqual([true, false, false])
  expect(field('Nombre del ejercicio').value).toBe('Back squat')
  expect(screen.getByRole<HTMLInputElement>('radio', { name: 'Piernas' }).checked).toBe(true)
  expect(field('Porcentaje de tu máximo').value).toBe('80')

  openExercise('Bench press')
  expect(opened()).toEqual([false, false, true])
  expect(field('Porcentaje de tu máximo').value).toBe('67,5')
  openExercise('Romanian deadlift')
  expect(field('Repeticiones que te guardas').value).toBe('2')
  openExercise('Romanian deadlift')
  expect(opened()).toEqual([false, false, false])
  expect(screen.queryByRole('navigation', { name: 'Principal' })).toBeNull()
})

test('saves what was entered and shows the week', async () => {
  const invalidate = vi.spyOn(QueryClient.prototype, 'invalidateQueries')
  const calls = await openGym({ [`POST ${EDIT}`]: { body: week } })

  fill('Día', 'FRIDAY')
  fill('Hora', '18:30')
  fill('Duración en minutos', ' 80 ')
  fill('Nombre del ejercicio', 'Front squat')
  click('Una serie más')
  expect(exercises()[0].textContent).toBe('Front squat 5 series')
  fill('Porcentaje de tu máximo', '72,5')
  openExercise('Romanian deadlift')
  click('Quitar ejercicio')
  openExercise('Bench press')
  click('Una serie menos')
  expect(exercises()[1].textContent).toBe('Bench press 1 serie')
  pick('Reps que me guardo')
  expect(field('Repeticiones que te guardas').value).toBe('')
  fill('Repeticiones que te guardas', '3')
  click('Guardar cambios')

  await weekShown()
  expect(sent(calls)).toHaveLength(1)
  expect(sent(calls)[0].route).toBe(`POST ${EDIT}`)
  expect(sent(calls)[0].body).toEqual({
    base: '2026-12-14T00:00:00',
    session: 'thu-full-body',
    choice: 'type:3:Gym:Full Body',
    day: 'FRIDAY',
    time: '18:30',
    minutes: '80',
    exercises: [
      row('Front squat', { sets: '5', intensity: '72.5' }),
      row('Bench press', {
        region: 'UPPER_BODY',
        sets: '1',
        intensityKind: 'RIR',
        intensity: '3',
      }),
    ],
  })
  expect(invalidate.mock.calls.map(([filter]) => filter?.queryKey?.[0])).toEqual([
    'plan',
    'home',
    'occurrence',
    'stats',
  ])
})

test('adds a Session at a set time, which has no exercises', async () => {
  const calls = await openNew({ [`POST ${EDIT}`]: { body: week } })

  expect(screen.getByRole('heading', { level: 1, name: 'Añadir un entreno' })).toBeDefined()
  expect(field('Día').value).toBe('MONDAY')
  expect(screen.queryByRole('group', { name: 'Ejercicios' })).toBeNull()
  expect(screen.queryByRole('button', { name: /Quitar/ })).toBeNull()
  click('Guardar')
  expect(await alert()).toBe('Dime qué entreno es.')
  pick('Boxing a hora fija')
  expect(screen.queryByRole('group', { name: 'Ejercicios' })).toBeNull()
  expect(await alert()).toBe('Pon la hora a la que empieza.')
  fill('Hora', '09:00')
  expect(await alert()).toBe('Pon cuántos minutos dura, sin decimales.')
  fill('Duración en minutos', '60')
  expect(screen.queryByRole('alert')).toBeNull()
  click('Guardar')

  await weekShown()
  expect(sent(calls)[0].body).toEqual({
    base: '2026-12-14T00:00:00',
    session: '',
    choice: 'fixed:Boxing',
    day: 'MONDAY',
    time: '09:00',
    minutes: '60',
    exercises: [],
  })
})

test('adds a Session with exercises, saying what each one lacks', async () => {
  const calls = await openNew({ [`POST ${EDIT}`]: { body: week } })
  pick('Gym · Full Body')
  fill('Hora', '17:00')
  fill('Duración en minutos', '60')
  click('Guardar')
  expect(await alert()).toBe('Añade al menos un ejercicio.')

  click('Añadir ejercicio')
  expect(exercises().map((summary) => summary.textContent)).toEqual(['Ejercicio 1 3 series'])
  expect(await alert()).toBe('Ponle nombre al ejercicio 1.')
  fill('Nombre del ejercicio', 'Lunge')
  expect(await alert()).toBe('Dime qué trabaja Lunge: tren superior o piernas.')
  pick('Piernas')
  expect(await alert()).toBe('Dime cómo eliges el peso de Lunge.')
  pick('% de mi máximo')
  expect(await alert()).toBe('Pon el porcentaje de Lunge, de 1 a 100.')
  fill('Porcentaje de tu máximo', '120')
  expect(await alert()).toBe('Pon el porcentaje de Lunge, de 1 a 100.')
  pick('Reps que me guardo')
  fill('Repeticiones que te guardas', '1,5')
  expect(await alert()).toBe('Pon cuántas repeticiones te guardas en Lunge, sin decimales.')
  fill('Repeticiones que te guardas', '0')
  expect(screen.queryByRole('alert')).toBeNull()

  click('Guardar')
  await weekShown()
  expect(sent(calls)[0].body).toMatchObject({
    session: '',
    choice: 'type:3:Gym:Full Body',
    exercises: [row('Lunge', { sets: '3', intensityKind: 'RIR', intensity: '0' })],
  })
})

test('opens the exercise something is missing from', async () => {
  await openGym()
  fill('Nombre del ejercicio', ' ')
  openExercise('Bench press')
  click('Guardar cambios')

  expect(await alert()).toBe('Ponle nombre al ejercicio 1.')
  expect(field('Nombre del ejercicio').value).toBe(' ')
})

test('a Session can become another one, keeping its exercises if it goes back', async () => {
  await openGym()

  pick('Boxing a hora fija')
  expect(screen.getByRole('heading', { level: 1, name: 'Boxing' })).toBeDefined()
  expect(screen.queryByRole('group', { name: 'Ejercicios' })).toBeNull()
  pick('Gym · Full Body')
  expect(screen.getByRole('heading', { level: 1, name: 'Full Body' })).toBeDefined()
  expect(exercises()).toHaveLength(3)
})

test('removes the Session from the week against the displayed version', async () => {
  const calls = await openGym({ [`POST ${EDIT}/remove`]: { body: week } })
  click('Quitar este entreno de la semana')

  await weekShown()
  expect(sent(calls)).toHaveLength(1)
  expect(sent(calls)[0].route).toBe(`POST ${EDIT}/remove`)
  expect(sent(calls)[0].body).toEqual({ base: '2026-12-14T00:00:00', session: 'thu-full-body' })
})

test('keeps everything entered when the save is refused as invalid', async () => {
  await openGym({ [`POST ${EDIT}`]: { status: 400, body: { detail: 'Name each exercise' } } })
  fill('Duración en minutos', '43')
  click('Guardar cambios')

  expect(await alert()).toBe('No se ha podido guardar. Revisa lo que has puesto.')
  expect(field('Duración en minutos').value).toBe('43')
  expect(screen.queryByRole('link', { name: /Cargar/ })).toBeNull()
})

const stale = { status: 409, body: { detail: 'The Plan has changed. Reload it before saving.' } }

test('after a stale edit keeps the draft and offers to load the current Session', async () => {
  await openGym({
    [GYM]: [
      { body: gym },
      { body: { ...gym, base: '2026-12-17T10:30:00', form: { ...gym.form, minutes: '44' } } },
    ],
    [`POST ${EDIT}`]: stale,
  })
  fill('Duración en minutos', '43')
  click('Guardar cambios')

  const reload = await screen.findByRole('link', { name: 'Cargar el entreno como está ahora' })
  expect(await alert()).toBe('Tu semana ha cambiado mientras la editabas. No he guardado nada.')
  expect(screen.getByText('Perderás lo que has puesto aquí.')).toBeDefined()
  expect(field('Duración en minutos').value).toBe('43')

  fireEvent.click(reload)
  await waitFor(() => expect(field('Duración en minutos').value).toBe('44'))
  expect(screen.queryByRole('alert')).toBeNull()
})

test('leads to the current week when the Session has left it', async () => {
  await openGym({
    [`POST ${EDIT}`]: stale,
    [`GET ${EDIT}`]: { body: { ...week, sessions: [week.sessions[2]] } },
  })
  click('Guardar cambios')

  fireEvent.click(await screen.findByRole('link', { name: 'Ver tu semana como está ahora' }))
  await weekShown()
  expect(await screen.findByRole('link', { name: 'Boxing 9:00' })).toBeDefined()
  expect(screen.queryByText('Full Body')).toBeNull()
})

test('says when the Session is not in the week', async () => {
  const detail = 'This Session is not in the current recurring Plan.'
  mockApi({ [`GET ${EDIT}?session=gone`]: { status: 404, body: { detail } } })
  renderApp('/app/plan/edit?session=gone')

  expect(
    await screen.findByRole('heading', { level: 1, name: 'Ese entreno ya no está en tu semana' }),
  ).toBeDefined()
  expect(screen.getByRole('link', { name: 'Volver a Tu semana tipo' })).toBeDefined()
})

test('says where a Session comes from when there is none to choose', async () => {
  mockApi({ [`GET ${EDIT}`]: { body: { ...week, base: '', sessions: [], choices: [] } } })
  renderApp('/app/plan/edit?day=MONDAY')

  const first = await screen.findByRole('link', { name: 'He entrenado otra cosa' })
  expect(first.getAttribute('href')).toBe('/app/sessions/unplanned')
  expect(screen.queryByRole('button', { name: 'Guardar' })).toBeNull()
})
