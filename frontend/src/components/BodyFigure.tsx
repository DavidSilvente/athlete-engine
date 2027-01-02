import type { Cell } from '@/api/stats'
import { cn } from '@/lib/utils'
import { bodyShapes } from './bodyShapes'

export type Level = Cell['level']

/** How much training loaded each zone: load received, never how recovered it is (ADR 0001). */
export type Load = { upper: Level; lower: Level; whole: Level }

const fills: Record<Level, string> = { hard: 'fill-hard', moderate: 'fill-moderate', '': 'fill-body' }
const glows: Record<Level, string | undefined> = {
  hard: 'var(--hard)',
  moderate: 'var(--moderate)',
  '': undefined,
}

type Props = {
  load: Load
  side?: keyof typeof bodyShapes
  /** What the figure shows, when no text next to it says so. */
  label?: string
  className?: string
}

export function BodyFigure({ load, side = 'front', label, className }: Props) {
  const shapes = bodyShapes[side]
  const glow = glows[load.whole]
  const half = (mirrored: boolean) => (
    <g transform={mirrored ? 'translate(200 0) scale(-1 1)' : undefined}>
      <path className="fill-body" d={shapes.rest} />
      {(['upper', 'lower'] as const).map((zone) => (
        <path
          key={zone}
          // One half carries the data, so that each zone appears once.
          {...(!mirrored && { 'data-zone': zone, 'data-level': load[zone] })}
          className={cn('transition-[fill] duration-300', fills[load[zone]])}
          d={shapes[zone]}
        />
      ))}
    </g>
  )
  return (
    <svg
      viewBox="20 6 160 410"
      className={className}
      data-glow={load.whole}
      style={
        glow
          ? {
              background: `radial-gradient(closest-side, color-mix(in srgb, ${glow} 42%, transparent), transparent)`,
            }
          : undefined
      }
      {...(label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true })}
    >
      {half(false)}
      {half(true)}
    </svg>
  )
}
