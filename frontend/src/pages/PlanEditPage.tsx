import { Link, useLocation, useSearchParams } from 'react-router'
import { useEditor, type Editor } from '@/api/plan'
import { Problem, Screen, Title, Up } from '@/components/screen'
import { weekdays } from '@/lib/load'
import { shortTitle } from '@/lib/session'
import { clock } from '@/lib/time'
import EditSession from './plan/EditSession'

/** The recurring week, or one Session of it: `?session=` a planned one, `?day=` a new one. */
export default function PlanEditPage() {
  const [params] = useSearchParams()
  const { key } = useLocation()
  const session = params.get('session') ?? ''
  const day = params.get('day') ?? ''
  return (
    <Screen>
      {session || day ? (
        // Keyed by navigation, so no draft or refusal carries over to another.
        <EditSession key={key} session={session} day={day} />
      ) : (
        <RecurringWeek />
      )}
    </Screen>
  )
}

function RecurringWeek() {
  const { data: editor, error } = useEditor('')
  return (
    <>
      <Up to="/stats">Mi semana</Up>
      <Title>Tu semana tipo</Title>
      <p className="mt-1.5 text-muted-foreground">
        Se repite cada semana. Si cambias algo, vale desde ahora; lo que ya hiciste no se toca.
      </p>
      {editor ? (
        <Days sessions={editor.sessions} />
      ) : error ? (
        <Problem error={error} className="mt-4" />
      ) : (
        <p>Cargando…</p>
      )}
    </>
  )
}

function Days({ sessions }: Pick<Editor, 'sessions'>) {
  return (
    <ul aria-label="Tu semana tipo" className="mt-3">
      {weekdays.map(({ code, name }) => {
        const planned = sessions
          .filter(({ day }) => day === code)
          .sort((one, other) => one.time.localeCompare(other.time))
        return (
          <li
            key={code}
            className="grid grid-cols-[2.75rem_1fr_2.75rem] items-start gap-2 border-b py-2"
          >
            <b className="flex min-h-11 items-center text-muted-foreground">
              <span aria-hidden="true">{name.slice(0, 3)}</span>
              <span className="sr-only">{name}</span>
            </b>
            <div>
              {planned.length === 0 && (
                <p className="flex min-h-11 items-center text-muted-foreground">Descanso</p>
              )}
              {planned.map(({ id, time, title }) => (
                <Link
                  key={id}
                  to={`/plan/edit?session=${encodeURIComponent(id)}`}
                  className="flex min-h-11 items-center justify-between gap-2 font-bold"
                >
                  {shortTitle(title)}{' '}
                  <span className="font-normal text-muted-foreground tabular-nums">
                    {clock(time)}
                  </span>
                </Link>
              ))}
            </div>
            <Link
              to={`/plan/edit?day=${code}`}
              aria-label={`Añadir entreno el ${name.toLowerCase()}`}
              className="grid size-11 place-items-center rounded-xl bg-card text-2xl"
            >
              +
            </Link>
          </li>
        )
      })}
    </ul>
  )
}
