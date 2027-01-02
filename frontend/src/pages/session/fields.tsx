// What the Athlete says of any Session: how it felt and how long it took.
import { BodyFigure, type Load } from '@/components/BodyFigure'
import { Pick } from '@/components/Pick'
import { feelOf, feels } from '@/lib/effort'
import { describe } from '@/lib/load'

/** `load` is what it does to the body as it is being entered. */
export function Feel({
  effort,
  onEffort,
  load,
}: {
  effort: number | null
  onEffort: (effort: number) => void
  load: Load
}) {
  return (
    <fieldset>
      <legend className="mb-2 font-bold">¿Cómo ha sido?</legend>
      <div className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.25fr)] items-center gap-3">
        <BodyFigure load={load} label={describe(load)} className="h-75 w-full" />
        <div className="flex flex-col gap-2">
          {feels.map(({ feel, effort: saved, hint }) => (
            <Pick
              key={feel}
              name="feel"
              label={`${feel}: ${hint.toLowerCase()}`}
              checked={effort !== null && feelOf(effort) === feel}
              onPick={() => onEffort(saved)}
              className="flex min-h-15 flex-col justify-center bg-card px-4 py-2"
            >
              {feel}
              <span className="text-sm font-normal text-muted-foreground">{hint}</span>
            </Pick>
          ))}
        </div>
      </div>
    </fieldset>
  )
}

export function Minutes({
  minutes,
  onMinutes,
}: {
  minutes: number
  onMinutes: (minutes: number) => void
}) {
  return (
    <fieldset>
      <legend className="mb-2 font-bold">¿Cuánto ha durado?</legend>
      <div className="grid grid-cols-[3.5rem_1fr_3.5rem] items-center gap-2 text-center">
        <Step label="5 minutos menos" onStep={() => onMinutes(Math.max(5, minutes - 5))}>
          −
        </Step>
        <output aria-live="polite" className="text-2xl font-bold tabular-nums">
          {minutes} min
        </output>
        <Step label="5 minutos más" onStep={() => onMinutes(minutes + 5)}>
          +
        </Step>
      </div>
    </fieldset>
  )
}

function Step({
  label,
  onStep,
  children,
}: {
  label: string
  onStep: () => void
  children: string
}) {
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onStep}
      className="min-h-14 rounded-2xl bg-card text-2xl font-bold"
    >
      {children}
    </button>
  )
}

export type TypeOption = { value: string; name: string; label: string }

export function TypePicks({
  options,
  picked,
  onPick,
}: {
  options: TypeOption[]
  picked: string | null
  onPick: (value: string) => void
}) {
  return (
    <div className="flex flex-wrap gap-2">
      {options.map(({ value, name, label }) => (
        <Pick
          key={value}
          name="type"
          label={label}
          checked={picked === value}
          onPick={() => onPick(value)}
          className="grid min-h-12 place-items-center bg-card px-4"
        >
          {name}
        </Pick>
      ))}
    </div>
  )
}
