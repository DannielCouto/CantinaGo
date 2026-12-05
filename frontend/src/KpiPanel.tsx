import { useEffect, useState } from 'react'
import { fetchKpis, type Kpis, type Severity } from './api'
import { dayHourMinute, lisbonMonth } from './time'

const SEVERITY_LABEL: Record<Severity, string> = { NORMAL: 'Normal', CRITICAL: 'Crítico' }
const MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const DASH = '—'

/** The month the API counts as current: the Lisbon calendar, whatever the browser's zone. */
function thisMonth(): string {
  return lisbonMonth(new Date())
}

function percent(rate: number | null): string {
  return rate === null ? DASH : `${Math.round(rate * 100)} %`
}

function minutes(value: number | null): string {
  if (value === null) return DASH
  const total = Math.round(value)
  if (total < 60) return `${total} min`
  const h = Math.floor(total / 60)
  const m = total % 60
  return m === 0 ? `${h} h` : `${h} h ${m} min`
}

function partOf(part: number, whole: number, rate: number | null): string {
  return rate === null ? DASH : `${part} de ${whole} (${percent(rate)})`
}

function dayLabel(date: string): string {
  const [, month, day] = date.split('-').map(Number)
  return `${day} ${MONTHS[month - 1]}`
}

function Card({ label, value }: { label: string; value: string | number }) {
  return (
    <li>
      <span className="count-label">{label}</span>
      <span className="count">{value}</span>
    </li>
  )
}

/** US11.1 and US11.3: the service manager's indicators for a month (scenario C5). */
export default function KpiPanel({ token }: { token: string }) {
  const [month, setMonth] = useState(thisMonth)
  // What was loaded, and for which month: anything for another month is stale and not shown.
  const [loaded, setLoaded] = useState<{ month: string; kpis: Kpis | null }>({ month: '', kpis: null })

  useEffect(() => {
    let active = true
    fetchKpis(token, month)
      .then((k) => {
        if (active) setLoaded({ month, kpis: k })
      })
      .catch(() => {
        if (active) setLoaded({ month, kpis: null })
      })
    return () => {
      active = false
    }
  }, [token, month])

  const current = loaded.month === month
  const kpis = current ? loaded.kpis : null
  const error = current && loaded.kpis === null
  const busiest = kpis ? Math.max(1, ...kpis.fleet.rentalsPerDay.map((d) => d.count)) : 1

  return (
    <section aria-label="Indicadores" className="panel">
      <h2>Indicadores</h2>
      <label className="station-filter">
        Mês
        <input type="month" value={month} max={thisMonth()} onChange={(e) => e.target.value && setMonth(e.target.value)} />
      </label>
      {!current && <p className="empty">A carregar…</p>}
      {error && (
        <p role="alert" className="error">
          Não foi possível carregar os indicadores.
        </p>
      )}
      {kpis && (
        <>
          <h3>Serviço</h3>
          <ul className="counts" aria-label="Indicadores do serviço">
            <Card label="Entregas" value={kpis.service.deliveries} />
            <Card label="Tempo médio de entrega" value={minutes(kpis.service.averageDeliveryMinutes)} />
            <Card label="Taxa de cancelamento" value={percent(kpis.service.cancellationRate)} />
          </ul>
          <h3>Frota</h3>
          <ul className="counts" aria-label="Indicadores da frota">
            <Card label="Utilização da frota" value={percent(kpis.fleet.utilisation)} />
            <Card
              label="Disponibilidade agora"
              value={partOf(kpis.fleet.availableNow, kpis.fleet.ebikes, kpis.fleet.availabilityNow)}
            />
            <Card label="Usos no mês" value={kpis.fleet.rentals} />
            <Card label="Tempo médio de reparação" value={minutes(kpis.fleet.averageRepairMinutes)} />
            <Card
              label="Cumprimento do SLA"
              value={partOf(kpis.fleet.ticketsWithinSla, kpis.fleet.ticketsClosed, kpis.fleet.slaCompliance)}
            />
          </ul>
          <h3>Usos por dia</h3>
          <ul className="per-day" aria-label="Usos por dia">
            {kpis.fleet.rentalsPerDay.map((d) => (
              <li key={d.date}>
                <span className="per-day-label">
                  {dayLabel(d.date)}: {d.count}
                </span>
                <span className="per-day-bar" style={{ width: `${(d.count / busiest) * 100}%` }} />
              </li>
            ))}
          </ul>
          <h3>Tickets fora do SLA</h3>
          {kpis.fleet.lateTickets.length === 0 ? (
            <p className="empty">Todos os tickets cumpriram o SLA.</p>
          ) : (
            <div className="table-wrap">
              <table className="fleet" aria-label="Tickets fora do SLA">
                <thead>
                  <tr>
                    <th>E-bike</th>
                    <th>Gravidade</th>
                    <th>Prazo</th>
                    <th>Fechado</th>
                  </tr>
                </thead>
                <tbody>
                  {kpis.fleet.lateTickets.map((t) => (
                    <tr key={t.id}>
                      <td>{t.ebikeCode}</td>
                      <td>{SEVERITY_LABEL[t.severity]}</td>
                      <td>{dayHourMinute(t.slaDeadline)}</td>
                      <td>{dayHourMinute(t.closedAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  )
}
