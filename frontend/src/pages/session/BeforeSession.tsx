import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { Occurrence } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { Cta, textLink, Title } from '@/components/screen'
import { describe, loadedOn, zones } from '@/lib/load'
import { sessionPath, shortTitle } from '@/lib/session'
import { cn } from '@/lib/utils'
import type { OccurrenceWrite } from '../SessionPage'
import ChooseChange from './ChooseChange'
import Doses from './Doses'

type Props = { occurrence: Occurrence; write: OccurrenceWrite; children: ReactNode }

export default function BeforeSession({ occurrence, write, children }: Props) {
  const { accumulation, adjustments, missingLogs, prescription, removeSetChoices } = occurrence
  const notes = [
    occurrence.exchangedFrom &&
      `En tu semana era ${shortTitle(occurrence.exchangedFrom)}. Lo cambiaste.`,
    occurrence.eased && 'Va más suave que en tu semana, como elegiste.',
    occurrence.reduced && 'Le has quitado una serie, solo por esta vez.',
  ].filter((note) => typeof note === 'string')
  const toLog = missingLogs.find(({ sessionId, date }) => sessionId && date)
  return (
    <>
      <Title>{shortTitle(occurrence.title)}</Title>
      {children}
      {notes.map((note) => (
        <p key={note} className="mt-2 font-semibold">
          {note}
        </p>
      ))}

      {accumulation.length > 0 && (
        <Accumulated signals={accumulation} canEase={removeSetChoices.length > 0} />
      )}

      {missingLogs.length > 0 && (
        <div className="mt-4 text-warn">
          <p>
            Te falta apuntar un entreno. Hasta entonces no puedo avisarte si este choca.
          </p>
          {toLog && (
            <Link
              to={sessionPath({ sessionId: toLog.sessionId!, date: toLog.date! })}
              className={textLink}
            >
              Apuntarlo
            </Link>
          )}
        </div>
      )}

      <ChooseChange occurrence={occurrence} proposals={adjustments.forThis} write={write} />

      {prescription.length > 0 && (
        <>
          <h2 className="mt-6 text-xl font-bold">Lo que toca</h2>
          <Doses doses={prescription} />
        </>
      )}

      <div className="mt-auto flex flex-col gap-2 pt-6">
        {removeSetChoices.length > 0 && (
          <Cta asChild quiet>
            <Link to={sessionPath(occurrence, '/remove-set')}>Quitar una serie</Link>
          </Cta>
        )}
        {occurrence.canSkip && (
          <button
            type="button"
            className={cn(textLink, 'self-center')}
            disabled={write.isPending}
            onClick={() => write.mutate({ action: 'skip' })}
          >
            No lo voy a hacer
          </button>
        )}
      </div>
    </>
  )
}

const headings = {
  UPPER_BODY_IMPACT: 'Tu tren superior ya lleva lo suyo',
  LOWER_BODY: 'Tus piernas ya llevan lo suyo',
  SYSTEMIC: 'Tu cuerpo ya lleva lo suyo',
}

/** What the zones this Session hits have taken already: a notice, never advice to stop. */
function Accumulated({
  signals,
  canEase,
}: {
  signals: Occurrence['accumulation']
  canEase: boolean
}) {
  const load = loadedOn(signals.map(({ axis }) => axis))
  const [{ axis: first }] = signals
  return (
    <section className="mt-4 grid grid-cols-[5.75rem_1fr] items-center gap-4">
      <BodyFigure load={load} label={describe(load)} className="h-55 w-full" />
      <div className="flex flex-col gap-2">
        <h2 className="text-xl leading-tight font-bold">
          {signals.length > 1 ? 'Ya llevas mucho encima' : headings[first]}
        </h2>
        {signals.map((signal) => (
          <p key={signal.axis} className="text-muted-foreground">
            {signals.length > 1 &&
              `${zones.find(({ axis }) => axis === signal.axis)!.name}: `}
            {`${signal.recent === 1 ? '1 entreno duro' : `${signal.recent} entrenos duros`} en los 7 días antes de este${signal.sustained ? `, y otros ${signal.previous} en los 7 anteriores` : ''}.`}
          </p>
        ))}
        <p>{`Puedes entrenar igual.${canEase ? ' Si quieres aflojar, quita una serie.' : ''}`}</p>
      </div>
    </section>
  )
}
