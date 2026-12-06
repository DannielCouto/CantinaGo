import { useEffect, useRef, useState } from 'react'
import { fetchAssisted, INCIDENT_LABEL, releaseAssisted, type AssistedOrder } from './api'
import { dayHourMinute } from './time'

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/**
 * SCRUM-50: the manager puts an order whose courier can no longer deliver it back in the queue, before
 * pickup, so dispatch proposes it to another courier.
 */
export default function ReassignPanel({ token }: { token: string }) {
  const [orders, setOrders] = useState<AssistedOrder[] | null>(null)
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped when an order is put back here; a list asked for before it is stale.
  const listVersion = useRef(0)

  useEffect(() => {
    let active = true
    const load = () => {
      const version = listVersion.current
      return fetchAssisted(token)
        .then((list) => {
          if (active && version === listVersion.current) setOrders(list.filter((o) => o.status === 'ASSIGNED'))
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

  async function release(o: AssistedOrder) {
    setBusy(true)
    setError(null)
    setStatus(null)
    try {
      await releaseAssisted(token, o.id)
      listVersion.current += 1
      setOrders((list) => (list ?? []).filter((x) => x.id !== o.id))
      setStatus(`Pedido ${o.id} devolvido à fila. Vai ser proposto a outro estafeta.`)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Reatribuir pedidos" className="panel">
      <h2>Reatribuir pedidos</h2>
      <p className="muted">Pedidos aceites e ainda por recolher. Devolvido à fila, o pedido vai para outro estafeta.</p>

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
      {orders?.length === 0 && <p className="empty">Sem pedidos por recolher.</p>}

      {orders?.map((o) => (
        <section key={o.id} aria-label={`Pedido ${o.id}`} className={o.incident ? 'order reported' : 'order'}>
          <div className="ticket-head">
            <strong>
              #{o.id} · {o.vendorName}
            </strong>
            <span className="state">Por recolher</span>
          </div>
          {o.incident && (
            <p className="error">
              {INCIDENT_LABEL[o.incident.kind]}
              {o.incident.description && `: ${o.incident.description}`} · {dayHourMinute(o.incident.reportedAt)}
            </p>
          )}
          <p>
            Estafeta: <strong>{o.courierName}</strong>
          </p>
          <p className="muted">
            {o.location} · {dayHourMinute(o.deliverAt)}
          </p>
          <button type="button" className="secondary" disabled={busy} onClick={() => void release(o)}>
            Devolver à fila
          </button>
        </section>
      ))}
    </section>
  )
}
