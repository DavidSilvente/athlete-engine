import type { Occurrence } from '@/api/types'
import { loadOf } from '@/lib/load'
import { sessionPath, shortTitle } from '@/lib/session'
import { daysBetween } from '@/lib/time'
import type { OccurrenceWrite } from '../SessionPage'
import ChooseChange from './ChooseChange'
import Result, { CorrectLink } from './Result'

type Props = { occurrence: Occurrence; write: OccurrenceWrite }

/** What a logged Session did to the body, and what to do with the ones it clashes with. */
export default function SessionResult({ occurrence, write }: Props) {
  const { adjustments, date, demand, log, title, types } = occurrence
  const effort = log?.effort ?? null
  const done = types.find(({ name }) => name === log?.sessionType)
  // The engine looks 24 hours ahead, so an older log has nothing to do with what it proposes.
  const proposals = [...adjustments.forThis, ...adjustments.other].filter(
    ({ sessions: [target] }) => Math.abs(daysBetween(date, target.date)) <= 1,
  )
  return (
    <Result
      name={log?.sessionType ?? shortTitle(title)}
      minutes={log?.minutes ?? occurrence.minutes}
      effort={effort}
      load={loadOf(done?.demand ?? demand, effort)}
      deciding={proposals.length > 0}
      correct={<CorrectLink to={sessionPath(occurrence, '/correct')} />}
    >
      {occurrence.adjustmentsNotShown && (
        <p className="text-muted-foreground">
          Es de hace más de una semana: si entonces lo cambiaste por otro, aquí no se ve.
        </p>
      )}
      <ChooseChange occurrence={occurrence} proposals={proposals} write={write} />
    </Result>
  )
}
