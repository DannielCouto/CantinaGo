import type { MouseEvent } from 'react'

/** Side of the square SVG maps, in viewBox units. */
export const SIZE = 400
const KM_PER_DEGREE = 111.32

export interface Point {
  latitude: number
  longitude: number
}

/** Great-circle distance, with the same formula and Earth radius as the backend's BR10 check (orders/domain/Geo). */
export function distanceKm(a: Point, b: Point) {
  const rad = Math.PI / 180
  const dLat = (b.latitude - a.latitude) * rad
  const dLon = (b.longitude - a.longitude) * rad
  const h =
    Math.sin(dLat / 2) ** 2 + Math.cos(a.latitude * rad) * Math.cos(b.latitude * rad) * Math.sin(dLon / 2) ** 2
  return 2 * 6371.0 * Math.asin(Math.sqrt(h))
}

export type Projection = ReturnType<typeof projection>

/**
 * A flat map around a fixed point, good enough over a few km: {@code halfKm} from the middle to each
 * edge, north up.
 */
export function projection(origin: Point, halfKm: number) {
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

/** The point under a click on a map drawn with {@code map}; null when the map has no size yet. */
export function pointAt(e: MouseEvent<SVGSVGElement>, map: Projection): Point | null {
  const box = e.currentTarget.getBoundingClientRect()
  if (!box.width || !box.height) return null
  const x = ((e.clientX - box.left) * SIZE) / box.width
  const y = ((e.clientY - box.top) * SIZE) / box.height
  return map.toPoint(x, y)
}

/** BR10: inside up to the radius itself, with the backend's floating-point slack. */
export function withinKm(from: Point, to: Point, radiusKm: number) {
  return distanceKm(from, to) <= radiusKm + 1e-6
}

export function km(value: number) {
  return value.toLocaleString('pt-PT', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
}
