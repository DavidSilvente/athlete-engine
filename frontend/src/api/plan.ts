// The shapes of docs/api/plan.md. The screens word these facts (ADR 0010).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post } from './client'
import type { Dose, SessionFact } from './types'

/** `change` says whether an Adjustment of it waits for an answer, or an accepted one changed it. */
export type PlanSession = SessionFact & {
  fixed: boolean
  change: '' | 'proposed' | 'changed'
  prescription: Dose[]
}

export type Plan = { today: string; days: { date: string; sessions: PlanSession[] }[] }

/** A Session kind to choose: Fixed in its Discipline when it has no `name`. */
export type Choice = { value: string; discipline: string; name: string | null }

/** Every field is the text entered; `region` and `intensityKind` are empty until chosen. */
export type ExerciseFields = {
  name: string
  region: '' | 'UPPER_BODY' | 'LOWER_BODY'
  sets: string
  intensityKind: '' | 'RIR' | 'PERCENT'
  intensity: string
}

export type PlanForm = {
  session: string
  choice: string
  day: string
  time: string
  minutes: string
  exercises: ExerciseFields[]
}

export type Editor = {
  base: string
  sessions: { id: string; day: string; time: string; title: string }[]
  choices: Choice[]
  form: PlanForm
}

export type PlanWrite =
  ({ action: 'save'; base: string } & PlanForm) | { action: 'remove'; base: string; session: string }

const editorPath = '/api/plan/edit'

export const usePlan = () => useQuery({ queryKey: ['plan'], queryFn: () => get<Plan>('/api/plan') })

export const useEditor = (session: string) =>
  useQuery({
    queryKey: ['plan-edit', session],
    queryFn: () =>
      get<Editor>(session ? `${editorPath}?session=${encodeURIComponent(session)}` : editorPath),
    // A draft is made from what is fetched, so nothing older is kept for the next visit.
    gcTime: 0,
  })

/** The Plan as it is now, beside a draft that a newer version refused. */
export const useCurrentPlan = (enabled: boolean) =>
  useQuery({
    queryKey: ['plan-edit-current'],
    queryFn: () => get<Editor>(editorPath),
    enabled,
    gcTime: 0,
  })

export function usePlanWrite() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ action, ...body }: PlanWrite) =>
      post<Editor>(action === 'save' ? editorPath : `${editorPath}/remove`, body),
    onSuccess: () => {
      for (const key of ['plan', 'home', 'occurrence', 'stats']) {
        void client.invalidateQueries({ queryKey: [key] })
      }
      client.removeQueries({ queryKey: ['plan-edit'] })
    },
  })
}
