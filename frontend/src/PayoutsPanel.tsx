import { useEffect, useState, type FormEvent } from 'react'
import { ApiError, fetchPayoutRuns, generatePayouts, type PayoutPeriod, type PayoutRun } from './api'
import { dayHourMinute, euros, lastPeriodStart, periodLabel } from './time'

interface Props {
  token: string
}

function message(err: unknown): string {
  if (err instanceof ApiError && err.status === 409) return 'Os pagamentos deste período já foram gerados.'
  if (err instanceof ApiError && err.status === 400) return err.detail ?? 'Período inválido.'
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US9.3: the manager generates the courier payouts for a week or a month (no money is transferred). */
export default function PayoutsPanel({ token }: Props) {
  const [runs, setRuns] = useState<PayoutRun[] | null>(null)
  const [period, setPeriod] = useState<PayoutPeriod>('MONTH')
  const [start, setStart] = useState(() => lastPeriodStart('MONTH', new Date()))
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchPayoutRuns(token)
      .then((r) => active && setRuns(r))
      .catch((err) => active && setError(message(err)))
    return () => {
      active = false
    }
  }, [token])

  function choose(next: PayoutPeriod) {
    setPeriod(next)
    setStart(lastPeriodStart(next, new Date()))
  }

  async function generate(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setStatus(null)
    setError(null)
    try {
      const run = await generatePayouts(token, period, start)
      setRuns((list) => [run, ...(list ?? [])])
      setStatus(`Pagamentos de ${periodLabel(run.period, run.start, run.end)} gerados.`)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Pagamentos aos estafetas" className="panel">
      <h2>Pagamentos aos estafetas</h2>
      <p className="muted">Taxas de entrega e gorjetas das entregas feitas no período (BR14). Não transfere dinheiro.</p>
      <form className="rules" onSubmit={generate}>
        <label>
          Período
          <select value={period} onChange={(e) => choose(e.target.value as PayoutPeriod)}>
            <option value="MONTH">Mês</option>
            <option value="WEEK">Semana</option>
          </select>
        </label>
        <label>
          Início
          <input type="date" required value={start} onChange={(e) => setStart(e.target.value)} />
        </label>
        <button type="submit" disabled={busy}>
          Gerar pagamentos
        </button>
      </form>

      {status && (
        <p role="status" className="ok">
          {status}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}

      {runs?.length === 0 && <p className="empty">Ainda não foram gerados pagamentos.</p>}
      {runs?.map((run) => {
        const label = periodLabel(run.period, run.start, run.end)
        return (
          <div key={run.id}>
            <h3>{label}</h3>
            <p className="muted">
              Total: {euros(run.total)} · gerado por {run.generatedBy} a {dayHourMinute(run.generatedAt)}
            </p>
            {run.payouts.length === 0 ? (
              <p className="empty">Nenhum estafeta fez entregas neste período.</p>
            ) : (
              <table aria-label={`Pagamentos de ${label}`}>
                <thead>
                  <tr>
                    <th>Estafeta</th>
                    <th>Entregas</th>
                    <th>Taxas</th>
                    <th>Gorjetas</th>
                    <th>Total</th>
                  </tr>
                </thead>
                <tbody>
                  {run.payouts.map((p) => (
                    <tr key={p.courierId}>
                      <th scope="row">{p.courierName}</th>
                      <td>{p.deliveries}</td>
                      <td>{euros(p.fees)}</td>
                      <td>{euros(p.tips)}</td>
                      <td>{euros(p.total)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )
      })}
    </section>
  )
}
