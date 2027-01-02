import { useState, type ReactNode } from 'react'
import { proposalsLike } from '@/api/queries'
import type { Adjustment, Dose, Occurrence } from '@/api/types'
import { Pick } from '@/components/Pick'
import { Cta } from '@/components/screen'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { percentText, shortTitle } from '@/lib/session'
import { capitalised, clock, weekdayOf } from '@/lib/time'
import type { OccurrenceWrite } from '../SessionPage'

type Props = { occurrence: Occurrence; proposals: Adjustment[]; write: OccurrenceWrite }

/** Asks about one Session at a time, with every change proposed for it. */
export default function ChooseChange({ occurrence, proposals, write }: Props) {
  if (proposals.length === 0) return null
  const ways = proposalsLike(proposals[0], occurrence)
  // Keyed so that what is left to decide starts afresh.
  return <Ways key={JSON.stringify(ways.map(({ key }) => key))} ways={ways} write={write} />
}

const headings: Record<string, string> = {
  R1: 'Vienen otra vez piernas',
  R2: 'Viene otra vez tren superior',
  R3: 'Tu cuerpo entero viene cargado',
}

type Way = { label: string; hint: string; action: string }

const cuts: Record<string, Way> = {
  CUT_VOLUME: {
    label: 'Hacer menos series',
    hint: 'Los mismos ejercicios, más corto',
    action: 'Hacer menos series',
  },
  CUT_INTENSITY: {
    label: 'Hacerlo con menos peso',
    hint: 'Los mismos ejercicios, más suaves',
    action: 'Hacerlo con menos peso',
  },
}

const leaveIt: Way = {
  label: 'Dejarlo como está',
  hint: 'La app no toca nada',
  action: 'Dejarlo como está',
}

function wayOf({ key, sessions: [target, partner] }: Adjustment): Way {
  if (!partner) return cuts[key.lever]
  return {
    label: `Cambiarlo por el del ${weekdayOf(partner.date)}`,
    hint: `${shortTitle(partner.title)} el ${weekdayOf(target.date)}, ${shortTitle(target.title)} el ${weekdayOf(partner.date)}`,
    action: 'Hacer el cambio',
  }
}

function Ways({ ways, write }: { ways: Adjustment[]; write: OccurrenceWrite }) {
  const [picked, setPicked] = useState(0)
  const [chip, setChip] = useState('')
  const [words, setWords] = useState('')
  const [
    {
      key: { rule },
      sessions: [target],
    },
  ] = ways
  const options = [...ways.map(wayOf), leaveIt]
  const way: Adjustment | undefined = ways[picked]

  function decide() {
    const reason = [chip, words.trim()].filter(Boolean).join(': ')
    write.mutate(
      way
        ? { action: 'accept', key: way.key }
        : { action: 'leave', proposals: ways, ...(reason && { reason }) },
    )
  }

  return (
    <section className="mt-4">
      <h2 className="text-xl font-bold">{headings[rule.slice(0, 2)]}</h2>
      <p className="text-muted-foreground">
        {`${shortTitle(target.title)}, el ${weekdayOf(target.date)} a las ${clock(target.time)}.`}
      </p>
      <fieldset className="mt-4 flex flex-col gap-2">
        <legend className="mb-2 font-bold">{`¿Qué hacemos con ${shortTitle(target.title)}?`}</legend>
        {options.map(({ label, hint }, index) => (
          <Pick
            key={label}
            name="way"
            label={`${label}. ${hint}`}
            checked={picked === index}
            onPick={() => setPicked(index)}
            className="flex flex-col bg-card px-4 py-3"
          >
            {label}
            <span className="text-sm font-normal text-muted-foreground">{hint}</span>
          </Pick>
        ))}
      </fieldset>

      <div aria-live="polite" className="mt-4">
        {way ? (
          <After adjustment={way} />
        ) : (
          <WhyNot chip={chip} onChip={setChip} words={words} onWords={setWords} />
        )}
      </div>
      <Cta className="mt-4" disabled={write.isPending} onClick={decide}>
        {options[picked].action}
      </Cta>
    </section>
  )
}

/** What the change leaves, next to what there is now. */
function After({ adjustment: { from, sessions, to } }: { adjustment: Adjustment }) {
  const [target, partner] = sessions
  const swapped = partner ? [target, partner] : []
  return (
    <>
      <h3 className="text-lg font-bold">Así queda</h3>
      <ul aria-label="Así queda">
        {swapped.map(({ date, time, title }, index) => (
          <Change
            key={date}
            name={`${capitalised(weekdayOf(date))}, ${clock(time)}`}
            before={shortTitle(title)}
            after={shortTitle(swapped[1 - index].title)}
          />
        ))}
        {/* A cut keeps every exercise in order. */}
        {from.map((dose, index) => {
          const change = changeOf(dose, to[index])
          return change && <Change key={index} name={dose.name} {...change} />
        })}
      </ul>
    </>
  )
}

/** What changes of a dose, or nothing when the cut leaves it as it was. */
function changeOf(from: Dose, to: Dose) {
  if (from.sets !== to.sets) {
    return { unit: 'series', before: String(from.sets), after: String(to.sets) }
  }
  if (from.percent !== null && to.percent !== null && from.percent !== to.percent) {
    return {
      unit: 'de tu máximo',
      before: percentText(from.percent),
      after: percentText(to.percent),
    }
  }
  if (from.reserve !== to.reserve) {
    return { unit: 'reps que te guardas', before: String(from.reserve), after: String(to.reserve) }
  }
  return null
}

function Change({
  name,
  unit,
  before,
  after,
}: {
  name: string
  unit?: string
  before: ReactNode
  after: ReactNode
}) {
  return (
    <li className="flex items-center justify-between gap-3 border-b py-3">
      <span>
        {name}
        {unit && <small className="block text-sm text-muted-foreground">{unit}</small>}
      </span>
      <b className="text-right tabular-nums">
        <del className="mr-1 font-normal text-muted-foreground">{before}</del> {after}
      </b>
    </li>
  )
}

const chips = ['Me encuentro bien', 'No me va ese día', 'Otra cosa']

function WhyNot({
  chip,
  onChip,
  words,
  onWords,
}: {
  chip: string
  onChip: (chip: string) => void
  words: string
  onWords: (words: string) => void
}) {
  return (
    <>
      <div role="radiogroup" aria-labelledby="why">
        <h3 id="why" className="text-lg font-bold">
          ¿Por qué no? Si quieres contarlo
        </h3>
        <div className="my-3 flex flex-wrap gap-2">
          {chips.map((reason) => (
            <Pick
              key={reason}
              name="why"
              label={reason}
              checked={chip === reason}
              onPick={() => onChip(reason)}
              className="grid min-h-11 place-items-center bg-card px-4"
            >
              {reason}
            </Pick>
          ))}
        </div>
      </div>
      <Label htmlFor="words" className="mb-2">
        Con tus palabras
      </Label>
      <Input
        id="words"
        // Leaves room for the chip within the 500 characters a reason may have.
        maxLength={450}
        value={words}
        onChange={(event) => onWords(event.target.value)}
      />
    </>
  )
}
