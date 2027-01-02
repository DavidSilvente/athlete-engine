// The shapes and calls of docs/api/unplanned.md.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post } from './client'
import type { Demand, LogRequest } from './types'

export type UnplannedOptions = {
  date: string
  time: string
  sessionTypes: { value: string; label: string; discipline: string; name: string; demand: Demand }[]
  disciplines: string[]
}

/** An Unplanned session is known by when it started. */
export type Start = { date: string; time: string }

/** One logged long ago may lack its effort or its Session type. */
export type UnplannedSession = Start & {
  minutes: number
  effort: number | null
  sessionType: string | null
  title: string | null
  demand: Demand | null
}

export type UnplannedRequest = Omit<LogRequest, 'newSessionType'> &
  Start & { newSessionType?: Demand & { name: string; discipline: string } }

const path = '/api/sessions/unplanned'
const pathOf = ({ date, time }: Start) => `${path}/${date}/${time}`
const keyOf = ({ date, time }: Start) => ['unplanned', date, time]

// Not cached between visits: the form starts at the time it is opened.
export const useUnplannedOptions = () =>
  useQuery({ queryKey: ['unplanned'], queryFn: () => get<UnplannedOptions>(path), gcTime: 0 })

export const useUnplanned = (start: Start) =>
  useQuery({ queryKey: keyOf(start), queryFn: () => get<UnplannedSession>(pathOf(start)) })

export function useLogUnplanned() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (request: UnplannedRequest) => post<UnplannedOptions>(path, request),
    // It adds load, and may define a Discipline: every cached query may be stale.
    onSuccess: () => void client.invalidateQueries(),
  })
}

/** Both answer a Session: as it is now, or as it was before removing it. */
export function useUnplannedWrite(start: Start) {
  const client = useQueryClient()
  const key = JSON.stringify(keyOf(start))
  // `start` itself is not read again, for there may be nothing there any more.
  const refreshTheRest = () =>
    void client.invalidateQueries({ predicate: ({ queryKey }) => JSON.stringify(queryKey) !== key })
  const correct = useMutation({
    mutationFn: (request: UnplannedRequest) =>
      post<UnplannedSession>(`${pathOf(start)}/correct`, request),
    onSuccess: (session) => {
      client.setQueryData(keyOf(session), session)
      refreshTheRest()
    },
  })
  const remove = useMutation({
    mutationFn: () => post<UnplannedSession>(`${pathOf(start)}/remove`),
    onSuccess: refreshTheRest,
  })
  return { correct, remove }
}
