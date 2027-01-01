// The example bodies of docs/api/session-loop.md.
import type { Adjustment, Home, Occurrence } from '@/api/types'

export const home: Home = {
  greeting: 'Thursday 17 December',
  next: {
    headline: 'Today: Gym · Full Body at 17:00',
    sessionId: 'thu-full-body',
    date: '2026-12-17',
  },
  decision: {
    title: 'Log first',
    line: '1 Session to log before the engine proposes anything',
    action: 'Log it',
    sessionId: 'tue-boxing',
    date: '2026-12-15',
  },
  week: {
    adherence: 'adherence 1 of 4',
    days: [
      {
        date: '2026-12-17',
        weekday: 'Thu',
        dayOfMonth: 17,
        today: true,
        marks: [
          { title: 'Boxing', kind: 'Fixed', logged: true },
          { title: 'Gym · Full Body', kind: 'prescribed', logged: false },
        ],
      },
      {
        date: '2026-12-18',
        weekday: 'Fri',
        dayOfMonth: 18,
        today: false,
        marks: [{ title: 'Football · Match', kind: 'Unplanned', logged: true }],
      },
    ],
  },
  today: {
    date: '2026-12-17',
    label: 'Today',
    sessions: [
      {
        sessionId: 'thu-boxing',
        date: '2026-12-17',
        time: '09:00',
        minutes: 60,
        title: 'Boxing',
        badge: 'BO',
        fixed: true,
        status: 'Logged',
        chip: 'Logged',
        logged: 'effort 8, 60 min, Boxing · Conditioning · load 480',
        exercises: [],
      },
      {
        sessionId: 'thu-full-body',
        date: '2026-12-17',
        time: '17:00',
        minutes: 75,
        title: 'Gym · Full Body',
        badge: 'GY',
        fixed: false,
        status: '',
        chip: 'Planned',
        logged: null,
        exercises: [
          { name: 'Back squat', dose: '4 × 80% 1RM' },
          { name: 'Romanian deadlift', dose: '3 × RIR 2' },
        ],
      },
    ],
    unplanned: [],
  },
  coming: [
    {
      date: '2026-12-18',
      label: 'Fri 18 Dec',
      sessions: [
        {
          sessionId: 'fri-boxing',
          date: '2026-12-18',
          time: '09:00',
          minutes: 60,
          title: 'Boxing',
          badge: 'BO',
          fixed: true,
          status: '',
          chip: 'Proposal',
          logged: null,
          exercises: [],
        },
      ],
      unplanned: [
        { time: '11:00', title: 'Football · Match', minutes: 90, logged: 'effort 8 · load 720' },
      ],
    },
  ],
}

export const boxing: Occurrence = {
  sessionId: 'thu-boxing',
  date: '2026-12-17',
  day: 'Thu 17 Dec',
  time: '09:00',
  minutes: 60,
  title: 'Boxing',
  badge: 'BO',
  fixed: true,
  exercises: [],
  status: 'open',
  logged: null,
  canLog: false,
  canSkip: true,
  change: null,
  reduced: false,
  adjustmentsNotShown: false,
  sessionTypes: ['Conditioning', 'Sparring'],
  removeSetChoices: [],
  accumulation: [],
  missingLogs: [
    {
      day: 'Tue 15 Dec',
      time: '09:00',
      discipline: 'Boxing',
      what: 'effort and Session type',
      sessionId: 'tue-boxing',
      date: '2026-12-15',
    },
  ],
  adjustments: { forThis: [], other: [] },
}

export const cutVolume: Adjustment = {
  key: {
    rule: 'R1_LOWER_BODY_CLASH',
    lever: 'CUT_VOLUME',
    occurrences: [{ sessionId: 'thu-full-body', date: '2026-12-17' }],
  },
  label: 'Cut volume',
  occurrences: ['Thu 17 Dec Gym · Full Body'],
  reason: '…the engine’s reason, as the page shows it…',
  proposed: [
    { name: 'Back squat', dose: '3 × 80% 1RM' },
    { name: 'Romanian deadlift', dose: '2 × RIR 2' },
  ],
  comparison: [
    { name: 'Back squat', planned: '4 × 80% 1RM', proposed: '3 × 80% 1RM' },
    { name: 'Romanian deadlift', planned: '3 × RIR 2', proposed: '2 × RIR 2' },
  ],
}

// Only an occurrence that is not Fixed carries accumulation.
export const upper: Occurrence = {
  ...boxing,
  sessionId: 'sat-upper',
  date: '2026-12-19',
  day: 'Sat 19 Dec',
  time: '10:00',
  minutes: 75,
  title: 'Gym · Upper',
  badge: 'GY',
  fixed: false,
  sessionTypes: [],
  exercises: [{ name: 'Bench press', dose: '4 × 80% 1RM' }],
  removeSetChoices: [
    {
      exercise: 'opaque-bench-press',
      name: 'Bench press',
      dose: '4 × 80% 1RM',
    },
  ],
  accumulation: [
    {
      axis: 'UPPER_BODY_IMPACT',
      label: 'Upper body / impact',
      recent: 2,
      previous: 2,
      sustained: true,
    },
  ],
  missingLogs: [],
}
