import { useState } from 'react'
import type { Occurrence } from '@/api/types'
import { Pick } from '@/components/Pick'
import { Cta, Title } from '@/components/screen'
import { setsText } from '@/lib/session'

type Props = {
  choices: Occurrence['removeSetChoices']
  pending: boolean
  onRemove: (exercise: string) => void
}

export default function RemoveSet({ choices, pending, onRemove }: Props) {
  const [picked, setPicked] = useState(choices[0].exercise)
  return (
    <>
      <Title>¿De dónde quitas una serie?</Title>
      <p className="mt-2 text-muted-foreground">Solo por esta vez. Tu semana se queda igual.</p>
      <div role="radiogroup" aria-label="Ejercicio" className="mt-4 flex flex-col gap-2">
        {choices.map(({ exercise, name, sets }) => (
          <Pick
            key={exercise}
            name="exercise"
            label={`${name}: de ${setsText(sets)} a ${sets - 1}`}
            checked={picked === exercise}
            onPick={() => setPicked(exercise)}
            className="flex min-h-15 items-center justify-between gap-3 bg-card px-4 py-2.5"
          >
            {name}
            <span className="shrink-0 font-normal text-muted-foreground tabular-nums">
              {picked === exercise ? (
                <>
                  <del>{setsText(sets)}</del>{' '}
                  <b className="ml-1 text-foreground">{setsText(sets - 1)}</b>
                </>
              ) : (
                setsText(sets)
              )}
            </span>
          </Pick>
        ))}
      </div>
      <div className="mt-auto flex flex-col gap-3 pt-6">
        <p className="text-muted-foreground">Puedes quitar una por entreno.</p>
        <Cta disabled={pending} onClick={() => onRemove(picked)}>
          Quitar la serie
        </Cta>
      </div>
    </>
  )
}
