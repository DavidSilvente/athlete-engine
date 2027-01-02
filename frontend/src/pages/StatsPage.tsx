import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { Area, Done, Week, WeekTotal } from '@/api/stats'
import { BodyFigure } from '@/components/BodyFigure'
import { Title } from '@/components/screen'
import { MissingLog, WeekScreen, type PlannedStats } from '@/components/week'
import { feltHard } from '@/lib/effort'
import {
  allDays,
  daysAt,
  describeDay,
  loadOn,
  todayOf,
  weekdays,
  zones,
} from '@/lib/load'
import { capitalised, daysBetween, duration, weekRange } from '@/lib/time'
import { cn } from '@/lib/utils'

export default function StatsPage() {
  return <WeekScreen name="Mi semana">{(stats) => <MyWeek {...stats} />}</WeekScreen>
}

function MyWeek({ week, weeks, missing }: PlannedStats) {
  const [current, ...earlier] = weeks
  const { planned, completed, minutes } = current
  const hardDays = daysAt('hard', week.areas).length
  return (
    <>
      <p className="text-muted-foreground">Semana {weekRange(week.monday)}</p>
      <Title>{headline(week)}</Title>

      <ol aria-label="Tu semana, día a día" className="-mx-2 mt-4 grid grid-cols-7 gap-1">
        {weekdays.map(({ name, letter }, day) => (
          <li
            key={name}
            className={cn(
              'flex flex-col items-center gap-1 text-sm font-semibold text-muted-foreground',
              day > todayOf(week) && 'opacity-55',
            )}
          >
            <BodyFigure
              load={loadOn(week.areas, [day])}
              label={describeDay(week, day)}
              className="h-28 w-full"
            />
            <span aria-hidden="true">{letter}</span>
          </li>
        ))}
      </ol>
      <MissingLog missing={missing} />

      <ul aria-label="Resumen" className="mt-5 flex justify-between gap-3 text-muted-foreground">
        <Figure value={duration(minutes)}>entrenadas</Figure>
        {planned > 0 ? (
          <Figure value={`${completed} de ${planned}`}>del plan</Figure>
        ) : (
          <Figure value="–">nada en el plan</Figure>
        )}
        <Figure value={String(hardDays)}>{hardDays === 1 ? 'día fuerte' : 'días fuertes'}</Figure>
      </ul>
      {current.decided > 0 && (
        <p className="mt-3 text-muted-foreground">{capitalised(acceptedText(current))}.</p>
      )}

      {week.sessions.length > 0 && <HoursPerDay week={week} />}
      {earlier.length > 0 && <LastWeeks weeks={weeks} />}

      <Section heading="La que viene">
        <nav aria-label="Preparar la semana" className="flex flex-col">
          <Onward to="/plan/edit">Ver y editar la semana</Onward>
          <Onward to="/priority">Qué deporte va primero</Onward>
        </nav>
      </Section>
    </>
  )
}

/** Names the week after the zone with the most hard days; the whole body only when alone. */
function headline({ areas, sessions }: Week) {
  if (sessions.length === 0) return 'Aún no has registrado nada esta semana'
  const counted = zones.map(({ name, axis }) => ({
    name: name.toLowerCase(),
    axis,
    days: daysAt('hard', areas.filter(ofAxis(axis))).length,
  }))
  const parts = counted.filter(({ axis }) => axis !== 'SYSTEMIC')
  const most = Math.max(...parts.map(({ days }) => days))
  const named =
    most > 0
      ? parts.filter(({ days }) => days === most)
      : counted.filter(({ days }) => days > 0)
  return named.length > 0
    ? `Semana de ${named.map(({ name }) => name).join(' y ')}`
    : 'Ningún día fuerte por ahora'
}

const ofAxis = (axis: Area['axis']) => (area: Area) => area.axis === axis

const acceptedText = ({ accepted, decided }: WeekTotal) =>
  `aceptaste ${accepted} de ${decided} ${decided === 1 ? 'cambio propuesto' : 'cambios propuestos'}`

function Figure({ value, children }: { value: string; children: string }) {
  return (
    <li>
      <b className="block text-[1.75rem] leading-tight font-extrabold tracking-tight text-foreground tabular-nums">
        {value}
      </b>
      {children}
    </li>
  )
}

