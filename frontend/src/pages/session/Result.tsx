import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { BodyFigure, type Load } from '@/components/BodyFigure'
import { Cta, textLink, Title } from '@/components/screen'
import { feelOf } from '@/lib/effort'
import { describe, hardZones } from '@/lib/load'
import { cn } from '@/lib/utils'

type Props = {
  name: string
  minutes: number
  effort: number | null
  load: Load
  /** Whether `children` asks for a decision, which comes before leaving. */
  deciding: boolean
  /** The link to correct it. */
  correct: ReactNode
  children?: ReactNode
}

/** What a logged Session did to the body. */
export default function Result({ name, minutes, effort, load, deciding, correct, children }: Props) {
  const hit = hardZones(load, 'the')
  const shown = describe(load)
  return (
    <>
      <p className="text-muted-foreground">
        {`${name} · ${minutes} min${effort === null ? '' : `, ${feelOf(effort).toLowerCase()}`}`}
      </p>
      <Title>
        {effort === null
          ? 'Está apuntado a medias'
          : hit
            ? `Te has cargado ${hit}`
            : 'Un entreno sin mucha carga'}
      </Title>
      <div className="my-3 flex justify-center gap-1">
        <BodyFigure load={load} label={`Por delante: ${shown}`} className="h-82 w-40" />
        <BodyFigure load={load} side="back" label={`Por detrás: ${shown}`} className="h-82 w-40" />
      </div>

      {children}

      <div className="mt-auto flex flex-col gap-2 pt-6">
        {!deciding && (
          <Cta asChild>
            <Link to="/">Volver a Hoy</Link>
          </Cta>
        )}
        {correct}
      </div>
    </>
  )
}

/** `replace` is for a Session whose address may change when corrected. */
export function CorrectLink({ to, replace }: { to: string; replace?: boolean }) {
  return (
    <Link to={to} replace={replace} className={cn(textLink, 'self-center')}>
      Corregir
    </Link>
  )
}
