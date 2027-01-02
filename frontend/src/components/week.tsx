// What the screens about the week share: Mi cuerpo and Mi semana.
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { useStats, type Stats, type Week } from '@/api/stats'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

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
    <div lang="es" className="flex flex-1 flex-col">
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
    </div>
  )
}

/** `live` announces a title that changes with what the Athlete picks. */
export function Title({ live, children }: { live?: boolean; children: string }) {
  return (
    <h1
      aria-live={live ? 'polite' : undefined}
      className="text-3xl leading-[1.12] font-extrabold tracking-tight text-balance"
    >
      {children}
    </h1>
  )
}

export function MissingLog({ logFirst }: { logFirst: Stats['logFirst'] }) {
  if (!logFirst) return null
  return (
    <div className="mt-4 text-warn">
      <p>Te falta registrar algún entreno, así que el muñeco está incompleto.</p>
      {logFirst.sessionId && logFirst.date && (
        <Link
          className="inline-flex min-h-11 items-center font-bold underline underline-offset-3"
          to={`/sessions/${logFirst.sessionId}/${logFirst.date}`}
        >
          Registrarlo
        </Link>
      )}
    </div>
  )
}
