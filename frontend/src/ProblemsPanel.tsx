import { useEffect, useRef, useState } from 'react'
import { approveProblem, fetchPendingProblems, fetchProblemPhoto, rejectProblem, type PendingProblem } from './api'
import { dayHourMinute, euros } from './time'

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** Loads the photo with the session and shows it from memory. */
function ProblemPhoto({ token, problem }: { token: string; problem: PendingProblem }) {
  const [src, setSrc] = useState<string | null>(null)

  useEffect(() => {
    let url: string | null = null
    let active = true
    fetchProblemPhoto(token, problem.id)
      .then((blob) => {
        if (!active) return
        url = URL.createObjectURL(blob)
        setSrc(url)
      })
      .catch(() => undefined)
    return () => {
      active = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [token, problem.id])

  return src ? (
    <a href={src} target="_blank" rel="noreferrer">
      <img className="problem-photo" src={src} alt={`Fotografia do problema do pedido ${problem.orderId}`} />
    </a>
  ) : null
}

/** SCRUM-61: the operator refunds the dishes a customer reported, or says why not. */
export default function ProblemsPanel({ token }: { token: string }) {
  const [problems, setProblems] = useState<PendingProblem[] | null>(null)
  const [reasons, setReasons] = useState<Record<number, string>>({})
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped when a report is decided here; a list asked for before it is stale.
  const listVersion = useRef(0)

  useEffect(() => {
    let active = true
    const load = () => {
      const version = listVersion.current
      return fetchPendingProblems(token)
        .then((list) => {
          if (active && version === listVersion.current) setProblems(list)
        })
        .catch(() => undefined)
    }
    void load()
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  async function decide(p: PendingProblem, action: () => Promise<unknown>, done: string) {
    setBusy(true)
    setError(null)
    setStatus(null)
    try {
      await action()
      listVersion.current += 1
      setProblems((list) => (list ?? []).filter((x) => x.id !== p.id))
      setStatus(done)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Problemas reportados" className="panel">
      <h2>Problemas reportados</h2>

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
      {problems?.length === 0 && <p className="empty">Sem problemas por decidir.</p>}

      {problems?.map((p) => {
        const reason = reasons[p.id]?.trim() ?? ''
        return (
          <section key={p.id} aria-label={`Problema do pedido ${p.orderId}`} className="order reported">
            <div className="ticket-head">
              <strong>
                #{p.orderId} · {p.vendorName}
              </strong>
              <span className="muted">reportado {dayHourMinute(p.reportedAt)}</span>
            </div>
            <p>
              Cliente: <strong>{p.customerName}</strong> ({p.customerEmail})
            </p>
            <p>{p.description}</p>
            <p className="muted">
              {p.lines.map((l) => `${l.quantity}× ${l.productName} (${euros(l.amount)})`).join(', ')}
            </p>
            {p.hasPhoto && <ProblemPhoto token={token} problem={p} />}
            <div className="close-form">
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void decide(
                    p,
                    () => approveProblem(token, p.id),
                    `Reembolso de ${euros(p.refundAmount)} aprovado para o pedido ${p.orderId}.`,
                  )
                }
              >
                Aprovar reembolso de {euros(p.refundAmount)}
              </button>
              <input
                aria-label="Motivo da recusa"
                placeholder="Motivo da recusa"
                maxLength={300}
                value={reasons[p.id] ?? ''}
                onChange={(e) => setReasons({ ...reasons, [p.id]: e.target.value })}
              />
              <button
                type="button"
                className="secondary"
                disabled={busy || !reason}
                onClick={() =>
                  void decide(p, () => rejectProblem(token, p.id, reason), `Pedido ${p.orderId}: reembolso recusado.`)
                }
              >
                Recusar
              </button>
            </div>
          </section>
        )
      })}
    </section>
  )
}
