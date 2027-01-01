import { useState, type FormEvent } from 'react'
import type { Level, LogRequest, Occurrence } from '@/api/types'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'

const efforts = Array.from({ length: 11 }, (_, effort) => effort)

const axes = [
  {
    field: 'systemic',
    label: 'Systemic',
    hint: 'Whole-body fatigue. High, at a high effort, cuts the intensity of the next Session, whatever it is.',
  },
  {
    field: 'lowerBody',
    label: 'Lower body',
    hint: 'Legs. High moves a following leg-heavy Session to a lighter day, or cuts its lower-body volume.',
  },
  {
    field: 'upperBodyImpact',
    label: 'Upper body / impact',
    hint: 'Arms, shoulders and blows taken. High cuts the upper-body volume of a following upper-heavy Session.',
  },
] as const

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
  const [newType, setNewType] = useState({
    name: '',
    systemic: '',
    lowerBody: '',
    upperBodyImpact: '',
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    const filled = Object.entries(newType).filter(([, value]) => value.trim() !== '')
    onLog({
      effort,
      minutes: minutes === '' ? null : Number(minutes),
      ...(sessionType && { sessionType }),
      ...(filled.length > 0 && {
        newSessionType: Object.fromEntries(filled) as Record<keyof typeof newType, Level>,
      }),
    })
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-3">
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      <fieldset className="flex flex-col gap-2">
        <legend className="mb-2 font-bold">Effort (CR-10)</legend>
        <div className="flex flex-wrap gap-1.5">
          {efforts.map((value) => (
            <Label key={value} className="relative">
              <input
                type="radio"
                name="effort"
                required
                className="peer absolute inset-0 cursor-pointer opacity-0"
                checked={effort === value}
                onChange={() => setEffort(value)}
              />
              <span className="grid size-11 place-items-center rounded-md border border-input bg-background text-base font-bold peer-checked:border-primary peer-checked:bg-primary peer-checked:text-primary-foreground peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-ring peer-focus-visible:outline-solid">
                {value}
              </span>
            </Label>
          ))}
        </div>
        <p className="text-xs text-muted-foreground">0 is rest, 10 is maximal.</p>
      </fieldset>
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
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-2 font-bold">
              New Session type <small>(only when it isn't listed above)</small>
            </legend>
            <Label htmlFor="name">Name</Label>
            <Input
              id="name"
              maxLength={100}
              value={newType.name}
              onChange={(event) => setNewType({ ...newType, name: event.target.value })}
            />
            <p className="font-bold">Demand profile</p>
            <p className="text-muted-foreground">
              How hard this kind of Session is on each area. When you log it as a hard Session, the
              engine uses this to propose Adjustments to the Sessions that follow.
            </p>
            {axes.map(({ field, label, hint }) => (
              <div key={field} className="flex flex-col gap-1">
                <Label htmlFor={field}>{label}</Label>
                <p id={`${field}-hint`} className="text-muted-foreground">
                  {hint}
                </p>
                <NativeSelect
                  id={field}
                  aria-describedby={`${field}-hint`}
                  className="w-full"
                  value={newType[field]}
                  onChange={(event) => setNewType({ ...newType, [field]: event.target.value })}
                >
                  <NativeSelectOption value="">Choose…</NativeSelectOption>
                  <NativeSelectOption value="LOW">Low</NativeSelectOption>
                  <NativeSelectOption value="MEDIUM">Medium</NativeSelectOption>
                  <NativeSelectOption value="HIGH">High</NativeSelectOption>
                </NativeSelect>
              </div>
            ))}
          </fieldset>
        </>
      )}
      <Button type="submit" disabled={pending}>
        Save
      </Button>
    </form>
  )
}
