// The shapes and calls of docs/api/priority.md.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post } from './client'

export type Priority = { disciplines: { discipline: string; rank: number | null }[] }

const priorityKey = ['priority']

export const usePriority = () =>
  useQuery({ queryKey: priorityKey, queryFn: () => get<Priority>('/api/priority') })

export function useRankDisciplines() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (request: Priority) => post<Priority>('/api/priority', request),
    onSuccess: (saved) => {
      client.setQueryData(priorityKey, saved)
      // The ranking decides what is proposed: Home, occurrences and the Plan are stale.
      void client.invalidateQueries({ predicate: (query) => query.queryKey[0] !== priorityKey[0] })
    },
  })
}
