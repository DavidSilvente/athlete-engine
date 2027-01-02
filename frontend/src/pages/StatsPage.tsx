import { Link } from 'react-router'
import { useStats, type Area, type EarlierWeek, type Stats, type Week } from '@/api/stats'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { cn } from '@/lib/utils'

export default function StatsPage() {
  const { data: stats, error } = useStats()
  return (
    <>
      <Link
        className="inline-flex min-h-11 items-center self-start font-bold text-primary"
        to="/plan"
      >
        ← This week
      </Link>
      <div>
        <h1 className="text-[1.625rem] leading-tight font-bold">Weekly stats</h1>
        {stats?.week && <p className="text-sm text-muted-foreground">{stats.week.range}</p>}
      </div>
      {stats ? (
        <Loaded stats={stats} />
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

function Loaded({ stats }: { stats: Stats }) {
  const { week, earlier } = stats
  return (
    <>
      <WatchOut stats={stats} />
      {week ? (
        <>
          <WeekHits week={week} />
          <Trained week={week} />
        </>
      ) : (
        <p>Nothing planned yet.</p>
      )}
      {earlier.length > 0 && <Earlier weeks={earlier} />}
    </>
  )
}

const heading = 'mt-2 text-[1.05rem] font-bold'

function DecisionLink({ to, children }: { to: string; children: string }) {
  return (
    <Button asChild className="min-h-11 bg-primary-foreground text-primary hover:bg-accent">
      <Link to={to}>{children}</Link>
    </Button>
  )
}

function WatchOut({ stats: { logFirst, alerts } }: { stats: Stats }) {
  return (
    <section className="flex flex-col items-start gap-2 rounded-[1.375rem] bg-primary p-4 text-primary-foreground **:focus-visible:outline-primary-foreground">
      <h2 className="text-[0.8rem] font-bold tracking-wider uppercase">Watch out today</h2>
      {logFirst && (
        <>
          <p className="font-semibold">{logFirst.title}</p>
          <p className="text-sm">{logFirst.line}</p>
          {logFirst.sessionId && logFirst.date && (
            <DecisionLink to={`/sessions/${logFirst.sessionId}/${logFirst.date}`}>
              {logFirst.action}
            </DecisionLink>
          )}
        </>
      )}
      {alerts.map(({ line, reason, sessionId, date }, index) => (
        <div key={index} className="flex flex-col items-start gap-2">
          <p className="font-semibold">{line}</p>
          <p className="text-sm">{reason}</p>
          <DecisionLink to={`/sessions/${sessionId}/${date}`}>Decide on the Session</DecisionLink>
        </div>
      ))}
      {!logFirst && alerts.length === 0 && (
        <p className="font-semibold">
          Nothing to watch out for: no Adjustments proposed for the next 24 h.
        </p>
      )}
    </section>
  )
}

const levelTones = {
  hard: 'bg-hard text-primary-foreground',
  moderate: 'bg-warn-soft text-warn',
  '': 'bg-background',
}

function WeekHits({ week }: { week: Week }) {
  return (
    <section className="flex flex-col gap-2.5">
      <h2 className={heading}>Where the week hit</h2>
      <Card size="sm">
        <CardContent className="flex flex-col gap-2">
          <p className="text-muted-foreground">
            Each row is a body area, each column a day. A coloured cell means a Session that day
            loaded that area; the number is its effort (0–10).
          </p>
          <table className="w-full table-fixed border-separate border-spacing-0.5 text-center text-xs tabular-nums">
            <caption className="sr-only">
              Hard and moderate Sessions per area and day this week
            </caption>
            <thead className="text-muted-foreground">
              <tr>
                <th scope="col" className="w-18">
                  <span className="sr-only">Area</span>
                </th>
                {week.days.map((day) => (
                  <th key={day.name} scope="col" abbr={day.name}>
                    {day.letter}
                  </th>
                ))}
                <th scope="col" abbr="Hard Sessions" className="w-8">
                  Hard
                </th>
                <th scope="col" abbr="Moderate Sessions" className="w-8">
                  Mod.
                </th>
              </tr>
            </thead>
            <tbody>
              {week.areas.map((area) => (
                <AreaRow key={area.name} area={area} />
              ))}
            </tbody>
          </table>
          <div className="text-xs text-muted-foreground">
            <Legend className="bg-hard">
              {`Hard: effort ${week.hardThreshold}+ on an area rated High`}
            </Legend>
            <Legend className="border border-warn bg-warn-soft">
              Moderate: lighter load on that area
            </Legend>
          </div>
          <p className="text-xs text-muted-foreground">{week.hardNote}</p>
        </CardContent>
      </Card>
    </section>
  )
}

function AreaRow({ area }: { area: Area }) {
  return (
    <tr>
      <th scope="row" className="text-left font-bold">
        {area.name}
      </th>
      {area.cells.map((cell, index) => (
        <td key={index} className={cn('h-8.5 rounded-lg font-extrabold', levelTones[cell.level])}>
          {cell.level && (
            <>
              {cell.effort} <span className="sr-only">{cell.level}</span>
            </>
          )}
        </td>
      ))}
      <td className="text-sm">{area.hard}</td>
      <td className="text-sm">{area.moderate}</td>
    </tr>
  )
}

function Legend({ className, children }: { className: string; children: string }) {
  return (
    <p className="flex items-center gap-1.5">
      <span aria-hidden="true" className={cn('size-3 shrink-0 rounded', className)} />
      <span>{children}</span>
    </p>
  )
}

function Trained({ week: { training } }: { week: Week }) {
  return (
    <section className="flex flex-col gap-2.5">
      <h2 className={heading}>How much you trained</h2>
      <Card size="sm">
        <CardContent className="flex flex-col tabular-nums">
          <Stat label="Load so far" value={training.load} note={training.lastWeek}>
            <span role="img" aria-label={training.trendLabel} className="flex h-7 items-end gap-1">
              {training.heights.map((height, index) => (
                <span
                  key={index}
                  className="min-h-0.5 w-2 rounded-sm bg-input last:bg-primary"
                  style={{ height: `${height}%` }}
                />
              ))}
            </span>
          </Stat>
          {training.disciplines.map((discipline) => (
            <Stat key={discipline.name} label={discipline.name} value={discipline.load}>
              <span
                aria-hidden="true"
                className="h-2 w-30 shrink-0 overflow-hidden rounded-full bg-background"
              >
                <span
                  className="block h-full bg-primary"
                  style={{ width: `${discipline.share}%` }}
                />
              </span>
            </Stat>
          ))}
          <Stat label="Adherence" value={training.adherence ?? 'Nothing planned so far'}>
            {training.adherencePercent && (
              <span className="text-muted-foreground">{training.adherencePercent}</span>
            )}
          </Stat>
          <Stat
            label="Adjustments accepted"
            value={training.acceptance ?? 'No Adjustments decided'}
          >
            {training.acceptancePercent && (
              <span className="text-muted-foreground">{training.acceptancePercent}</span>
            )}
          </Stat>
          <p className="text-xs text-muted-foreground">Load = effort (0–10) × minutes.</p>
          <p className="mt-1 text-xs text-muted-foreground">
            Adherence counts the Sessions planned so far: started, or skipped beforehand. The
            acceptance rate counts the Adjustments you accepted or rejected.
          </p>
        </CardContent>
      </Card>
    </section>
  )
}

function Stat({
  label,
  value,
  note,
  children,
}: {
  label: string
  value: string
  note?: string | null
  children: React.ReactNode
}) {
  return (
    <div className="flex items-center justify-between gap-3 border-b py-2">
      <div>
        <p className="text-muted-foreground">{label}</p>
        <p>
          <b className="text-lg">{value}</b>{' '}
          {note && <span className="text-muted-foreground">{note}</span>}
        </p>
      </div>
      {children}
    </div>
  )
}

function Earlier({ weeks }: { weeks: EarlierWeek[] }) {
  return (
    <section className="flex flex-col gap-2.5">
      <h2 className={heading}>Earlier weeks</h2>
      {weeks.map((week) => (
        <Card key={week.monday} size="sm">
          <CardContent>
            <article>
              <h3 className="font-bold">Week of {week.monday}</h3>
              <p>Adherence: {week.adherence}</p>
              <p>Acceptance rate: {week.acceptance}</p>
              <p className="tabular-nums">Load: {week.load}</p>
            </article>
          </CardContent>
        </Card>
      ))}
    </section>
  )
}
