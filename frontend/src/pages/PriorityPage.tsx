import { useRef, useState } from 'react'
import { flushSync } from 'react-dom'
import { usePriority, useRankDisciplines, type Priority } from '@/api/priority'
import { Cta, Problem, Screen, Title, Up } from '@/components/screen'
import { cn } from '@/lib/utils'

/** Which Discipline goes first: the one whose Sessions the app protects most. */
export default function PriorityPage() {
  const { data: priority, error } = usePriority()
  return (
    <Screen>
      <Up to="/stats">Mi semana</Up>
      <Title>¿Qué deporte va primero?</Title>
      {priority ? (
        priority.disciplines.length > 1 ? (
          <Ranking priority={priority} />
        ) : (
          <p className="mt-2 text-muted-foreground">
            {priority.disciplines.length === 1
              ? 'Solo tienes un deporte, así que no hay nada que ordenar.'
              : 'Todavía no tienes ningún deporte.'}
          </p>
        )
      ) : error ? (
        <Problem error={error} className="mt-4" />
      ) : (
        <p>Cargando…</p>
      )}
    </Screen>
  )
}

const rankedOf = ({ disciplines }: Priority) =>
  disciplines.filter(({ rank }) => rank !== null).map(({ discipline }) => discipline)

function Ranking({ priority }: { priority: Priority }) {
  const names = priority.disciplines.map(({ discipline }) => discipline)
  const indifferent = rankedOf(priority).length === 0
  // The ones in order, first the one that goes first; with no order saved, one to start from.
  const [order, setOrder] = useState(indifferent ? names : rankedOf(priority))
  const save = useRankDisciplines()
  const list = useRef<HTMLOListElement>(null)
  const apart = names.filter((name) => !order.includes(name))

  function change(next: string[]) {
    save.reset()
    setOrder(next)
  }

  function move(from: number, by: -1 | 1) {
    const next = [...order]
    const [moved] = next.splice(from, 1)
    next.splice(from + by, 0, moved)
    flushSync(() => change(next))
    // The row took its buttons along: stay on them, on the other one at the end of the way.
    const buttons = [...list.current!.children[from + by].querySelectorAll('button')]
    const same = buttons.find(({ dataset }) => dataset.by === String(by))
    ;(same ?? buttons[0]).focus()
  }

  const send = (ranking: string[]) =>
    save.mutate({
      disciplines: [
        ...ranking.map((discipline, place) => ({ discipline, rank: place + 1 })),
        ...names
          .filter((name) => !ranking.includes(name))
          .map((discipline) => ({ discipline, rank: null })),
      ],
    })

  return (
    <>
      <p className="mt-2 text-muted-foreground">
        Cuando dos entrenos chocan, la app protege más al de arriba.
      </p>
      {indifferent && (
        <p className="mt-2 font-semibold">Ahora te dan igual. Ponlos en orden y guarda.</p>
      )}

      <ol ref={list} aria-label="El orden" className="mt-5 flex flex-col gap-2.5">
        {order.map((name, place) => (
          <li
            key={name}
            className={cn(
              'grid grid-cols-[2.25rem_1fr_auto] items-center gap-2 rounded-2xl p-4',
              place === 0 ? 'bg-accent' : 'bg-card',
            )}
          >
            <span
              aria-hidden="true"
              className={cn(
                'text-4xl font-extrabold tabular-nums',
                place > 0 && 'text-muted-foreground',
              )}
            >
              {place + 1}
            </span>
            <b className="text-xl">{name}</b>
            <span className="flex gap-2">
              {place > 0 && (
                <Arrow by={-1} label={`Subir ${name}`} onMove={() => move(place, -1)} />
              )}
              {place < order.length - 1 && (
                <Arrow by={1} label={`Bajar ${name}`} onMove={() => move(place, 1)} />
              )}
            </span>
          </li>
        ))}
      </ol>

      {apart.length > 0 && (
        <section className="mt-6">
          <h2 className="text-lg font-bold">Sin orden</h2>
          <p className="text-muted-foreground">La app no lo pone por delante ni por detrás de nada.</p>
          <ul className="mt-2">
            {apart.map((name) => (
              <li key={name} className="flex items-center justify-between gap-3 border-b py-2">
                <b>{name}</b>
                <button
                  type="button"
                  aria-label={`Poner ${name} en el orden`}
                  onClick={() => change([...order, name])}
                  className="min-h-11 font-semibold underline underline-offset-3"
                >
                  Poner en el orden
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}

      <section className="mt-6 flex flex-col gap-2.5">
        <h2 className="text-lg font-bold">Qué cambia</h2>
        <p aria-live="polite" className="text-lg">
          {effectOf(order)}
        </p>
        <p className="text-muted-foreground">
          Los entrenos que tienes a hora fija no los mueve nunca la app.
        </p>
      </section>

      <div className="mt-auto flex flex-col gap-2.5 pt-6">
        <Problem error={save.error} />
        {save.isSuccess && (
          <p role="status" className="text-center font-semibold">
            Guardado.
          </p>
        )}
        <Cta disabled={save.isPending} onClick={() => send(order)}>
          Guardar
        </Cta>
        <Cta quiet disabled={save.isPending} onClick={() => send([])}>
          {names.length === 2 ? 'Me dan igual los dos' : 'Me dan igual todos'}
        </Cta>
      </div>
    </>
  )
}

/** How the engine reads the order: what is below needs more effort to count as hard. */
function effectOf([first, ...others]: string[]) {
  if (others.length === 0) return 'Con un solo deporte en el orden no cambia nada.'
  const below = others.length === 1 ? others[0] : 'los demás'
  return `Con ${first} primero, hará falta un día más duro de ${below} para que la app te proponga cambiar tu entreno de ${first}.`
}

function Arrow({ by, label, onMove }: { by: -1 | 1; label: string; onMove: () => void }) {
  return (
    <button
      type="button"
      aria-label={label}
      data-by={by}
      onClick={onMove}
      className="size-11 rounded-xl bg-input/60 text-xl font-bold"
    >
      {by === 1 ? '↓' : '↑'}
    </button>
  )
}
