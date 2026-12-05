import { useEffect, useState } from 'react'
import { fetchEarnings, type Earnings } from './api'
import { dayHourMinute, euros } from './time'

interface Props {
  token: string
}

const REFRESH_MS = 5000

/** US9.1: what the courier earned per delivery, today and this month; SCRUM-60: how customers rated it. */
export default function EarningsPanel({ token }: Props) {
  const [earnings, setEarnings] = useState<Earnings | null>(null)

  useEffect(() => {
    let active = true
    const load = () =>
      fetchEarnings(token)
        .then((e) => active && setEarnings(e))
        .catch(() => undefined)
    void load()
    const timer = setInterval(load, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  return (
    <section aria-label="Ganhos" className="panel">
      <h2>Ganhos</h2>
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
          <li>
            <span className="count-label">Avaliação média</span>
            <span className="count">
              {earnings.averageRating == null
                ? 'sem avaliações'
                : `${earnings.averageRating.toLocaleString('pt-PT')} ★ (${earnings.ratings})`}
            </span>
          </li>
        </ul>
      )}
      {earnings?.deliveries.length === 0 && <p className="empty">Ainda não fizeste entregas.</p>}
      {earnings && earnings.deliveries.length > 0 && (
        <>
          <h3>Ganhos por entrega</h3>
          <ul className="menu" aria-label="Ganhos por entrega">
            {earnings.deliveries.map((d) => (
              <li key={d.orderId} className="dish">
                <div>
                  <span className="dish-name">#{d.orderId} · {d.vendorName}</span>
                  <span className="muted dish-desc">
                    {dayHourMinute(d.deliveredAt)} · entrega {euros(d.fee)}
                    {d.tip > 0 && ` · gorjeta ${euros(d.tip)}`}
                    {d.stars != null && ` · ${d.stars} ★`}
                  </span>
                </div>
                <span className="price">{euros(d.earning)}</span>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}
