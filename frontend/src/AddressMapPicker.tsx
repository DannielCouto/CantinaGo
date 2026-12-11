import { useState, type MouseEvent } from 'react'
import type { Building, ServiceArea } from './api'
import { distanceKm, km, pointAt, projection, SIZE, withinKm, type Point } from './geo'

interface Props {
  area: ServiceArea
  buildings: Building[]
  value: Point | null
  onChange: (p: Point) => void
}

/** Two decimals, so a point just past a 2 km edge never reads "2,0 km". */
function km2(value: number) {
  return value.toLocaleString('pt-PT', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function coordinate(n: number) {
  return n.toFixed(5)
}

/**
 * US3.1: the customer marks where to deliver on a map of the service area (BR10), instead of typing
 * coordinates. The circle is only a hint: the backend still decides whether the address is inside.
 */
export default function AddressMapPicker({ area, buildings, value, onChange }: Props) {
  const centre = { latitude: area.campusLatitude, longitude: area.campusLongitude }
  const map = projection(centre, Math.max(1, area.serviceRadiusKm * 1.2))
  const c = map.toXY(centre)
  const away = value ? distanceKm(centre, value) : null
  const outside = value != null && !withinKm(centre, value, area.serviceRadiusKm)
  const [lat, setLat] = useState('')
  const [lon, setLon] = useState('')

  function clickMap(e: MouseEvent<SVGSVGElement>) {
    const p = pointAt(e, map)
    if (p) onChange(p)
  }

  function typed(nextLat: string, nextLon: string) {
    setLat(nextLat)
    setLon(nextLon)
    const latitude = Number(nextLat)
    const longitude = Number(nextLon)
    if (nextLat.trim() && nextLon.trim() && Number.isFinite(latitude) && Number.isFinite(longitude)) {
      onChange({ latitude, longitude })
    }
  }

  const pin = value ? map.toXY(value) : null

  return (
    <div className="address-map">
      <p className="muted">Toca no mapa onde queres receber o pedido. A área verde é onde entregamos.</p>
      <svg
        role="img"
        aria-label={
          value
            ? `Local de entrega: ${coordinate(value.latitude)}, ${coordinate(value.longitude)}`
            : 'Local de entrega: por marcar'
        }
        className="service-map"
        viewBox={`0 0 ${SIZE} ${SIZE}`}
        onClick={clickMap}
      >
        <rect width={SIZE} height={SIZE} className="service-map-ground" />
        <circle cx={c.x} cy={c.y} r={area.serviceRadiusKm * map.pxPerKm} className="service-map-area" />
        {buildings.map((b) => {
          const p = map.toXY(b)
          return (
            <circle key={b.id} cx={p.x} cy={p.y} r={4} className="service-map-building">
              <title>{b.name}</title>
            </circle>
          )
        })}
        {pin && <circle data-pin cx={pin.x} cy={pin.y} r={6} className="service-map-centre" />}
        <text x={8} y={SIZE - 8} className="service-map-north">
          ↑ Norte
        </text>
      </svg>
      {away != null &&
        (outside ? (
          <p role="alert" className="error">
            Fora da área de entrega: {km2(away)} km do campus, o máximo é {km(area.serviceRadiusKm)} km.
          </p>
        ) : (
          <p className="ok">Dentro da área de entrega ({km2(away)} km do campus).</p>
        ))}
      <details>
        <summary>Indicar coordenadas</summary>
        <div className="row">
          <label>
            Latitude
            <input inputMode="decimal" value={lat} onChange={(e) => typed(e.target.value, lon)} />
          </label>
          <label>
            Longitude
            <input inputMode="decimal" value={lon} onChange={(e) => typed(lat, e.target.value)} />
          </label>
        </div>
      </details>
    </div>
  )
}