function Section({ heading, children }: { heading: string; children: ReactNode }) {
  return (
    <section className="mt-7">
      <h2 className="text-lg font-bold">{heading}</h2>
      {children}
    </section>
  )
}

const sum = (sessions: Done[]) => sessions.reduce((total, { minutes }) => total + minutes, 0)

function HoursPerDay({ week: { monday, sessions } }: { week: Week }) {
  const days = allDays.map((day) => {
    const done = sessions.filter(({ date }) => daysBetween(monday, date) === day)
    const hard = sum(done.filter(({ effort }) => feltHard(effort)))
    return { day, total: sum(done), hard }
  })
  const longest = Math.max(...days.map(({ total }) => total))
  const label = days
    .filter(({ total }) => total > 0)
    .map(({ day, total, hard }) => {
      const red =
        hard === 0 ? '' : hard === total ? ', todo en rojo' : `, de ellas ${duration(hard)} en rojo`
      return `${weekdays[day].name.toLowerCase()}, ${duration(total)}${red}`
    })
    .join('; ')
  return (
    <Section heading="Horas por día">
      <p className="text-sm text-muted-foreground">En rojo, los entrenos duros o a tope</p>
      <div role="img" aria-label={capitalised(label)} className="mt-3 grid grid-cols-7 gap-2">
        {days.map(({ day, total, hard }) => (
          <div key={day} className="text-center text-sm font-semibold text-muted-foreground">
            <div className="flex h-36 flex-col justify-end gap-0.5 border-b pb-px">
              {total > 0 && (
                <span className="text-xs whitespace-nowrap text-foreground">{duration(total)}</span>
              )}
              <Bar share={hard / longest} className="bg-hard" />
              <Bar share={(total - hard) / longest} className="bg-input" />
            </div>
            {weekdays[day].letter}
          </div>
        ))}
      </div>
    </Section>
  )
}

function Bar({ share, className }: { share: number; className: string }) {
  if (share === 0) return null
  return (
    <div className={cn('min-h-1 rounded-md', className)} style={{ height: `${share * 7}rem` }} />
  )
}

const SHOWN_WEEKS = 5

function LastWeeks({ weeks }: { weeks: WeekTotal[] }) {
  const shown = weeks.slice(0, SHOWN_WEEKS)
  const longest = Math.max(1, ...shown.map(({ minutes }) => minutes))
  return (
    <Section heading="Tus últimas semanas">
      <ol aria-label="Horas de tus últimas semanas" className="mt-3 grid grid-cols-5 gap-2.5">
        {shown
          .map(({ monday, minutes }, ago) => (
            <li
              key={monday}
              className={cn(
                'flex h-40 flex-col justify-end text-center text-[0.8125rem] text-muted-foreground',
                ago === 0 && 'font-bold text-foreground',
              )}
            >
              <span>{duration(minutes)}</span>
              <span
                aria-hidden="true"
                className={cn('my-1 min-h-1 rounded-md', ago === 0 ? 'bg-foreground' : 'bg-input')}
                style={{ height: `${(minutes / longest) * 7}rem` }}
              />
              <span>{ago === 0 ? 'esta' : ago === 1 ? 'pasada' : `hace ${ago}`}</span>
            </li>
          ))
          .reverse()}
      </ol>
      <details className="mt-2">
        <summary className="flex min-h-11 cursor-pointer items-center font-semibold underline underline-offset-3">
          Semanas anteriores, una a una
        </summary>
        <ul>
          {weeks.slice(1).map((past) => (
            <li key={past.monday} className="border-b py-2.5">
              <b className="block">{capitalised(weekRange(past.monday))}</b>
              <span className="text-muted-foreground">
                {[
                  duration(past.minutes),
                  past.planned > 0
                    ? `${past.completed} de ${past.planned} del plan`
                    : 'nada en el plan',
                  ...(past.decided > 0 ? [acceptedText(past)] : []),
                ].join(' · ')}
              </span>
            </li>
          ))}
        </ul>
      </details>
    </Section>
  )
}

function Onward({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} className="flex min-h-13 items-center justify-between border-b font-semibold">
      {children}
      <span aria-hidden="true">›</span>
    </Link>
  )
}
