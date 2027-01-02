import { Link } from 'react-router'
import { useHome } from '@/api/queries'
import { BodyFigure } from '@/components/BodyFigure'
import { Cta, textLink, Title } from '@/components/screen'
import { describe, recentLoad } from '@/lib/load'
import { shortTitle } from '@/lib/session'
import { fullDay } from '@/lib/time'
import { cn } from '@/lib/utils'

type Props = {
  date: string
  title: string | null
  /** What became of it. */
  children: string
  pending: boolean
  /** Without it, there is no way back. */
  onUndo?: () => void
}

/** A Session that did not happen, with the body as it stays without it. */
export default function NotDone({ date, title, children, pending, onUndo }: Props) {
  // What was read before it was taken away still counts it. If it cannot be read, there is no body.
  const { data: home, isFetchedAfterMount } = useHome()
  const load = home && isFetchedAfterMount && recentLoad(home.recent)
  return (
    <>
      <p className="text-muted-foreground">{fullDay(date)}</p>
      <Title>{title === null ? 'Vale, borrado' : `Vale, sin ${shortTitle(title)}`}</Title>
      <div className="my-6 flex min-h-85 justify-center">
        {load && <BodyFigure load={load} label={describe(load)} className="h-85 w-44" />}
      </div>
      <p>{children}</p>
      <div className="mt-auto flex flex-col gap-2 pt-6">
        <Cta asChild>
          <Link to="/">Volver a Hoy</Link>
        </Cta>
        {onUndo && (
          <button
            type="button"
            className={cn(textLink, 'self-center')}
            disabled={pending}
            onClick={onUndo}
          >
            Deshacer
          </button>
        )}
      </div>
    </>
  )
}
