import { useLocation, useNavigate } from 'react-router'

/** To the screen the Athlete came from, or to `fallback` when this one was opened directly. */
export function useGoBack(fallback: string) {
  const { key } = useLocation()
  const navigate = useNavigate()
  return () => void (key === 'default' ? navigate(fallback, { replace: true }) : navigate(-1))
}
