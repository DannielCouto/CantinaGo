import { useEffect, useState, type MouseEvent } from 'react'
import { fetchBuildings, fetchServiceArea, saveServiceArea, type Building } from './api'

/** SCRUM-53: the radius the backend accepts, to the 100 m. */
const MIN_KM = 0.5
const MAX_KM = 10
const SIZE = 400
const KM_PER_DEGREE = 111.32

interface Point {
  latitude: number
  longitude: number
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function distanceKm(a: Point, b: Point) {
  const rad = Math.PI / 180
  const dLat = (b.latitude - a.latitude) * rad
  const dLon = (b.longitude - a.longitude) * rad
  const h =
    Math.sin(dLat / 2) ** 2 + Math.cos(a.latitude * rad) * Math.cos(b.latitude * rad) * Math.sin(dLon / 2) ** 2
  return 2 * 6371.0088 * Math.asin(Math.sqrt(h))
}

function validRadius(text: string) {
  const km = Number(text)
  return text.trim() !== '' && km >= MIN_KM && km <= MAX_KM && /^\d+(\.\d)?$/.test(text.trim())
}

function km(value: number) {
  return value.toLocaleString('pt-PT', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
}

/**
 * A flat map around a fixed point, good enough over a few km: {@code halfKm} from the middle to each
 * edge, north up.
 */
function projection(origin: Point, halfKm: number) {
  const kmPerLon = KM_PER_DEGREE * Math.cos((origin.latitude * Math.PI) / 180)
  const pxPerKm = SIZE / 2 / halfKm
  return {
    pxPerKm,
    toXY: (p: Point) => ({
      x: SIZE / 2 + (p.longitude - origin.longitude) * kmPerLon * pxPerKm,
      y: SIZE / 2 - (p.latitude - origin.latitude) * KM_PER_DEGREE * pxPerKm,
    }),
    toPoint: (x: number, y: number): Point => ({
      latitude: origin.latitude - (y - SIZE / 2) / pxPerKm / KM_PER_DEGREE,
      longitude: origin.longitude + (x - SIZE / 2) / pxPerKm / kmPerLon,
    }),
  }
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
  const inside = buildings.filter((b) => distanceKm(centre, b) <= radiusKm + 1e-6).length
  const atBuilding = buildings.find((b) => b.latitude === centre.latitude && b.longitude === centre.longitude)

  function clickMap(e: MouseEvent<SVGSVGElement>) {
    const box = e.currentTarget.getBoundingClientRect()
    if (!box.width || !box.height) return
    const x = ((e.clientX - box.left) * SIZE) / box.width
    const y = ((e.clientY - box.top) * SIZE) / box.height
    setCentre(map.toPoint(x, y))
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
