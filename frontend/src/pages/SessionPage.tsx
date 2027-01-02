import { useNavigate, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { useOccurrence, useOccurrenceWrite } from '@/api/queries'
import type { Occurrence, OccurrenceRef } from '@/api/types'
import { Back, Problem, Screen, Title } from '@/components/screen'
import { sessionPath, shortTitle } from '@/lib/session'
import { clock, fullDay } from '@/lib/time'
import { useGoBack } from '@/lib/useGoBack'
import BeforeSession from './session/BeforeSession'
import LogForm from './session/LogForm'
import NotDone from './session/NotDone'
import RemoveSet from './session/RemoveSet'
import SessionResult from './session/SessionResult'

export type OccurrenceWrite = ReturnType<typeof useOccurrenceWrite>

/** One Session, before, while and after doing it; `step` is a detour from that. */
export default function SessionPage() {
  const { sessionId = '', date = '', step = '' } = useParams()
  // Keyed so nothing entered or refused on one screen carries over to another.
  return (
    <OneSession key={`${sessionId}/${date}/${step}`} sessionId={sessionId} date={date} step={step} />
  )
}

function OneSession({ step, ...ref }: OccurrenceRef & { step: string }) {
  const { data: occurrence, error } = useOccurrence(ref)
  const write = useOccurrenceWrite(ref)
  const unknown = error instanceof ApiError && error.status === 404
  return (
    <Screen>
      <Back fallback={step ? sessionPath(ref) : '/'} />
      {occurrence ? (
        <>
          <Problem error={write.error} className="mb-4" />
          <Moment occurrence={occurrence} step={step} write={write} />
        </>
      ) : unknown ? (
        <Title>No encuentro ese entreno</Title>
      ) : error ? (
        <Problem error={error} />
      ) : (
        <p>Cargando…</p>
      )}
    </Screen>
  )
}

type Props = { occurrence: Occurrence; step: string; write: OccurrenceWrite }

function Moment({ occurrence, step, write }: Props) {
  const goBack = useGoBack(sessionPath(occurrence))
  const navigate = useNavigate()
  const { status, canLog, removeSetChoices } = occurrence

  if (status === 'skipped') {
    return (
      <NotDone
        date={occurrence.date}
        title={occurrence.title}
        pending={write.isPending}
        onUndo={() => write.mutate({ action: 'undo-skip' })}
      >
        Tu cuerpo no suma nada por este entreno. En Mi semana saldrá como no hecho.
      </NotDone>
    )
  }
  if (status === 'logged' && step === 'correct') {
    return (
      <>
        <Title>{`Corregir ${shortTitle(occurrence.title)}`}</Title>
        <When occurrence={occurrence} />
        <LogForm
          occurrence={occurrence}
          save="Guardar cambios"
          pending={write.isPending}
          onSave={(body) => write.mutate({ action: 'correct', body }, { onSuccess: goBack })}
          notDone="En realidad no lo hice"
          onNotDone={() =>
            write.mutate(
              { action: 'not-done' },
              { onSuccess: () => navigate(sessionPath(occurrence), { replace: true }) },
            )
          }
        />
      </>
    )
  }
  if (status === 'logged') return <SessionResult occurrence={occurrence} write={write} />
  if (canLog) {
    return (
      <>
        <Title>{`¿Qué tal ${shortTitle(occurrence.title)}?`}</Title>
        <When occurrence={occurrence} />
        <LogForm
          occurrence={occurrence}
          save="Guardar"
          pending={write.isPending}
          onSave={(body) => write.mutate({ action: 'log', body })}
          notDone="No lo he hecho"
          onNotDone={() => write.mutate({ action: 'skip' })}
        />
      </>
    )
  }
  if (step === 'remove-set' && removeSetChoices.length > 0) {
    return (
      <RemoveSet
        choices={removeSetChoices}
        pending={write.isPending}
        onRemove={(exercise) =>
          write.mutate({ action: 'remove-set', body: { exercise } }, { onSuccess: goBack })
        }
      />
    )
  }
  return (
    <BeforeSession occurrence={occurrence} write={write}>
      <When occurrence={occurrence} minutes />
    </BeforeSession>
  )
}

function When({
  occurrence: { date, time, minutes },
  minutes: planned,
}: {
  occurrence: Occurrence
  minutes?: boolean
}) {
  return (
    <p className="text-muted-foreground tabular-nums">
      {`${fullDay(date)}, ${clock(time)}${planned ? ` · ${minutes} min` : ''}`}
    </p>
  )
}
