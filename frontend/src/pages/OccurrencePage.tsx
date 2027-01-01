import type { ReactNode } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { useOccurrence, useOccurrenceWrite, type Write } from '@/api/queries'
import type { Adjustment, Occurrence, OccurrenceRef } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { ExerciseList, SessionBadge } from '@/components/session'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import AdjustmentCard from './AdjustmentCard'
import LogForm from './LogForm'

export default function OccurrencePage() {
  const { sessionId = '', date = '' } = useParams()
  // Keyed so nothing entered or refused on one occurrence carries over to another.
  return <SessionOccurrence key={`${sessionId}/${date}`} sessionId={sessionId} date={date} />
}

function SessionOccurrence(ref: OccurrenceRef) {
  const { data: occurrence, error } = useOccurrence(ref)
  const write = useOccurrenceWrite(ref)

  return (
    <>
      <Link className="inline-flex min-h-11 items-center self-start font-bold text-primary" to="/">
        ← Home
      </Link>
      {occurrence ? (
        <Loaded occurrence={occurrence} write={write} />
      ) : error instanceof ApiError && error.status === 404 ? (
        <>
          <h1 className="text-[1.625rem] leading-tight font-bold">Not found</h1>
          <p>{error.message}</p>
        </>
      ) : error ? (
        <Alert variant="destructive">
          <AlertDescription>{error.message}</AlertDescription>
        </Alert>
      ) : (
        <p>Loading…</p>
      )}
    </>
  )
}

type Props = { occurrence: Occurrence; write: ReturnType<typeof useOccurrenceWrite> }

