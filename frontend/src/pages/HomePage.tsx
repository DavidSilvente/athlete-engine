import { Fragment } from 'react'
import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import type { WeekDay } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { DaySessions } from '@/components/day'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

export default function HomePage() {
  const { data: home, error } = useHome()
  if (!home) {
    return error ? (
      <Alert variant="destructive">
        <AlertDescription>{error.message}</AlertDescription>
      </Alert>
    ) : (
      <p>Loading…</p>
    )
  }

  const { next, decision, week, today, coming } = home
  return (
    <>
      <div>
        <p className="text-muted-foreground">{home.greeting}</p>
        <h1 className="text-[1.625rem] leading-tight font-bold">
          {next ? (
            <Link to={`/sessions/${next.sessionId}/${next.date}`}>{next.headline}</Link>
          ) : (
            'Nothing planned ahead'
          )}
        </h1>
      </div>

      {decision && (
        <section className="flex flex-col items-start gap-2 rounded-[1.375rem] bg-primary p-4 text-primary-foreground **:focus-visible:outline-primary-foreground">
          <h2 className="text-[0.8rem] font-bold tracking-wider uppercase">{decision.title}</h2>
          <p className="font-semibold">{decision.line}</p>
          {decision.sessionId && decision.date && (
            <Button
              asChild
              className="mt-1 min-h-11 bg-primary-foreground text-primary hover:bg-accent"
            >
              <Link to={`/sessions/${decision.sessionId}/${decision.date}`}>{decision.action}</Link>
            </Button>
          )}
        </section>
      )}

      <nav aria-label="Days of this week" className="grid grid-cols-7 gap-1.5">
        {week.days.map((day) => (
          <WeekDayLink key={day.date} day={day} />
        ))}
      </nav>

      <section className="flex flex-col gap-2.5">
        <div className="mt-2 flex items-baseline justify-between gap-3">
          <h2 className="text-[1.05rem] font-bold">Today</h2>
          {today.label !== 'Today' && (
            <p className="text-sm text-muted-foreground">{today.label}</p>
          )}
        </div>
        {today.sessions.length === 0 && today.unplanned.length === 0 && (
          <p className="text-muted-foreground">Rest</p>
        )}
        <DaySessions day={today} />
      </section>

      {coming.length > 0 && (
        <section className="flex flex-col gap-2.5">
          <h2 className="mt-2 text-[1.05rem] font-bold">Coming up</h2>
          {coming.map((day) => (
            <DaySessions key={day.date} day={day} prefix={`${day.label} · `} />
          ))}
        </section>
      )}

      <section className="flex flex-col gap-2.5">
        <div className="mt-2 flex items-baseline justify-between gap-3">
          <h2 className="text-[1.05rem] font-bold">This week</h2>
          <p className="text-sm text-muted-foreground">{week.adherence}</p>
        </div>
        <nav aria-label="More" className="flex flex-wrap gap-2">
          {screens.map(({ to, label }) => (
            <Link
              key={to}
              to={to}
              className="flex min-h-11 flex-[1_1_8rem] items-center justify-center rounded-[0.875rem] border bg-card p-2 text-center text-sm font-bold"
            >
              {label}
            </Link>
          ))}
        </nav>
      </section>
    </>
  )
}

const screens = [
  { to: '/plan', label: 'Full week' },
  { to: '/sessions/unplanned', label: 'Log Unplanned' },
  { to: '/stats', label: 'Stats' },
  { to: '/plan/edit', label: 'Edit Plan' },
  { to: '/priority', label: 'Priority' },
]

const markTones = {
  Fixed: { outline: 'rounded-full border-fixed', filled: 'bg-fixed' },
  prescribed: { outline: 'rounded-[2px] border-prescribed', filled: 'bg-prescribed' },
  Unplanned: { outline: 'rounded-full border-muted-foreground', filled: 'bg-muted-foreground' },
}

function WeekDayLink({ day }: { day: WeekDay }) {
  return (
    <Link
      to={`/plan#${day.date}`}
      aria-current={day.today ? 'date' : undefined}
      className="min-h-16 rounded-[0.875rem] border bg-card py-2 text-center aria-[current]:border-foreground aria-[current]:bg-foreground aria-[current]:text-background"
    >
      <span className="block text-[0.7rem] font-semibold">{day.weekday}</span>
      <b className="block">{day.dayOfMonth}</b>
      <span
        className={cn(
          'mx-auto mt-1 flex min-h-2 w-fit justify-center gap-[3px]',
          day.today && day.marks.length > 0 && 'rounded-full bg-card px-1 py-0.5',
        )}
      >
        {day.marks.map(({ title, kind, logged }, index) => (
          <Fragment key={index}>
            <i
              aria-hidden="true"
              className={cn(
                'size-2 border-2',
                markTones[kind].outline,
                logged && markTones[kind].filled,
              )}
            />
            <span className="sr-only">
              {title}, {kind}, {logged ? 'logged' : 'not logged'};{' '}
            </span>
          </Fragment>
        ))}
      </span>
    </Link>
  )
}
