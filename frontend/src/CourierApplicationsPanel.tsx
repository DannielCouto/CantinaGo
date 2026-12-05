import { useEffect, useState } from 'react'
import {
  approveApplication,
  fetchPendingApplications,
  rejectApplication,
  type CourierApplication,
} from './api'
import { dayHourMinute } from './time'

interface Props {
  token: string
}

function message(err: unknown) {
  return err instanceof Error ? err.message : String(err)
}

/** US1.3: the service manager approves (after the safety training) or rejects courier applications. */
export default function CourierApplicationsPanel({ token }: Props) {
  const [applications, setApplications] = useState<CourierApplication[] | null>(null)
  const [trained, setTrained] = useState<Record<number, boolean>>({})
  const [rejecting, setRejecting] = useState<number | null>(null)
  const [reason, setReason] = useState('')
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // The application whose decision is being sent: its buttons stay disabled until the answer.
  const [busy, setBusy] = useState<number | null>(null)

  useEffect(() => {
    let active = true
    fetchPendingApplications(token)
      .then((list) => active && setApplications(list))
      .catch((err) => active && setError(message(err)))
    return () => {
      active = false
    }
  }, [token])

  async function decide(a: CourierApplication, action: () => Promise<CourierApplication>, done: string) {
    setError(null)
    setStatus(null)
    setBusy(a.id)
    try {
      await action()
      setApplications((list) => (list ?? []).filter((x) => x.id !== a.id))
      setRejecting(null)
      setReason('')
      setStatus(done)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(null)
    }
  }

  return (
    <section aria-label="Candidaturas a estafeta" className="panel">
      <h2>Candidaturas a estafeta</h2>
      {status && (
        <p aria-live="polite" className="ok">
          {status}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {applications?.length === 0 && <p className="empty">Não há candidaturas pendentes.</p>}
      {applications && applications.length > 0 && (
        <ul className="menu">
          {applications.map((a) => (
            <li key={a.id} aria-label={`Candidatura de ${a.name}`} className="order">
              <div className="ticket-head">
                <strong>{a.name}</strong>
                <span className="muted">
                  n.º {a.studentNumber} · {dayHourMinute(a.appliedAt)}
                </span>
              </div>
              <label>
                <input
                  type="checkbox"
                  checked={!!trained[a.id]}
                  onChange={(e) => setTrained((t) => ({ ...t, [a.id]: e.target.checked }))}
                />{' '}
                Formação de segurança concluída
              </label>
              <div className="actions">
                <button
                  type="button"
                  disabled={busy === a.id}
                  onClick={() =>
                    decide(a, () => approveApplication(token, a.id, !!trained[a.id]), `${a.name} é agora estafeta.`)
                  }
                >
                  Aprovar
                </button>
                <button
                  type="button"
                  className="secondary danger"
                  disabled={busy === a.id}
                  onClick={() => setRejecting(a.id)}
                >
                  Recusar
                </button>
              </div>
              {rejecting === a.id && (
                <div className="actions">
                  <label>
                    Motivo da recusa
                    <input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={300} />
                  </label>
                  <button
                    type="button"
                    className="secondary danger"
                    disabled={!reason.trim() || busy === a.id}
                    onClick={() =>
                      decide(a, () => rejectApplication(token, a.id, reason.trim()), `Candidatura de ${a.name} recusada.`)
                    }
                  >
                    Confirmar recusa
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
