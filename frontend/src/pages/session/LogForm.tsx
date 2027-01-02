import { useState, type FormEvent } from 'react'
import type { Demand, LogRequest, Occurrence } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { emptyNewType, newSessionType } from '@/components/newSessionType'
import { NewSessionTypeFields } from '@/components/NewSessionTypeFields'
import { Pick } from '@/components/Pick'
import { Cta, Notice, textLink } from '@/components/screen'
import { feelOf, feels } from '@/lib/effort'
import { describe, loadOf } from '@/lib/load'
import { cn } from '@/lib/utils'
import Doses from './Doses'

type Props = {
  /** When it has a log, the form starts from it. */
  occurrence: Occurrence
  save: string
  pending: boolean
  onSave: (log: LogRequest) => void
  notDone: string
  onNotDone: () => void
}

/** The type picked when it is none of the list. */
const OTHER = null

export default function LogForm(props: Props) {
  const { occurrence, pending } = props
  const { demand, fixed, log, prescription, types } = occurrence
  const [effort, setEffort] = useState(log?.effort ?? null)
  const [minutes, setMinutes] = useState(log?.minutes ?? occurrence.minutes)
  // With no list to choose from, the only way is to define one.
  const [type, setType] = useState<string | typeof OTHER | undefined>(
    log?.sessionType ?? (types.length > 0 ? undefined : OTHER),
  )
  const [newType, setNewType] = useState(emptyNewType)
  // What is missing is said once the Athlete tries to save.
  const [tried, setTried] = useState(false)

  const defining = fixed && type === OTHER
  const picked = defining
    ? (newType as Partial<Demand>)
    : (types.find(({ name }) => name === type)?.demand ?? demand)
  const load = loadOf(picked, effort)
  const missing = whatIsMissing()

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    if (missing) return
    props.onSave({
      effort,
      minutes,
      ...(fixed && (defining ? { newSessionType: newSessionType(newType) } : { sessionType: type! })),
    })
  }

  function whatIsMissing() {
    if (fixed && type === undefined) {
      return effort === null ? 'Dime qué has hecho y cómo ha sido.' : 'Dime qué has hecho.'
    }
    if (effort === null) return 'Dime cómo ha sido.'
    const incomplete = Object.values(newType).some((value) => value.trim() === '')
    return defining && incomplete ? 'Rellena el nombre y cuánto te exige.' : ''
  }

  return (
    <form onSubmit={submit} noValidate className="mt-4 flex flex-1 flex-col gap-5">
      {prescription.length > 0 && (
        <details>
          <summary className="min-h-11 cursor-pointer content-center font-semibold">
            Ver los ejercicios
          </summary>
          <Doses doses={prescription} />
        </details>
      )}

      {fixed && (
        <fieldset>
          <legend className="mb-2 font-bold">¿Qué has hecho?</legend>
          <div className="flex flex-wrap gap-2">
            {types.map(({ name }) => (
              <Pick
                key={name}
                name="type"
                label={name}
                checked={type === name}
                onPick={() => setType(name)}
                className={chip}
              >
                {name}
              </Pick>
            ))}
            <Pick
              name="type"
              label="Otra cosa"
              checked={type === OTHER}
              onPick={() => setType(OTHER)}
              className={chip}
            >
              Otra cosa
            </Pick>
          </div>
        </fieldset>
      )}
      {defining && (
        <div lang="en" className="rounded-2xl bg-card p-4">
          <NewSessionTypeFields value={newType} onChange={setNewType} />
        </div>
      )}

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
                onPick={() => setEffort(saved)}
                className="flex min-h-15 flex-col justify-center bg-card px-4 py-2"
              >
                {feel}
                <span className="text-sm font-normal text-muted-foreground">{hint}</span>
              </Pick>
            ))}
          </div>
        </div>
      </fieldset>

      <fieldset>
        <legend className="mb-2 font-bold">¿Cuánto ha durado?</legend>
        <div className="grid grid-cols-[3.5rem_1fr_3.5rem] items-center gap-2 text-center">
          <Step label="5 minutos menos" onStep={() => setMinutes(Math.max(5, minutes - 5))}>
            −
          </Step>
          <output aria-live="polite" className="text-2xl font-bold tabular-nums">
            {minutes} min
          </output>
          <Step label="5 minutos más" onStep={() => setMinutes(minutes + 5)}>
            +
          </Step>
        </div>
      </fieldset>

      <div className="mt-auto flex flex-col gap-2">
        {tried && missing && <Notice>{missing}</Notice>}
        <Cta type="submit" disabled={pending}>
          {props.save}
        </Cta>
        <button
          type="button"
          className={cn(textLink, 'self-center')}
          disabled={pending}
          onClick={props.onNotDone}
        >
          {props.notDone}
        </button>
      </div>
    </form>
  )
}

const chip = 'grid min-h-12 place-items-center bg-card px-4'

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
