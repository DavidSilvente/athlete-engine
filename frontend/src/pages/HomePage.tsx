import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import type { Day, SessionSummary } from '@/api/types'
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

  const { decision, today, coming } = home
  return (
    <>
      <h1 className="text-[1.625rem] leading-tight font-bold">{home.greeting}</h1>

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

      <a className="inline-flex min-h-11 items-center self-center font-bold text-primary" href="/">
        Open the current pages
      </a>
    </>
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
