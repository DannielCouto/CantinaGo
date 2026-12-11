import { useEffect, useState, type MouseEvent } from 'react'
import { fetchBuildings, fetchServiceArea, saveServiceArea, type Building } from './api'
import { km, pointAt, projection, SIZE, withinKm, type Point } from './geo'

/** SCRUM-53: the radius the backend accepts, to the 100 m. */
const MIN_KM = 0.5
const MAX_KM = 10

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function validRadius(text: string) {
  const value = Number(text)
  return text.trim() !== '' && value >= MIN_KM && value <= MAX_KM && /^\d+(\.\d)?$/.test(text.trim())
}

/** SCRUM-53 (US8.3): the manager sets the service area (BR10) on a map of the campus. */
export default function ServiceAreaPanel({ token }: { token: string }) {
  const [origin, setOrigin] = useState<Point | null>(null)
  const [centre, setCentre] = useState<Point | null>(null)
  const [radius, setRadius] = useState('')
  const [buildings, setBuildings] = useState<Building[]>([])
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    Promise.all([fetchServiceArea(token), fetchBuildings(token)])
      .then(([area, list]) => {
        if (!active) return
        const c = { latitude: area.campusLatitude, longitude: area.campusLongitude }
        setOrigin(c)
        setCentre(c)
        setRadius(String(area.serviceRadiusKm.toFixed(1)))
        setBuildings(list)
      })
      .catch((err: unknown) => {
        if (active) setError(message(err))
      })
    return () => {
      active = false
    }
  }, [token])

  if (!origin || !centre) {
    return (
      <section aria-label="Área de serviço" className="panel">
        <h2>Área de serviço</h2>
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
      </section>
    )
  }

  const ok = validRadius(radius)
  const radiusKm = ok ? Number(radius) : MIN_KM
  const map = projection(origin, Math.max(3, radiusKm * 1.2))
  const c = map.toXY(centre)
  const inside = buildings.filter((b) => withinKm(centre, b, radiusKm)).length
  const atBuilding = buildings.find((b) => b.latitude === centre.latitude && b.longitude === centre.longitude)

  function clickMap(e: MouseEvent<SVGSVGElement>) {
    const p = pointAt(e, map)
    if (!p) return
    setCentre(p)
    setStatus(null)
  }

  async function save() {
    if (!centre || !ok) return
    setBusy(true)
    setError(null)
    setStatus(null)
    try {
      const saved = await saveServiceArea(token, {
        radiusKm: Number(radius),
        latitude: centre.latitude,
        longitude: centre.longitude,
      })
      setCentre({ latitude: saved.campusLatitude, longitude: saved.campusLongitude })
      setRadius(saved.serviceRadiusKm.toFixed(1))
      setStatus('Área de serviço guardada.')
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Área de serviço" className="panel">
      <h2>Área de serviço</h2>
      <p className="muted">Clica no mapa para mudar o centro. Só são aceites moradas dentro do círculo (BR10).</p>

      <svg
        role="img"
        aria-label={`Área de serviço: ${km(radiusKm)} km à volta do centro`}
        className="service-map"
        viewBox={`0 0 ${SIZE} ${SIZE}`}
        onClick={clickMap}
      >
        <rect width={SIZE} height={SIZE} className="service-map-ground" />
        <circle cx={c.x} cy={c.y} r={radiusKm * map.pxPerKm} className="service-map-area" />
        {buildings.map((b) => {
          const p = map.toXY(b)
          return (
            <circle key={b.id} data-building={b.id} cx={p.x} cy={p.y} r={4} className="service-map-building">
              <title>{b.name}</title>
            </circle>
          )
        })}
        <circle cx={c.x} cy={c.y} r={5} className="service-map-centre" />
        <text x={8} y={SIZE - 8} className="service-map-north">
          ↑ Norte · 1 km = {Math.round(map.pxPerKm)} px
        </text>
      </svg>

      <p>
        {inside} de {buildings.length} edifícios dentro da área.
      </p>

      <div className="service-area-form">
        <label>
          Centro no edifício{' '}
          <select
            value={atBuilding ? String(atBuilding.id) : ''}
            onChange={(e) => {
              const b = buildings.find((x) => String(x.id) === e.target.value)
              if (b) setCentre({ latitude: b.latitude, longitude: b.longitude })
            }}
          >
            <option value="">— ponto no mapa —</option>
            {buildings.map((b) => (
              <option key={b.id} value={b.id}>
                {b.name}
              </option>
            ))}
          </select>
        </label>
        <label>
          Raio (km){' '}
          <input
            type="number"
            min={MIN_KM}
            max={MAX_KM}
            step={0.1}
            value={radius}
            onChange={(e) => setRadius(e.target.value)}
          />
        </label>
        <button type="button" disabled={busy || !ok} onClick={() => void save()}>
          Guardar área
        </button>
      </div>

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
    </section>
  )
}
