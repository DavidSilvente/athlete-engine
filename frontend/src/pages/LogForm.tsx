import { useState, type FormEvent } from 'react'
import type { LogRequest, Occurrence } from '@/api/types'
import { EffortScale } from '@/components/EffortScale'
import { emptyNewType, newSessionType } from '@/components/newSessionType'
import { NewSessionTypeFields } from '@/components/NewSessionTypeFields'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'

type Props = {
  occurrence: Occurrence
  error?: string
  pending: boolean
  onLog: (request: LogRequest) => void
}

export default function LogForm({ occurrence, error, pending, onLog }: Props) {
  const [effort, setEffort] = useState<number | null>(null)
  const [minutes, setMinutes] = useState(String(occurrence.minutes))
  const [sessionType, setSessionType] = useState('')
  const [newType, setNewType] = useState(emptyNewType)

  function submit(event: FormEvent) {
    event.preventDefault()
    const defined = newSessionType(newType)
    onLog({
      effort,
      minutes: minutes === '' ? null : Number(minutes),
      ...(sessionType && { sessionType }),
      ...(defined && { newSessionType: defined }),
    })
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-3">
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      <EffortScale effort={effort} onChange={setEffort} />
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
      {occurrence.fixed && (
        <>
          <Label htmlFor="sessionType">Session type</Label>
          <NativeSelect
            id="sessionType"
            className="w-full"
            value={sessionType}
            onChange={(event) => setSessionType(event.target.value)}
          >
            <NativeSelectOption value="">Choose…</NativeSelectOption>
            {occurrence.sessionTypes.map((type) => (
              <NativeSelectOption key={type} value={type}>
                {type}
              </NativeSelectOption>
            ))}
          </NativeSelect>
          <NewSessionTypeFields value={newType} onChange={setNewType} />
        </>
      )}
      <Button type="submit" disabled={pending}>
        Save
      </Button>
    </form>
  )
}
