import { useEffect, useState } from 'react'
import { fetchEarnings, fetchMyPayouts, type Earnings, type MyPayout } from './api'
import { dayHourMinute, euros, periodLabel } from './time'

interface Props {
  token: string
}

const REFRESH_MS = 5000

/**
 * US9.1: what the courier earned per delivery, today and this month; SCRUM-60: how customers rated it;
 * US9.3: the payouts generated for them.
 */
export default function EarningsPanel({ token }: Props) {
  const [earnings, setEarnings] = useState<Earnings | null>(null)
  const [payouts, setPayouts] = useState<MyPayout[] | null>(null)

  // US9.3: payouts change only when the manager generates them; read once.
  useEffect(() => {
    let active = true
    fetchMyPayouts(token)
      .then((p) => active && setPayouts(p))
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [token])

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
      {payouts && (
        <>
          <h3>Pagamentos</h3>
          {payouts.length === 0 ? (
            <p className="empty">Ainda não foram gerados pagamentos.</p>
          ) : (
            <ul className="menu" aria-label="Pagamentos">
              {payouts.map((p) => (
                <li key={p.id} className="dish">
                  <div>
                    <span className="dish-name">{periodLabel(p.period, p.start, p.end)}</span>
                    <span className="muted dish-desc">
                      {p.deliveries} {p.deliveries === 1 ? 'entrega' : 'entregas'} · gorjetas {euros(p.tips)}
                    </span>
                  </div>
                  <span className="price">{euros(p.total)}</span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  )
}
