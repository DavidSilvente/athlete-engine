import { Fragment } from 'react'
import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import type { Day, SessionSummary, WeekDay } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { ExerciseList, SessionBadge } from '@/components/session'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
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

function DaySessions({ day, prefix = '' }: { day: Day; prefix?: string }) {
  return (
    <>
      {day.sessions.map((session) => (
        <SessionCard key={session.sessionId} session={session} prefix={prefix} />
      ))}
      {day.unplanned.map((unplanned, index) => (
        <Card key={index} size="sm">
          <CardContent className="flex items-center gap-3">
            <div className="flex-1">
              <p className="font-bold">{unplanned.title}</p>
              <p className="text-muted-foreground tabular-nums">
                {prefix}
                {unplanned.time} · {unplanned.minutes} min · {unplanned.logged}
              </p>
            </div>
            <Chip label="Unplanned" />
          </CardContent>
        </Card>
      ))}
    </>
  )
}

const chipTones: Record<string, string> = {
  Logged: 'bg-prescribed-soft text-prescribed',
  Proposal: 'bg-warn-soft text-warn',
  Adjusted: 'bg-warn-soft text-warn',
  Skipped: 'bg-border text-muted-foreground',
}

function Chip({ label }: { label: string }) {
  return (
    <Badge className={cn('h-auto py-1 font-bold', chipTones[label] ?? 'bg-accent text-primary')}>
      {label}
    </Badge>
  )
}

function SessionCard({ session, prefix }: { session: SessionSummary; prefix: string }) {
  return (
    <Link className="block rounded-[1.125rem]" to={`/sessions/${session.sessionId}/${session.date}`}>
      <Card
        size="sm"
        className={cn('border-l-4', session.fixed ? 'border-l-fixed' : 'border-l-prescribed')}
      >
        <CardContent className="flex flex-col gap-3">
          <div className="flex items-center gap-3">
            <SessionBadge fixed={session.fixed}>{session.badge}</SessionBadge>
            <div className="flex-1">
              <p className="text-base font-bold">{session.title}</p>
              <p className="text-muted-foreground tabular-nums">
                {prefix}
                {session.time} · {session.logged ?? `${session.minutes} min`}
              </p>
            </div>
            <Chip label={session.chip} />
          </div>
          {session.logged === null && session.exercises.length > 0 && (
            <ExerciseList exercises={session.exercises} className="border-t pt-3" />
          )}
        </CardContent>
      </Card>
    </Link>
  )
}
