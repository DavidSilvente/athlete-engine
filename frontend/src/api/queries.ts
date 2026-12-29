import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, get, post } from './client'
import type { Home, Occurrence, OccurrenceRef } from './types'

const homeKey = ['home']
const occurrenceKey = ({ sessionId, date }: OccurrenceRef) => ['occurrence', sessionId, date]
const occurrencePath = ({ sessionId, date }: OccurrenceRef) =>
  `/api/sessions/${encodeURIComponent(sessionId)}/${encodeURIComponent(date)}`

export const useHome = () => useQuery({ queryKey: homeKey, queryFn: () => get<Home>('/api/home') })

export const useOccurrence = (ref: OccurrenceRef) =>
  useQuery({
    queryKey: occurrenceKey(ref),
    queryFn: () => get<Occurrence>(occurrencePath(ref)),
  })

export type Write = {
  action: 'log' | 'skip' | 'remove-set' | 'adjustments/accept' | 'adjustments/reject'
  body?: unknown
  /** The occurrence written to, when it is not the one on the page. */
  ref?: OccurrenceRef
}

export function useOccurrenceWrite(page: OccurrenceRef) {
  const client = useQueryClient()
  const refetchPage = () => client.invalidateQueries({ queryKey: occurrenceKey(page) })
  return useMutation({
    mutationFn: ({ action, body, ref = page }: Write) =>
      post<Occurrence>(`${occurrencePath(ref)}/${action}`, body),
    onSuccess: (occurrence, { ref }) => {
      client.setQueryData(occurrenceKey(occurrence), occurrence)
      if (ref) void refetchPage()
      void client.invalidateQueries({ queryKey: homeKey })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) void refetchPage()
    },
  })
}
