// The example bodies of docs/api/session-loop.md, on Thursday 17 December 2026.
import type { Adjustment, Home, Occurrence, SessionFact } from '@/api/types'

export const boxingFact: SessionFact = {
  sessionId: 'thu-boxing',
  date: '2026-12-17',
  time: '09:00',
  minutes: 60,
  title: 'Boxing',
  status: 'open',
  effort: null,
}

export const fullBodyFact: SessionFact = {
  ...boxingFact,
  sessionId: 'thu-full-body',
  time: '17:00',
  minutes: 75,
  title: 'Gym · Full Body',
}

const sparring = { date: '2026-12-15', title: 'Boxing · Sparring' }

// Boxing is over and waits to be logged; Full Body comes later.
export const home: Home = {
  now: '2026-12-17T10:30',
  recent: [
    { axis: 'UPPER_BODY_IMPACT', level: 'hard', session: sparring },
    { axis: 'SYSTEMIC', level: 'hard', session: sparring },
    { axis: 'LOWER_BODY', level: 'moderate', session: sparring },
  ],
  missing: [boxingFact],
  pending: [],
  today: [boxingFact, fullBodyFact],
  next: fullBodyFact,
}

export const boxing: Occurrence = {
  sessionId: 'thu-boxing',
  date: '2026-12-17',
  time: '09:00',
  minutes: 60,
  title: 'Boxing',
  fixed: true,
  status: 'open',
  canLog: true,
  canSkip: true,
  reduced: false,
  adjustmentsNotShown: false,
  demand: null,
  types: [
    { name: 'Technique', demand: { upperBodyImpact: 'MEDIUM', lowerBody: 'LOW', systemic: 'LOW' } },
    { name: 'Sparring', demand: { upperBodyImpact: 'HIGH', lowerBody: 'MEDIUM', systemic: 'HIGH' } },
    {
      name: 'Conditioning',
      demand: { upperBodyImpact: 'MEDIUM', lowerBody: 'HIGH', systemic: 'HIGH' },
    },
  ],
  log: null,
  prescription: [],
  exchangedFrom: null,
  eased: false,
  removeSetChoices: [],
  accumulation: [],
  missingLogs: [],
  adjustments: { forThis: [], other: [] },
}

export const loggedBoxing: Occurrence = {
  ...boxing,
  status: 'logged',
  canLog: false,
  canSkip: false,
  log: { effort: 8, minutes: 60, sessionType: 'Conditioning' },
}

export const fullBody: Occurrence = {
  ...boxing,
  sessionId: 'thu-full-body',
  time: '17:00',
  minutes: 75,
  title: 'Gym · Full Body',
  fixed: false,
  canLog: false,
  demand: { upperBodyImpact: 'MEDIUM', lowerBody: 'HIGH', systemic: 'MEDIUM' },
  types: [],
  prescription: [
    { name: 'Back squat', sets: 4, percent: 80, reserve: null },
    { name: 'Romanian deadlift', sets: 3, percent: null, reserve: 2 },
  ],
  removeSetChoices: [
    { exercise: 'opaque-back-squat', name: 'Back squat', sets: 4 },
    { exercise: 'opaque-deadlift', name: 'Romanian deadlift', sets: 3 },
  ],
}

const fullBodyRef = {
  sessionId: 'thu-full-body',
  date: '2026-12-17',
  time: '17:00',
  title: 'Gym · Full Body',
}
const upperRef = {
  sessionId: 'sat-upper',
  date: '2026-12-19',
  time: '10:00',
  title: 'Gym · Upper',
}
const keyOf = (rule: string, lever: string, ...sessions: (typeof upperRef)[]) => ({
  rule,
  lever,
  occurrences: sessions.map(({ sessionId, date }) => ({ sessionId, date })),
})

export const exchange: Adjustment = {
  key: keyOf('R1_LOWER_BODY_CLASH', 'EXCHANGE', fullBodyRef, upperRef),
  sessions: [fullBodyRef, upperRef],
  from: [],
  to: [],
}

export const fewerSets: Adjustment = {
  key: keyOf('R1_LOWER_BODY_CLASH', 'CUT_VOLUME', fullBodyRef),
  sessions: [fullBodyRef],
  from: [
    { name: 'Back squat', sets: 4, percent: 80, reserve: null },
    { name: 'Bench press', sets: 3, percent: 75, reserve: null },
  ],
  to: [
    { name: 'Back squat', sets: 3, percent: 80, reserve: null },
    { name: 'Bench press', sets: 3, percent: 75, reserve: null },
  ],
}

export const lessWeight: Adjustment = {
  key: keyOf('R3_SYSTEMIC', 'CUT_INTENSITY', fullBodyRef),
  sessions: [fullBodyRef],
  from: [
    { name: 'Back squat', sets: 4, percent: 75, reserve: null },
    { name: 'Romanian deadlift', sets: 3, percent: null, reserve: 2 },
  ],
  to: [
    { name: 'Back squat', sets: 4, percent: 67.5, reserve: null },
    { name: 'Romanian deadlift', sets: 3, percent: null, reserve: 4 },
  ],
}
