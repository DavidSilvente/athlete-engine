import { Dialog } from 'radix-ui'
import { useState, type FormEvent } from 'react'
import type { Demand, Level } from '@/api/types'
import { BodyFigure } from '@/components/BodyFigure'
import { Pick } from '@/components/Pick'
import { backLink, Cta, Notice, textLink, titleText } from '@/components/screen'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { describe, loadOf, zones } from '@/lib/load'

export type NewType = Demand & { name: string; discipline: string }

type Props = {
  /** The Disciplines to suggest; without them it is not asked, for it is already known. */
  disciplines?: string[]
  /** Whether a Session type with that name is already there to pick. */
  isListed: (type: { discipline: string; name: string }) => boolean
  onSave: (type: NewType) => void
}

/** The way out of the list: names a Session and says what it demands, once. */
export default function NewSessionType(props: Props) {
  const [open, setOpen] = useState(false)
  return (
    <Dialog.Root open={open} onOpenChange={setOpen}>
      <Dialog.Trigger className={textLink}>Es otra cosa</Dialog.Trigger>
      <Dialog.Portal>
        <Dialog.Content
          lang="es"
          className="fixed inset-0 z-50 overflow-y-auto bg-background outline-none"
        >
          <div className="mx-auto flex min-h-full max-w-[40rem] flex-col px-5 pt-6 pb-8">
            <Dialog.Close className={backLink}>
              <span aria-hidden="true">‹</span> Volver
            </Dialog.Close>
            <Dialog.Title className={titleText}>¿Qué entreno es?</Dialog.Title>
            <Fields
              {...props}
              onSave={(type) => {
                props.onSave(type)
                setOpen(false)
              }}
            />
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}

const levels: { level: Level; text: string }[] = [
  { level: 'LOW', text: 'Poco' },
  { level: 'MEDIUM', text: 'Medio' },
  { level: 'HIGH', text: 'Mucho' },
]

/** The demand is what a hard day of it does, so that is what the figure shows. */
const HARD = 7

function Fields({ disciplines, isListed, onSave }: Props) {
  const [name, setName] = useState('')
  const [discipline, setDiscipline] = useState('')
  const [demand, setDemand] = useState<Partial<Demand>>({})
  const [tried, setTried] = useState(false)
  const load = loadOf(demand, HARD)
  const type = { name: name.trim(), discipline: discipline.trim() }
  const problem = whatIsWrong()

  function whatIsWrong() {
    const named = type.name && (!disciplines || type.discipline)
    const painted = zones.every((zone) => demand[zone.demand])
    const name = disciplines ? 'Ponle nombre y deporte' : 'Ponle nombre'
    if (!named) return painted ? `${name}.` : `${name}${disciplines ? ',' : ''} y dime cuánto te exige.`
    if (!painted) return 'Dime cuánto te exige, zona por zona.'
    return isListed(type) ? 'Ese entreno ya está en la lista.' : ''
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    // React bubbles it to the form this was opened from.
    event.stopPropagation()
    setTried(true)
    if (!problem) onSave({ ...type, ...(demand as Demand) })
  }

  return (
    <form onSubmit={submit} noValidate className="mt-4 flex flex-1 flex-col gap-5">
      <div className="flex flex-col gap-2">
        <Label htmlFor="name">Nombre</Label>
        <Input
          id="name"
          maxLength={100}
          autoComplete="off"
          value={name}
          onChange={(event) => setName(event.target.value)}
        />
      </div>
      {disciplines && (
        <div className="flex flex-col gap-2">
          <Label htmlFor="discipline">Deporte</Label>
          <Input
            id="discipline"
            list="disciplines"
            maxLength={100}
            autoComplete="off"
            value={discipline}
            onChange={(event) => setDiscipline(event.target.value)}
          />
          <datalist id="disciplines">
            {disciplines.map((known) => (
              <option key={known} value={known} />
            ))}
          </datalist>
        </div>
      )}

      <fieldset>
        <legend className="font-bold">¿Cuánto te exige?</legend>
        <p className="text-muted-foreground">Piensa en un día duro de este entreno.</p>
        <div className="mt-2 grid grid-cols-[minmax(0,1fr)_minmax(0,1.7fr)] items-center gap-3">
          <BodyFigure load={load} label={describe(load)} className="h-75 w-full" />
          <div className="flex flex-col gap-4">
            {zones.map(({ zone, demand: axis, name: zoneName }) => {
              const asked = zone === 'upper' ? 'Tren superior y golpes' : zoneName
              return (
                <fieldset key={zone}>
                  <legend className="mb-1.5 font-semibold">{asked}</legend>
                  <div className="grid grid-cols-3 gap-1.5">
                    {levels.map(({ level, text }) => (
                      <Pick
                        key={level}
                        name={axis}
                        label={`${asked}: ${text.toLowerCase()}`}
                        checked={demand[axis] === level}
                        onPick={() => setDemand({ ...demand, [axis]: level })}
                        className="grid min-h-12 place-items-center bg-card text-sm"
                      >
                        {text}
                      </Pick>
                    ))}
                  </div>
                </fieldset>
              )
            })}
          </div>
        </div>
      </fieldset>

      <div className="mt-auto flex flex-col gap-3">
        <Dialog.Description className="text-muted-foreground">
          Solo lo rellenas una vez. Después aparecerá en la lista.
        </Dialog.Description>
        {tried && problem && <Notice>{problem}</Notice>}
        <Cta type="submit">Guardar entreno</Cta>
      </div>
    </form>
  )
}
