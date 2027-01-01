// The cards of a day, on Home and on this week's Plan.
import { Link } from 'react-router'
import type { Day, SessionSummary } from '@/api/types'
import { ExerciseList, SessionBadge } from '@/components/session'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent } from '@/components/ui/card'
import { cn } from '@/lib/utils'

type Props = {
  day: Day
  prefix?: string
  /** Also says which Sessions are Fixed, and keeps the Prescription of a logged one. */
  full?: boolean
}

export function DaySessions({ day, prefix = '', full = false }: Props) {
  return (
    <>
      {day.sessions.map((session) => (
        <SessionCard key={session.sessionId} session={session} prefix={prefix} full={full} />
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

export function Chip({ label }: { label: string }) {
  return (
    <Badge className={cn('h-auto py-1 font-bold', chipTones[label] ?? 'bg-accent text-primary')}>
      {label}
    </Badge>
  )
}

export function SessionCard({
  session,
  prefix,
  full = false,
}: {
  session: SessionSummary
  prefix: string
  full?: boolean
}) {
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
                {full && session.fixed && ' · Fixed'}
              </p>
            </div>
            <Chip label={session.chip} />
          </div>
          {(full || session.logged === null) && session.exercises.length > 0 && (
            <ExerciseList exercises={session.exercises} className="border-t pt-3" />
          )}
        </CardContent>
      </Card>
    </Link>
  )
}
