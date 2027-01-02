import { useNavigate } from 'react-router'
import { useLogUnplanned, useUnplannedOptions } from '@/api/unplanned'
import { Back, Problem, Screen, Title } from '@/components/screen'
import { unplannedPath, unplannedProblems } from '@/lib/session'
import UnplannedForm from './session/UnplannedForm'

/** Logs a Session that was not in the Plan. */
export default function UnplannedPage() {
  const { data: options, error } = useUnplannedOptions()
  const log = useLogUnplanned()
  const navigate = useNavigate()
  return (
    <Screen>
      <Back />
      <Title>¿Qué has entrenado?</Title>
      {options ? (
        <UnplannedForm
            options={options}
            save="Guardar"
            pending={log.isPending}
            onSave={(request) =>
              log.mutate(request, {
                onSuccess: () => navigate(unplannedPath(request), { replace: true }),
              })
            }
            problem={<Problem error={log.error} texts={unplannedProblems} />}
          />
      ) : error ? (
        <Problem error={error} />
      ) : (
        <p>Cargando…</p>
      )}
    </Screen>
  )
}
