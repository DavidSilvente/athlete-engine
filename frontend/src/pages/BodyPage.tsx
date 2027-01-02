import { useState } from 'react'
import type { Week } from '@/api/stats'
import { BodyFigure } from '@/components/BodyFigure'
import { MissingLog, Title, WeekScreen, type PlannedStats } from '@/components/week'
import { feelOf } from '@/lib/effort'
import {
  allDays,
  dayList,
  daysAt,
  describe,
  describeDay,
  hardZones,
  loadOn,
  todayOf,
  weekdays,
  zones,
} from '@/lib/load'
import { daysBetween } from '@/lib/time'
import { cn } from '@/lib/utils'

export default function BodyPage() {
  return <WeekScreen name="Mi cuerpo">{(stats) => <WeekOnTheBody {...stats} />}</WeekScreen>
}

type Row = { name: string; side: string; note: string }

function WeekOnTheBody({ week, logFirst }: PlannedStats) {
  /** A day, from Monday, or null for the whole week. */
  const [picked, setPicked] = useState<number | null>(null)
  const today = todayOf(week)
  const load = loadOn(week.areas, picked === null ? allDays : [picked])
  const { heading, rows } = picked === null ? wholeWeek(week) : oneDay(week, picked)
  const shown = describe(load)

  return (
    <>
      <p className="text-muted-foreground">
        Esta semana, hasta el {weekdays[today].name.toLowerCase()}
      </p>
      <Title live>{heading}</Title>

      <div className="my-3 flex justify-center gap-1">
        <BodyFigure load={load} label={`Por delante: ${shown}`} className="h-82 w-40" />
        <BodyFigure load={load} side="back" label={`Por detrás: ${shown}`} className="h-82 w-40" />
      </div>

      <div role="radiogroup" aria-label="Elige un día" className="flex flex-col gap-2.5">
        <div className="-mx-2 grid grid-cols-7 gap-1">
          {weekdays.map(({ name, letter }, day) => {
            return (
              <Pick
                key={name}
                label={describeDay(week, day)}
                checked={picked === day}
                disabled={day > today}
                onPick={() => setPicked(day)}
                className="flex flex-col items-center gap-1 border-transparent py-2 text-sm text-muted-foreground peer-checked:text-foreground peer-disabled:opacity-55"
              >
                <BodyFigure load={loadOn(week.areas, [day])} className="h-28 w-full" />
                {letter}
              </Pick>
            )
          })}
        </div>
        <Pick
          label="Toda la semana junta"
          checked={picked === null}
          onPick={() => setPicked(null)}
          className="grid min-h-12 place-items-center border-transparent bg-card"
        >
          Toda la semana junta
        </Pick>
      </div>

      {rows.length > 0 && (
        <ul aria-label="Detalle" className="mt-3 flex flex-col">
          {rows.map(({ name, side, note }, index) => (
            <li key={index} className="grid grid-cols-[1fr_auto] gap-x-3 border-b py-2.5">
              <b>{name}</b>
              <b>{side}</b>
              <span className="text-muted-foreground">{note}</span>
            </li>
          ))}
        </ul>
      )}

      <MissingLog logFirst={logFirst} />

      <p className="mt-4 flex gap-4 text-sm text-muted-foreground">
        <Key className="bg-hard">Mucha carga</Key>
        <Key className="bg-moderate">Algo de carga</Key>
      </p>
    </>
  )
}

function Pick({
  label,
  checked,
  disabled,
  onPick,
  className,
  children,
}: {
  label: string
  checked: boolean
  disabled?: boolean
  onPick: () => void
  className: string
  children: React.ReactNode
}) {
  return (
    <label className="relative block font-semibold">
      <input
        type="radio"
        name="day"
        aria-label={label}
        checked={checked}
        disabled={disabled}
        onChange={onPick}
        className="peer absolute inset-0 size-full cursor-pointer opacity-0 disabled:cursor-default"
      />
      <span
        aria-hidden="true"
        className={cn(
          'rounded-lg border-2 peer-checked:border-foreground peer-checked:bg-accent peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-ring peer-focus-visible:outline-solid',
          className,
        )}
      >
        {children}
      </span>
    </label>
  )
}

function Key({ className, children }: { className: string; children: string }) {
  return (
    <span className="flex items-center gap-1.5">
      <span aria-hidden="true" className={cn('size-3 rounded', className)} />
      {children}
    </span>
  )
}

function wholeWeek({ areas, sessions }: Week): { heading: string; rows: Row[] } {
  const hard = daysAt('hard', areas)
  return {
    heading:
      sessions.length === 0
        ? 'Aún no has registrado nada esta semana'
        : hard.length === 0
          ? 'Ningún día fuerte por ahora'
          : hard.length === 1
            ? `El ${weekdays[hard[0]].name.toLowerCase()}, tu día fuerte`
            : `${dayList(hard)}, tus días fuertes`,
    rows: zones.map(({ name, axis }) => {
      const area = areas.filter((candidate) => candidate.axis === axis)
      const strong = daysAt('hard', area)
      const some = daysAt('moderate', area)
      if (strong.length > 0) {
        const note = strong.length === 1 ? '1 día fuerte' : `${strong.length} días fuertes`
        return { name, side: dayList(strong), note }
      }
      return { name, side: dayList(some), note: some.length > 0 ? 'Algo de carga' : 'Sin carga' }
    }),
  }
}

function oneDay({ areas, monday, sessions }: Week, day: number): { heading: string; rows: Row[] } {
  const done = sessions.filter(({ date }) => daysBetween(monday, date) === day)
  const hit = hardZones(loadOn(areas, [day]))
  return {
    heading: `${weekdays[day].name}, ${hit || (done.length > 0 ? 'sin mucha carga' : 'nada registrado')}`,
    rows: done.map(({ title: name, effort, minutes }) => ({
      name,
      side: feelOf(effort),
      note: `${minutes} min`,
    })),
  }
}
