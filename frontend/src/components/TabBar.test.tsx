import { screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import { home } from '@/test/fixtures'
import { mockApi } from '@/test/mockApi'
import { renderApp } from '@/test/renderApp'

const tabs = () => within(screen.getByRole('navigation', { name: 'Principal' }))
const current = () =>
  tabs()
    .getAllByRole('link')
    .filter((tab) => tab.getAttribute('aria-current') === 'page')
    .map((tab) => tab.textContent)

test('three tabs lead to what is next, the body and the week', () => {
  mockApi({ 'GET /api/home': { body: home } })
  renderApp()

  expect(
    tabs()
      .getAllByRole('link')
      .map((tab) => [tab.textContent, tab.getAttribute('href')]),
  ).toEqual([
    ['Hoy', '/app/'],
    ['Mi cuerpo', '/app/body'],
    ['Mi semana', '/app/stats'],
  ])
})

test.each([
  ['/app/', 'Hoy'],
  ['/app/body', 'Mi cuerpo'],
  ['/app/stats', 'Mi semana'],
  ['/app/plan', 'Mi semana'],
  ['/app/plan/edit', 'Mi semana'],
  ['/app/priority', 'Mi semana'],
])('%s belongs to the tab %s', (path, tab) => {
  mockApi({})
  renderApp(path)

  expect(current()).toEqual([tab])
})

test.each([
  '/app/sessions/unplanned',
  '/app/sessions/thu-boxing/2026-12-17',
  '/app/plan/edit?session=thu-boxing',
  '/app/plan/edit?day=MONDAY',
])(
  '%s is a step to finish, so it has no tabs',
  (path) => {
    mockApi({})
    renderApp(path)

    expect(screen.queryByRole('navigation', { name: 'Principal' })).toBeNull()
  },
)
