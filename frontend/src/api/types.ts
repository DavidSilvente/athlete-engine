// The shapes of docs/api/session-loop.md. Display text is shown as the server sends it.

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

export type WeekDay = {
  date: string
  weekday: string
  dayOfMonth: number
  today: boolean
  marks: { title: string; kind: 'Fixed' | 'prescribed' | 'Unplanned'; logged: boolean }[]
}

export type Home = {
  greeting: string
  next: { headline: string; sessionId: string; date: string } | null
  decision: {
    title: string
    line: string
    action: string
    sessionId: string | null
    date: string | null
  } | null
  week: { adherence: string; days: WeekDay[] }
  today: Day
  coming: Day[]
}

export type OccurrenceRef = { sessionId: string; date: string }

export type AdjustmentKey = { rule: string; lever: string; occurrences: OccurrenceRef[] }

export type Adjustment = {
  key: AdjustmentKey
  label: string
  occurrences: string[]
  reason: string
  proposed: Exercise[]
  comparison: { name: string; planned: string; proposed: string }[]
}

export type MissingLog = {
  day: string
  time: string
  discipline: string
  what: string
  sessionId: string | null
  date: string | null
}

export type Occurrence = {
  sessionId: string
  date: string
  day: string
  time: string
  minutes: number
  title: string
  badge: string
  fixed: boolean
  exercises: Exercise[]
  status: 'open' | 'logged' | 'skipped'
  logged: string | null
  canLog: boolean
  canSkip: boolean
  change: string | null
  reduced: boolean
  adjustmentsNotShown: boolean
  sessionTypes: string[]
  removeSetChoices: { exercise: string; name: string; dose: string }[]
  accumulation: {
    axis: string
    label: string
    recent: number
    previous: number
    sustained: boolean
  }[]
  missingLogs: MissingLog[]
  adjustments: { forThis: Adjustment[]; other: Adjustment[] }
}

export type Level = 'LOW' | 'MEDIUM' | 'HIGH'

export type LogRequest = {
  effort: number | null
  minutes: number | null
  sessionType?: string
  newSessionType?: { name?: string; systemic?: Level; lowerBody?: Level; upperBodyImpact?: Level }
}
