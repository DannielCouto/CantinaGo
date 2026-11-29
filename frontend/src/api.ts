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
