import { useEffect, useState, type ReactNode } from 'react'
import { describeHours, fetchMenu, fetchVendors, orderWindowsOf, type Product, type Vendor } from './api'
import { euros, nextWorkingDay } from './time'

interface Props {
  /** Shown next to each available product (e.g. "add to cart"). */
  actions?: (product: Product, vendor: Vendor) => ReactNode
  /** Told the day picked, empty for today. */
  onDateChange?: (date: string) => void
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US2.1: the menu of each point of sale, with prices, descriptions and hours. */
export default function MenuBrowser({ actions, onDateChange }: Props = {}) {
  const [vendors, setVendors] = useState<Vendor[]>([])
  const [vendorId, setVendorId] = useState<number | null>(null)
  const [next] = useState(() => nextWorkingDay(new Date()))
  /** Empty for today. */
  const [date, setDate] = useState('')
  const [menu, setMenu] = useState<Product[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchVendors()
      .then((list) => {
        if (!active) return
        setVendors(list)
        const crasto = list.find((v) => v.name === 'Cantina do Crasto') ?? list[0]
        if (crasto) setVendorId(crasto.id)
      })
      .catch((e) => active && setError(message(e)))
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (vendorId === null) return
    let active = true
    fetchMenu(vendorId, date || undefined)
      .then((list) => active && setMenu(list))
      .catch((e) => active && setError(message(e)))
    return () => {
      active = false
    }
  }, [vendorId, date])

  const vendor = vendors.find((v) => v.id === vendorId)

  return (
    <section aria-label="Ementas" className="panel">
      <h2>Ementas</h2>
      <label className="station-filter">
        Ponto de venda
        <select value={vendorId ?? ''} onChange={(e) => setVendorId(Number(e.target.value))} disabled={vendors.length === 0}>
          {vendors.map((v) => (
            <option key={v.id} value={v.id}>
              {v.name}
            </option>
          ))}
        </select>
      </label>
      <label className="station-filter">
        Dia
        <select
          value={date}
          onChange={(e) => {
            setDate(e.target.value)
            onDateChange?.(e.target.value)
          }}
        >
          <option value="">Hoje</option>
          <option value={next.date}>{next.label}</option>
        </select>
      </label>
      {vendor && (
        <p className="muted">
          <strong className={vendor.openNow ? 'ok' : 'late'}>{vendor.openNow ? 'Aberto agora' : 'Fechado agora'}</strong> ·
          dias úteis, {describeHours(vendor.windows)}
          {orderWindowsOf(vendor).length === 0
            ? ' · não aceita encomendas'
            : describeHours(orderWindowsOf(vendor)) !== describeHours(vendor.windows) &&
              ` · encomendas para as ${describeHours(orderWindowsOf(vendor))}`}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {menu?.length === 0 && <p className="empty">Sem ementa para este dia.</p>}
      {menu && menu.length > 0 && (
        <ul className="menu" aria-label="Ementa">
          {menu.map((p) => (
            <li key={p.id} className={p.available ? 'dish' : 'dish sold-out'}>
              <div>
                <span className="dish-name">{p.name}</span>
                {p.description && <span className="muted dish-desc">{p.description}</span>}
              </div>
              <div className="dish-side">
                <span className="price">{euros(p.price)}</span>
                {!p.available && <span className="late">Esgotado</span>}
                {p.available && vendor && actions?.(p, vendor)}
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
