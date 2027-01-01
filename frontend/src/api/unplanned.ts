// The shapes and calls of docs/api/unplanned.md.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post } from './client'
import type { LogRequest } from './types'

export type UnplannedOptions = {
  date: string
  time: string
  sessionTypes: { value: string; label: string }[]
  disciplines: string[]
}

export type UnplannedRequest = Omit<LogRequest, 'newSessionType'> & {
  date: string
  time: string
  newSessionType?: LogRequest['newSessionType'] & { discipline?: string }
}

const path = '/api/sessions/unplanned'

// Not cached between visits: the form starts at the time it is opened.
export const useUnplannedOptions = () =>
  useQuery({ queryKey: ['unplanned'], queryFn: () => get<UnplannedOptions>(path), gcTime: 0 })

export function useLogUnplanned() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (request: UnplannedRequest) => post<UnplannedOptions>(path, request),
    // It adds load, and may define a Discipline: every cached query may be stale.
    onSuccess: () => void client.invalidateQueries(),
  })
}
