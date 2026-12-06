import { useEffect, useState } from 'react'
import { fetchTopDishes, type DishCount } from './api'

const PERIODS = [
  { days: 7, label: 'Últimos 7 dias' },
  { days: 30, label: 'Últimos 30 dias' },
]

function plural(n: number, one: string, many: string) {
  return `${n} ${n === 1 ? one : many}`
}

/** SCRUM-64 (US11.2): the point of sale's most ordered dishes, to plan production. */
export default function TopDishesCard({ token, vendorId }: { token: string; vendorId: number }) {
  const [days, setDays] = useState(7)
  const [dishes, setDishes] = useState<DishCount[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchTopDishes(token, vendorId, days)
      .then((list) => {
        if (!active) return
        setDishes(list)
        setError(null)
      })
      .catch((err: unknown) => {
        if (active) setError(err instanceof Error ? err.message : 'Erro inesperado.')
      })
    return () => {
      active = false
    }
  }, [token, vendorId, days])

  return (
    <section aria-label="Pratos mais pedidos" className="top-dishes">
      <div className="ticket-head">
        <h3>Pratos mais pedidos</h3>
        <label>
          Período{' '}
          <select value={days} onChange={(e) => setDays(Number(e.target.value))}>
            {PERIODS.map((p) => (
              <option key={p.days} value={p.days}>
                {p.label}
              </option>
            ))}
          </select>
        </label>
      </div>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {dishes?.length === 0 && <p className="empty">Sem pedidos neste período.</p>}
      {dishes && dishes.length > 0 && (
        <ol aria-label="Pratos mais pedidos">
          {dishes.map((d) => (
            <li key={d.productId}>
              <strong>{d.name}</strong>{' '}
              <span className="muted">
                {plural(d.quantity, 'prato', 'pratos')} em {plural(d.orders, 'pedido', 'pedidos')}
              </span>
            </li>
          ))}
        </ol>
      )}
    </section>
  )
}
