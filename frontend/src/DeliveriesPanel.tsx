import { useEffect, useRef, useState } from 'react'
import {
  acceptOffer,
  deliverOrder,
  fetchAvailability,
  fetchCarrying,
  fetchWaiting,
  INCIDENT_LABEL,
  refuseOffer,
  reportIncident,
  requestOffer,
  setAvailability,
  type CourierOrder,
  type IncidentKind,
  type Offer,
} from './api'
import IncidentForm from './IncidentForm'
import DirectionsLinks from './DirectionsLinks'
import PickupQr from './PickupQr'
import { dayHourMinute, euros } from './time'

interface Props {
  token: string
  /** Told how many orders the courier has in hand. */
  onCarryingChange?: (count: number) => void
}

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function secondsLeft(iso: string, now: number) {
  return Math.max(0, Math.ceil((new Date(iso).getTime() - now) / 1000))
}

/**
 * US5.1: switch availability; US6.1: take orders within the time limit (BR17); US3.7: deliver with the
 * code.
 */
export default function DeliveriesPanel({ token, onCarryingChange }: Props) {
  const [offer, setOffer] = useState<Offer | null>(null)
  const [carrying, setCarrying] = useState<CourierOrder[]>([])
  const [codes, setCodes] = useState<Record<number, string>>({})
  const [waiting, setWaiting] = useState(0)
  // null until the API answers; offers and the waiting count only while available (US5.1).
  const [available, setAvailable] = useState<boolean | null>(null)
  const [switching, setSwitching] = useState(false)
  // The availability now, for answers that arrive after it changed.
  const availableNow = useRef<boolean | null>(null)
  useEffect(() => {
    availableNow.current = available
  }, [available])
  const [now, setNow] = useState(() => Date.now())
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped on every local change to the orders; a list asked for before it is stale.
  const listVersion = useRef(0)
  // Reported orders (SCRUM-62): one that leaves the list by itself was closed by the assistance.
  const reported = useRef(new Set<number>())

  useEffect(() => {
    let active = true
    const load = () => {
      const version = listVersion.current
      return fetchCarrying(token)
        .then((list) => {
          if (!active || version !== listVersion.current) return
          setCarrying(list)
          const closed = [...reported.current].filter((id) => !list.some((o) => o.id === id))
          reported.current = new Set(list.filter((o) => o.incident).map((o) => o.id))
          if (closed.length > 0) setStatus(closed.map((id) => `A assistência fechou o pedido ${id}.`).join(' '))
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

  useEffect(() => onCarryingChange?.(carrying.length), [carrying.length, onCarryingChange])

  // Asked again until it loads: without it the courier could not switch nor look for orders.
  useEffect(() => {
    if (available !== null) return
    let active = true
    const load = () =>
      fetchAvailability(token)
        .then((a) => {
          if (!active) return
          setAvailable(a.available)
          setError(null)
        })
        .catch((err) => active && setError(message(err)))
    void load()
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token, available])

  // US4.2: tell the courier when an order is ready.
  useEffect(() => {
    if (!available) return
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
  }, [token, available])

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

  /** Switching off withdraws the proposed order on the server, so it is dropped here too. */
  const toggle = async () => {
    if (available === null) return
    setSwitching(true)
    setError(null)
    setStatus(null)
    let a: { available: boolean }
    try {
      a = await setAvailability(token, !available)
    } catch (err) {
      setError(message(err))
      // The change may have been made even though the answer was lost: show what the server has.
      a = await fetchAvailability(token).catch(() => ({ available }))
    }
    availableNow.current = a.available
    setAvailable(a.available)
    if (!a.available) {
      setOffer(null)
      setWaiting(0)
    }
    setSwitching(false)
  }

  const look = () =>
    run(async () => {
      const found = await requestOffer(token)
      // Switched off meanwhile: the server withdrew this offer.
      if (!availableNow.current) return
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
      reported.current.delete(o.id)
      setCarrying((list) => list.filter((x) => x.id !== o.id))
      setStatus(`Pedido ${o.id} entregue. Ganhaste ${euros(o.fee + o.tip)}.`)
    })

  const report = (o: CourierOrder, kind: IncidentKind, description: string) =>
    run(async () => {
      const updated = await reportIncident(token, o.id, kind, description)
      listVersion.current += 1
      reported.current.add(o.id)
      setCarrying((list) => list.map((x) => (x.id === o.id ? updated : x)))
    })

  const left = offer ? secondsLeft(offer.expiresAt, now) : 0

  return (
    <section aria-label="Entregas" className="panel">
      <h2>Entregas</h2>

      <label className="availability">
        <input
          type="checkbox"
          role="switch"
          checked={available === true}
          disabled={available === null || switching}
          onChange={() => void toggle()}
        />{' '}
        Disponível para receber pedidos
      </label>

      {available === false && (
        <p className="muted">Estás indisponível: não recebes pedidos novos. Os pedidos que já aceitaste continuam aqui.</p>
      )}

      <p aria-live="polite" className="ok">
        {available &&
          !offer &&
          waiting > 0 &&
          (waiting === 1 ? 'Há 1 pedido pronto para recolher.' : `Há ${waiting} pedidos prontos para recolher.`)}
      </p>

      {available && !offer && (
        <button type="button" onClick={look}>
          Procurar pedido
        </button>
      )}

      {available && offer && (
        <section aria-label="Proposta" className="order">
          <div className="ticket-head">
            <strong>#{offer.orderId} · {offer.vendorName}</strong>
            <span className={left <= 10 ? 'late' : 'muted'}>{left > 0 ? `${left} s para aceitar` : 'Expirou'}</span>
          </div>
          <p className="muted">
            {offer.location} · {dayHourMinute(offer.deliverAt)} · ganhas {euros(offer.fee)}
          </p>
          {offer.groupsWith != null && (
            <p className="ok">Mesmo destino que o pedido #{offer.groupsWith}: leva os dois na mesma viagem.</p>
          )}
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
          <p>
            Cliente: <strong>{o.customerName}</strong>
          </p>
          <p className="muted">
            {o.lines.map((l) => `${l.quantity}× ${l.productName}`).join(', ')} · {o.location} · {dayHourMinute(o.deliverAt)}
          </p>
          {o.status === 'ASSIGNED' && <PickupQr orderId={o.id} token={o.pickupToken} />}
          {o.status === 'PICKED_UP' && (
            <DirectionsLinks
              directions={o.directions ?? { latitude: o.latitude, longitude: o.longitude, note: null }}
            />
          )}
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
          {o.incident ? (
            <p className="muted">
              {INCIDENT_LABEL[o.incident.kind]}. A assistência foi avisada e vai resolver o pedido contigo.
            </p>
          ) : (
            <IncidentForm orderId={o.id} onReport={(kind, description) => report(o, kind, description)} />
          )}
        </section>
      ))}
    </section>
  )
}
