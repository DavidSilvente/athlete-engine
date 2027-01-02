import { expect, test } from 'vitest'
import { clock, duration, fullDay, relativeDay, weekRange } from './time'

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

test('a day reads in full, and a time without its leading zero', () => {
  expect(fullDay('2026-12-17')).toBe('Jueves 17 de diciembre')
  expect(clock('09:00')).toBe('9:00')
  expect(clock('17:30')).toBe('17:30')
})

test.each([
  ['2026-12-17', 'hoy'],
  ['2026-12-16', 'ayer'],
  ['2026-12-18', 'mañana'],
  ['2026-12-20', 'el domingo'],
  ['2026-12-11', 'el viernes'],
  ['2026-12-24', 'el jueves 24'],
])('from Thursday 17, %s is "%s"', (date, text) => {
  expect(relativeDay('2026-12-17', date)).toBe(text)
})
