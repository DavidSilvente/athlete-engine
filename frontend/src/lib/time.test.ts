import { expect, test } from 'vitest'
import { duration, weekRange } from './time'

test.each([
  [0, '0 h'],
  [45, '45 min'],
  [60, '1 h'],
  [125, '2 h 05'],
  [405, '6 h 45'],
])('%i minutes read as %s', (minutes, text) => {
  expect(duration(minutes)).toBe(text)
})

test('a week names its month once, or both when it crosses them', () => {
  expect(weekRange('2026-12-21')).toBe('del 21 al 27 de diciembre')
  expect(weekRange('2026-12-28')).toBe('del 28 de diciembre al 3 de enero')
})
