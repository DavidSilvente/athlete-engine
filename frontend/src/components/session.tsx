import type { Exercise } from '@/api/types'
import { cn } from '@/lib/utils'

export function SessionBadge({ fixed, children }: { fixed: boolean; children: string }) {
  return (
    <span
      aria-hidden="true"
      className={cn(
        'grid size-10 shrink-0 place-items-center rounded-xl text-[0.8rem] font-extrabold',
        fixed ? 'bg-fixed-soft text-fixed' : 'bg-prescribed-soft text-prescribed',
      )}
    >
      {children}
    </span>
  )
}

export function ExerciseList({
  exercises,
  className,
}: {
  exercises: Exercise[]
  className?: string
}) {
  return (
    <ul className={className}>
      {exercises.map((exercise) => (
        <li key={exercise.name} className="flex justify-between gap-3 py-0.5">
          <span>{exercise.name}</span>
          <span className="text-right text-muted-foreground">{exercise.dose}</span>
        </li>
      ))}
    </ul>
  )
}
