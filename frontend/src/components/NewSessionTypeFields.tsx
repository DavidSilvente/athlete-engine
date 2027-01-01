import type { ReactNode } from 'react'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'
import type { NewType } from './newSessionType'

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

type Props<T> = {
  value: T
  onChange: (value: T) => void
  /** Fields that come before the name. */
  children?: ReactNode
}

export function NewSessionTypeFields<T extends NewType>({ value, onChange, children }: Props<T>) {
  return (
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-2 font-bold">
        New Session type <small>(only when it isn't listed above)</small>
      </legend>
      {children}
      <Label htmlFor="name">Name</Label>
      <Input
        id="name"
        maxLength={100}
        value={value.name}
        onChange={(event) => onChange({ ...value, name: event.target.value })}
      />
      <p className="font-bold">Demand profile</p>
      <p className="text-muted-foreground">
        How hard this kind of Session is on each area. When you log it as a hard Session, the engine
        uses this to propose Adjustments to the Sessions that follow.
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
            value={value[field]}
            onChange={(event) => onChange({ ...value, [field]: event.target.value })}
          >
            <NativeSelectOption value="">Choose…</NativeSelectOption>
            <NativeSelectOption value="LOW">Low</NativeSelectOption>
            <NativeSelectOption value="MEDIUM">Medium</NativeSelectOption>
            <NativeSelectOption value="HIGH">High</NativeSelectOption>
          </NativeSelect>
        </div>
      ))}
    </fieldset>
  )
}
