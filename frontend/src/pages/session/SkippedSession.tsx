import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import type { Occurrence } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { Cta, textLink, Title } from '@/components/screen'
import { describe, recentLoad } from '@/lib/load'
import { shortTitle } from '@/lib/session'
import { fullDay } from '@/lib/time'
import { cn } from '@/lib/utils'
import type { OccurrenceWrite } from '../SessionPage'

type Props = { occurrence: Occurrence; write: OccurrenceWrite }

export default function SkippedSession({ occurrence, write }: Props) {
  // The body as it stays, without this Session; the screen does without it if it cannot be read.
  const { data: home } = useHome()
  const load = home && recentLoad(home.recent)
  return (
    <>
      <p className="text-muted-foreground">{fullDay(occurrence.date)}</p>
      <Title>{`Vale, sin ${shortTitle(occurrence.title)}`}</Title>
      <div className="my-6 flex min-h-85 justify-center">
        {load && <BodyFigure load={load} label={describe(load)} className="h-85 w-44" />}
      </div>
      <p>Tu cuerpo no suma nada por este entreno. En Mi semana saldrá como no hecho.</p>
      <div className="mt-auto flex flex-col gap-2 pt-6">
        <Cta asChild>
          <Link to="/">Volver a Hoy</Link>
        </Cta>
        <button
          type="button"
          className={cn(textLink, 'self-center')}
          disabled={write.isPending}
          onClick={() => write.mutate({ action: 'undo-skip' })}
        >
          Deshacer
        </button>
      </div>
    </>
  )
}
