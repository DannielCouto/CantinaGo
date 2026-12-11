import { useEffect, useState } from 'react'
import {
  fetchMenu,
  fetchMyVendors,
  fetchQueue,
  markReady,
  pickUpOrder,
  setSoldOut,
  type Product,
  type QueuedOrder,
  type Vendor,
} from './api'
import OrderHoursForm from './OrderHoursForm'
import QrReader from './QrReader'
import TopDishesCard from './TopDishesCard'
import { dayHourMinute, euros } from './time'

const REFRESH_MS = 5000

const QUEUE_LABEL: Record<string, string> = { PAID: 'Por preparar', READY: 'Pronto', ASSIGNED: 'Estafeta a caminho' }

interface Props {
  token: string
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/**
 * US2.2: staff marks the dishes of their point of sale as sold out, or back in stock; SCRUM-33: sets
 * when it takes orders.
 */
export default function StaffPanel({ token }: Props) {
  const [vendor, setVendor] = useState<Vendor | null>(null)
  const [menu, setMenu] = useState<Product[]>([])
  const [queue, setQueue] = useState<QueuedOrder[]>([])
  const [qr, setQr] = useState<Record<number, string>>({})
  /** The order whose QR the camera is reading. */
  const [scanning, setScanning] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchMyVendors(token)
      .then(async (list) => {
        if (!active || list.length === 0) return
        setVendor(list[0])
        const products = await fetchMenu(list[0].id)
        if (active) setMenu(products)
      })
      .catch((e) => active && setError(message(e)))
    return () => {
      active = false
    }
  }, [token])

  // US4.1: the queue refreshes on its own, ordered by pickup time.
  useEffect(() => {
    if (!vendor) return
    let active = true
    const load = () =>
      fetchQueue(token, vendor.id)
        .then((list) => active && setQueue(list))
        .catch(() => undefined)
    void load()
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token, vendor])

  async function ready(o: QueuedOrder) {
    setError(null)
    try {
      const saved = await markReady(token, o.id)
      setQueue((list) => list.map((x) => (x.id === saved.id ? saved : x)))
    } catch (err) {
      setError(message(err))
    }
  }

  async function handOver(o: QueuedOrder, pickupToken: string) {
    setError(null)
    setScanning(null)
    try {
      const saved = await pickUpOrder(token, o.id, pickupToken.trim())
      setQueue((list) => list.filter((x) => x.id !== saved.id))
    } catch (err) {
      setError(message(err))
    }
  }

  async function toggle(p: Product) {
    if (!vendor) return
    setError(null)
    try {
      const saved = await setSoldOut(token, vendor.id, p.id, p.available)
      setMenu((list) => list.map((x) => (x.id === saved.id ? saved : x)))
      // The paid orders with this dish are flagged (or no longer are).
      setQueue(await fetchQueue(token, vendor.id))
    } catch (err) {
      setError(message(err))
    }
  }

  return (
    <section aria-label="Ponto de venda" className="panel">
      <h2>{vendor ? vendor.name : 'Ponto de venda'}</h2>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {vendor && <OrderHoursForm key={`hours-${vendor.id}`} token={token} vendor={vendor} onSaved={setVendor} />}
      <h3>Fila de pedidos</h3>
      {queue.length === 0 && <p className="empty">Sem pedidos pagos.</p>}
      <ul className="tickets" aria-label="Fila de pedidos">
        {queue.map((o) => (
          <li key={o.id} className="ticket">
            <div className="ticket-head">
              <strong>#{o.id} · {dayHourMinute(o.deliverAt)}</strong>
              <span className="state">{QUEUE_LABEL[o.status] ?? o.status}</span>
            </div>
            <p className="ticket-desc">
              {o.lines.map((l) => `${l.quantity}× ${l.productName}`).join(', ')} · {o.location}
            </p>
            {o.soldOut.length > 0 && <p className="late">Esgotado: {o.soldOut.join(', ')}</p>}
            {o.status === 'PAID' && (
              <button type="button" onClick={() => ready(o)} aria-label={`Pronto #${o.id}`}>
                Marcar como pronto
              </button>
            )}
            {o.status === 'ASSIGNED' && (
              <form
                className="close-form"
                onSubmit={(e) => {
                  e.preventDefault()
                  void handOver(o, qr[o.id] ?? '')
                }}
              >
                <input
                  aria-label={`QR do estafeta para #${o.id}`}
                  placeholder="Ler o QR do estafeta"
                  value={qr[o.id] ?? ''}
                  onChange={(e) => setQr({ ...qr, [o.id]: e.target.value })}
                  required
                />
                <button type="submit" aria-label={`Entregar #${o.id} ao estafeta`}>
                  Entregar ao estafeta
                </button>
                <button
                  type="button"
                  className="secondary"
                  onClick={() => setScanning(scanning === o.id ? null : o.id)}
                  aria-label={scanning === o.id ? `Fechar a câmara de #${o.id}` : `Ler com a câmara o QR de #${o.id}`}
                >
                  {scanning === o.id ? 'Fechar câmara' : 'Ler com a câmara'}
                </button>
              </form>
            )}
            {o.status === 'ASSIGNED' && scanning === o.id && <QrReader onRead={(text) => handOver(o, text)} />}
          </li>
        ))}
      </ul>

      <h3>Ementa</h3>
      <ul className="menu">
        {menu.map((p) => (
          <li key={p.id} className={p.available ? 'dish' : 'dish sold-out'}>
            <div>
              <span className="dish-name">{p.name}</span>
              <span className="muted dish-desc">{euros(p.price)}</span>
            </div>
            <label className="check">
              <input type="checkbox" checked={!p.available} onChange={() => toggle(p)} aria-label={`${p.name} esgotado`} />
              Esgotado
            </label>
          </li>
        ))}
      </ul>

      {vendor && <TopDishesCard key={`top-${vendor.id}`} token={token} vendorId={vendor.id} />}
    </section>
  )
}
