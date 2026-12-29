import { useState, type FormEvent } from 'react'
import type { Adjustment } from '@/api/types'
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
        <article className="flex flex-col gap-2">
          <h4 className="font-medium">{label}</h4>
          <p>{occurrences.join(' ⇄ ')}</p>
          <p className="text-muted-foreground">{adjustment.reason}</p>
          {comparison.length > 0 ? (
            <table className="w-full text-left">
              <thead>
                <tr>
                  <th scope="col">Exercise</th>
                  <th scope="col">Plan</th>
                  <th scope="col">Proposed</th>
                </tr>
              </thead>
              <tbody>
                {comparison.map((exercise) => (
                  <tr key={exercise.name}>
                    <th scope="row">{exercise.name}</th>
                    <td>{exercise.planned}</td>
                    <td className="font-medium">{exercise.proposed}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            proposed.length > 0 && (
              <ul>
                {proposed.map((exercise) => (
                  <li key={exercise.name} className="flex justify-between gap-2">
                    <span>{exercise.name}</span>
                    <span>{exercise.dose}</span>
                  </li>
                ))}
              </ul>
            )
          )}
          <Button disabled={pending} onClick={onAccept}>
            Accept
          </Button>
          <form onSubmit={reject} className="flex flex-col gap-2">
            <Label className="flex-col items-stretch">
              Why not? (optional)
              <Input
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
