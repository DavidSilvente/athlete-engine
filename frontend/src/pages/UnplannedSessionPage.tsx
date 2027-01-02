import { useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { useHome, useOccurrence, useOccurrenceWrite } from '@/api/queries'
import type { OccurrenceRef } from '@/api/types'
import {
  useLogUnplanned,
  useUnplanned,
  useUnplannedOptions,
  useUnplannedWrite,
  type Start,
  type UnplannedSession,
} from '@/api/unplanned'
import { Back, Problem, Screen, textLink, Title } from '@/components/screen'
import { loadOf } from '@/lib/load'
import { shortTitle, unplannedPath, unplannedProblems } from '@/lib/session'
import { daysBetween } from '@/lib/time'
import { cn } from '@/lib/utils'
import ChooseChange from './session/ChooseChange'
import NotDone from './session/NotDone'
import Result, { CorrectLink } from './session/Result'
import UnplannedForm from './session/UnplannedForm'

/** One Unplanned session: what it did, `step` to correct it, or what it was once removed. */
export default function UnplannedSessionPage() {
  const { date = '', time = '', step = '' } = useParams()
  const removed = (useLocation().state as { removed?: UnplannedSession } | null)?.removed
  return (
    <Screen>
      <Back fallback={step ? unplannedPath({ date, time }) : '/'} />
      {removed ? (
        <Removed session={removed} />
      ) : (
        // Keyed so nothing entered or refused on one screen carries over to another.
        <OneSession key={`${date}/${time}/${step}`} start={{ date, time }} step={step} />
      )}
    </Screen>
  )
}

function OneSession({ start, step }: { start: Start; step: string }) {
  const { data: session, error } = useUnplanned(start)
  if (error instanceof ApiError && error.status === 404) {
    return <Title>No encuentro ese entreno</Title>
  }
  if (session) {
    return step === 'correct' ? <Correct session={session} /> : <Done session={session} />
  }
  return error ? <Problem error={error} /> : <p>Cargando…</p>
}

function Done({ session }: { session: UnplannedSession }) {
  // What was read before logging or correcting it may hold other clashes.
  const { data: home, isFetchedAfterMount } = useHome()
  const pending = isFetchedAfterMount && home ? home.pending : []
  // The engine looks 24 hours ahead, so it has nothing to do with a clash further away.
  const clash = pending.find(
    ({ sessionId, date }) => sessionId && Math.abs(daysBetween(session.date, date)) <= 1,
  )
  return (
    <Result
      name={shortTitle(session.title)}
      minutes={session.minutes}
      effort={session.effort}
      load={loadOf(session.demand, session.effort)}
      deciding={clash !== undefined}
      correct={<CorrectLink to={unplannedPath(session, '/correct')} replace />}
    >
      {clash && <Clash sessionId={clash.sessionId!} date={clash.date} />}
    </Result>
  )
}

/** A Session of the Plan that this one leaves with changes to decide. */
function Clash(ref: OccurrenceRef) {
  const { data: occurrence, error } = useOccurrence(ref)
  const write = useOccurrenceWrite(ref)
  return (
    <>
      <Problem error={write.error ?? error} />
      {occurrence && (
        <ChooseChange
          occurrence={occurrence}
          proposals={occurrence.adjustments.forThis}
          write={write}
        />
      )}
    </>
  )
}

function Correct({ session }: { session: UnplannedSession }) {
  const { data: options, error } = useUnplannedOptions()
  const { correct, remove } = useUnplannedWrite(session)
  const navigate = useNavigate()
  const pending = correct.isPending || remove.isPending
  return (
    <>
      <Title>{`Corregir ${shortTitle(session.title)}`}</Title>
      {options ? (
        <UnplannedForm
          options={options}
          session={session}
          save="Guardar cambios"
          pending={pending}
          onSave={(request) => {
            remove.reset()
            correct.mutate(request, {
              onSuccess: (corrected) => navigate(unplannedPath(corrected), { replace: true }),
            })
          }}
          problem={<Problem error={correct.error ?? remove.error} texts={unplannedProblems} />}
        >
          <button
            type="button"
            className={cn(textLink, 'self-center')}
            disabled={pending}
            onClick={() => {
              correct.reset()
              remove.mutate(undefined, {
                onSuccess: (removed) =>
                  navigate(unplannedPath(session), { replace: true, state: { removed } }),
              })
            }}
          >
            En realidad no lo hice
          </button>
        </UnplannedForm>
      ) : (
        error ? <Problem error={error} /> : <p>Cargando…</p>
      )}
    </>
  )
}

function Removed({ session }: { session: UnplannedSession }) {
  const log = useLogUnplanned()
  const navigate = useNavigate()
  const { date, time, minutes, effort, sessionType } = session
  const undo = (type: string) =>
    log.mutate(
      { date, time, minutes, effort, sessionType: type },
      { onSuccess: () => navigate(unplannedPath(session), { replace: true }) },
    )
  return (
    <>
      <Problem error={log.error} texts={unplannedProblems} className="mb-4" />
      <NotDone
        date={date}
        title={session.title}
        pending={log.isPending}
        // One that lacked something could not be logged like that again.
        onUndo={sessionType && effort !== null ? () => undo(sessionType) : undefined}
      >
        Lo he borrado: tu cuerpo no suma nada por este entreno.
      </NotDone>
    </>
  )
}
