import { useEffect, useRef, useState } from 'react'
import { cancelAssisted, confirmAssisted, fetchAssisted, INCIDENT_LABEL, type AssistedOrder } from './api'
import { dayHourMinute, euros } from './time'

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** SCRUM-62: the operator sees the orders in couriers' hands and closes those that cannot be delivered normally. */
export default function AssistancePanel({ token }: { token: string }) {
  const [orders, setOrders] = useState<AssistedOrder[] | null>(null)
  const [reasons, setReasons] = useState<Record<number, string>>({})
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped when an order is closed here; a list asked for before it is stale.
  const listVersion = useRef(0)

  useEffect(() => {
    let active = true
    const load = () => {
      const version = listVersion.current
      return fetchAssisted(token)
        .then((list) => {
          if (active && version === listVersion.current) setOrders(list)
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

  async function close(o: AssistedOrder, action: typeof confirmAssisted, done: string) {
    setBusy(true)
    setError(null)
    setStatus(null)
    try {
      await action(token, o.id, (reasons[o.id] ?? '').trim())
      listVersion.current += 1
      setOrders((list) => (list ?? []).filter((x) => x.id !== o.id))
      setStatus(done)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Assistência às entregas" className="panel">
      <h2>Assistência às entregas</h2>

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
      {orders?.length === 0 && <p className="empty">Sem pedidos nas mãos de estafetas.</p>}

      {orders?.map((o) => {
        const blocked = busy || !reasons[o.id]?.trim()
        return (
          <section key={o.id} aria-label={`Pedido ${o.id}`} className={o.incident ? 'order reported' : 'order'}>
            <div className="ticket-head">
              <strong>
                #{o.id} · {o.vendorName}
              </strong>
              <span className="state">{o.status === 'ASSIGNED' ? 'Por recolher' : 'A caminho do cliente'}</span>
            </div>
            {o.incident && (
              <p className="error">
                {INCIDENT_LABEL[o.incident.kind]}
                {o.incident.description && `: ${o.incident.description}`} · {dayHourMinute(o.incident.reportedAt)}
              </p>
            )}
            <p>
              Cliente: <strong>{o.customerName}</strong> ({o.customerEmail})
            </p>
            <p>
              Estafeta: <strong>{o.courierName}</strong>
            </p>
            <p className="muted">
              {o.location} · {dayHourMinute(o.deliverAt)} · {euros(o.total)}
            </p>
            <div className="close-form">
              <input
                aria-label="Motivo"
                placeholder="Motivo"
                maxLength={300}
                value={reasons[o.id] ?? ''}
                onChange={(e) => setReasons({ ...reasons, [o.id]: e.target.value })}
              />
              {o.status === 'PICKED_UP' && (
                <button
                  type="button"
                  disabled={blocked}
                  onClick={() => void close(o, confirmAssisted, `Pedido ${o.id} entregue.`)}
                >
                  Confirmar entrega
                </button>
              )}
              <button
                type="button"
                className="secondary"
                disabled={blocked}
                onClick={() =>
                  void close(o, cancelAssisted, `Pedido ${o.id} cancelado. O cliente é reembolsado.`)
                }
              >
                Cancelar e reembolsar
              </button>
            </div>
          </section>
        )
      })}
    </section>
  )
}
