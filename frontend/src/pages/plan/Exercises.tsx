import { useRef } from 'react'
import { Pick } from '@/components/Pick'
import { textLink } from '@/components/screen'
import { Stepper } from '@/components/Stepper'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { setsText } from '@/lib/session'
import { cn } from '@/lib/utils'
import { newRow, type Row } from './draft'

type Props = {
  rows: Row[]
  onRows: (rows: Row[]) => void
  /** The key of the one that is open, if any. */
  open: number | null
  onOpen: (key: number | null) => void
}

/** The exercises of a Session, opened one at a time. */
export default function Exercises({ rows, onRows, open, onOpen }: Props) {
  const nextKey = useRef(Math.max(-1, ...rows.map(({ key }) => key)) + 1)

  function add() {
    const row = newRow(nextKey.current++)
    onRows([...rows, row])
    onOpen(row.key)
  }

  return (
    <fieldset>
      <legend className="mb-2 font-bold">Ejercicios</legend>
      <div className="flex flex-col gap-2">
        {rows.map((row, position) => (
          <details key={row.key} open={row.key === open} className="rounded-2xl bg-card px-4">
            <summary
              onClick={(event) => {
                // React holds which one is open.
                event.preventDefault()
                onOpen(row.key === open ? null : row.key)
              }}
              className="flex min-h-14 cursor-pointer list-none items-center justify-between gap-3 font-bold [&::-webkit-details-marker]:hidden"
            >
              {row.name.trim() || `Ejercicio ${position + 1}`}{' '}
              <span className="shrink-0 font-normal text-muted-foreground tabular-nums">
                {setsText(Number(row.sets))}
              </span>
            </summary>
            {row.key === open && (
              <Exercise
                row={row}
                onChange={(change) =>
                  onRows(rows.map((other) => (other === row ? { ...row, ...change } : other)))
                }
                onRemove={() => onRows(rows.filter((other) => other !== row))}
              />
            )}
          </details>
        ))}
      </div>
      <button type="button" onClick={add} className={cn(textLink, 'mt-1')}>
        Añadir ejercicio
      </button>
    </fieldset>
  )
}

const regions = [
  { region: 'UPPER_BODY', text: 'Tren superior' },
  { region: 'LOWER_BODY', text: 'Piernas' },
] as const

const kinds = [
  { kind: 'PERCENT', text: '% de mi máximo', value: 'Porcentaje de tu máximo' },
  { kind: 'RIR', text: 'Reps que me guardo', value: 'Repeticiones que te guardas' },
] as const

const choice = 'grid min-h-12 place-items-center bg-accent px-2 text-center text-[0.9375rem]'

function Exercise({
  row,
  onChange,
  onRemove,
}: {
  row: Row
  onChange: (change: Partial<Row>) => void
  onRemove: () => void
}) {
  const sets = Number(row.sets)
  const asked = kinds.find(({ kind }) => kind === row.intensityKind)
  return (
    <div className="flex flex-col gap-3 pt-1 pb-4">
      <Input
        aria-label="Nombre del ejercicio"
        placeholder="Nombre del ejercicio"
        autoComplete="off"
        value={row.name}
        onChange={(event) => onChange({ name: event.target.value })}
      />
      <fieldset className="grid grid-cols-2 gap-2">
        <legend className="sr-only">¿Qué trabaja?</legend>
        {regions.map(({ region, text }) => (
          <Pick
            key={region}
            name={`region-${row.key}`}
            label={text}
            checked={row.region === region}
            onPick={() => onChange({ region })}
            className={cn(choice, picked)}
          >
            {text}
          </Pick>
        ))}
      </fieldset>
      <Stepper
        less="Una serie menos"
        more="Una serie más"
        onLess={() => onChange({ sets: String(Math.max(1, sets - 1)) })}
        onMore={() => onChange({ sets: String(sets + 1) })}
        className="min-h-12 bg-accent"
      >
        {setsText(sets)}
      </Stepper>
      <fieldset>
        <legend className="mb-2 text-muted-foreground">¿Cómo eliges el peso?</legend>
        <div className="grid grid-cols-2 gap-2">
          {kinds.map(({ kind, text }) => (
            <Pick
              key={kind}
              name={`kind-${row.key}`}
              label={text}
              checked={row.intensityKind === kind}
              // The same number would mean something else.
              onPick={() => onChange({ intensityKind: kind, intensity: '' })}
              className={cn(choice, picked)}
            >
              {text}
            </Pick>
          ))}
        </div>
      </fieldset>
      {asked && (
        <div className="flex flex-col gap-2">
          <Label htmlFor={`intensity-${row.key}`}>{asked.value}</Label>
          <Input
            id={`intensity-${row.key}`}
            inputMode={asked.kind === 'RIR' ? 'numeric' : 'decimal'}
            autoComplete="off"
            value={row.intensity}
            onChange={(event) => onChange({ intensity: event.target.value })}
          />
        </div>
      )}
      <button
        type="button"
        onClick={onRemove}
        className="min-h-11 self-center font-semibold text-destructive"
      >
        Quitar ejercicio
      </button>
    </div>
  )
}

/** On a card, the usual colour of what is picked does not stand out. */
const picked = 'peer-checked:bg-input/60'
