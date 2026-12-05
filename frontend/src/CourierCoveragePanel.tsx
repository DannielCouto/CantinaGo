import { useEffect, useState } from 'react'
import { fetchCourierCoverage, type CourierCoverage, type Weekday } from './api'

interface Props {
  token: string
}

const DAY: Record<Weekday, string> = {
  MONDAY: 'Segunda',
  TUESDAY: 'Terça',
  WEDNESDAY: 'Quarta',
  THURSDAY: 'Quinta',
  FRIDAY: 'Sexta',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo',
}

function hour(h: number): string {
  return `${String(h).padStart(2, '0')}h`
}

/** US5.3: how many couriers are expected each hour of the week (their free time); short hours are marked. */
export default function CourierCoveragePanel({ token }: Props) {
  const [grid, setGrid] = useState<CourierCoverage | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchCourierCoverage(token)
      .then((g) => active && setGrid(g))
      .catch(() => active && setError('Não foi possível carregar os estafetas previstos.'))
    return () => {
      active = false
    }
  }, [token])

  const short = grid ? grid.days.flatMap((d) => d.counts).filter((c) => c < grid.minimum).length : 0

  return (
    <section aria-label="Estafetas previstos por hora" className="panel">
      <h2>Estafetas previstos por hora</h2>
      <p className="muted">Pelos tempos livres que os estafetas indicaram; conta quem está livre durante a hora inteira.</p>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {grid && (
        <>
          <p>
            {short === 0
              ? `Nenhuma hora com menos de ${grid.minimum} estafetas.`
              : `${short} ${short === 1 ? 'hora' : 'horas'} com menos de ${grid.minimum} estafetas.`}
          </p>
          <div className="table-scroll">
            <table className="coverage" aria-label="Estafetas previstos por hora">
              <thead>
                <tr>
                  <th>Dia</th>
                  {grid.hours.map((h) => (
                    <th key={h}>{hour(h)}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {grid.days.map((d) => (
                  <tr key={d.day}>
                    <th scope="row">{DAY[d.day]}</th>
                    {d.counts.map((c, i) => {
                      const isShort = c < grid.minimum
                      return (
                        <td key={grid.hours[i]} className={isShort ? 'short' : undefined}>
                          {c}
                          {isShort && <span className="visually-hidden"> em falta</span>}
                        </td>
                      )
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  )
}
