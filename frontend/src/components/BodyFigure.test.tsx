import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import { BodyFigure } from './BodyFigure'

const tones = (container: HTMLElement) =>
  [...container.querySelectorAll('[data-zone]')].map((zone) => [
    zone.getAttribute('data-zone'),
    zone.getAttribute('data-level'),
  ])

test('colours each zone by its load and glows with the whole body', () => {
  const { container } = render(
    <BodyFigure load={{ upper: 'hard', lower: 'moderate', whole: 'hard' }} label="Por delante" />,
  )

  expect(tones(container)).toEqual([
    ['upper', 'hard'],
    ['lower', 'moderate'],
  ])
  const figure = screen.getByRole('img', { name: 'Por delante' })
  expect(figure.getAttribute('data-glow')).toBe('hard')
})

test('a body with no load has no colour and no glow', () => {
  const { container } = render(<BodyFigure load={{ upper: '', lower: '', whole: '' }} />)

  expect(tones(container)).toEqual([
    ['upper', ''],
    ['lower', ''],
  ])
  expect(container.querySelector('svg')!.getAttribute('data-glow')).toBe('')
})

test('a figure whose text stands next to it is hidden from assistive technology', () => {
  const { container } = render(<BodyFigure load={{ upper: '', lower: '', whole: '' }} />)

  expect(screen.queryByRole('img')).toBeNull()
  expect(container.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true')
})
