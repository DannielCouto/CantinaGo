import { useEffect, useRef, useState, type FormEvent } from 'react'
import {
  changeLifecycle,
  fetchFleet,
  fetchStations,
  registerEBike,
  registerStation,
  type EBikeStatus,
  type EBikeType,
  type FleetEBike,
  type Station,
} from './api'

interface Props {
  token: string
  /** The operator registers bikes and changes their lifecycle; the manager only looks. */
  canManage: boolean
}

const REFRESH_MS = 5000

const STATUS_LABEL: Record<EBikeStatus, string> = {
  AVAILABLE: 'Disponível',
  RESERVED: 'Reservada',
  IN_USE: 'Em uso',
  MAINTENANCE: 'Manutenção',
  RETIRED: 'Retirada',
}
const COUNT_LABEL: Record<EBikeStatus, string> = {
  AVAILABLE: 'Disponíveis',
  RESERVED: 'Reservadas',
  IN_USE: 'Em uso',
  MAINTENANCE: 'Em manutenção',
  RETIRED: 'Retiradas',
}
const STATUSES = Object.keys(STATUS_LABEL) as EBikeStatus[]

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function Position({ bike }: { bike: FleetEBike }) {
  if (bike.latitude === null || bike.longitude === null) return <span className="muted">sem posição</span>
  const { latitude: lat, longitude: lon } = bike
  return (
    <a
      href={`https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=18/${lat}/${lon}`}
      target="_blank"
      rel="noreferrer"
      aria-label={`Ver ${bike.code} no mapa`}
    >
      {lat.toFixed(5)}, {lon.toFixed(5)}
    </a>
  )
}

