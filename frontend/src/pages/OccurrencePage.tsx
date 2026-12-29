import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { useOccurrence, useOccurrenceWrite, type Write } from '@/api/queries'
import type { Adjustment, Occurrence, OccurrenceRef } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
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
      <Link className="underline" to="/">
        ← Home
      </Link>
      {occurrence ? (
        <Loaded occurrence={occurrence} write={write} />
      ) : error instanceof ApiError && error.status === 404 ? (
        <>
          <h1 className="text-2xl font-semibold">Not found</h1>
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

  return (
    <>
      <header className="flex items-center gap-3">
        <Badge variant={fixed ? 'default' : 'secondary'} aria-hidden="true">
          {occurrence.badge}
        </Badge>
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">{occurrence.title}</h1>
          <p className="text-muted-foreground">
            {`${occurrence.day} · ${occurrence.time} · ${occurrence.minutes} min${fixed ? ' · Fixed' : ''}`}
          </p>
        </div>
      </header>

      {occurrence.change && <p>{occurrence.change}</p>}
      {occurrence.reduced && <p>Adjusted: You removed one set for this Session only.</p>}
      {occurrence.adjustmentsNotShown && (
        <p>Adjustments are not shown for occurrences before last week</p>
      )}

      {accumulation.length > 0 && (
        <Card size="sm">
          <CardContent className="flex flex-col gap-2">
            <h2 className="text-base font-medium">Before this Session</h2>
            <p>This Session places high demand on:</p>
            {accumulation.map((signal) => (
              <p key={signal.axis}>
                <strong>{signal.label}</strong>{' '}
                <span>{signal.recent} hard Sessions logged in the 7 days before this Session.</span>
                {signal.sustained && (
                  <span>
                    {' '}
                    This pattern continued: {signal.previous} in the 7 days before that.
                  </span>
                )}
              </p>
            ))}
            <p className="text-muted-foreground">
              Only logged Sessions count. Consider doing one less set if you want to ease the load.
            </p>
          </CardContent>
        </Card>
      )}

      {occurrence.exercises.length > 0 && (
        <Card size="sm">
          <CardContent>
            <ul>
              {occurrence.exercises.map((exercise) => (
                <li key={exercise.name} className="flex justify-between gap-2">
                  <span>{exercise.name}</span>
                  <span>{exercise.dose}</span>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      )}

      {write.error && !logError && (
        <Alert>
          <AlertDescription>{write.error.message}</AlertDescription>
        </Alert>
      )}
      {occurrence.logged && <p>Logged: {occurrence.logged}</p>}
      {occurrence.status === 'skipped' && <p>Skipped</p>}

      {occurrence.removeSetChoices.length > 0 && (
        <section className="flex flex-col gap-2">
          <h2 className="text-lg font-medium">Remove one set</h2>
          <p className="text-muted-foreground">
            Choose one exercise for this Session only. Your recurring Plan stays the same.
          </p>
          {occurrence.removeSetChoices.map(({ exercise, name, dose }) => (
            <Button
              key={exercise}
              variant="secondary"
              disabled={write.isPending}
              onClick={() => send({ action: 'remove-set', body: { exercise } })}
            >
              {`${name} · ${dose} − 1 set`}
            </Button>
          ))}
        </section>
      )}

      {canLog && (
        <section className="flex flex-col gap-3">
          <h2 className="text-lg font-medium">Log it</h2>
          <LogForm
            occurrence={occurrence}
            error={logError}
            pending={write.isPending}
            onLog={(body) => send({ action: 'log', body })}
          />
          {canSkip && (
            <Button
              variant="ghost"
              disabled={write.isPending}
              onClick={() => send({ action: 'skip' })}
            >
              I didn't do it
            </Button>
          )}
        </section>
      )}

      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-medium">Adjustments</h2>
        {missingLogs.length > 0 ? (
          <>
            <p>
              <strong>Log first</strong>: the engine proposes nothing until these Sessions are
              logged.
            </p>
            {missingLogs.map(({ sessionId, date, day, time, discipline, what }, index) => (
              <article key={index} className="flex flex-col items-start gap-2">
                <p>{`${day} ${time} ${discipline}: ${what}`}</p>
                {sessionId && date && (
                  <div className="flex gap-2">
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
          </>
        ) : adjustments.forThis.length === 0 && adjustments.other.length === 0 ? (
          <p>No Adjustments for the next 24 h.</p>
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
      </section>

      {canSkip && !canLog && (
        <section className="flex flex-col items-start gap-2">
          <h2 className="text-lg font-medium">Log it after training</h2>
          <p className="text-muted-foreground">You can log it once it starts.</p>
          <Button
            variant="secondary"
            disabled={write.isPending}
            onClick={() => send({ action: 'skip' })}
          >
            I won't do it
          </Button>
        </section>
      )}
    </>
  )
}

type ListProps = { title: string; list: Adjustment[]; write: Props['write'] }

function Adjustments({ title, list, write }: ListProps) {
  if (list.length === 0) return null
  return (
    <section className="flex flex-col gap-2">
      <h3 className="font-medium">{title}</h3>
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
