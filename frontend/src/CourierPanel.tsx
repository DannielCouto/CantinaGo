import { useCallback, useEffect, useState } from 'react'
import {
  cancelReservation,
  fetchActiveRental,
  fetchActiveReservation,
  reserveEBike,
  unlockEBike,
  type EBike,
  type Rental,
  type Reservation,
} from './api'
import StationBrowser from './StationBrowser'
import { hourMinute } from './time'

interface Props {
  token: string
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US7.1: the courier reserves and unlocks an e-bike (BR1, BR6, BR7 enforced by the API). */
export default function CourierPanel({ token }: Props) {
  const [reservation, setReservation] = useState<Reservation | null>(null)
  const [rental, setRental] = useState<Rental | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [refreshKey, setRefreshKey] = useState(0)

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
    </>
  )
}
