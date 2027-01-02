// The shapes of docs/api/stats.md. The screens word these facts (ADR 0010).
import { useQuery } from '@tanstack/react-query'
import { get } from './client'
import type { SessionFact } from './types'

export type Axis = 'UPPER_BODY_IMPACT' | 'SYSTEMIC' | 'LOWER_BODY'

export type Level = '' | 'hard' | 'moderate'

/** How much each day loaded an axis, Monday to Sunday. */
export type Area = { axis: Axis; levels: Level[] }

/** `sessionId` is null for an Unplanned session. */
export type Done = {
  sessionId: string | null
  date: string
  time: string
  title: string
  minutes: number
  effort: number
}

/** `monday` is the week's first day and `today` the last one it covers, as ISO dates. */
export type Week = { monday: string; today: string; areas: Area[]; sessions: Done[] }

export type WeekTotal = {
  monday: string
  minutes: number
  completed: number
  planned: number
  accepted: number
  decided: number
}

/** `weeks` go from this one, newest first, back to the first Plan's. */
export type Stats = { missing: SessionFact[]; week: Week | null; weeks: WeekTotal[] }

export const useStats = () =>
  useQuery({ queryKey: ['stats'], queryFn: () => get<Stats>('/api/stats') })
