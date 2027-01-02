// What the screens about the week share: Mi cuerpo and Mi semana.
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { useStats, type Stats, type Week } from '@/api/stats'
import { Screen, Title } from '@/components/screen'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { sessionPath } from '@/lib/session'

export type PlannedStats = Stats & { week: Week }

/** Reads the stats and shows `children` once there is a week, under `name` until then. */
export function WeekScreen({
  name,
  children,
}: {
  name: string
  children: (stats: PlannedStats) => ReactNode
}) {
  const { data: stats, error } = useStats()
  return (
    <Screen>
      {stats ? (
        stats.week ? (
          children({ ...stats, week: stats.week })
        ) : (
          <div className="flex flex-col items-start gap-4">
            <Title>{name}</Title>
            <p className="text-muted-foreground">Todavía no has escrito tu semana.</p>
            <Button asChild>
              <Link to="/plan/edit">Escribir mi semana</Link>
            </Button>
          </div>
        )
      ) : error ? (
        <Alert variant="destructive">
          <AlertDescription>{error.message}</AlertDescription>
        </Alert>
      ) : (
        <p>Cargando…</p>
      )}
    </Screen>
  )
}

export function MissingLog({ missing }: { missing: Stats['missing'] }) {
  if (missing.length === 0) return null
  const [{ sessionId, date }] = missing
  return (
    <div className="mt-4 text-warn">
      <p>Te falta registrar algún entreno, así que el muñeco está incompleto.</p>
      {sessionId && (
        <Link
          className="inline-flex min-h-11 items-center font-bold underline underline-offset-3"
          to={sessionPath({ sessionId, date })}
        >
          Registrarlo
        </Link>
      )}
    </div>
  )
}
