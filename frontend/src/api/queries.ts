import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post } from './client'
import type { Adjustment, AdjustmentKey, Home, LogRequest, Occurrence, OccurrenceRef } from './types'

const occurrenceKey = ({ sessionId, date }: OccurrenceRef) => ['occurrence', sessionId, date]
const occurrencePath = ({ sessionId, date }: OccurrenceRef) =>
  `/api/sessions/${encodeURIComponent(sessionId)}/${encodeURIComponent(date)}`

export const useHome = () =>
  useQuery({ queryKey: ['home'], queryFn: () => get<Home>('/api/home') })

export const useOccurrence = (ref: OccurrenceRef) =>
  useQuery({
    queryKey: occurrenceKey(ref),
    queryFn: () => get<Occurrence>(occurrencePath(ref)),
  })

export type Write =
  | { action: 'log' | 'correct'; body: LogRequest }
  | { action: 'skip' | 'undo-skip' | 'not-done' }
  | { action: 'remove-set'; body: { exercise: string } }
  | { action: 'accept'; key: AdjustmentKey }
  | { action: 'leave'; proposals: Adjustment[]; reason?: string }

const targetOf = ({ sessions: [target] }: Adjustment) => `${target.sessionId}/${target.date}`

/** The proposals on the occurrence `of` changes, as the engine lists them. */
export const proposalsLike = (of: Adjustment, { adjustments }: Occurrence) =>
  [...adjustments.forThis, ...adjustments.other].filter(
    (proposal) => targetOf(proposal) === targetOf(of),
  )

/** A rule turned down may fall back to another lever, so this goes on until none is left. */
async function leave(path: string, proposals: Adjustment[], reason?: string) {
  const [first] = proposals
  let left = first
  for (;;) {
    const occurrence = await post<Occurrence>(`${path}/adjustments/reject`, {
      key: left.key,
      ...(reason && { reason }),
    })
    const next = proposalsLike(first, occurrence)
    if (next.length === 0) return occurrence
    left = next[0]
  }
}

function send(path: string, write: Write) {
  switch (write.action) {
    case 'accept':
      return post<Occurrence>(`${path}/adjustments/accept`, { key: write.key })
    case 'leave':
      return leave(path, write.proposals, write.reason)
    default:
      return post<Occurrence>(
        `${path}/${write.action}`,
        'body' in write ? write.body : undefined,
      )
  }
}

/** Any write changes what the other screens show, and an exchange changes another occurrence. */
export function useOccurrenceWrite(ref: OccurrenceRef) {
  const client = useQueryClient()
  const key = occurrenceKey(ref)
  return useMutation({
    mutationFn: (write: Write) => send(occurrencePath(ref), write),
    onSuccess: (occurrence) => {
      client.setQueryData(key, occurrence)
      void client.invalidateQueries({
        predicate: ({ queryKey }) => JSON.stringify(queryKey) !== JSON.stringify(key),
      })
    },
    // It may have been refused for having changed, or stopped halfway.
    onError: () => void client.invalidateQueries({ queryKey: key }),
  })
}
