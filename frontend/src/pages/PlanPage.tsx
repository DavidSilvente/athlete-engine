import { useEffect } from 'react'
import { Link, useLocation } from 'react-router'
import { usePlan } from '@/api/plan'
import { Chip, DaySessions } from '@/components/day'
import { Alert, AlertDescription } from '@/components/ui/alert'

const link = 'inline-flex min-h-11 items-center font-bold text-primary'

export default function PlanPage() {
  const { data: plan, error } = usePlan()
  const { hash, key } = useLocation()
  const loaded = plan !== undefined

  // The days arrive after the address does, so the browser cannot scroll to one by itself.
  useEffect(() => {
    if (loaded && hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [loaded, hash, key])

  return (
    <>
      <Link className={`${link} self-start`} to="/">
        ← Today
      </Link>
      <h1 className="text-[1.625rem] leading-tight font-bold">This week</h1>
      <nav aria-label="More" className="flex flex-wrap gap-x-5">
        <Link className={link} to="/plan/edit">
          Edit recurring Plan
        </Link>
        <Link className={link} to="/stats">
          Weekly stats
        </Link>
        <Link className={link} to="/sessions/unplanned">
          Log an Unplanned session
        </Link>
      </nav>
      {!plan ? (
        error ? (
          <Alert variant="destructive">
            <AlertDescription>{error.message}</AlertDescription>
          </Alert>
        ) : (
          <p>Loading…</p>
        )
      ) : (
        plan.days.map((day) => {
          const today = day.date === plan.today
          return (
            <section
              key={day.date}
              id={day.date}
              aria-current={today ? 'date' : undefined}
              className="flex scroll-mt-4 flex-col gap-2.5"
            >
              <div className="mt-2 flex items-center justify-between gap-3">
                <h2 className="text-[1.05rem] font-bold">{day.label}</h2>
                {today && <Chip label="Today" />}
              </div>
              {day.sessions.length === 0 && day.unplanned.length === 0 && (
                <p className="text-muted-foreground">Rest</p>
              )}
              <DaySessions day={day} full />
            </section>
          )
        })
      )}
    </>
  )
}
