export type EBikeType = 'NORMAL' | 'CARGO'

export interface Station {
  id: number
  name: string
  latitude: number
  longitude: number
  capacity: number
}

export interface EBike {
  code: string
  type: EBikeType
  status: string
  battery: number
}

export type Role = 'CUSTOMER' | 'COURIER' | 'STAFF' | 'OPERATOR' | 'TECHNICIAN' | 'MANAGER' | 'ADMIN'

export interface User {
  id: number
  name: string
  email: string
  roles: Role[]
}

export interface Session {
  token: string
  user: User
}

/** An error response from the API, with the RFC 9457 problem detail when there is one. */
export class ApiError extends Error {
  readonly status: number
  readonly detail?: string

  constructor(status: number, statusText: string, detail?: string) {
    super(detail ?? `${status} ${statusText}`.trim())
    this.status = status
    this.detail = detail
  }
}

interface RequestOptions {
  method?: string
  token?: string
  body?: unknown
}

async function request<T>(url: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = {}
  if (options.token) headers.Authorization = `Bearer ${options.token}`
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  const init: RequestInit = { method: options.method ?? 'GET', headers }
  if (options.body !== undefined) init.body = JSON.stringify(options.body)

  const res = await fetch(url, init)
  if (!res.ok) {
    let detail: string | undefined
    try {
      detail = ((await res.json()) as { detail?: string }).detail
    } catch {
      detail = undefined
    }
    throw new ApiError(res.status, res.statusText, detail)
  }
  if (res.status === 204) return undefined as T
  return res.json() as Promise<T>
}

function getJson<T>(url: string): Promise<T> {
  return request<T>(url)
}

export function login(email: string, password: string): Promise<Session> {
  return request<Session>('/api/auth/login', { method: 'POST', body: { email, password } })
}

export function fetchStations(): Promise<Station[]> {
  return getJson<Station[]>('/api/stations')
}

export function fetchReservableEBikes(stationId: number, type?: EBikeType): Promise<EBike[]> {
  const query = type ? `?type=${type}` : ''
  return getJson<EBike[]>(`/api/stations/${stationId}/ebikes${query}`)
}

export interface UsageRules {
  maxRentalMinutes: number
  minBattery: number
  reservationMinutes: number
  deposit: number
  overtimeBlockMinutes: number
  overtimeBlockPrice: number
  safetyTrainingRequired: boolean
}

export function fetchRules(token: string): Promise<UsageRules> {
  return request<UsageRules>('/api/rules', { token })
}

export function updateRules(token: string, rules: UsageRules): Promise<UsageRules> {
  return request<UsageRules>('/api/rules', { method: 'PUT', token, body: rules })
}

export function changeCapacity(token: string, stationId: number, capacity: number): Promise<Station> {
  return request<Station>(`/api/stations/${stationId}/capacity`, { method: 'PUT', token, body: { capacity } })
}

export interface Reservation {
  id: number
  ebikeCode: string
  createdAt: string
  expiresAt: string
  status: 'ACTIVE' | 'CANCELLED' | 'EXPIRED' | 'CONVERTED'
}

export interface Rental {
  id: number
  ebikeCode: string
  startStationId: number | null
  startedAt: string
  maxRentalMinutes: number
  endStationId: number | null
  endedAt: string | null
  durationMinutes: number | null
  status: 'ACTIVE' | 'ENDED'
  /** Amounts in EUR; null when there was no such charge. */
  deposit: number | null
  depositRefunded: number | null
  overtime: number | null
  overtimeStatus: 'ACCEPTED' | 'DECLINED' | null
}

/** 204 means "none". */
export async function fetchActiveReservation(token: string): Promise<Reservation | null> {
  return (await request<Reservation | undefined>('/api/reservations/active', { token })) ?? null
}

export async function fetchActiveRental(token: string): Promise<Rental | null> {
  return (await request<Rental | undefined>('/api/rentals/active', { token })) ?? null
}

export function reserveEBike(token: string, ebikeCode: string): Promise<Reservation> {
  return request<Reservation>('/api/reservations', { method: 'POST', token, body: { ebikeCode } })
}

export function cancelReservation(token: string, id: number): Promise<void> {
  return request<void>(`/api/reservations/${id}`, { method: 'DELETE', token })
}

export function unlockEBike(token: string, ebikeCode: string): Promise<Rental> {
  return request<Rental>('/api/rentals', { method: 'POST', token, body: { ebikeCode } })
}

/** US7.5: ends the use at a station; 409 when the station is full (BR3). */
export function returnEBike(token: string, rentalId: number, endStationId: number): Promise<Rental> {
  return request<Rental>(`/api/rentals/${rentalId}`, { method: 'PATCH', token, body: { endStationId } })
}
