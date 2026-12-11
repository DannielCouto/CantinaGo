import { useCallback, useEffect, useState } from 'react'
import {
  cancelReservation,
  fetchActiveRental,
  fetchActiveReservation,
  fetchStations,
  reportFault,
  reserveEBike,
  returnEBike,
  unlockEBike,
  type EBike,
  type Rental,
  type Reservation,
  type Station,
} from './api'
import RentalHistory from './RentalHistory'
import StationBrowser from './StationBrowser'
import { euros, hourMinute } from './time'

interface Props {
  token: string
}

/** What the courier sees after a return: duration, deposit back and overtime (US7.6, US9.4). */
function describe(r: Rental): string {
  const parts = [`Devolveste a ${r.ebikeCode} ao fim de ${r.durationMinutes ?? 0} min`]
  if (r.depositRefunded != null) parts.push(`depósito devolvido: ${euros(r.depositRefunded)}`)
  if (r.overtime != null) {
    parts.push(
      r.overtimeStatus === 'DECLINED'
        ? `overtime por cobrar: ${euros(r.overtime)}`
        : `overtime: ${euros(r.overtime)}`,
    )
  } else {
    parts.push('sem overtime')
  }
  return parts.join(' · ') + '.'
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US7.1, US7.5, US9.4: the courier reserves, unlocks and returns an e-bike (BR1–BR7 enforced by the API). */
export default function CourierPanel({ token }: Props) {
  const [reservation, setReservation] = useState<Reservation | null>(null)
  const [rental, setRental] = useState<Rental | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [refreshKey, setRefreshKey] = useState(0)
  const [stations, setStations] = useState<Station[]>([])
  const [returnStation, setReturnStation] = useState('')
  const [summary, setSummary] = useState<string | null>(null)
  const [fault, setFault] = useState('')

  useEffect(() => {
    fetchStations()
      .then(setStations)
      .catch(() => setStations([]))
  }, [])

  const reload = useCallback(
    () =>
      Promise.all([fetchActiveReservation(token), fetchActiveRental(token)]).then(([res, ren]) => {
        setReservation(res)
        setRental(ren)
      }),
    [token],
  )

  useEffect(() => {
    let active = true
    Promise.all([fetchActiveReservation(token), fetchActiveRental(token)])
      .then(([res, ren]) => {
        if (!active) return
        setReservation(res)
        setRental(ren)
      })
      .catch((err) => active && setError(message(err)))
      .finally(() => active && setLoaded(true))
    return () => {
      active = false
    }
  }, [token])

  /** Applies the action's result; on failure shows the problem detail and resyncs with the API. */
  async function run(action: () => Promise<void>) {
    setError(null)
    setSummary(null)
    try {
      await action()
    } catch (err) {
      setError(message(err))
      await reload().catch(() => undefined)
    }
    setRefreshKey((k) => k + 1)
  }

  const reserve = (bike: EBike) =>
    run(async () => {
      setReservation(await reserveEBike(token, bike.code))
    })
  const unlock = (code: string) =>
    run(async () => {
      setRental(await unlockEBike(token, code))
      setReservation(null)
    })
  const cancel = (id: number) =>
    run(async () => {
      await cancelReservation(token, id)
      setReservation(null)
    })

  const giveBack = (id: number) =>
    run(async () => {
      const ended = await returnEBike(token, id, Number(returnStation))
      setRental(null)
      setReturnStation('')
      setSummary(describe(ended))
    })

  const report = (r: Rental) =>
    run(async () => {
      const after = await reportFault(token, r.id, fault, returnStation ? Number(returnStation) : undefined)
      setRental(null)
      setFault('')
      setReturnStation('')
      setSummary(
        after.status === 'CANCELLED'
          ? `Avaria reportada: o uso da ${after.ebikeCode} foi cancelado sem custos. Podes reservar outra e-bike.`
          : `Avaria reportada. ${describe(after)}`,
      )
    })

  const idle = loaded && !reservation && !rental

  return (
    <>
      <section aria-label="A minha e-bike" className="panel mine">
        <h2>A minha e-bike</h2>
        {rental && (
          <p>
            <strong>Em uso: {rental.ebikeCode}</strong> desde as {hourMinute(rental.startedAt)} · duração máxima{' '}
            {rental.maxRentalMinutes} min
          </p>
        )}
        {rental && (
          <form
            className="return"
            onSubmit={(e) => {
              e.preventDefault()
              void giveBack(rental.id)
            }}
          >
            <label>
              Estação de devolução
              <select value={returnStation} onChange={(e) => setReturnStation(e.target.value)} required>
                <option value="" disabled>
                  Escolhe a estação
                </option>
                {stations.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </label>
            <button type="submit" disabled={!returnStation}>
              Devolver
            </button>
          </form>
        )}
        {rental && (
          <form
            className="fault"
            onSubmit={(e) => {
              e.preventDefault()
              void report(rental)
            }}
          >
            <label>
              O que avariou?
              <input value={fault} onChange={(e) => setFault(e.target.value)} placeholder="ex.: travões, pedal" required />
            </label>
            <button type="submit" className="secondary">
              Reportar avaria
            </button>
            <p className="muted hint">
              Nos primeiros 5 minutos o uso é cancelado sem custos; depois, indica acima a estação onde deixaste a e-bike.
            </p>
          </form>
        )}
        {summary && (
          <p role="status" className="ok">
            {summary}
          </p>
        )}
        {reservation && !rental && (
          <div className="reservation">
            <p>
              <strong>Reserva ativa: {reservation.ebikeCode}</strong> · expira às {hourMinute(reservation.expiresAt)}
            </p>
            <div className="actions">
              <button type="button" onClick={() => unlock(reservation.ebikeCode)} aria-label={`Desbloquear ${reservation.ebikeCode}`}>
                Desbloquear
              </button>
              <button type="button" className="secondary" onClick={() => cancel(reservation.id)}>
                Cancelar reserva
              </button>
            </div>
          </div>
        )}
        {idle && <p className="empty">Sem e-bike reservada nem em uso.</p>}
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
      </section>

      <StationBrowser
        refreshKey={refreshKey}
        actions={
          idle
            ? (bike) => (
                <div className="actions">
                  <button type="button" className="secondary" onClick={() => reserve(bike)} aria-label={`Reservar ${bike.code}`}>
                    Reservar
                  </button>
                  <button type="button" onClick={() => unlock(bike.code)} aria-label={`Desbloquear ${bike.code}`}>
                    Desbloquear
                  </button>
                </div>
              )
            : undefined
        }
      />

      <RentalHistory token={token} stations={stations} refreshKey={refreshKey} />
    </>
  )
}
