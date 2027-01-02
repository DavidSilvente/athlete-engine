import { useState, type FormEvent } from 'react'
import type { LogRequest, Occurrence } from '@/api/types'
import { Cta, Notice, textLink } from '@/components/screen'
import { loadOf } from '@/lib/load'
import { sameName } from '@/lib/session'
import { cn } from '@/lib/utils'
import Doses from './Doses'
import { Feel, Minutes, TypePicks } from './fields'
import NewSessionType, { type NewType } from './NewSessionType'

type Props = {
  /** When it has a log, the form starts from it. */
  occurrence: Occurrence
  save: string
  pending: boolean
  onSave: (log: LogRequest) => void
  notDone: string
  onNotDone: () => void
}

export default function LogForm(props: Props) {
  const { occurrence, pending } = props
  const { demand, fixed, log, prescription } = occurrence
  const [effort, setEffort] = useState(log?.effort ?? null)
  const [minutes, setMinutes] = useState(log?.minutes ?? occurrence.minutes)
  const [type, setType] = useState(log?.sessionType ?? null)
  const [defined, setDefined] = useState<NewType | null>(null)
  // What is missing is said once the Athlete tries to save.
  const [tried, setTried] = useState(false)

  const types = defined
    ? [...occurrence.types, { name: defined.name, demand: defined }]
    : occurrence.types
  const load = loadOf(types.find(({ name }) => name === type)?.demand ?? demand, effort)
  const missing = whatIsMissing()

  function whatIsMissing() {
    if (fixed && type === null) {
      return effort === null ? 'Dime qué has hecho y cómo ha sido.' : 'Dime qué has hecho.'
    }
    return effort === null ? 'Dime cómo ha sido.' : ''
  }

  function typeToSend(): Partial<LogRequest> {
    if (!fixed) return {}
    if (type !== defined?.name) return { sessionType: type! }
    const { discipline: _, ...newSessionType } = defined
    return { newSessionType }
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    if (!missing) props.onSave({ effort, minutes, ...typeToSend() })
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
          <TypePicks
            options={types.map(({ name }) => ({ value: name, name, label: name }))}
            picked={type}
            onPick={setType}
          />
          <NewSessionType
            isListed={({ name }) => occurrence.types.some((listed) => sameName(listed.name, name))}
            onSave={(newType) => {
              setDefined(newType)
              setType(newType.name)
            }}
          />
        </fieldset>
      )}

      <Feel effort={effort} onEffort={setEffort} load={load} />
      <Minutes minutes={minutes} onMinutes={setMinutes} />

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
