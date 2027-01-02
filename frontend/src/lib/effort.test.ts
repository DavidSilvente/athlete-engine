import { expect, test } from 'vitest'
import { feelOf } from './effort'

test('reads a logged effort back as one of the four words', () => {
  expect(Array.from({ length: 11 }, (_, effort) => feelOf(effort))).toEqual([
    'Suave', 'Suave', 'Suave', 'Suave',
    'Normal', 'Normal', 'Normal',
    'Duro',
    'A tope', 'A tope', 'A tope',
  ])
})
