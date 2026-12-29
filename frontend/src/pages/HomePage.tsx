import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import type { Day, SessionSummary } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'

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
      <h1 className="text-2xl font-semibold tracking-tight">{home.greeting}</h1>

      {decision && (
        <Card>
          <CardContent>
            <section className="flex flex-col items-start gap-2">
              <h2 className="text-base font-medium">{decision.title}</h2>
              <p>{decision.line}</p>
              {decision.sessionId && decision.date && (
                <Button asChild>
                  <Link to={`/sessions/${decision.sessionId}/${decision.date}`}>
                    {decision.action}
                  </Link>
                </Button>
              )}
            </section>
          </CardContent>
        </Card>
      )}

      <section className="flex flex-col gap-2">
        <h2 className="text-lg font-medium">Today</h2>
        {today.label !== 'Today' && <p className="text-muted-foreground">{today.label}</p>}
        {today.sessions.length === 0 && today.unplanned.length === 0 && <p>Rest</p>}
        <DaySessions day={today} />
      </section>

      {coming.length > 0 && (
        <section className="flex flex-col gap-2">
          <h2 className="text-lg font-medium">Coming up</h2>
          {coming.map((day) => (
            <DaySessions key={day.date} day={day} prefix={`${day.label} · `} />
          ))}
        </section>
      )}

      <a className="underline" href="/">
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
          <CardContent>
            <p className="font-medium">{unplanned.title}</p>
            <p className="text-muted-foreground">
              {prefix}
              {unplanned.time} · {unplanned.minutes} min · {unplanned.logged}
            </p>
            <Badge variant="outline">Unplanned</Badge>
          </CardContent>
        </Card>
      ))}
    </>
  )
}

function SessionCard({ session, prefix }: { session: SessionSummary; prefix: string }) {
  return (
    <Link to={`/sessions/${session.sessionId}/${session.date}`}>
      <Card size="sm">
        <CardContent className="flex flex-col gap-2">
          <div className="flex items-center gap-3">
            <Badge variant={session.fixed ? 'default' : 'secondary'} aria-hidden="true">
              {session.badge}
            </Badge>
            <div className="flex-1">
              <p className="font-medium">{session.title}</p>
              <p className="text-muted-foreground">
                {prefix}
                {session.time} · {session.logged ?? `${session.minutes} min`}
              </p>
            </div>
            <Badge variant="outline">{session.chip}</Badge>
          </div>
          {session.logged === null && session.exercises.length > 0 && (
            <ul>
              {session.exercises.map((exercise) => (
                <li key={exercise.name} className="flex justify-between gap-2">
                  <span>{exercise.name}</span>
                  <span>{exercise.dose}</span>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </Link>
  )
}
