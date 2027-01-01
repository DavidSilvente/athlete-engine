import { useQueryClient } from '@tanstack/react-query'
import { useRef, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { ApiError } from '@/api/client'
import {
  useCurrentPlan,
  useEditor,
  usePlanWrite,
  type Editor,
  type ExerciseFields,
  type Option,
} from '@/api/plan'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect, NativeSelectOption } from '@/components/ui/native-select'

const link = 'inline-flex min-h-11 items-center font-bold text-primary'
const heading = 'text-[1.05rem] font-bold'
const blank: ExerciseFields = {
  name: '',
  region: '',
  sets: '',
  intensityKind: '',
  intensity: '',
}

export default function PlanEditPage() {
  const [params] = useSearchParams()
  const { key } = useLocation()
  // Keyed by navigation, so no draft or refusal carries over to another.
  return <RecurringPlan key={key} session={params.get('session') ?? ''} />
}

function RecurringPlan({ session }: { session: string }) {
  const { data, error } = useEditor(session)
  return (
    <>
      <Link className={`${link} self-start`} to="/plan">
        ← This week
      </Link>
      <h1 className="text-[1.625rem] leading-tight font-bold">Recurring Plan</h1>
      <p>
        Changes take effect immediately when you save or remove a Session. Sessions that have already
        started keep the Plan that was in force at their start.
      </p>
      {data ? (
        <Editing editor={data} />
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

function Editing({ editor }: { editor: Editor }) {
  // The draft and the version it edits stay as first shown, whatever is fetched later.
  const [base] = useState(editor.base)
  const [fields, setFields] = useState(editor.form)
  const [rows, setRows] = useState(() => editor.form.exercises.map((row, key) => ({ ...row, key })))
  const nextKey = useRef(rows.length)
  const write = usePlanWrite()
  const navigate = useNavigate()
  const client = useQueryClient()

  const conflict = write.error instanceof ApiError && write.error.status === 409
  const current = useCurrentPlan(conflict)
  const sessions = current.data?.sessions ?? editor.sessions
  const { session } = fields
  const inPlan = sessions.some(({ id }) => id === session)

  const set = (change: Partial<typeof fields>) => setFields({ ...fields, ...change })
  const saved = { onSuccess: () => void navigate('/plan/edit') }

  function save(event: FormEvent) {
    event.preventDefault()
    // The row key is the screen's own: JSON leaves out an undefined one.
    const exercises = rows.map((row) => ({ ...row, key: undefined }))
    write.mutate({ action: 'save', ...fields, base, exercises }, saved)
  }

  return (
    <>
      <Card size="sm">
        <CardContent>
          <nav aria-label="Recurring Sessions" className="flex flex-col items-start">
            <h2 className={heading}>Sessions</h2>
            {sessions.length === 0 && <p>No recurring Sessions yet.</p>}
            {sessions.map(({ id, label }) => (
              <Link
                key={id}
                className="inline-flex min-h-11 items-center text-primary underline aria-[current=page]:font-bold"
                to={`/plan/edit?session=${encodeURIComponent(id)}`}
                aria-current={id === session ? 'page' : undefined}
              >
                {label}
              </Link>
            ))}
            <Link className={link} to="/plan/edit">
              Add Session
            </Link>
          </nav>
        </CardContent>
      </Card>

      <h2 className={heading}>{session === '' ? 'Add Session' : 'Edit Session'}</h2>
      <form onSubmit={save} noValidate className="flex flex-col gap-3">
        {write.error && (
          <Alert variant="destructive">
            <AlertDescription>{write.error.message}</AlertDescription>
          </Alert>
        )}
        {conflict && current.data && (
          <p>
            <Link
              className={link}
              to={inPlan ? `/plan/edit?session=${encodeURIComponent(session)}` : '/plan/edit'}
              onClick={() => client.removeQueries({ queryKey: ['plan-edit'] })}
            >
              {inPlan ? 'Reload current Session' : 'Reload current Plan'}
            </Link>
            . Reloading discards this draft.
          </p>
        )}

        <Pick
          id="choice"
          label="Session kind"
          prompt="Choose a kind"
          options={editor.choices}
          value={fields.choice}
          onChange={(choice) => set({ choice })}
        />
        <Pick
          id="day"
          label="Day"
          prompt="Choose a day"
          options={editor.days}
          value={fields.day}
          onChange={(day) => set({ day })}
        />
        <Field
          id="time"
          label="Start time (24-hour, e.g. 09:00)"
          value={fields.time}
          onChange={(time) => set({ time })}
        />
        <Field
          id="minutes"
          label="Duration (minutes)"
          inputMode="numeric"
          value={fields.minutes}
          onChange={(minutes) => set({ minutes })}
        />

        {/* A Fixed Session has no Prescription. Its rows are kept for when the kind changes. */}
        {!fields.choice.startsWith('fixed:') && (
          <section className="flex flex-col gap-3">
            <h3 className={heading}>Prescription</h3>
            <p>Add at least one exercise for a non-fixed Session.</p>
            {rows.map((row, position) => {
              const change = (changed: Partial<ExerciseFields>) =>
                setRows(rows.map((other) => (other === row ? { ...row, ...changed } : other)))
              return (
                <fieldset key={row.key} className="flex flex-col gap-2 rounded-[1.125rem] border p-3">
                  <legend className="px-1 font-bold">{`Exercise ${position + 1}`}</legend>
                  <Field
                    id={`name-${row.key}`}
                    label="Exercise name"
                    value={row.name}
                    onChange={(name) => change({ name })}
                  />
                  <Pick
                    id={`region-${row.key}`}
                    label="Body region"
                    prompt="Choose a region"
                    options={editor.regions}
                    value={row.region}
                    onChange={(region) => change({ region })}
                  />
                  <Field
                    id={`sets-${row.key}`}
                    label="Sets"
                    inputMode="numeric"
                    value={row.sets}
                    onChange={(sets) => change({ sets })}
                  />
                  <Pick
                    id={`kind-${row.key}`}
                    label="Intensity kind"
                    prompt="Choose an intensity kind"
                    options={editor.intensityKinds}
                    value={row.intensityKind}
                    onChange={(intensityKind) => change({ intensityKind })}
                  />
                  <Field
                    id={`intensity-${row.key}`}
                    label="Intensity value"
                    inputMode="decimal"
                    value={row.intensity}
                    onChange={(intensity) => change({ intensity })}
                  />
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => setRows(rows.filter((other) => other !== row))}
                  >
                    {`Remove exercise ${position + 1}`}
                  </Button>
                </fieldset>
              )
            })}
            <Button
              type="button"
              variant="secondary"
              onClick={() => setRows([...rows, { ...blank, key: nextKey.current++ }])}
            >
              Add exercise
            </Button>
          </section>
        )}

        <Button type="submit" disabled={write.isPending}>
          Save Session
        </Button>
        {session !== '' && (
          <Button
            type="button"
            variant="secondary"
            disabled={write.isPending}
            onClick={() => write.mutate({ action: 'remove', base, session }, saved)}
          >
            Remove Session
          </Button>
        )}
      </form>
    </>
  )
}

type FieldProps = {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
}

function Field({
  id,
  label,
  value,
  onChange,
  inputMode,
}: FieldProps & { inputMode?: 'numeric' | 'decimal' }) {
  return (
    <>
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        inputMode={inputMode}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </>
  )
}

function Pick({
  id,
  label,
  value,
  onChange,
  prompt,
  options,
}: FieldProps & { prompt: string; options: Option[] }) {
  return (
    <>
      <Label htmlFor={id}>{label}</Label>
      <NativeSelect
        id={id}
        className="w-full"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      >
        <NativeSelectOption value="">{prompt}</NativeSelectOption>
        {value !== '' && !options.some((option) => option.value === value) && (
          <NativeSelectOption value={value}>{`Unavailable: ${value}`}</NativeSelectOption>
        )}
        {options.map((option) => (
          <NativeSelectOption key={option.value} value={option.value}>
            {option.label}
          </NativeSelectOption>
        ))}
      </NativeSelect>
    </>
  )
}
