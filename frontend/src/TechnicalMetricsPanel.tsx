import { useEffect, useState } from 'react'
import { fetchTechnicalMetrics, type TechnicalMetrics } from './api'
import { dayHourMinute, hourMinute } from './time'

const REFRESH_MS = 10_000
const DASH = '—'

function upTo(ms: number | null): string {
  return ms === null ? DASH : `≤ ${ms} ms`
}

function ms(value: number | null): string {
  return value === null ? DASH : `${Math.round(value)} ms`
}

function percent(rate: number | null): string {
  return rate === null ? DASH : `${Math.round(rate * 100)} %`
}

/** Error rates are small: one decimal, Portuguese comma. */
function errorPercent(rate: number | null): string {
  return rate === null ? DASH : `${(rate * 100).toFixed(1).replace('.', ',')} %`
}

function Card({ label, value }: { label: string; value: string | number }) {
  return (
    <li>
      <span className="count-label">{label}</span>
      <span className="count">{value}</span>
    </li>
  )
}

/** US11.4: API latency, error rate and telemetry delay since the backend last started. */
export default function TechnicalMetricsPanel({ token }: { token: string }) {
  const [metrics, setMetrics] = useState<TechnicalMetrics | null>(null)
  const [error, setError] = useState(false)

  useEffect(() => {
    let active = true
    const load = () =>
      fetchTechnicalMetrics(token)
        .then((m) => {
          if (!active) return
          setMetrics(m)
          setError(false)
        })
        .catch(() => {
          if (active) setError(true)
        })
    void load()
    const timer = setInterval(() => void load(), REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  return (
    <section aria-label="Métricas técnicas" className="panel">
      <h2>Métricas técnicas</h2>
      {error && (
        <p role="alert" className="error">
          Não foi possível carregar as métricas técnicas.
        </p>
      )}
      {metrics && (
        <>
          <p className="muted">desde {dayHourMinute(metrics.since)} (último arranque)</p>
          <h3>API</h3>
          <ul className="counts" aria-label="Métricas da API">
            <Card label="Pedidos à API" value={metrics.api.requests} />
            <Card label="Latência p95" value={upTo(metrics.api.p95Ms)} />
            <Card label="Taxa de erros" value={errorPercent(metrics.api.errorRate)} />
            <Card label="Erros 4xx" value={metrics.api.clientErrors} />
          </ul>
          <h3>Telemetria</h3>
          <ul className="counts" aria-label="Métricas da telemetria">
            <Card label="Atraso da telemetria p95" value={upTo(metrics.telemetry.p95Ms)} />
            <Card label="Leituras dentro do SLO" value={percent(metrics.telemetry.withinSlo)} />
            <Card
              label="Última leitura"
              value={metrics.telemetry.lastReadingAt ? hourMinute(metrics.telemetry.lastReadingAt) : DASH}
            />
          </ul>
          <h3>Rotas</h3>
          <div className="table-wrap">
            <table className="fleet" aria-label="Rotas da API">
              <thead>
                <tr>
                  <th>Rota</th>
                  <th>Pedidos</th>
                  <th>p95</th>
                  <th>Média</th>
                  <th>Erros</th>
                  <th>SLO</th>
                </tr>
              </thead>
              <tbody>
                {metrics.api.endpoints.map((e) => (
                  <tr key={`${e.method} ${e.path}`}>
                    <td>
                      {e.method} {e.path}
                    </td>
                    <td>{e.requests}</td>
                    <td>{upTo(e.p95Ms)}</td>
                    <td>{ms(e.meanMs)}</td>
                    <td>{errorPercent(e.errorRate)}</td>
                    <td>{e.sloMs === null ? DASH : `≤ ${e.sloMs} ms: ${percent(e.withinSlo)}`}</td>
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
