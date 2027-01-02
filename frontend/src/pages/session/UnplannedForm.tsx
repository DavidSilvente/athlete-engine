import { useState, type FormEvent, type ReactNode } from 'react'
import type { UnplannedOptions, UnplannedRequest, UnplannedSession } from '@/api/unplanned'
import { Cta, Notice } from '@/components/screen'
import { Input } from '@/components/ui/input'
import { loadOf } from '@/lib/load'
import { sameName } from '@/lib/session'
import { Feel, Minutes, TypePicks } from './fields'
import NewSessionType, { type NewType } from './NewSessionType'

type Props = {
  options: UnplannedOptions
  /** When there is one, the form starts from it. */
  session?: UnplannedSession
  save: string
  pending: boolean
  onSave: (request: UnplannedRequest) => void
  /** What went wrong the last time it was sent. */
  problem: ReactNode
  /** What else can be done, under the button that saves. */
  children?: ReactNode
}

/** The value of the one being defined, which no listed one has: theirs always have a ":". */
const NEW = 'new'

export default function UnplannedForm(props: Props) {
  const { options, session, pending, onSave } = props
  const [type, setType] = useState(session?.sessionType ?? null)
  const [defined, setDefined] = useState<NewType | null>(null)
  const [effort, setEffort] = useState(session?.effort ?? null)
  const [date, setDate] = useState(session?.date ?? options.date)
  const [time, setTime] = useState(session?.time ?? options.time)
  const [minutes, setMinutes] = useState(session?.minutes ?? 60)
  // What is missing is said once the Athlete tries to save.
  const [tried, setTried] = useState(false)

  const types = defined
    ? [
        ...options.sessionTypes,
        {
          value: NEW,
          label: `${defined.discipline} · ${defined.name}`,
          discipline: defined.discipline,
          name: defined.name,
          demand: defined,
        },
      ]
    : options.sessionTypes
  const disciplines = [...new Set(types.map(({ discipline }) => discipline))]
  const load = loadOf(types.find(({ value }) => value === type)?.demand, effort)
  const missing = whatIsMissing()

  function whatIsMissing() {
    if (type === null) {
      return effort === null ? 'Dime qué has hecho y cómo ha sido.' : 'Dime qué has hecho.'
    }
    if (effort === null) return 'Dime cómo ha sido.'
    return date && time ? '' : 'Dime cuándo ha sido.'
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    if (missing) return
    onSave({
      date,
      time,
      effort,
      minutes,
      ...(type === NEW ? { newSessionType: defined! } : { sessionType: type! }),
    })
  }

  function define(newType: NewType) {
    // One Discipline, however it is typed this time.
    const known = options.disciplines.find((listed) => sameName(listed, newType.discipline))
    setDefined({ ...newType, discipline: known ?? newType.discipline })
    setType(NEW)
  }

  return (
    <form onSubmit={submit} noValidate className="mt-4 flex flex-1 flex-col gap-5">
      <div className="flex flex-col gap-4">
        {disciplines.map((discipline) => (
          <fieldset key={discipline}>
            <legend className="mb-2 font-bold">{discipline}</legend>
            <TypePicks
              options={types.filter((option) => option.discipline === discipline)}
              picked={type}
              onPick={setType}
            />
          </fieldset>
        ))}
        <div>
          <NewSessionType
            disciplines={options.disciplines}
            isListed={({ discipline, name }) =>
              options.sessionTypes.some(
                (listed) => sameName(listed.discipline, discipline) && sameName(listed.name, name),
              )
            }
            onSave={define}
          />
        </div>
      </div>

      <Feel effort={effort} onEffort={setEffort} load={load} />

      <fieldset>
        <legend className="mb-2 font-bold">¿Cuándo?</legend>
        <div className="grid grid-cols-[1.4fr_1fr] gap-2">
          <Input
            type="date"
            aria-label="Día"
            value={date}
            onChange={(event) => setDate(event.target.value)}
            className={when}
          />
          <Input
            type="time"
            aria-label="Hora de inicio"
            value={time}
            onChange={(event) => setTime(event.target.value)}
            className={when}
          />
        </div>
      </fieldset>

      <Minutes minutes={minutes} onMinutes={setMinutes} />

      <div className="mt-auto flex flex-col gap-2">
        {tried && missing ? <Notice>{missing}</Notice> : props.problem}
        <Cta type="submit" disabled={pending}>
          {props.save}
        </Cta>
        {props.children}
      </div>
    </form>
  )
}

const when = 'min-h-14 rounded-2xl border-transparent bg-card px-4 font-semibold dark:bg-card'
