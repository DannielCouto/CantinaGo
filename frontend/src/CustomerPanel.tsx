import { useEffect, useState, type FormEvent } from 'react'
import {
  fetchBuildings,
  fetchMyOrders,
  fetchServiceArea,
  cancelOrder,
  payOrder,
  orderWindowsOf,
  placeOrder,
  type Building,
  type Order,
  type OrderLocation,
  type OrderStatus,
  type ProblemSummary,
  type Product,
  type ServiceArea,
  type Vendor,
} from './api'
import AddressMapPicker from './AddressMapPicker'
import type { Point } from './geo'
import RatingForm from './RatingForm'
import TipForm from './TipForm'
import ProblemForm from './ProblemForm'
import MenuBrowser from './MenuBrowser'
import Tabs from './Tabs'
import { useArrivalNotice } from './useArrivalNotice'
import { dayHourMinute, euros, suggestDelivery } from './time'

interface Props {
  token: string
}

interface CartLine {
  product: Product
  quantity: number
}

const REFRESH_MS = 5000

const STATUS_LABEL: Record<OrderStatus, string> = {
  AWAITING_PAYMENT: 'Por pagar',
  PAID: 'Pago',
  READY: 'Pronto',
  ASSIGNED: 'Atribuído',
  PICKED_UP: 'Recolhido',
  DELIVERED: 'Entregue',
  CANCELLED: 'Cancelado',
}

