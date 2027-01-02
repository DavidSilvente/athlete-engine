import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

type Props = {
  /** The radio group it belongs to. */
  name: string
  /** What it says to a screen reader, in place of `children`. */
  label: string
  checked: boolean
  disabled?: boolean
  onPick: () => void
  className?: string
  children: ReactNode
}

/** One choice of a radio group, as large as a finger needs. */
export function Pick({ name, label, checked, disabled, onPick, className, children }: Props) {
  return (
    <label className="relative block font-semibold">
      <input
        type="radio"
        name={name}
        aria-label={label}
        checked={checked}
        disabled={disabled}
        onChange={onPick}
        className="peer absolute inset-0 size-full cursor-pointer opacity-0 disabled:cursor-default"
      />
      <span
        aria-hidden="true"
        className={cn(
          'rounded-lg border-2 border-transparent peer-checked:border-foreground peer-checked:bg-accent peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-ring peer-focus-visible:outline-solid',
          className,
        )}
      >
        {children}
      </span>
    </label>
  )
}
