// The example bodies of docs/api/session-loop.md.
import type { Adjustment, Home, Occurrence } from '@/api/types'

export const home: Home = {
  greeting: 'Thursday 17 December',
  decision: {
    title: 'Log first',
    line: '1 Session to log before the engine proposes anything',
    action: 'Log it',
    sessionId: 'tue-boxing',
    date: '2026-12-15',
  },
  today: {
    date: '2026-12-17',
    label: 'Today',
    sessions: [
      {
        sessionId: 'thu-full-body',
        date: '2026-12-17',
        time: '07:00',
        minutes: 60,
        title: 'Gym · Full Body',
        badge: 'GY',
        fixed: false,
        status: 'Logged',
        chip: 'Logged',
        logged: 'effort 7, 55 min, Gym · Full Body · load 385',
        exercises: [
          { name: 'Back squat', dose: '4 × 80% 1RM' },
          { name: 'Romanian deadlift', dose: '3 × RIR 2' },
        ],
      },
      {
        sessionId: 'thu-boxing',
        date: '2026-12-17',
        time: '19:00',
        minutes: 60,
        title: 'Boxing',
        badge: 'BO',
        fixed: true,
        status: '',
        chip: 'Planned',
        logged: null,
        exercises: [],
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
          time: '19:00',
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
  time: '19:00',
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
  accumulation: [
    {
      axis: 'UPPER_BODY_IMPACT',
      label: 'Upper body / impact',
      recent: 2,
      previous: 2,
      sustained: true,
    },
  ],
  missingLogs: [
    {
      day: 'Tue 15 Dec',
      time: '19:00',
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
