import { Label } from '@/components/ui/label'

const efforts = Array.from({ length: 11 }, (_, effort) => effort)

export function EffortScale({
  effort,
  onChange,
}: {
  effort: number | null
  onChange: (effort: number) => void
}) {
  return (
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
              onChange={() => onChange(value)}
            />
            <span className="grid size-11 place-items-center rounded-md border border-input bg-background text-base font-bold peer-checked:border-primary peer-checked:bg-primary peer-checked:text-primary-foreground peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-ring peer-focus-visible:outline-solid">
              {value}
            </span>
          </Label>
        ))}
      </div>
      <p className="text-xs text-muted-foreground">0 is rest, 10 is maximal.</p>
    </fieldset>
  )
}
