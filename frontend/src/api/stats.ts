// The shapes of docs/api/stats.md. Display text is shown as the server sends it.
import { useQuery } from '@tanstack/react-query'
import { get } from './client'
import type { Home } from './types'

export type Cell = { effort: string; level: '' | 'hard' | 'moderate' }

export type Axis = 'UPPER_BODY_IMPACT' | 'SYSTEMIC' | 'LOWER_BODY'

export type Done = { date: string; title: string; minutes: number; effort: number }

export type Area = { name: string; axis: Axis; cells: Cell[]; hard: number; moderate: number }

export type Training = {
  load: string
  lastWeek: string | null
  trendLabel: string
  heights: number[]
  disciplines: { name: string; load: string; share: number }[]
  adherence: string | null
  adherencePercent: string | null
  acceptance: string | null
  acceptancePercent: string | null
}

export type Week = {
  range: string
  /** ISO dates: the week's first day and the last one it covers. */
  monday: string
  today: string
  days: { letter: string; name: string }[]
  areas: Area[]
  sessions: Done[]
  hardThreshold: number
  hardNote: string
  training: Training
}

export type EarlierWeek = { monday: string; adherence: string; acceptance: string; load: string }

export type Stats = {
  logFirst: Home['decision']
  alerts: { line: string; reason: string; sessionId: string; date: string }[]
  week: Week | null
  earlier: EarlierWeek[]
}

export const useStats = () =>
  useQuery({ queryKey: ['stats'], queryFn: () => get<Stats>('/api/stats') })