/** SCRUM-61 */
function problemText(p: ProblemSummary): string {
  if (p.status === 'APPROVED') return `Reembolso de ${euros(p.refundAmount)} aprovado.`
  if (p.status === 'REJECTED') return `Reembolso recusado: ${p.rejectionReason ?? ''}`
  return `Problema reportado: em análise (${euros(p.refundAmount)}).`
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US3.1–US3.5: the customer orders from a menu, picks where and when, pays and follows the order. */
export default function CustomerPanel({ token }: Props) {
  const [vendor, setVendor] = useState<Vendor | null>(null)
  const [cart, setCart] = useState<CartLine[]>([])
  const [buildings, setBuildings] = useState<Building[]>([])
  const [where, setWhere] = useState<'campus' | 'address'>('campus')
  const [buildingId, setBuildingId] = useState('')
  const [room, setRoom] = useState('')
  const [address, setAddress] = useState('')
  /** US3.1: where to deliver an address, marked on the map. */
  const [point, setPoint] = useState<Point | null>(null)
  const [area, setArea] = useState<ServiceArea | null>(null)
  /** The day of the menu on screen, empty for today. */
  const [day, setDay] = useState('')
  const [deliverAt, setDeliverAt] = useState('')
  const [orders, setOrders] = useState<Order[]>([])
  const [error, setError] = useState<string | null>(null)
  const [tab, setTab] = useState<'order' | 'orders'>('order')
  const arrival = useArrivalNotice(orders)

  useEffect(() => {
    let active = true
    fetchBuildings(token)
      .then((list) => active && setBuildings(list))
      .catch(() => undefined)
    fetchServiceArea(token)
      .then((a) => active && setArea(a))
      .catch(() => undefined)
    const load = () =>
      fetchMyOrders(token)
        .then((list) => active && setOrders(list))
        .catch(() => undefined)
    void load()
    // US3.5: the state follows without reloading the page.
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  function add(p: Product, v: Vendor) {
    if (cart.length === 0 || vendor?.id !== v.id) setDeliverAt(suggestDelivery(orderWindowsOf(v), day, new Date()))
    if (vendor && vendor.id !== v.id) {
      setCart([{ product: p, quantity: 1 }])
    } else {
      setCart((lines) => {
        const found = lines.find((l) => l.product.id === p.id)
        return found
          ? lines.map((l) => (l.product.id === p.id ? { ...l, quantity: l.quantity + 1 } : l))
          : [...lines, { product: p, quantity: 1 }]
      })
    }
    setVendor(v)
  }

  function changeDay(next: string) {
    setDay(next)
    if (vendor) setDeliverAt(suggestDelivery(orderWindowsOf(vendor), next, new Date()))
  }

  function changeQuantity(id: number, delta: number) {
    setCart((lines) =>
      lines.map((l) => (l.product.id === id ? { ...l, quantity: l.quantity + delta } : l)).filter((l) => l.quantity > 0),
    )
  }

  function useMyLocation() {
    navigator.geolocation?.getCurrentPosition((pos) => {
      setPoint({ latitude: pos.coords.latitude, longitude: pos.coords.longitude })
    })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!vendor || cart.length === 0) return
    setError(null)
    if (where === 'address' && !point) {
      setError('Marca no mapa onde entregar.')
      return
    }
    const location: OrderLocation =
      where === 'campus' || !point
        ? { buildingId: Number(buildingId), room }
        : { address, latitude: point.latitude, longitude: point.longitude }
    try {
      const placed = await placeOrder(
        token,
        vendor.id,
        cart.map((l) => ({ productId: l.product.id, quantity: l.quantity })),
        location,
        new Date(deliverAt).toISOString(),
      )
      setOrders((list) => [placed, ...list.filter((o) => o.id !== placed.id)])
      setCart([])
      setTab('orders')
    } catch (err) {
      setError(message(err))
    }
  }

  async function pay(o: Order, method: 'MBWAY' | 'CARD') {
    setError(null)
    try {
      const paid = await payOrder(token, o.id, method)
      setOrders((list) => list.map((x) => (x.id === paid.id ? paid : x)))
    } catch (err) {
      setError(message(err))
    }
  }

  async function cancel(o: Order) {
    setError(null)
    try {
      const cancelled = await cancelOrder(token, o.id)
      setOrders((list) => list.map((x) => (x.id === cancelled.id ? cancelled : x)))
    } catch (err) {
      setError(message(err))
    }
  }

  const building = buildings.find((b) => String(b.id) === buildingId)
  const inProgress = orders.filter((o) => o.status !== 'DELIVERED' && o.status !== 'CANCELLED').length
  const itemsTotal = cart.reduce((sum, l) => sum + l.product.price * l.quantity, 0)

  const shop = (
    <div className="shop">
      <MenuBrowser
        onDateChange={changeDay}
        actions={(p, v) => (
          <button type="button" className="secondary small" onClick={() => add(p, v)} aria-label={`Adicionar ${p.name}`}>
            Adicionar
          </button>
        )}
      />

      {cart.length > 0 && vendor && (
        <section aria-label="Carrinho" className="panel mine">
          <h2>Carrinho · {vendor.name}</h2>
          <ul className="cart">
            {cart.map((l) => (
              <li key={l.product.id}>
                <span>{l.product.name}</span>
                <span className="qty">
                  <button type="button" className="secondary small" onClick={() => changeQuantity(l.product.id, -1)} aria-label={`Menos ${l.product.name}`}>
                    −
                  </button>
                  {l.quantity}
                  <button type="button" className="secondary small" onClick={() => changeQuantity(l.product.id, 1)} aria-label={`Mais ${l.product.name}`}>
                    +
                  </button>
                </span>
                <span className="price">{euros(l.product.price * l.quantity)}</span>
              </li>
            ))}
          </ul>
          <p className="muted">Produtos: {euros(itemsTotal)} · a taxa de entrega depende do local (campus ou morada).</p>

          <form className="checkout" onSubmit={submit}>
            <fieldset>
              <legend>Onde entregar</legend>
              <label className="radio">
                <input type="radio" checked={where === 'campus'} onChange={() => setWhere('campus')} /> No campus
              </label>
              <label className="radio">
                <input type="radio" checked={where === 'address'} onChange={() => setWhere('address')} /> Numa morada perto
              </label>
            </fieldset>

            {where === 'campus' ? (
              <div className="row">
                <label>
                  Edifício
                  <select value={buildingId} onChange={(e) => { setBuildingId(e.target.value); setRoom('') }} required>
                    <option value="" disabled>
                      Escolhe…
                    </option>
                    {buildings.map((b) => (
                      <option key={b.id} value={b.id}>
                        {b.name}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Sala
                  <select value={room} onChange={(e) => setRoom(e.target.value)} required disabled={!building}>
                    <option value="" disabled>
                      Escolhe…
                    </option>
                    {building?.rooms.map((r) => (
                      <option key={r} value={r}>
                        {r}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
            ) : (
              <>
                <div className="row">
                  <label className="wide">
                    Morada
                    <input value={address} onChange={(e) => setAddress(e.target.value)} required />
                  </label>
                  <button type="button" className="secondary" onClick={useMyLocation}>
                    Usar a minha localização
                  </button>
                </div>
                {area && <AddressMapPicker area={area} buildings={buildings} value={point} onChange={setPoint} />}
              </>
            )}

            <label>
              Entregar às
              <input type="datetime-local" value={deliverAt} onChange={(e) => setDeliverAt(e.target.value)} required />
            </label>
            <button type="submit">Encomendar</button>
          </form>
        </section>
      )}
    </div>
  )

  const myOrders = (
    <section aria-label="Os meus pedidos" className="panel">
      <h2>Os meus pedidos</h2>
      {orders.length === 0 && <p className="empty">Ainda não tens pedidos.</p>}
      {arrival.canAsk && orders.length > 0 && (
        <p className="actions">
          <button type="button" className="secondary" onClick={() => void arrival.ask()}>
            Avisar-me quando o estafeta estiver a chegar
          </button>
        </p>
      )}
      {orders.map((o) => (
        <section key={o.id} aria-label={`Pedido ${o.id}`} className="order">
          <div className="ticket-head">
            <strong>#{o.id} · {o.vendorName}</strong>
            <span className={`state state-${o.status.toLowerCase()}`}>{STATUS_LABEL[o.status]}</span>
          </div>
          {o.courierArriving && (
            <p className="arriving">
              <strong>O estafeta está a chegar.</strong> Vai até à entrada com o código de entrega.
            </p>
          )}
          <p className="muted">
            {o.lines.map((l) => `${l.quantity}× ${l.productName}`).join(', ')} · {o.location} · {dayHourMinute(o.deliverAt)}
          </p>
          <p>
            Total {euros(o.total)} <span className="muted">(entrega {euros(o.deliveryFee)})</span>
          </p>
          {o.status === 'AWAITING_PAYMENT' && (
            <div className="actions">
              <button type="button" onClick={() => pay(o, 'MBWAY')}>
                Pagar com MB WAY
              </button>
              <button type="button" className="secondary" onClick={() => pay(o, 'CARD')}>
                Pagar com cartão
              </button>
            </div>
          )}
          {(o.status === 'AWAITING_PAYMENT' || o.status === 'PAID') && (
            <button type="button" className="secondary danger small" onClick={() => cancel(o)} aria-label={`Cancelar pedido ${o.id}`}>
              Cancelar pedido
            </button>
          )}
          {o.status !== 'AWAITING_PAYMENT' && o.status !== 'CANCELLED' && o.status !== 'DELIVERED' && (
            <p className="code-line">
              Código de entrega: <strong>{o.deliveryCode}</strong>
            </p>
          )}
          {o.status === 'DELIVERED' && !o.problem && (
            <ProblemForm
              token={token}
              order={o}
              onReported={(p) =>
                setOrders((list) =>
                  list.map((x) =>
                    x.id === o.id
                      ? { ...x, problem: { id: p.id, status: p.status, refundAmount: p.refundAmount, rejectionReason: null, hasPhoto: p.hasPhoto } }
                      : x,
                  ),
                )
              }
            />
          )}
          {o.status === 'DELIVERED' && !o.rating && (
            <RatingForm
              token={token}
              orderId={o.id}
              onRated={(rated) => setOrders((list) => list.map((x) => (x.id === o.id ? { ...x, rating: rated.rating } : x)))}
            />
          )}
          {o.status === 'DELIVERED' && o.tip === 0 && (
            <TipForm
              token={token}
              orderId={o.id}
              onTipped={(tipped) =>
                setOrders((list) => list.map((x) => (x.id === o.id ? { ...x, tip: tipped.tip, total: tipped.total } : x)))
              }
            />
          )}
          {o.tip > 0 && <p className="ok">Deste {euros(o.tip)} de gorjeta ao estafeta. Obrigado!</p>}
          {o.rating && (
            <p className="muted">
              A tua avaliação: {o.rating.stars} de 5 estrelas <span aria-hidden="true">{'★'.repeat(o.rating.stars)}</span>
            </p>
          )}
          {o.problem && <p className={o.problem.status === 'REJECTED' ? 'error' : 'ok'}>{problemText(o.problem)}</p>}
        </section>
      ))}
    </section>
  )

  return (
    <>
      <Tabs
        label="Espaço do cliente"
        selected={tab}
        onSelect={(next) => {
          setError(null)
          setTab(next)
        }}
        tabs={[
          { id: 'order', label: 'Encomendar', content: shop },
          { id: 'orders', label: 'Os meus pedidos', count: inProgress, content: myOrders },
        ]}
      />
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </>
  )
}
