import { ChartNoAxesColumn, Clock, PersonStanding } from 'lucide-react'
import { Link, useLocation } from 'react-router'

const tabs = [
  { to: '/', label: 'Hoy', icon: Clock, screens: /^\/$/ },
  { to: '/body', label: 'Mi cuerpo', icon: PersonStanding, screens: /^\/body/ },
  { to: '/stats', label: 'Mi semana', icon: ChartNoAxesColumn, screens: /^\/(stats|plan|priority)/ },
]

/** The three places of the app. A Session's own screens are steps to finish, so they have none. */
export function TabBar() {
  const { pathname, search } = useLocation()
  // The address of the week's editor names a Session, or the day of a new one, while editing it.
  const editing = pathname === '/plan/edit' && search !== ''
  if (pathname.startsWith('/sessions') || editing) return null
  return (
    <nav
      aria-label="Principal"
      lang="es"
      className="fixed inset-x-0 bottom-0 border-t bg-background pb-[env(safe-area-inset-bottom)]"
    >
      <div className="mx-auto grid max-w-[40rem] grid-cols-3 px-3 py-2">
        {tabs.map(({ to, label, icon: Icon, screens }) => (
          <Link
            key={to}
            to={to}
            aria-current={screens.test(pathname) ? 'page' : undefined}
            className="flex min-h-13 flex-col items-center justify-center gap-0.5 rounded-2xl text-[0.8125rem] font-semibold text-muted-foreground aria-[current]:bg-accent aria-[current]:text-foreground"
          >
            <Icon aria-hidden="true" className="size-6" />
            {label}
          </Link>
        ))}
      </div>
    </nav>
  )
}
