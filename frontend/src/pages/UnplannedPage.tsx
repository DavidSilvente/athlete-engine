import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useLogUnplanned, useUnplannedOptions, type UnplannedOptions } from '@/api/unplanned'
import { EffortScale } from '@/components/EffortScale'
import { emptyNewType, newSessionType } from '@/components/newSessionType'
import { NewSessionTypeFields } from '@/components/NewSessionTypeFields'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'

export default function UnplannedPage() {
  const { data: options, error } = useUnplannedOptions()
  return (
    <>
      <Link
        className="inline-flex min-h-11 items-center self-start font-bold text-primary"
        to="/plan"
      >
        ← This week
      </Link>
      <h1 className="text-[1.625rem] leading-tight font-bold">Log an Unplanned session</h1>
      <p className="text-muted-foreground">
        A Session that wasn't in the Plan still counts toward your recent load.
      </p>
      {options ? (
        <UnplannedForm options={options} />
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

function UnplannedForm({ options }: { options: UnplannedOptions }) {
  const log = useLogUnplanned()
  const navigate = useNavigate()
  const [date, setDate] = useState(options.date)
  const [time, setTime] = useState(options.time)
  const [minutes, setMinutes] = useState('')
  const [effort, setEffort] = useState<number | null>(null)
  const [sessionType, setSessionType] = useState('')
  const [newType, setNewType] = useState({ discipline: '', ...emptyNewType })

  function submit(event: FormEvent) {
    event.preventDefault()
    const defined = newSessionType(newType)
    log.mutate(
      {
        date,
        time,
        effort,
        minutes: minutes === '' ? null : Number(minutes),
        ...(sessionType && { sessionType }),
        ...(defined && { newSessionType: defined }),
      },
      { onSuccess: () => navigate('/plan') },
    )
  }

  return (
    <Card size="sm">
      <CardContent>
        <form onSubmit={submit} className="flex flex-col gap-3">
          {log.error && (
            <Alert variant="destructive">
              <AlertDescription>{log.error.message}</AlertDescription>
            </Alert>
          )}
          <Label htmlFor="date">Date</Label>
          <Input
            id="date"
            type="date"
            required
            value={date}
            onChange={(event) => setDate(event.target.value)}
          />
          <Label htmlFor="time">Started at</Label>
          <Input
            id="time"
            type="time"
            required
            value={time}
            onChange={(event) => setTime(event.target.value)}
          />
          <Label htmlFor="minutes">Minutes</Label>
          <Input
            id="minutes"
            type="number"
            min={1}
            inputMode="numeric"
            required
            value={minutes}
            onChange={(event) => setMinutes(event.target.value)}
          />
          <EffortScale effort={effort} onChange={setEffort} />
          <Label htmlFor="sessionType">Session type</Label>
          <NativeSelect
            id="sessionType"
            className="w-full"
            value={sessionType}
            onChange={(event) => setSessionType(event.target.value)}
          >
            <NativeSelectOption value="">A new one, defined below</NativeSelectOption>
            {options.sessionTypes.map(({ value, label }) => (
              <NativeSelectOption key={value} value={value}>
                {label}
              </NativeSelectOption>
            ))}
          </NativeSelect>
          <NewSessionTypeFields value={newType} onChange={setNewType}>
            <Label htmlFor="discipline">Discipline</Label>
            <Input
              id="discipline"
              list="disciplines"
              maxLength={100}
              value={newType.discipline}
              onChange={(event) => setNewType({ ...newType, discipline: event.target.value })}
            />
            <datalist id="disciplines">
              {options.disciplines.map((discipline) => (
                <option key={discipline} value={discipline} />
              ))}
            </datalist>
          </NewSessionTypeFields>
          <Button type="submit" disabled={log.isPending}>
            Save
          </Button>
        </form>
      </CardContent>
    </Card>
  )
}
