import { useEffect } from 'react'
import { Link, useLocation } from 'react-router'
import { usePlan, type Plan, type PlanSession } from '@/api/plan'
import { Back, Cta, Problem, Screen, textLink, Title } from '@/components/screen'
import { feelOf } from '@/lib/effort'
import { sessionPath, shortTitle, unplannedPath } from '@/lib/session'
import { capitalised, clock, fullDay, weekRange } from '@/lib/time'
import { cn } from '@/lib/utils'
import Doses from './session/Doses'

/** This week's Plan, day by day: what was done of it and what is left. */
export default function PlanPage() {
  const { data: plan, error } = usePlan()
  const { hash, key } = useLocation()
  const loaded = plan !== undefined

  // The days arrive after the address does, so the browser cannot scroll to one by itself.
  useEffect(() => {
    if (loaded && hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [loaded, hash, key])

  return (
    <Screen>
      <Back />
      <Title>Tu semana</Title>
      {plan ? <Days {...plan} /> : error ? <Problem error={error} /> : <p>Cargando…</p>}
    </Screen>
  )
}

function Days({ today, days }: Plan) {
  return (
    <>
      <p className="text-muted-foreground">{capitalised(weekRange(days[0].date))}</p>
      {days.map(({ date, sessions }) => (
        <section
          key={date}
          id={date}
          aria-current={date === today ? 'date' : undefined}
          className="mt-6 scroll-mt-4"
        >
          <div className="flex items-center justify-between gap-3">
            <h2 className={cn('text-lg font-bold', date < today && 'text-muted-foreground')}>
              {fullDay(date)}
            </h2>
            {date === today && (
              <span className="rounded-full bg-foreground px-3 py-0.5 text-sm font-bold text-background">
                Hoy
              </span>
            )}
          </div>
          {sessions.length === 0 ? (
            <p className="mt-1 text-muted-foreground">Descanso</p>
          ) : (
            <ul className="mt-2 flex flex-col gap-2">
              {sessions.map((session) => (
                <Session
                  key={`${session.sessionId} ${session.time}`}
                  session={session}
                  past={date < today}
                />
              ))}
            </ul>
          )}
        </section>
      ))}

      <Cta asChild quiet className="mt-8">
        <Link to="/plan/edit">Editar mi semana tipo</Link>
      </Cta>
      <Link to="/sessions/unplanned" className={cn(textLink, 'mt-2 self-center')}>
        He entrenado otra cosa
      </Link>
    </>
  )
}

function Session({ session, past }: { session: PlanSession; past: boolean }) {
  const { sessionId, date, time, minutes, title, fixed, prescription } = session
  const { word, tone } = state(session, past)
  return (
    <li className="rounded-2xl bg-card px-4">
      <Link
        to={sessionId ? sessionPath({ sessionId, date }) : unplannedPath({ date, time })}
        className="flex min-h-16 items-center justify-between gap-3 py-2"
      >
        <span>
          <b className="block">{shortTitle(title)}</b>{' '}
          <span className="text-muted-foreground tabular-nums">
            {`${clock(time)} · ${minutes} min${fixed ? ' · a hora fija' : ''}`}
          </span>
        </span>{' '}
        <span className="flex shrink-0 items-center gap-2">
          <span className={cn('font-semibold', tone)}>{word}</span>
          <span aria-hidden="true" className="text-muted-foreground">
            ›
          </span>
        </span>
      </Link>
      {prescription.length > 0 && (
        <details className="border-t">
          <summary className="min-h-11 cursor-pointer content-center text-muted-foreground">
            Ver los ejercicios
          </summary>
          <Doses doses={prescription} />
        </details>
      )}
    </li>
  )
}

/** Where the Session stands, when there is something to say of it. */
function state({ status, effort, change }: PlanSession, past: boolean) {
  if (status === 'logged') return { word: effort === null ? 'A medias' : feelOf(effort) }
  if (status === 'skipped') return { word: 'No hecho', tone: 'text-muted-foreground' }
  if (past) return { word: 'Sin apuntar', tone: 'text-warn' }
  if (change === 'proposed') return { word: 'Por decidir', tone: 'text-warn' }
  return { word: change === 'changed' ? 'Cambiado' : '', tone: 'text-muted-foreground' }
}
