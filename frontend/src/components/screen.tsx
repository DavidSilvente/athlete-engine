// The pieces every Spanish screen is made of.
import type { ComponentProps, ReactNode } from 'react'
import { Link } from 'react-router'
import { ApiError } from '@/api/client'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { useGoBack } from '@/lib/useGoBack'
import { cn } from '@/lib/utils'

export function Screen({ children }: { children: ReactNode }) {
  return (
    <div lang="es" className="flex flex-1 flex-col">
      {children}
    </div>
  )
}

export const titleText =
  'text-3xl leading-[1.12] font-extrabold tracking-tight text-balance'

/** `live` announces a title that changes with what the Athlete picks. */
export function Title({ live, children }: { live?: boolean; children: string }) {
  return (
    <h1
      aria-live={live ? 'polite' : undefined}
      className={titleText}
    >
      {children}
    </h1>
  )
}

export const backLink =
  '-mt-2 inline-flex min-h-11 items-center gap-1.5 self-start font-semibold text-muted-foreground'

export function Back({ fallback = '/' }: { fallback?: string }) {
  const goBack = useGoBack(fallback)
  return (
    <Link
      to={fallback}
      onClick={(event) => {
        event.preventDefault()
        goBack()
      }}
      className={backLink}
    >
      <span aria-hidden="true">‹</span> Volver
    </Link>
  )
}

/** To the screen this one hangs from, which `children` names. */
export function Up({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} aria-label={`Volver a ${children}`} className={backLink}>
      <span aria-hidden="true">‹</span> {children}
    </Link>
  )
}

/** What a refusal means, by its status, where it says more than the usual. */
export type ProblemTexts = Partial<Record<number, string>>

/** What a refusal means to the Athlete; the server's detail is for whoever calls the API. */
function problemText(error: Error, texts?: ProblemTexts) {
  const status = error instanceof ApiError ? error.status : 0
  const text = texts?.[status]
  if (text) return text
  if (status === 409) return 'Esto ha cambiado mientras lo mirabas. Ya lo tienes al día.'
  if (status === 400) return 'No se ha podido guardar. Revisa lo que has puesto.'
  return 'Algo ha fallado. Prueba otra vez.'
}

export function Problem({
  error,
  texts,
  className,
}: {
  error: Error | null
  texts?: ProblemTexts
  className?: string
}) {
  return error && <Notice className={className}>{problemText(error, texts)}</Notice>
}

export function Notice({ className, children }: { className?: string; children: string }) {
  return (
    <Alert variant="destructive" className={className}>
      <AlertDescription>{children}</AlertDescription>
    </Alert>
  )
}

/** The one thing to do on a screen, or with `quiet` the alternative to it. */
export function Cta({ quiet, className, ...props }: ComponentProps<typeof Button> & { quiet?: boolean }) {
  return (
    <Button
      variant={quiet ? 'secondary' : 'default'}
      className={cn('min-h-14 w-full rounded-2xl text-lg', className)}
      {...props}
    />
  )
}

export const textLink =
  'inline-flex min-h-11 items-center justify-center font-semibold underline underline-offset-3'
