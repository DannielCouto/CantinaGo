import type { Directions } from './api'

/** SCRUM-52 (US8.2): the bike route to the door, opened in the courier's maps app. */
function routeLinks(d: Directions) {
  const to = `${d.latitude},${d.longitude}`
  return {
    osm: `https://www.openstreetmap.org/directions?engine=fossgis_osrm_bike&route=${encodeURIComponent(`;${to}`)}`,
    google: `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(to)}&travelmode=bicycling`,
  }
}

/** SCRUM-52: the entrance note, if the building has one, and the route links. */
export default function DirectionsLinks({ directions }: { directions: Directions }) {
  const links = routeLinks(directions)
  return (
    <div className="directions">
      {directions.note && (
        <p>
          <strong>Entrada:</strong> {directions.note}
        </p>
      )}
      <p className="actions">
        <a href={links.osm} target="_blank" rel="noopener noreferrer">
          Rota no OpenStreetMap
        </a>
        <a href={links.google} target="_blank" rel="noopener noreferrer">
          Rota no Google Maps
        </a>
      </p>
    </div>
  )
}
