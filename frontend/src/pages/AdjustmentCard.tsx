import { useState, type FormEvent } from 'react'
import type { Adjustment } from '@/api/types'
import { ExerciseList } from '@/components/session'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

type Props = {
  adjustment: Adjustment
  pending: boolean
  onAccept: () => void
  onReject: (reason: string) => void
}

export default function AdjustmentCard({ adjustment, pending, onAccept, onReject }: Props) {
  const [reason, setReason] = useState('')
  const { label, occurrences, comparison, proposed } = adjustment

  function reject(event: FormEvent) {
    event.preventDefault()
    onReject(reason.trim())
  }

  return (
    <Card size="sm">
      <CardContent>
        <article className="flex flex-col gap-2.5">
          <h4 className="text-base font-bold">{label}</h4>
          <p>{occurrences.join(' ⇄ ')}</p>
          <p className="rounded-md bg-warn-soft px-3 py-2.5 text-warn">{adjustment.reason}</p>
          {comparison.length > 0 ? (
            <table className="w-full text-right tabular-nums [&_td]:border-t [&_td]:py-1.5 [&_td]:pl-2 [&_th]:py-1.5 [&_th]:pl-2 [&_th:first-child]:pl-0 [&_th:first-child]:text-left">
              <thead className="text-xs text-muted-foreground">
                <tr>
                  <th scope="col">Exercise</th>
                  <th scope="col">Plan</th>
                  <th scope="col">Proposed</th>
                </tr>
              </thead>
              <tbody>
                {comparison.map((exercise) => (
                  <tr key={exercise.name}>
                    <th scope="row" className="border-t font-medium">
                      {exercise.name}
                    </th>
                    <td className="text-muted-foreground">{exercise.planned}</td>
                    <td className="font-bold">{exercise.proposed}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            proposed.length > 0 && <ExerciseList exercises={proposed} className="border-t pt-3" />
          )}
          <Button disabled={pending} onClick={onAccept}>
            Accept
          </Button>
          <form onSubmit={reject} className="flex flex-col gap-2">
            <Label className="flex-col items-stretch leading-normal font-bold">
              Why not? (optional)
              <Input
                className="font-normal"
                maxLength={500}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Label>
            <Button type="submit" variant="secondary" disabled={pending}>
              Reject
            </Button>
          </form>
        </article>
      </CardContent>
    </Card>
  )
}
