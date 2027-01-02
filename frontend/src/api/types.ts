// The shapes of docs/api/session-loop.md. Hoy and the Session screens word these facts (ADR 0010);
// this week's Plan still shows the text the server sends.
import type { Axis, Level as LoadLevel } from './stats'

export type Exercise = { name: string; dose: string }

export type SessionSummary = {
  sessionId: string
  date: string
  time: string
  minutes: number
  title: string
  badge: string
  fixed: boolean
  status: '' | 'Logged' | 'Skipped'
  chip: string
  logged: string | null
  exercises: Exercise[]
}

export type UnplannedSummary = { time: string; title: string; minutes: number; logged: string }

export type Day = {
  date: string
  label: string
  sessions: SessionSummary[]
  unplanned: UnplannedSummary[]
}

/** One Session, done or to do; `sessionId` is null for an Unplanned one. */
export type SessionFact = {
  sessionId: string | null
  date: string
  time: string
  minutes: number | null
  title: string | null
  status: 'open' | 'logged' | 'skipped' | 'incomplete'
  effort: number | null
}

export type Home = {
  /** The Athlete's local date and time. */
  now: string
  /** The strongest load of each axis in the last three days, and the Session behind it. */
  recent: { axis: Axis; level: LoadLevel; session: { date: string; title: string } | null }[]
  missing: SessionFact[]
  pending: SessionFact[]
  today: SessionFact[]
  next: SessionFact | null
}

export type OccurrenceRef = { sessionId: string; date: string }

export type AdjustmentKey = { rule: string; lever: string; occurrences: OccurrenceRef[] }

/** One exercise's dose: a percentage of the one-rep max, or the reps kept in reserve. */
export type Dose = {
  name: string
  sets: number
  percent: number | null
  reserve: number | null
}

/** `sessions` has the target first; `from` and `to` are its doses around a cut. */
export type Adjustment = {
  key: AdjustmentKey
  sessions: { sessionId: string; date: string; time: string; title: string }[]
  from: Dose[]
  to: Dose[]
}

export type Demand = { upperBodyImpact: Level; lowerBody: Level; systemic: Level }

/** What the screens read of an occurrence; the body also has the text of the old ones. */
export type Occurrence = {
  sessionId: string
  date: string
  time: string
  minutes: number
  title: string
  fixed: boolean
  status: 'open' | 'logged' | 'skipped'
  canLog: boolean
  canSkip: boolean
  reduced: boolean
  adjustmentsNotShown: boolean
  /** Null for a Fixed session, which has `types` to choose from instead. */
  demand: Demand | null
  types: { name: string; demand: Demand }[]
  log: { effort: number | null; minutes: number; sessionType: string | null } | null
  prescription: Dose[]
  exchangedFrom: string | null
  eased: boolean
  removeSetChoices: { exercise: string; name: string; sets: number }[]
  accumulation: { axis: Axis; recent: number; previous: number; sustained: boolean }[]
  missingLogs: { sessionId: string | null; date: string | null }[]
  adjustments: { forThis: Adjustment[]; other: Adjustment[] }
}

export type Level = 'LOW' | 'MEDIUM' | 'HIGH'

export type LogRequest = {
  effort: number | null
  minutes: number | null
  sessionType?: string
  newSessionType?: { name?: string; systemic?: Level; lowerBody?: Level; upperBodyImpact?: Level }
}
