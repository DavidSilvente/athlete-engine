import type { ReactNode } from 'react'
import { Link, useNavigate } from 'react-router'
import { useHome, useOccurrenceWrite } from '@/api/queries'
import type { Home, SessionFact } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { Cta, Problem, Screen, textLink, Title } from '@/components/screen'
import { feelOf } from '@/lib/effort'
import { describe, levelText, recentLoad, zones } from '@/lib/load'
import { sessionPath, shortTitle } from '@/lib/session'
import { capitalised, clock, daysBetween, fullDay, relativeDay } from '@/lib/time'
import { cn } from '@/lib/utils'

export default function TodayPage() {
  const { data: home, error } = useHome()
  return (
    <Screen>
      {home ? <Today {...home} /> : error ? <Problem error={error} /> : <p>Cargando…</p>}
    </Screen>
  )
}

function Today(home: Home) {
  const { missing, recent, today } = home
  const day = home.now.slice(0, 10)
  const done = today.filter(({ status }) => status === 'logged' || status === 'skipped')
  return (
    <>
      <p className="text-muted-foreground">{fullDay(day)}</p>
      {missing.length > 1 ? (
        <SeveralMissing missing={missing} day={day} />
      ) : (
        <>
          <Title>Así llega tu cuerpo a hoy</Title>
          <Body recent={recent} day={day} />
          <Now {...home} day={day} />
        </>
      )}

      <Link to="/sessions/unplanned" className={cn(textLink, 'mt-2 self-center')}>
        He entrenado otra cosa
      </Link>

      {done.length > 0 && (
        <>
          <h2 className="mt-5 text-xl font-bold">Hoy</h2>
          <ul aria-label="Hoy" className="mt-1">
            {done.map((session, index) => (
              <Done key={index} {...session} />
            ))}
          </ul>
        </>
      )}
      <Link to="/plan" className={cn(textLink, 'mt-3 self-center text-muted-foreground')}>
        Ver toda la semana
      </Link>
    </>
  )
}

/** The figure, with each zone's load next to it and the Session that put it there. */
function Body({ recent, day }: { recent: Home['recent']; day: string }) {
  const load = recentLoad(recent)
  return (
    <div className="my-4 grid grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)] items-center gap-3">
      <BodyFigure load={load} label={describe(load)} className="h-85 w-full" />
      <ul className="flex flex-col gap-4">
        {zones.map(({ zone, axis, name }) => {
          const cause = recent.find((area) => area.axis === axis)?.session
          return (
            <li key={zone} className="flex flex-col">
              <b>{name}</b>
              <span
                className={cn(
                  'font-semibold',
                  { hard: 'text-hard-text', moderate: 'text-warn', '': 'text-muted-foreground' }[
                    load[zone]
                  ],
                )}
              >
                {capitalised(levelText[load[zone]])}
              </span>
              {cause && (
                <span className="text-sm text-muted-foreground">
                  {`${shortTitle(cause.title)} ${ofDay(day, cause.date)}`}
                </span>
              )}
            </li>
          )
        })}
      </ul>
    </div>
  )
}

/** E.g. "de hoy" or "del martes". */
const ofDay = (today: string, date: string) => `de ${relativeDay(today, date)}`.replace('de el', 'del')

/** E.g. "Boxing, 9:00" or, on another day, "Boxing, ayer a las 9:00". */
function nameAndTime({ title, date, time }: SessionFact, day: string) {
  const when = date === day ? clock(time) : `${relativeDay(day, date)} a las ${clock(time)}`
  return `${shortTitle(title)}, ${when}`
}

/** The one thing that matters now: a log that is missing, a change to decide or what comes next. */
function Now({ now, missing: [missing], pending: [pending], next, day }: Home & { day: string }) {
  const main = missing ?? pending
  return (
    <>
      <section className="rounded-3xl bg-card p-4">
        {missing ? (
          <ToLog session={missing} now={now} day={day} />
        ) : pending ? (
          <Act
            heading={nameAndTime(pending, day)}
            text="Choca con lo que ya has hecho. Decide qué hacer con él."
            to={pathOf(pending)}
          >
            Ver las opciones
          </Act>
        ) : next ? (
          <Act heading={nameAndTime(next, day)} text={`${next.minutes} min`} to={pathOf(next)} quiet>
            Ver el entreno
          </Act>
        ) : (
          <Act
            heading="Semana libre"
            text="No tienes nada en las próximas dos semanas."
            to="/plan/edit"
            quiet
          >
            Escribir mi semana
          </Act>
        )}
      </section>
      {main && next && pathOf(next) !== pathOf(main) && (
        <Link
          to={pathOf(next)!}
          className="mt-3 flex min-h-14 items-center justify-between gap-3 rounded-2xl border px-4 py-2"
        >
          <b>
            {next.date === day ? 'Luego' : capitalised(relativeDay(day, next.date))}:{' '}
            {shortTitle(next.title)}
          </b>
          <span className="shrink-0 text-muted-foreground tabular-nums">
            {clock(next.time)} · {next.minutes} min
          </span>
        </Link>
      )}
    </>
  )
}

