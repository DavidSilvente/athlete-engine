// A week of the seeded Plan, as docs/api/stats.md gives it.
import type { Axis, Done, Level, Stats, Week, WeekTotal } from '@/api/stats'

export const area = (axis: Axis, ...levels: Level[]) => ({
  axis,
  levels: [...levels, ...Array<Level>(7 - levels.length).fill('')],
})

export const idleAreas = [area('UPPER_BODY_IMPACT'), area('SYSTEMIC'), area('LOWER_BODY')]

const sessions: Done[] = [
  { sessionId: 'mon-boxing', date: '2026-12-21', time: '09:00', title: 'Boxing · Technique', minutes: 60, effort: 5 },
  { sessionId: 'tue-boxing', date: '2026-12-22', time: '09:00', title: 'Boxing · Sparring', minutes: 60, effort: 7 },
  { sessionId: null, date: '2026-12-22', time: '18:00', title: 'Gym · Upper', minutes: 75, effort: 3 },
  { sessionId: 'thu-boxing', date: '2026-12-24', time: '09:00', title: 'Boxing · Conditioning', minutes: 50, effort: 8 },
]

// Monday technique, Tuesday sparring and upper body, Thursday conditioning.
export const week: Week = {
  monday: '2026-12-21',
  today: '2026-12-24',
  areas: [
    area('UPPER_BODY_IMPACT', '', 'hard', '', 'moderate'),
    area('SYSTEMIC', '', 'hard', '', 'hard'),
    area('LOWER_BODY', '', 'moderate', '', 'hard'),
  ],
  sessions,
}

export const total = (monday: string, minutes: number, changes: Partial<WeekTotal> = {}) => ({
  monday,
  minutes,
  completed: 4,
  planned: 5,
  accepted: 0,
  decided: 0,
  ...changes,
})

export const stats: Stats = { missing: [], week, weeks: [total('2026-12-21', 245)] }
