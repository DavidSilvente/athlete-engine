import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

type Props = {
  /** What each button does, to a screen reader. */
  less: string
  more: string
  onLess: () => void
  onMore: () => void
  /** The value, as it reads. */
  children: ReactNode
  /** For its buttons. */
  className?: string
}

/** A number changed by steps, with a button on each side. */
export function Stepper({ less, more, onLess, onMore, children, className }: Props) {
  const button = cn('min-h-14 rounded-2xl bg-card text-2xl font-bold', className)
  return (
    <div className="grid grid-cols-[3.5rem_1fr_3.5rem] items-center gap-2 text-center">
      <button type="button" aria-label={less} onClick={onLess} className={button}>
        −
      </button>
      <output aria-live="polite" className="text-2xl font-bold tabular-nums">
        {children}
      </output>
      <button type="button" aria-label={more} onClick={onMore} className={button}>
        +
      </button>
    </div>
  )
}
