import { Link } from 'react-router'
import type { Occurrence } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { Cta, textLink, Title } from '@/components/screen'
import { feelOf } from '@/lib/effort'
import { describe, hardZones, loadOf } from '@/lib/load'
import { sessionPath, shortTitle } from '@/lib/session'
import { daysBetween } from '@/lib/time'
import { cn } from '@/lib/utils'
import type { OccurrenceWrite } from '../SessionPage'
import ChooseChange from './ChooseChange'

type Props = { occurrence: Occurrence; write: OccurrenceWrite }

/** What a logged Session did to the body, and what to do with the ones it clashes with. */
export default function SessionResult({ occurrence, write }: Props) {
  const { adjustments, date, demand, log, title, types } = occurrence
  const effort = log?.effort ?? null
  const load = loadOf(
    types.find(({ name }) => name === log?.sessionType)?.demand ?? demand,
    effort,
  )
  const hit = hardZones(load, 'the')
  const shown = describe(load)
  // The engine looks 24 hours ahead, so an older log has nothing to do with what it proposes.
  const proposals = [...adjustments.forThis, ...adjustments.other].filter(
    ({ sessions: [target] }) => Math.abs(daysBetween(date, target.date)) <= 1,
  )
  return (
    <>
      <p className="text-muted-foreground">
        {`${log?.sessionType ?? shortTitle(title)} · ${log?.minutes} min${effort === null ? '' : `, ${feelOf(effort).toLowerCase()}`}`}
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
      {occurrence.adjustmentsNotShown && (
        <p className="text-muted-foreground">
          Es de hace más de una semana: si entonces lo cambiaste por otro, aquí no se ve.
        </p>
      )}

      <ChooseChange occurrence={occurrence} proposals={proposals} write={write} />

      <div className="mt-auto flex flex-col gap-2 pt-6">
        {proposals.length === 0 && (
          <Cta asChild>
            <Link to="/">Volver a Hoy</Link>
          </Cta>
        )}
        <Link to={sessionPath(occurrence, '/correct')} className={cn(textLink, 'self-center')}>
          Corregir
        </Link>
      </div>
    </>
  )
}
