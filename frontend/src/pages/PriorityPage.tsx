import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { usePriority, useRankDisciplines, type Priority } from '@/api/priority'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'

export default function PriorityPage() {
  const { data: priority, error } = usePriority()
  return (
    <>
      <Link className="inline-flex min-h-11 items-center self-start font-bold text-primary" to="/">
        ← Home
      </Link>
      <h1 className="text-[1.625rem] leading-tight font-bold">Discipline priority</h1>
      <p className="text-muted-foreground">
        Rank your Disciplines, 1 highest. When load is high, a Session of a lower-ranked Discipline
        needs a higher effort to count as hard for a higher-ranked one. An unranked Discipline
        outranks none and is outranked by none.
      </p>
      {priority ? (
        <Ranking priority={priority} />
      ) : error ? (
        <Alert variant="destructive">
          <AlertDescription>{error.message}</AlertDescription>
        </Alert>
      ) : (
        <p>Loading…</p>
      )}
    </>
  )
}

function Ranking({ priority }: { priority: Priority }) {
  const save = useRankDisciplines()
  // Only what the Athlete changed since the last save; the rest shows the saved rank.
  const [entered, setEntered] = useState<Record<string, string>>({})
  const { disciplines } = priority
  const rankOf = ({ discipline, rank }: Priority['disciplines'][number]) =>
    entered[discipline] ?? String(rank ?? '')

  function submit(event: FormEvent) {
    event.preventDefault()
    const request = {
      disciplines: disciplines.map((row) => {
        const rank = rankOf(row)
        return { discipline: row.discipline, rank: rank === '' ? null : Number(rank) }
      }),
    }
    save.mutate(request, { onSuccess: () => setEntered({}) })
  }

  return (
    <Card size="sm">
      <CardContent>
        <form onSubmit={submit} className="flex flex-col gap-3">
          {save.error && (
            <Alert variant="destructive">
              <AlertDescription>{save.error.message}</AlertDescription>
            </Alert>
          )}
          {disciplines.map((row, index) => (
            <div key={row.discipline} className="flex flex-col gap-1">
              <Label htmlFor={`rank-${index}`}>{row.discipline}</Label>
              <NativeSelect
                id={`rank-${index}`}
                className="w-full"
                value={rankOf(row)}
                onChange={(event) =>
                  setEntered({ ...entered, [row.discipline]: event.target.value })
                }
              >
                <NativeSelectOption value="">Unranked</NativeSelectOption>
                {disciplines.map((_, position) => (
                  <NativeSelectOption key={position} value={position + 1}>
                    {position + 1}
                  </NativeSelectOption>
                ))}
              </NativeSelect>
            </div>
          ))}
          <Button type="submit" disabled={save.isPending}>
            Save
          </Button>
        </form>
      </CardContent>
    </Card>
  )
}
