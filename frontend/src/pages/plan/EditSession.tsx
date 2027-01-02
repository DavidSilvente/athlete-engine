import { useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError } from '@/api/client'
import { useCurrentPlan, useEditor, usePlanWrite, type Choice, type Editor } from '@/api/plan'
import { Cta, Notice, Problem, textLink, Title, Up } from '@/components/screen'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'
import { weekdays } from '@/lib/load'
import { shortTitle } from '@/lib/session'
import { TypePicks } from '../session/fields'
import { draftOf, formOf, lackOf } from './draft'
import Exercises from './Exercises'

/** One Session of the recurring week: `session` as planned, or a new one on `day`. */
export default function EditSession({ session, day }: { session: string; day: string }) {
  const { data: editor, error, isFetchedAfterMount } = useEditor(session)
  const gone = error instanceof ApiError && error.status === 404
  return (
    <>
      <Up to="/plan/edit">Tu semana tipo</Up>
      {/* A draft starts from the week as it is now, not as an earlier screen read it. */}
      {editor && isFetchedAfterMount ? (
        <SessionForm editor={editor} day={day} />
      ) : gone ? (
        <Title>Ese entreno ya no está en tu semana</Title>
      ) : error ? (
        <Problem error={error} />
      ) : (
        <p>Cargando…</p>
      )}
    </>
  )
}

const kindName = ({ discipline, name }: Choice) => name ?? discipline

function SessionForm({ editor, day }: { editor: Editor; day: string }) {
  // The draft and the version it edits stay as first shown, whatever is fetched later.
  const [{ base, form }] = useState(editor)
  const [draft, setDraft] = useState(() => draftOf(form, day))
  const [openRow, setOpenRow] = useState(draft.rows.length > 0 ? draft.rows[0].key : null)
  // What is missing is said once the Athlete tries to save.
  const [tried, setTried] = useState(false)
  const write = usePlanWrite()
  const navigate = useNavigate()

  const { session } = form
  const { choices } = editor
  const choice = choices.find(({ value }) => value === draft.choice)
  const lack = lackOf(draft, choice)
  const conflict = write.error instanceof ApiError && write.error.status === 409
  const planned = editor.sessions.find(({ id }) => id === session)

  const set = (change: Partial<typeof draft>) => setDraft({ ...draft, ...change })
  const toWeek = { onSuccess: () => void navigate('/plan/edit', { replace: true }) }

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    if (lack) {
      if (lack.row !== undefined) setOpenRow(lack.row)
      return
    }
    write.mutate({ action: 'save', base, session, ...formOf(draft, choice!) }, toWeek)
  }

  if (choices.length === 0) {
    return (
      <>
        <Title>Añadir un entreno</Title>
        <p className="mt-2 text-muted-foreground">
          Todavía no hay entrenos para elegir. Apunta uno que hayas hecho y aparecerá aquí.
        </p>
        <Link to="/sessions/unplanned" className={`${textLink} self-start`}>
          He entrenado otra cosa
        </Link>
      </>
    )
  }

  const kinds = (
    <Kinds choices={choices} picked={draft.choice} onPick={(value) => set({ choice: value })} />
  )
  return (
    <>
      <Title>
        {session === ''
          ? 'Añadir un entreno'
          : choice
            ? kindName(choice)
            : shortTitle(planned?.title ?? null)}
      </Title>
      <form onSubmit={submit} noValidate className="mt-4 flex flex-1 flex-col gap-5">
        {session === '' ? (
          kinds
        ) : (
          <details>
            <summary className="min-h-11 cursor-pointer content-center font-semibold">
              Cambiarlo por otro entreno
            </summary>
            {kinds}
          </details>
        )}

        <div className="grid grid-cols-2 gap-2">
          <div className="flex flex-col gap-2">
            <Label htmlFor="day">Día</Label>
            <NativeSelect
              id="day"
              className="w-full"
              value={draft.day}
              onChange={(event) => set({ day: event.target.value })}
            >
              {!weekdays.some(({ code }) => code === draft.day) && (
                <NativeSelectOption value={draft.day}>Elige</NativeSelectOption>
              )}
              {weekdays.map(({ code, name }) => (
                <NativeSelectOption key={code} value={code}>
                  {name}
                </NativeSelectOption>
              ))}
            </NativeSelect>
          </div>
          <div className="flex flex-col gap-2">
            <Label htmlFor="time">Hora</Label>
            <Input
              id="time"
              type="time"
              value={draft.time}
              onChange={(event) => set({ time: event.target.value })}
            />
          </div>
        </div>
        <div className="flex flex-col gap-2">
          <Label htmlFor="minutes">Duración en minutos</Label>
          <Input
            id="minutes"
            inputMode="numeric"
            autoComplete="off"
            value={draft.minutes}
            onChange={(event) => set({ minutes: event.target.value })}
          />
        </div>

        {/* A Fixed Session has none. They are kept for when the kind changes back. */}
        {choice && choice.name !== null && (
          <Exercises
            rows={draft.rows}
            onRows={(rows) => set({ rows })}
            open={openRow}
            onOpen={setOpenRow}
          />
        )}

        <div className="mt-auto flex flex-col gap-2">
          {tried && lack ? (
            <Notice>{lack.text}</Notice>
          ) : conflict ? (
            <Conflict session={session} day={day} />
          ) : (
            <Problem error={write.error} />
          )}
          <Cta type="submit" disabled={write.isPending}>
            {session === '' ? 'Guardar' : 'Guardar cambios'}
          </Cta>
          {session !== '' && (
            <button
              type="button"
              disabled={write.isPending}
              onClick={() => write.mutate({ action: 'remove', base, session }, toWeek)}
              className="min-h-11 self-center font-semibold text-destructive"
            >
              Quitar este entreno de la semana
            </button>
          )}
        </div>
      </form>
    </>
  )
}

