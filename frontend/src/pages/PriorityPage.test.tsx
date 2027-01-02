import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import type { Priority } from '@/api/priority'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

/** In the order the API gives them; a number ranks a Discipline and null does not. */
const priority = (ranks: Record<string, number | null>): Priority => ({
  disciplines: Object.entries(ranks).map(([discipline, rank]) => ({ discipline, rank })),
})
const unranked = priority({ Boxing: null, Gym: null })
const gymFirst = priority({ Gym: 1, Boxing: 2 })

const open = async (body: Priority, reply: { status?: number; body?: unknown } = {}) => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({ 'GET /api/priority': { body }, 'POST /api/priority': reply })
  renderApp('/app/priority')
  await screen.findByRole('list', { name: 'El orden' })
  return calls
}
const order = () =>
  within(screen.getByRole('list', { name: 'El orden' }))
    .getAllByRole('listitem')
    .map((row) => row.querySelector('b')!.textContent)
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const sent = (calls: Awaited<ReturnType<typeof open>>) =>
  calls.filter(({ route }) => route.startsWith('POST')).map(({ body }) => body)

test('shows the order and what it changes', async () => {
  await open(gymFirst)

  expect(screen.getByRole('heading', { level: 1, name: '¿Qué deporte va primero?' })).toBeDefined()
  expect(screen.getByRole('link', { name: 'Volver a Mi semana' }).getAttribute('href')).toBe(
    '/app/stats',
  )
  expect(order()).toEqual(['Gym', 'Boxing'])
  expect(
    screen.getByText(
      'Con Gym primero, hará falta un día más duro de Boxing para que la app te proponga cambiar tu entreno de Gym.',
    ),
  ).toBeDefined()
  expect(
    screen.getByText('Los entrenos que tienes a hora fija no los mueve nunca la app.'),
  ).toBeDefined()
  expect(screen.queryByText(/Ahora te dan igual/)).toBeNull()
  expect(screen.queryByRole('button', { name: 'Subir Gym' })).toBeNull()
  expect(screen.queryByRole('button', { name: 'Bajar Boxing' })).toBeNull()
})

test('an arrow changes the order, which is saved only on asking', async () => {
  const saved = priority({ Boxing: 1, Gym: 2 })
  const calls = await open(gymFirst, { body: saved })

  click('Bajar Gym')
  expect(order()).toEqual(['Boxing', 'Gym'])
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Subir Gym' }))
  expect(screen.getByText(/^Con Boxing primero, hará falta un día más duro de Gym/)).toBeDefined()
  expect(sent(calls)).toEqual([])

  click('Guardar')
  expect((await screen.findByRole('status')).textContent).toBe('Guardado.')
  expect(sent(calls)).toEqual([saved])
  expect(calls.find(({ route }) => route.startsWith('POST'))?.headers.get('X-XSRF-TOKEN')).toBe(
    'token-1',
  )

  click('Subir Gym')
  expect(screen.queryByRole('status')).toBeNull()
  expect(order()).toEqual(['Gym', 'Boxing'])
})

test('says when none goes first yet, and saves the order shown', async () => {
  const calls = await open(unranked, { body: priority({ Boxing: 1, Gym: 2 }) })

  expect(screen.getByText('Ahora te dan igual. Ponlos en orden y guarda.')).toBeDefined()
  click('Guardar')

  await waitFor(() => expect(screen.queryByText(/Ahora te dan igual/)).toBeNull())
  expect(sent(calls)).toEqual([priority({ Boxing: 1, Gym: 2 })])
})

test('"Me dan igual los dos" takes the order away', async () => {
  const calls = await open(gymFirst, { body: unranked })

  click('Me dan igual los dos')

  expect(await screen.findByText(/^Ahora te dan igual/)).toBeDefined()
  expect(sent(calls)).toEqual([priority({ Gym: null, Boxing: null })])
})

test('with more than two, each moves one place, and a new one waits apart', async () => {
  const calls = await open(priority({ Gym: 1, Boxing: 2, Padel: null }), {
    body: priority({ Gym: 1, Padel: 2, Boxing: 3 }),
  })

  expect(order()).toEqual(['Gym', 'Boxing'])
  expect(screen.getByRole('heading', { level: 2, name: 'Sin orden' })).toBeDefined()
  click('Poner Padel en el orden')
  expect(order()).toEqual(['Gym', 'Boxing', 'Padel'])
  expect(screen.queryByRole('heading', { name: 'Sin orden' })).toBeNull()
  expect(screen.getByText(/^Con Gym primero, hará falta un día más duro de los demás/)).toBeDefined()

  click('Subir Padel')
  expect(order()).toEqual(['Gym', 'Padel', 'Boxing'])
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Subir Padel' }))
  expect(screen.getByRole('button', { name: 'Me dan igual todos' })).toBeDefined()
  click('Guardar')
  await screen.findByRole('status')
  expect(sent(calls)).toEqual([priority({ Gym: 1, Padel: 2, Boxing: 3 })])
})

test('a Discipline left apart is saved without a rank', async () => {
  const body = priority({ Gym: 1, Boxing: 2, Padel: null })
  const calls = await open(body, { body })

  click('Guardar')

  await screen.findByRole('status')
  expect(sent(calls)).toEqual([body])
})

test('with one Discipline there is nothing to order', async () => {
  mockApi({ 'GET /api/priority': { body: priority({ Gym: null }) } })
  renderApp('/app/priority')

  expect(await screen.findByText(/Solo tienes un deporte/)).toBeDefined()
  expect(screen.queryByRole('button')).toBeNull()
})

test('a refused order says so in Spanish and keeps what was entered', async () => {
  await open(gymFirst, { status: 400, body: { detail: 'Unknown Discipline: Gym' } })

  click('Bajar Gym')
  click('Guardar')

  expect((await screen.findByRole('alert')).textContent).toBe(
    'No se ha podido guardar. Revisa lo que has puesto.',
  )
  expect(order()).toEqual(['Boxing', 'Gym'])
})
