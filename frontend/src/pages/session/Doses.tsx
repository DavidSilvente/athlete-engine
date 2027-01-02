import type { Dose } from '@/api/types'
import { intensityText, setsText } from '@/lib/session'

export default function Doses({ doses }: { doses: Dose[] }) {
  return (
    <ul aria-label="Lo que toca" className="mt-1">
      {doses.map((dose, index) => (
        <li key={index} className="flex justify-between gap-3 border-b py-3">
          <b>{dose.name}</b>
          <span className="shrink-0 text-right text-muted-foreground tabular-nums">
            {setsText(dose.sets)} <span className="block">{intensityText(dose)}</span>
          </span>
        </li>
      ))}
    </ul>
  )
}
