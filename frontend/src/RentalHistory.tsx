import { useEffect, useState } from 'react'
import { fetchRentals, type Rental, type Station } from './api'
import { dayHourMinute, euros } from './time'

interface Props {
  token: string
  stations: Station[]
  /** Changes after each action on the e-bike, so a use that just ended shows up. */
  refreshKey: number
}

function charges(r: Rental): string {
  const parts: string[] = []
  if (r.deposit != null) {
    parts.push(
      r.depositRefunded != null
        ? `depósito ${euros(r.deposit)}, devolvido ${euros(r.depositRefunded)}`
        : `depósito ${euros(r.deposit)}`,
    )
  }
  if (r.overtime != null) {
    parts.push(
      r.overtimeStatus === 'DECLINED' ? `overtime por cobrar: ${euros(r.overtime)}` : `overtime ${euros(r.overtime)}`,
    )
  }
  return parts.join(' · ')
}

/** US9.4: the courier's past uses of the e-bikes, with deposits and overtime. */
export default function RentalHistory({ token, stations, refreshKey }: Props) {
  const [rentals, setRentals] = useState<Rental[] | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let active = true
    fetchRentals(token)
      .then((list) => {
        if (!active) return
        setRentals(list)
        setFailed(false)
      })
      .catch(() => active && setFailed(true))
    return () => {
      active = false
    }
  }, [token, refreshKey])

  const past = (rentals ?? []).filter((r) => r.status !== 'ACTIVE')
  const stationName = (id: number | null) => stations.find((s) => s.id === id)?.name

  return (
    <section aria-label="Usos anteriores" className="panel">
      <h2>Usos anteriores</h2>
      {failed && <p className="muted">Não foi possível carregar os usos anteriores.</p>}
      {rentals && past.length === 0 && <p className="empty">Ainda não usaste nenhuma e-bike.</p>}
      {past.length > 0 && (
        <ul className="menu" aria-label="Usos anteriores">
          {past.map((r) => {
            const end = stationName(r.endStationId)
            const money = charges(r)
            return (
              <li key={r.id} className="dish">
                <div>
                  <span className="dish-name">
                    {r.ebikeCode} · {dayHourMinute(r.startedAt)}
                  </span>
                  <span className="muted dish-desc">
                    {r.status === 'CANCELLED' ? 'cancelado por avaria' : `${r.durationMinutes ?? 0} min`}
                    {end && ` · devolvida em ${end}`}
                    {money && ` · ${money}`}
                  </span>
                </div>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}