/** US7.3: the fleet by state and station; US7.7/US7.8 actions for the operator. */
export default function FleetPanel({ token, canManage }: Props) {
  const [bikes, setBikes] = useState<FleetEBike[] | null>(null)
  const [stations, setStations] = useState<Station[]>([])
  const [stationFilter, setStationFilter] = useState('')
  const [code, setCode] = useState('')
  const [type, setType] = useState<EBikeType>('NORMAL')
  const [stationId, setStationId] = useState('')
  const [station, setStation] = useState({ name: '', latitude: '', longitude: '', capacity: '' })
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped on every local change to the fleet; a list asked for before it is stale.
  const fleetVersion = useRef(0)

  useEffect(() => {
    let active = true
    const load = () => {
      const version = fleetVersion.current
      return fetchFleet(token).then((list) => {
        if (active && version === fleetVersion.current) setBikes(list)
      })
    }
    load().catch((e) => active && setError(message(e)))
    // US7.3: telemetry moves the bikes; follow it without reloading the page.
    const timer = setInterval(() => load().catch(() => undefined), REFRESH_MS)
    fetchStations()
      .then((list) => active && setStations(list))
      .catch(() => undefined)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token])

  function upsert(b: FleetEBike) {
    fleetVersion.current += 1
    setBikes((list) => {
      const rest = (list ?? []).filter((x) => x.code !== b.code)
      return [...rest, b].sort((x, y) => x.code.localeCompare(y.code))
    })
  }

  async function act(b: FleetEBike, action: 'deactivate' | 'activate' | 'retire') {
    setError(null)
    try {
      upsert(await changeLifecycle(token, b.code, action))
    } catch (err) {
      setError(message(err))
    }
  }

  async function register(e: FormEvent) {
    e.preventDefault()
    setError(null)
    try {
      upsert(await registerEBike(token, code.trim().toUpperCase(), type, Number(stationId)))
      setCode('')
    } catch (err) {
      setError(message(err))
    }
  }

  async function addStation(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setStatus(null)
    try {
      const saved = await registerStation(token, {
        name: station.name.trim(),
        latitude: Number(station.latitude),
        longitude: Number(station.longitude),
        capacity: Number(station.capacity),
      })
      setStations((list) => [...list.filter((s) => s.id !== saved.id), saved])
      setStation({ name: '', latitude: '', longitude: '', capacity: '' })
      setStatus(`Estação ${saved.name} registada, com ${saved.capacity} lugares.`)
    } catch (err) {
      setError(message(err))
    }
  }

  const shown = (bikes ?? []).filter((b) => !stationFilter || String(b.stationId) === stationFilter)

  return (
    <section aria-label="Frota" className="panel">
      <h2>Frota</h2>

      {bikes && (
        <ul className="counts" aria-label="E-bikes por estado">
          {STATUSES.map((s) => (
            <li key={s}>
              <span className="count-label">{COUNT_LABEL[s]}</span>
              <span className="count">{bikes.filter((b) => b.status === s).length}</span>
            </li>
          ))}
        </ul>
      )}

      {canManage && (
        <form className="register" onSubmit={register}>
          <label>
            Código
            <input value={code} onChange={(e) => setCode(e.target.value)} placeholder="EB-31" required />
          </label>
          <label>
            Tipo de e-bike
            <select value={type} onChange={(e) => setType(e.target.value as EBikeType)}>
              <option value="NORMAL">Normal</option>
              <option value="CARGO">Carga</option>
            </select>
          </label>
          <label>
            Estação inicial
            <select value={stationId} onChange={(e) => setStationId(e.target.value)} required>
              <option value="" disabled>
                Escolhe…
              </option>
              {stations.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </label>
          <button type="submit">Registar e-bike</button>
        </form>
      )}

      {canManage && (
        <form className="register" onSubmit={addStation} aria-label="Registar estação">
          <label>
            Nome da estação
            <input value={station.name} onChange={(e) => setStation({ ...station, name: e.target.value })} required />
          </label>
          <label>
            Latitude
            <input
              type="number"
              min="-90"
              max="90"
              step="any"
              value={station.latitude}
              onChange={(e) => setStation({ ...station, latitude: e.target.value })}
              required
            />
          </label>
          <label>
            Longitude
            <input
              type="number"
              min="-180"
              max="180"
              step="any"
              value={station.longitude}
              onChange={(e) => setStation({ ...station, longitude: e.target.value })}
              required
            />
          </label>
          <label>
            Lugares
            <input
              type="number"
              min="0"
              step="1"
              value={station.capacity}
              onChange={(e) => setStation({ ...station, capacity: e.target.value })}
              required
            />
          </label>
          <button type="submit">Registar estação</button>
        </form>
      )}

      {status && (
        <p role="status" className="ok">
          {status}
        </p>
      )}

      <label className="station-filter">
        Filtrar por estação
        <select value={stationFilter} onChange={(e) => setStationFilter(e.target.value)}>
          <option value="">Todas</option>
          {stations.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </select>
      </label>

      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}

      {bikes && (
        <div className="table-wrap">
          <table className="fleet">
            <thead>
              <tr>
                <th scope="col">E-bike</th>
                <th scope="col">Estado</th>
                <th scope="col">Bateria</th>
                <th scope="col">Estação</th>
                <th scope="col">Posição</th>
                {canManage && <th scope="col">Ações</th>}
              </tr>
            </thead>
            <tbody>
              {shown.map((b) => (
                <tr key={b.code} className={b.battery < 20 ? 'low' : undefined}>
                  <th scope="row">
                    {b.code}
                    <span className="muted"> · {b.type === 'CARGO' ? 'carga' : 'normal'}</span>
                  </th>
                  <td>
                    {STATUS_LABEL[b.status]}
                    {b.maintenancePending && <span className="late"> · manutenção na devolução</span>}
                  </td>
                  <td>{b.battery} %</td>
                  <td>{b.stationName ?? <span className="muted">em circulação</span>}</td>
                  <td>
                    <Position bike={b} />
                  </td>
                  {canManage && (
                    <td className="row-actions">
                      {(b.status === 'AVAILABLE' || b.status === 'RESERVED') && (
                        <button type="button" className="secondary" onClick={() => act(b, 'deactivate')} aria-label={`Desativar ${b.code}`}>
                          Desativar
                        </button>
                      )}
                      {b.status === 'MAINTENANCE' && (
                        <button type="button" className="secondary" onClick={() => act(b, 'activate')} aria-label={`Ativar ${b.code}`}>
                          Ativar
                        </button>
                      )}
                      {b.status !== 'RETIRED' && (
                        <button type="button" className="secondary danger" onClick={() => act(b, 'retire')} aria-label={`Retirar ${b.code}`}>
                          Retirar
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
