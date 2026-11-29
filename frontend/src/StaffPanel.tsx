import { useEffect, useState } from 'react'
import { fetchMenu, fetchMyVendors, setSoldOut, type Product, type Vendor } from './api'
import { euros } from './time'

interface Props {
  token: string
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US2.2: staff marks the dishes of their point of sale as sold out, or back in stock. */
export default function StaffPanel({ token }: Props) {
  const [vendor, setVendor] = useState<Vendor | null>(null)
  const [menu, setMenu] = useState<Product[]>([])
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

  async function toggle(p: Product) {
    if (!vendor) return
    setError(null)
    try {
      const saved = await setSoldOut(token, vendor.id, p.id, p.available)
      setMenu((list) => list.map((x) => (x.id === saved.id ? saved : x)))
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
    </section>
  )
}
