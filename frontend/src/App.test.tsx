import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import App from './App.tsx'

test('links to the current pages while the new interface is built', () => {
  render(<App />)

  expect(screen.getByRole('heading', { name: 'Athlete Engine' })).toBeDefined()
  expect(screen.getByRole('link', { name: 'Open the current pages' }).getAttribute('href')).toBe('/')
})