/** Someone saved a newer week meanwhile: the draft stays until the Athlete lets it go. */
function Conflict({ session, day }: { session: string; day: string }) {
  const { data: current } = useCurrentPlan(true)
  const client = useQueryClient()
  const left = session !== '' && current?.sessions.every(({ id }) => id !== session)
  const again = session ? `session=${encodeURIComponent(session)}` : `day=${day}`
  return (
    <div className="flex flex-col items-start">
      <Notice>Tu semana ha cambiado mientras la editabas. No he guardado nada.</Notice>
      {current && (
        <>
          <Link
            to={left ? '/plan/edit' : `/plan/edit?${again}`}
            replace
            onClick={() => client.removeQueries({ queryKey: ['plan-edit'] })}
            className={textLink}
          >
            {left
              ? 'Ver tu semana como está ahora'
              : session
                ? 'Cargar el entreno como está ahora'
                : 'Empezar otra vez con la semana como está ahora'}
          </Link>
          <p className="text-muted-foreground">Perderás lo que has puesto aquí.</p>
        </>
      )}
    </div>
  )
}

function Kinds({
  choices,
  picked,
  onPick,
}: {
  choices: Choice[]
  picked: string
  onPick: (value: string) => void
}) {
  const fixed = choices.filter(({ name }) => name === null)
  const types = choices.filter(({ name }) => name !== null)
  const option = (choice: Choice) => ({
    value: choice.value,
    name: kindName(choice),
    label: choice.name
      ? `${choice.discipline} · ${choice.name}`
      : `${choice.discipline} a hora fija`,
  })
  return (
    <div className="flex flex-col gap-4">
      <fieldset>
        <legend className="font-bold">A hora fija</legend>
        <p className="mb-2 text-muted-foreground">
          Como una clase de tu club: la app ni la mueve ni la cambia.
        </p>
        <TypePicks options={fixed.map(option)} picked={picked} onPick={onPick} />
      </fieldset>
      <fieldset>
        <legend className="font-bold">Con tus ejercicios</legend>
        <p className="mb-2 text-muted-foreground">
          La app puede proponerte cambios si choca con otro.
        </p>
        <div className="flex flex-col gap-3">
          {[...new Set(types.map(({ discipline }) => discipline))].map((discipline) => (
            <div key={discipline} role="group" aria-label={discipline}>
              <p aria-hidden="true" className="mb-1.5 font-semibold text-muted-foreground">
                {discipline}
              </p>
              <TypePicks
                options={types.filter((type) => type.discipline === discipline).map(option)}
                picked={picked}
                onPick={onPick}
              />
            </div>
          ))}
        </div>
      </fieldset>
    </div>
  )
}