function Loaded({ occurrence, write }: Props) {
  const { canLog, canSkip, fixed, accumulation, missingLogs, adjustments } = occurrence
  const send = (request: Write) => write.mutate(request)
  // An invalid log belongs to the form; anything else refused is said above the occurrence.
  const logError =
    write.variables?.action === 'log' &&
    write.error instanceof ApiError &&
    write.error.status === 400 &&
    canLog
      ? write.error.message
      : undefined

  const proposals = adjustments.forThis.length + adjustments.other.length

  const adjustmentsStep = (
    <Step key="adjustments" title="Adjustments">
      {missingLogs.length > 0 ? (
        <div className="flex flex-col gap-3 rounded-[1.125rem] border border-warn bg-warn-soft p-3.5">
          <p className="text-warn">
            <strong>Log first</strong>: the engine proposes nothing until these Sessions are logged.
          </p>
          {missingLogs.map(({ sessionId, date, day, time, discipline, what }, index) => (
            <article key={index} className="flex flex-col gap-2 rounded-md bg-card p-3">
              <p>{`${day} ${time} ${discipline}: ${what}`}</p>
              {sessionId && date && (
                <div className="grid grid-cols-2 gap-2">
                  <Button asChild>
                    <Link to={`/sessions/${sessionId}/${date}`}>Log it</Link>
                  </Button>
                  <Button
                    variant="secondary"
                    disabled={write.isPending}
                    onClick={() => send({ action: 'skip', ref: { sessionId, date } })}
                  >
                    I didn't do it
                  </Button>
                </div>
              )}
            </article>
          ))}
        </div>
      ) : proposals === 0 ? (
        <p className="text-muted-foreground">No Adjustments for the next 24 h.</p>
      ) : (
        <>
          <p className="text-muted-foreground">Decide the proposed change</p>
          <Adjustments title="For this Session" list={adjustments.forThis} write={write} />
          <Adjustments
            title="Other Adjustments in the next 24 h"
            list={adjustments.other}
            write={write}
          />
        </>
      )}
    </Step>
  )
  // A change waiting to be decided comes first: decide, then log.
  const decideFirst = missingLogs.length === 0 && proposals > 0

  return (
    <>
      <header className="flex items-center gap-3">
        <SessionBadge fixed={fixed}>{occurrence.badge}</SessionBadge>
        <div>
          <h1 className="text-[1.625rem] leading-tight font-bold">{occurrence.title}</h1>
          <p className="text-muted-foreground tabular-nums">
            {`${occurrence.day} · ${occurrence.time} · ${occurrence.minutes} min${fixed ? ' · Fixed' : ''}`}
          </p>
        </div>
      </header>

      {occurrence.change && <p className="font-bold">{occurrence.change}</p>}
      {occurrence.reduced && (
        <p className="font-bold">Adjusted: You removed one set for this Session only.</p>
      )}
      {occurrence.adjustmentsNotShown && (
        <p className="font-bold">Adjustments are not shown for occurrences before last week</p>
      )}

      {accumulation.length > 0 && (
        <section className="flex flex-col gap-2 rounded-[1.125rem] border border-warn bg-warn-soft p-3.5 text-warn">
          <h2 className="text-[1.05rem] font-bold">Before this Session</h2>
          <p>This Session places high demand on:</p>
          {accumulation.map((signal) => (
            <p key={signal.axis}>
              <strong>{signal.label}</strong>{' '}
              <span>{signal.recent} hard Sessions logged in the 7 days before this Session.</span>
              {signal.sustained && (
                <span> This pattern continued: {signal.previous} in the 7 days before that.</span>
              )}
            </p>
          ))}
          <p className="text-xs">
            Only logged Sessions count. Consider doing one less set if you want to ease the load.
          </p>
        </section>
      )}

      {occurrence.exercises.length > 0 && (
        <Card size="sm">
          <CardContent>
            <ExerciseList exercises={occurrence.exercises} />
          </CardContent>
        </Card>
      )}

      {write.error && !logError && (
        <Alert>
          <AlertDescription>{write.error.message}</AlertDescription>
        </Alert>
      )}
      {occurrence.logged && <p className="font-bold">Logged: {occurrence.logged}</p>}
      {occurrence.status === 'skipped' && <p className="font-bold">Skipped</p>}

      <ol className="mt-1 [counter-reset:step]">
        {decideFirst && adjustmentsStep}

        {occurrence.removeSetChoices.length > 0 && (
          <Step key="remove-set" title="Remove one set">
            <p className="text-muted-foreground">
              Choose one exercise for this Session only. Your recurring Plan stays the same.
            </p>
            {occurrence.removeSetChoices.map(({ exercise, name, dose }) => (
              <Button
                key={exercise}
                variant="secondary"
                className="whitespace-normal"
                disabled={write.isPending}
                onClick={() => send({ action: 'remove-set', body: { exercise } })}
              >
                {`${name} · ${dose} − 1 set`}
              </Button>
            ))}
          </Step>
        )}

        {canLog && (
          <Step key="log" title="Log it">
            <Card size="sm">
              <CardContent>
                <LogForm
                  occurrence={occurrence}
                  error={logError}
                  pending={write.isPending}
                  onLog={(body) => send({ action: 'log', body })}
                />
              </CardContent>
            </Card>
            {canSkip && (
              <Button
                variant="ghost"
                disabled={write.isPending}
                onClick={() => send({ action: 'skip' })}
              >
                I didn't do it
              </Button>
            )}
          </Step>
        )}

        {!decideFirst && adjustmentsStep}

        {canSkip && !canLog && (
          <Step key="after" title="Log it after training">
            <p className="text-muted-foreground">You can log it once it starts.</p>
            <Button
              variant="secondary"
              disabled={write.isPending}
              onClick={() => send({ action: 'skip' })}
            >
              I won't do it
            </Button>
          </Step>
        )}
      </ol>
    </>
  )
}

// The keys of the steps keep what was entered in the log when the order changes.
function Step({ title, children }: { title: string; children: ReactNode }) {
  return (
    <li className="relative flex flex-col gap-2.5 pb-5 pl-10 [counter-increment:step] before:absolute before:top-0 before:left-0 before:grid before:size-7 before:place-items-center before:rounded-full before:bg-foreground before:text-sm before:font-bold before:text-background before:content-[counter(step)] not-last:after:absolute not-last:after:top-8 not-last:after:bottom-1 not-last:after:left-[13.5px] not-last:after:w-px not-last:after:bg-input">
      <h2 className="mt-0.5 text-[1.05rem] font-bold">{title}</h2>
      {children}
    </li>
  )
}

type ListProps = { title: string; list: Adjustment[]; write: Props['write'] }

function Adjustments({ title, list, write }: ListProps) {
  if (list.length === 0) return null
  return (
    <section className="flex flex-col gap-2">
      <h3 className="font-bold">{title}</h3>
      {list.map((adjustment) => {
        const { key } = adjustment
        return (
          <AdjustmentCard
            key={JSON.stringify(key)}
            adjustment={adjustment}
            pending={write.isPending}
            onAccept={() => write.mutate({ action: 'adjustments/accept', body: { key } })}
            onReject={(reason) =>
              write.mutate({
                action: 'adjustments/reject',
                body: { key, ...(reason && { reason }) },
              })
            }
          />
        )
      })}
    </section>
  )
}