const pathOf = ({ sessionId, date }: SessionFact) =>
  sessionId === null ? undefined : sessionPath({ sessionId, date })

function ToLog({ session, now, day }: { session: SessionFact; now: string; day: string }) {
  const heading = nameAndTime(session, day)
  if (!session.sessionId) return <Act heading={heading} text="Está apuntado a medias." />
  const going = minutesSince(session, now) < (session.minutes ?? 0)
  return (
    <Act
      heading={heading}
      text={
        going
          ? 'Ya ha empezado. Cuando acabes, cuéntalo aquí.'
          : 'Ya ha terminado. ¿Qué tal ha ido?'
      }
      to={pathOf(session)}
    >
      Contar cómo ha ido
    </Act>
  )
}

function minutesSince({ date, time }: SessionFact, now: string) {
  const minutes = (clockTime: string) => {
    const [hours, rest] = clockTime.split(':').map(Number)
    return hours * 60 + rest
  }
  return daysBetween(date, now.slice(0, 10)) * 24 * 60 + minutes(now.slice(11)) - minutes(time)
}

function Act({
  heading,
  text,
  to,
  quiet,
  children,
}: {
  heading: string
  text: string
  to?: string
  quiet?: boolean
  children?: ReactNode
}) {
  return (
    <>
      <h2 className="text-xl font-bold">{heading}</h2>
      <p className="text-muted-foreground">{text}</p>
      {to && (
        <Cta asChild quiet={quiet} className="mt-3">
          <Link to={to}>{children}</Link>
        </Cta>
      )}
    </>
  )
}

const counts = ['', '', 'dos', 'tres', 'cuatro', 'cinco']

function SeveralMissing({ missing, day }: { missing: SessionFact[]; day: string }) {
  const count = counts[missing.length] ?? String(missing.length)
  return (
    <>
      <Title>{`Te faltan ${count} entrenos por apuntar`}</Title>
      <p className="mt-2.5 text-muted-foreground">
        Sin ellos, tu muñeco está incompleto y no puedo proponerte cambios.
      </p>
      <div className="mt-3">
        {missing.map((session, index) => (
          <section key={index} className="flex flex-col gap-3 border-b py-5">
            <div>
              <h2 className="text-xl font-bold">{shortTitle(session.title)}</h2>
              <p className="text-muted-foreground">
                {capitalised(relativeDay(day, session.date))}, {clock(session.time)}
                {session.minutes && ` · ${session.minutes} min`}
              </p>
            </div>
            {session.sessionId ? (
              <Answers sessionId={session.sessionId} date={session.date} />
            ) : (
              <p>Está apuntado a medias.</p>
            )}
          </section>
        ))}
      </div>
    </>
  )
}

function Answers(ref: { sessionId: string; date: string }) {
  const write = useOccurrenceWrite(ref)
  const navigate = useNavigate()
  return (
    <>
      <Problem error={write.error} />
      <div className="grid grid-cols-[1.5fr_1fr] gap-2">
        <Cta asChild className="px-3 text-base">
          <Link to={sessionPath(ref)}>Contar cómo fue</Link>
        </Cta>
        <Cta
          quiet
          className="px-3 text-base"
          disabled={write.isPending}
          onClick={() =>
            write.mutate({ action: 'skip' }, { onSuccess: () => navigate(sessionPath(ref)) })
          }
        >
          No lo hice
        </Cta>
      </div>
    </>
  )
}

function Done({ sessionId, date, title, minutes, effort, status }: SessionFact) {
  const row = (
    <>
      <b>{shortTitle(title)}</b>
      <span className="text-muted-foreground tabular-nums">
        {status === 'skipped'
          ? 'No hecho'
          : `${minutes} min${effort === null ? '' : ` · ${feelOf(effort)}`}`}
      </span>
    </>
  )
  const layout = 'flex min-h-12 items-center justify-between gap-3'
  return (
    <li className="border-b">
      {sessionId ? (
        <Link to={sessionPath({ sessionId, date })} className={layout}>
          {row}
        </Link>
      ) : (
        <p className={layout}>{row}</p>
      )}
    </li>
  )
}
