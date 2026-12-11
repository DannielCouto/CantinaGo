import { useEffect, useState, type FormEvent } from 'react'
import {
  fetchFleet,
  fetchMoves,
  fetchStations,
  moveEBike,
  type EBikeMove,
  type FleetEBike,
  type Station,
} from './api'
import { dayHourMinute } from './time'

interface Props {
  token: string
  /** The operator records moves; the manager only looks. */
  canMove: boolean
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** Only a bike standing at a station can be taken elsewhere (available or in maintenance). */
function docked(b: FleetEBike) {
  return b.stationId !== null && (b.status === 'AVAILABLE' || b.status === 'MAINTENANCE')
}

/** SCRUM-1130 (US7.13): the operator records e-bikes moved between stations to balance the offer. */
export default function RebalancePanel({ token, canMove }: Props) {
  const [bikes, setBikes] = useState<FleetEBike[]>([])
  const [stations, setStations] = useState<Station[]>([])
  const [moves, setMoves] = useState<EBikeMove[]>([])
  const [code, setCode] = useState('')
  const [toStationId, setToStationId] = useState('')
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    Promise.all([fetchFleet(token), fetchStations(), fetchMoves(token)])
      .then(([fleet, list, log]) => {
        if (!active) return
        setBikes(fleet)
        setStations(list)
        setMoves(log)
      })
      .catch((err: unknown) => active && setError(message(err)))
    return () => {
      active = false
    }
  }, [token])

  const bike = bikes.find((b) => b.code === code)
  // BR3: retired bikes leave their station; every other one takes a dock.
  const occupied = (stationId: number) =>
    bikes.filter((b) => b.stationId === stationId && b.status !== 'RETIRED').length

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!bike || !toStationId) return
    setBusy(true)
    setError(null)
    setStatus(null)
    try {
      const m = await moveEBike(token, bike.code, Number(toStationId))
      const to = Number(toStationId)
      setMoves((log) => [m, ...log])
      setBikes((list) =>
        list.map((b) => (b.code === m.ebikeCode ? { ...b, stationId: to, stationName: m.to } : b)),
      )
      setStatus(`${m.ebikeCode} levada para ${m.to}.`)
      setCode('')
      setToStationId('')
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Redistribuição" className="panel">
      <h2>Redistribuição de e-bikes</h2>

      {canMove && (
        <form className="register" onSubmit={submit}>
          <label>
            E-bike
            <select
              value={code}
              onChange={(e) => {
                setCode(e.target.value)
                setToStationId('')
              }}
              required
            >
              <option value="">— escolher —</option>
              {bikes.filter(docked).map((b) => (
                <option key={b.code} value={b.code}>
                  {b.code} · {b.stationName}
                </option>
              ))}
            </select>
          </label>
          <label>
            Para a estação
            <select value={toStationId} onChange={(e) => setToStationId(e.target.value)} required disabled={!bike}>
              <option value="">— escolher —</option>
              {stations
                .filter((s) => s.id !== bike?.stationId)
                .map((s) => {
                  const free = s.capacity - occupied(s.id)
                  return (
                    <option key={s.id} value={s.id} disabled={free <= 0}>
                      {free <= 0 ? `${s.name} (cheia)` : `${s.name} (${free} ${free === 1 ? 'lugar livre' : 'lugares livres'})`}
                    </option>
                  )
                })}
            </select>
          </label>
          <button type="submit" disabled={busy || !bike || !toStationId}>
            Registar redistribuição
          </button>
        </form>
      )}

      {status && (
        <p role="status" className="ok">
          {status}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}

      <h3>Últimas redistribuições</h3>
      {moves.length === 0 ? (
        <p className="empty">Ainda não há redistribuições.</p>
      ) : (
        <ul aria-label="Últimas redistribuições" className="moves">
          {moves.map((m) => (
            <li key={`${m.ebikeCode}-${m.movedAt}`}>
              {m.ebikeCode}: {m.from} → {m.to} <span className="muted">· {dayHourMinute(m.movedAt)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
