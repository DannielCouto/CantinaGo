import { useCallback, useEffect, useRef, useState } from 'react'
import {
  acceptOffer,
  deliverOrder,
  fetchCarrying,
  fetchEarnings,
  fetchWaiting,
  refuseOffer,
  requestOffer,
  type CourierOrder,
  type Earnings,
  type Offer,
} from './api'
import PickupQr from './PickupQr'
import { dayHourMinute, euros } from './time'

interface Props {
  token: string
}

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function secondsLeft(iso: string, now: number) {
  return Math.max(0, Math.ceil((new Date(iso).getTime() - now) / 1000))
}

/** US6.1: take orders within the time limit (BR17); US3.7: deliver with the code; US9.1: earnings. */
export default function DeliveriesPanel({ token }: Props) {
  const [offer, setOffer] = useState<Offer | null>(null)
  const [carrying, setCarrying] = useState<CourierOrder[]>([])
  const [earnings, setEarnings] = useState<Earnings | null>(null)
  const [codes, setCodes] = useState<Record<number, string>>({})
  const [waiting, setWaiting] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped on every local change to the orders; a list asked for before it is stale.
  const listVersion = useRef(0)

  const refresh = useCallback(() => {
    const version = listVersion.current
    return Promise.all([fetchCarrying(token), fetchEarnings(token)]).then(([list, e]) => {
      if (version !== listVersion.current) return
      setCarrying(list)
      setEarnings(e)
    })
  }, [token])

  useEffect(() => {
    let active = true
    const load = () => {
      const version = listVersion.current
      return Promise.all([fetchCarrying(token), fetchEarnings(token)])
        .then(([list, e]) => {
          if (!active || version !== listVersion.current) return
          setCarrying(list)
          setEarnings(e)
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

  // US4.2: tell the courier when an order is ready.
  useEffect(() => {
    let active = true
    const load = () =>
      fetchWaiting(token)
        .then((count) => active && setWaiting(count))
        .catch(() => undefined)
    void load()
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  // BR17 countdown
  useEffect(() => {
    if (!offer) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [offer])

  async function run(action: () => Promise<void>) {
    setError(null)
    setStatus(null)
    try {
      await action()
    } catch (err) {
      setError(message(err))
    }
  }

  const look = () =>
    run(async () => {
      const found = await requestOffer(token)
      setNow(Date.now())
      setOffer(found)
      if (!found) setStatus('Sem pedidos prontos de momento.')
    })
  const accept = (o: Offer) =>
    run(async () => {
      const order = await acceptOffer(token, o.orderId)
      listVersion.current += 1
      setOffer(null)
      setCarrying((list) => [...list.filter((x) => x.id !== order.id), order])
    })
  const refuse = (o: Offer) =>
    run(async () => {
      await refuseOffer(token, o.orderId)
      setOffer(null)
    })
  const deliver = (o: CourierOrder) =>
    run(async () => {
      await deliverOrder(token, o.id, codes[o.id] ?? '')
      listVersion.current += 1
      setCarrying((list) => list.filter((x) => x.id !== o.id))
      setStatus(`Pedido ${o.id} entregue. Ganhaste ${euros(o.fee + o.tip)}.`)
      await refresh().catch(() => undefined)
    })

  const left = offer ? secondsLeft(offer.expiresAt, now) : 0

  return (
    <section aria-label="Entregas" className="panel">
      <h2>Entregas</h2>

      {earnings && (
        <ul className="counts" aria-label="Ganhos">
          <li>
            <span className="count-label">Hoje</span>
            <span className="count">{euros(earnings.today)}</span>
          </li>
          <li>
            <span className="count-label">Este mês</span>
            <span className="count">{euros(earnings.thisMonth)}</span>
          </li>
          <li>
            <span className="count-label">Total</span>
            <span className="count">{euros(earnings.total)}</span>
          </li>
        </ul>
      )}

      {earnings && earnings.deliveries.length > 0 && (
        <details>
          <summary>Ganhos por entrega</summary>
          <ul className="menu" aria-label="Ganhos por entrega">
            {earnings.deliveries.map((d) => (
              <li key={d.orderId} className="dish">
                <div>
                  <span className="dish-name">#{d.orderId} · {d.vendorName}</span>
                  <span className="muted dish-desc">
                    {dayHourMinute(d.deliveredAt)} · entrega {euros(d.fee)}
                    {d.tip > 0 && ` · gorjeta ${euros(d.tip)}`}
                  </span>
                </div>
                <span className="price">{euros(d.earning)}</span>
              </li>
            ))}
          </ul>
        </details>
      )}

      <p aria-live="polite" className="ok">
        {!offer &&
          waiting > 0 &&
          (waiting === 1 ? 'Há 1 pedido pronto para recolher.' : `Há ${waiting} pedidos prontos para recolher.`)}
      </p>

      {!offer && (
        <button type="button" onClick={look}>
          Procurar pedido
        </button>
      )}

      {offer && (
        <section aria-label="Proposta" className="order">
          <div className="ticket-head">
            <strong>#{offer.orderId} · {offer.vendorName}</strong>
            <span className={left <= 10 ? 'late' : 'muted'}>{left > 0 ? `${left} s para aceitar` : 'Expirou'}</span>
          </div>
          <p className="muted">
            {offer.location} · {dayHourMinute(offer.deliverAt)} · ganhas {euros(offer.fee)}
          </p>
          <div className="actions">
            <button type="button" onClick={() => accept(offer)} disabled={left === 0}>
              Aceitar
            </button>
            <button type="button" className="secondary" onClick={() => refuse(offer)}>
              Recusar
            </button>
          </div>
        </section>
      )}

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

      {carrying.map((o) => (
        <section key={o.id} aria-label={`Entrega ${o.id}`} className="order">
          <div className="ticket-head">
            <strong>#{o.id} · {o.vendorName}</strong>
            <span className="state">{o.status === 'ASSIGNED' ? 'Recolher no balcão' : 'A caminho do cliente'}</span>
          </div>
          <p className="muted">
            {o.lines.map((l) => `${l.quantity}× ${l.productName}`).join(', ')} · {o.location} · {dayHourMinute(o.deliverAt)}
          </p>
          {o.status === 'ASSIGNED' && <PickupQr orderId={o.id} token={o.pickupToken} />}
          {o.status === 'PICKED_UP' && (
            <form
              className="close-form"
              onSubmit={(e) => {
                e.preventDefault()
                void deliver(o)
              }}
            >
              <input
                aria-label={`Código do cliente para o pedido ${o.id}`}
                placeholder="Código de 4 dígitos"
                inputMode="numeric"
                pattern="[0-9]{4}"
                maxLength={4}
                value={codes[o.id] ?? ''}
                onChange={(e) => setCodes({ ...codes, [o.id]: e.target.value })}
                required
              />
              <button type="submit" aria-label={`Confirmar entrega ${o.id}`}>
                Confirmar entrega
              </button>
            </form>
          )}
        </section>
      ))}
    </section>
  )
}
