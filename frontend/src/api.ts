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
  /** The whole problem detail, for the extra members some errors carry (e.g. the lines of an import). */
  readonly problem?: Record<string, unknown>

  constructor(status: number, statusText: string, detail?: string, problem?: Record<string, unknown>) {
    super(detail ?? `${status} ${statusText}`.trim())
    this.status = status
    this.detail = detail
    this.problem = problem
  }
}

/**
 * Builds an API URL whose interpolated values each stay one URL component: they are
 * percent-encoded, so a value holding "/", "?" or "#" cannot reach another endpoint.
 * A value that is "." or "..", which URL parsing resolves as a path step, is refused.
 */
export function path(strings: TemplateStringsArray, ...values: (string | number)[]): string {
  return strings.reduce((url, part, i) => {
    if (i === 0) return part
    const value = String(values[i - 1])
    if (value === '.' || value === '..') throw new Error(`Invalid URL component "${value}"`)
    return url + encodeURIComponent(value) + part
  }, '')
}

interface RequestOptions {
  method?: string
  token?: string
  /** Sent as JSON; FormData goes as it is (multipart, with its own boundary). */
  body?: unknown
}

type SessionRefused = (token: string) => void
let sessionRefused: SessionRefused | null = null

/** Calls the handler when the API refuses a token (expired, or signed before a restart of the backend). */
export function onSessionRefused(handler: SessionRefused): () => void {
  sessionRefused = handler
  return () => {
    if (sessionRefused === handler) sessionRefused = null
  }
}

async function send(url: string, options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = {}
  if (options.token) headers.Authorization = `Bearer ${options.token}`
  const form = options.body instanceof FormData
  if (options.body !== undefined && !form) headers['Content-Type'] = 'application/json'
  const init: RequestInit = { method: options.method ?? 'GET', headers }
  if (options.body !== undefined) init.body = form ? (options.body as FormData) : JSON.stringify(options.body)

  const res = await fetch(url, init)
  if (!res.ok) {
    if (res.status === 401 && options.token) sessionRefused?.(options.token)
    let problem: Record<string, unknown> | undefined
    try {
      problem = (await res.json()) as Record<string, unknown>
    } catch {
      problem = undefined
    }
    const detail = typeof problem?.detail === 'string' ? problem.detail : undefined
    throw new ApiError(res.status, res.statusText, detail, problem)
  }
  return res
}

async function request<T>(url: string, options: RequestOptions = {}): Promise<T> {
  const res = await send(url, options)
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
  const query = type ? path`?type=${type}` : ''
  return getJson<EBike[]>(path`/api/stations/${stationId}/ebikes` + query)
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

/** US7.7: the operator registers a station; 409 when the name is taken. */
export function registerStation(
  token: string,
  station: { name: string; latitude: number; longitude: number; capacity: number },
): Promise<Station> {
  return request<Station>('/api/stations', { method: 'POST', token, body: station })
}

export function changeCapacity(token: string, stationId: number, capacity: number): Promise<Station> {
  return request<Station>(path`/api/stations/${stationId}/capacity`, { method: 'PUT', token, body: { capacity } })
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
  status: 'ACTIVE' | 'ENDED' | 'CANCELLED'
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

/** US9.4: the courier's rentals, most recent first, with deposits and overtime. */
export function fetchRentals(token: string): Promise<Rental[]> {
  return request<Rental[]>('/api/rentals', { token })
}

export async function fetchActiveRental(token: string): Promise<Rental | null> {
  return (await request<Rental | undefined>('/api/rentals/active', { token })) ?? null
}

export function reserveEBike(token: string, ebikeCode: string): Promise<Reservation> {
  return request<Reservation>('/api/reservations', { method: 'POST', token, body: { ebikeCode } })
}

export function cancelReservation(token: string, id: number): Promise<void> {
  return request<void>(path`/api/reservations/${id}`, { method: 'DELETE', token })
}

export function unlockEBike(token: string, ebikeCode: string): Promise<Rental> {
  return request<Rental>('/api/rentals', { method: 'POST', token, body: { ebikeCode } })
}

/** US7.5: ends the use at a station; 409 when the station is full (BR3). */
export function returnEBike(token: string, rentalId: number, endStationId: number): Promise<Rental> {
  return request<Rental>(path`/api/rentals/${rentalId}`, { method: 'PATCH', token, body: { endStationId } })
}

export type Severity = 'NORMAL' | 'CRITICAL'

export interface Ticket {
  id: number
  ebikeCode: string
  severity: Severity
  description: string
  source: 'OPERATOR' | 'COURIER' | 'TELEMETRY'
  openedAt: string
  slaDeadline: string
  technicianId: number | null
  status: 'OPEN' | 'ASSIGNED' | 'CLOSED'
  closedAt: string | null
  intervention: string | null
  repairMinutes: number | null
  /** Past the SLA deadline (BR9). */
  overdue: boolean
}

export interface Technician {
  id: number
  name: string
}

export function fetchOpenTickets(token: string): Promise<Ticket[]> {
  return request<Ticket[]>('/api/tickets', { token })
}

export function fetchTechnicians(token: string): Promise<Technician[]> {
  return request<Technician[]>('/api/tickets/technicians', { token })
}

export function openTicket(token: string, ebikeCode: string, severity: Severity, description: string): Promise<Ticket> {
  return request<Ticket>('/api/tickets', { method: 'POST', token, body: { ebikeCode, severity, description } })
}

export function assignTicket(token: string, id: number, technicianId: number): Promise<Ticket> {
  return request<Ticket>(path`/api/tickets/${id}/technician`, { method: 'PUT', token, body: { technicianId } })
}

export function fetchMyTickets(token: string): Promise<Ticket[]> {
  return request<Ticket[]>('/api/tickets/mine', { token })
}

export function closeTicket(token: string, id: number, intervention: string): Promise<Ticket> {
  return request<Ticket>(path`/api/tickets/${id}/close`, { method: 'POST', token, body: { intervention } })
}

/** US7.2: stationId is where the bike was left; not needed in the first 5 minutes. */
export function reportFault(token: string, rentalId: number, description: string, stationId?: number): Promise<Rental> {
  const body = stationId ? { description, stationId } : { description }
  return request<Rental>(path`/api/rentals/${rentalId}/fault`, { method: 'POST', token, body })
}

export type EBikeStatus = 'AVAILABLE' | 'RESERVED' | 'IN_USE' | 'MAINTENANCE' | 'RETIRED'

/** US7.3: a bike as the operator and the manager see it. */
export interface FleetEBike {
  code: string
  type: EBikeType
  status: EBikeStatus
  battery: number
  latitude: number | null
  longitude: number | null
  locked: boolean
  stationId: number | null
  stationName: string | null
  lastTelemetryAt: string | null
  maintenancePending: boolean
}

export function fetchFleet(token: string): Promise<FleetEBike[]> {
  return request<FleetEBike[]>('/api/ebikes', { token })
}

export function registerEBike(token: string, code: string, type: EBikeType, stationId: number): Promise<FleetEBike> {
  return request<FleetEBike>('/api/ebikes', { method: 'POST', token, body: { code, type, stationId } })
}

/** SCRUM-1130 (US7.13): an e-bike taken from one station to another, with the names of the time. */
export interface EBikeMove {
  ebikeCode: string
  from: string
  to: string
  movedAt: string
}

export function fetchMoves(token: string): Promise<EBikeMove[]> {
  return request<EBikeMove[]>('/api/ebikes/moves', { token })
}

export function moveEBike(token: string, code: string, toStationId: number): Promise<EBikeMove> {
  return request<EBikeMove>(path`/api/ebikes/${code}/moves`, { method: 'POST', token, body: { toStationId } })
}

export function changeLifecycle(
  token: string,
  code: string,
  action: 'deactivate' | 'activate' | 'retire',
): Promise<FleetEBike> {
  return request<FleetEBike>(path`/api/ebikes/${code}/${action}`, { method: 'POST', token })
}

export interface ServiceWindow {
  opensAt: string
  closesAt: string
}

export interface Vendor {
  id: number
  name: string
  openNow: boolean
  /** Weekdays (BR16). */
  windows: ServiceWindow[]
  /** SCRUM-33: delivery times it takes orders for, within `windows`; empty: no orders. */
  orderWindows?: ServiceWindow[]
}

/** The windows a point of sale takes orders for (its whole service when unknown). */
export function orderWindowsOf(vendor: Vendor): ServiceWindow[] {
  return vendor.orderWindows ?? vendor.windows
}

/** SCRUM-33: replaces the ordering hours ("12:00"); none stops taking orders. */
export function setOrderHours(token: string, vendorId: number, windows: ServiceWindow[]): Promise<Vendor> {
  return request<Vendor>(path`/api/vendors/${vendorId}/order-hours`, { method: 'PUT', token, body: { windows } })
}

export interface Product {
  id: number
  vendorId: number
  name: string
  description: string
  price: number
  /** False when sold out (US2.2). */
  available: boolean
}

export function fetchVendors(): Promise<Vendor[]> {
  return request<Vendor[]>('/api/vendors')
}

/** The menu of a day ("2026-11-30"), or today's. */
export function fetchMenu(vendorId: number, date?: string): Promise<Product[]> {
  const query = date ? path`?date=${date}` : ''
  return request<Product[]>(path`/api/vendors/${vendorId}/products` + query)
}

export function fetchMyVendors(token: string): Promise<Vendor[]> {
  return request<Vendor[]>('/api/vendors/mine', { token })
}

export function setSoldOut(token: string, vendorId: number, productId: number, soldOut: boolean): Promise<Product> {
  return request<Product>(path`/api/vendors/${vendorId}/products/${productId}/sold-out`, {
    method: 'PUT',
    token,
    body: { soldOut },
  })
}

/** "11:30–14:30 e 19:00–21:00" */
export function describeHours(windows: ServiceWindow[]): string {
  return windows.map((w) => `${w.opensAt.slice(0, 5)}–${w.closesAt.slice(0, 5)}`).join(' e ')
}

export type OrderStatus = 'AWAITING_PAYMENT' | 'PAID' | 'READY' | 'ASSIGNED' | 'PICKED_UP' | 'DELIVERED' | 'CANCELLED'

export interface OrderLine {
  productId: number
  productName: string
  unitPrice: number
  quantity: number
}

export interface Order {
  id: number
  vendorId: number
  vendorName: string
  status: OrderStatus
  lines: OrderLine[]
  locationKind: 'CAMPUS' | 'ADDRESS'
  location: string
  deliverAt: string
  createdAt: string
  itemsTotal: number
  deliveryFee: number
  tip: number
  total: number
  paymentMethod: 'MBWAY' | 'CARD' | null
  /** Given to the courier on delivery (US3.7). */
  deliveryCode: string
  /** SCRUM-61: the customer's report on a delivered order, if any. */
  problem?: ProblemSummary | null
  /** SCRUM-60: how the customer rated the delivery, if they did. */
  rating?: Rating | null
  /** SCRUM-39: the courier's e-bike is near the delivery point. */
  courierArriving?: boolean
}

export interface Rating {
  stars: number
  comment: string | null
  ratedAt: string
}

/** SCRUM-60: 1 to 5 stars, once, on a delivered order. */
export function rateOrder(token: string, orderId: number, stars: number, comment: string): Promise<Order> {
  return request<Order>(path`/api/orders/${orderId}/rating`, { method: 'POST', token, body: { stars, comment } })
}

/** SCRUM-58: tip the courier once, from 0.50 to 10.00 EUR, on a delivered order. */
export function tipOrder(token: string, orderId: number, amount: number): Promise<Order> {
  return request<Order>(path`/api/orders/${orderId}/tip`, { method: 'POST', token, body: { amount } })
}

export type ProblemStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ProblemSummary {
  id: number
  status: ProblemStatus
  refundAmount: number
  rejectionReason: string | null
  hasPhoto: boolean
}

/** A dish that was missing or wrong, and what it cost. */
export interface ProblemLine {
  productId: number
  productName: string
  quantity: number
  amount: number
}

export interface Problem {
  id: number
  orderId: number
  status: ProblemStatus
  description: string
  lines: ProblemLine[]
  refundAmount: number
  hasPhoto: boolean
  reportedAt: string
  rejectionReason: string | null
}

/** What the assistance needs to decide a report. */
export interface PendingProblem {
  id: number
  orderId: number
  vendorName: string
  customerName: string
  customerEmail: string
  deliveredAt: string | null
  description: string
  lines: ProblemLine[]
  refundAmount: number
  hasPhoto: boolean
  reportedAt: string
}

export const MAX_PHOTO_BYTES = 5 * 1024 * 1024

export function reportProblem(
  token: string,
  orderId: number,
  description: string,
  items: { productId: number; quantity: number }[],
  photo: File | null,
): Promise<Problem> {
  const body = new FormData()
  body.append('report', new Blob([JSON.stringify({ description, items })], { type: 'application/json' }))
  if (photo) body.append('photo', photo)
  return request<Problem>(path`/api/orders/${orderId}/problem`, { method: 'POST', token, body })
}

export function fetchPendingProblems(token: string): Promise<PendingProblem[]> {
  return request<PendingProblem[]>('/api/assistance/problems', { token })
}

export function approveProblem(token: string, id: number): Promise<Problem> {
  return request<Problem>(path`/api/assistance/problems/${id}/approve`, { method: 'POST', token })
}

export function rejectProblem(token: string, id: number, reason: string): Promise<Problem> {
  return request<Problem>(path`/api/assistance/problems/${id}/reject`, { method: 'POST', token, body: { reason } })
}

/** The photo needs the session, so it is fetched and shown from memory rather than linked. */
export async function fetchProblemPhoto(token: string, id: number): Promise<Blob> {
  return (await send(path`/api/problems/${id}/photo`, { token })).blob()
}

export interface Building {
  id: number
  name: string
  latitude: number
  longitude: number
  rooms: string[]
}

export type OrderLocation =
  | { buildingId: number; room: string }
  | { address: string; latitude: number; longitude: number }

/** The delivery rules, as `GET /api/rules/orders` gives them (backoffice OrderRules). */
export interface OrderRules {
  /** BR10 service area: radius around the campus centre. */
  serviceRadiusKm: number
  campusLatitude: number
  campusLongitude: number
  /** BR13 delivery fees (EUR). */
  campusFee: number
  addressFee: number
  /** BR15 minimum time between ordering and delivery. */
  minLeadMinutes: number
  /** BR8 simultaneous orders per e-bike. */
  maxOrdersNormalBike: number
  maxOrdersCargoBike: number
  /** BR17 time a courier has to accept a proposed order. */
  acceptSeconds: number
  /** BR18 range of an e-bike and the margin on top of a trip. */
  kmPerBatteryPercent: number
  rangeMarginPercent: number
  /** US5.3 fewer couriers expected than this in an hour is a shortage. */
  minCouriersPerHour: number
}

/** The service area within the delivery rules (BR10). */
export type ServiceArea = Pick<OrderRules, 'serviceRadiusKm' | 'campusLatitude' | 'campusLongitude'>

export function fetchOrderRules(token: string): Promise<OrderRules> {
  return request<OrderRules>('/api/rules/orders', { token })
}

/** Replaces all the delivery rules; MANAGER only. */
export function updateOrderRules(token: string, rules: OrderRules): Promise<OrderRules> {
  return request<OrderRules>('/api/rules/orders', { method: 'PUT', token, body: rules })
}

export function fetchServiceArea(token: string): Promise<ServiceArea> {
  return request<ServiceArea>('/api/rules/orders', { token })
}

/** SCRUM-53: centre and radius (0.5 to 10 km) of the service area. */
export function saveServiceArea(
  token: string,
  area: { radiusKm: number; latitude: number; longitude: number },
): Promise<ServiceArea> {
  return request<ServiceArea>('/api/rules/orders/service-area', { method: 'PUT', token, body: area })
}

export function fetchBuildings(token: string): Promise<Building[]> {
  return request<Building[]>('/api/buildings', { token })
}

export function fetchMyOrders(token: string): Promise<Order[]> {
  return request<Order[]>('/api/orders', { token })
}

export function placeOrder(
  token: string,
  vendorId: number,
  lines: { productId: number; quantity: number }[],
  location: OrderLocation,
  deliverAt: string,
): Promise<Order> {
  return request<Order>('/api/orders', { method: 'POST', token, body: { vendorId, lines, location, deliverAt } })
}

export function payOrder(token: string, id: number, method: 'MBWAY' | 'CARD'): Promise<Order> {
  return request<Order>(path`/api/orders/${id}/payment`, { method: 'POST', token, body: { method } })
}

/** What the point of sale sees of an order (US4.1): no delivery code. */
export interface QueuedOrder {
  id: number
  status: OrderStatus
  lines: OrderLine[]
  location: string
  deliverAt: string
  createdAt: string
  readyAt: string | null
  courierId: number | null
  /** Dishes of a paid order that sold out before being prepared (US2.2). */
  soldOut: string[]
}

/** SCRUM-64: a dish and how many were ordered, in how many orders. */
export interface DishCount {
  productId: number
  name: string
  quantity: number
  orders: number
}

/** SCRUM-64 (US11.2): the point of sale's most ordered dishes, for deliveries in the last days. */
export function fetchTopDishes(token: string, vendorId: number, days: number): Promise<DishCount[]> {
  return request<DishCount[]>(`${path`/api/vendors/${vendorId}/top-dishes`}?days=${days}`, { token })
}

export function fetchQueue(token: string, vendorId: number): Promise<QueuedOrder[]> {
  return request<QueuedOrder[]>(path`/api/vendors/${vendorId}/orders`, { token })
}

export function markReady(token: string, orderId: number): Promise<QueuedOrder> {
  return request<QueuedOrder>(path`/api/orders/${orderId}/ready`, { method: 'POST', token })
}

export function cancelOrder(token: string, orderId: number): Promise<Order> {
  return request<Order>(path`/api/orders/${orderId}/cancel`, { method: 'POST', token })
}

export interface Offer {
  orderId: number
  vendorName: string
  location: string
  deliverAt: string
  /** Fee plus tip: what the courier earns (BR14). */
  fee: number
  /** BR17: accept before this. */
  expiresAt: string
  /** SCRUM-48: the accepted order this one goes with in one trip, if any. */
  groupsWith?: number | null
}

/** The courier's view of an order: the pickup QR token, never the customer's code. */
export interface CourierOrder {
  id: number
  vendorName: string
  customerName: string
  status: OrderStatus
  lines: OrderLine[]
  location: string
  latitude: number
  longitude: number
  deliverAt: string
  fee: number
  tip: number
  pickupToken: string
  /** What the courier reported to the assistance (SCRUM-62). */
  incident: Incident | null
  /** SCRUM-52: where to ride to, up to the entrance of the building. */
  directions?: Directions | null
}

/** SCRUM-52 (US8.2): the point to ride to and, on campus, how to find the entrance. */
export interface Directions {
  latitude: number
  longitude: number
  note: string | null
}

export type IncidentKind = 'CUSTOMER_ABSENT' | 'ACCIDENT' | 'OTHER'

export const INCIDENT_LABEL: Record<IncidentKind, string> = {
  CUSTOMER_ABSENT: 'Cliente ausente',
  ACCIDENT: 'Acidente',
  OTHER: 'Outro problema',
}

export interface Incident {
  kind: IncidentKind
  description: string | null
  reportedAt: string
}

/** An order in a courier's hands, as the assistance sees it (SCRUM-62). */
export interface AssistedOrder {
  id: number
  vendorName: string
  status: OrderStatus
  customerName: string
  customerEmail: string
  courierName: string
  location: string
  deliverAt: string
  total: number
  incident: Incident | null
}

export interface Earnings {
  deliveries: {
    orderId: number
    vendorName: string
    deliveredAt: string
    fee: number
    tip: number
    earning: number
    /** SCRUM-60: null until the customer rates it. */
    stars?: number | null
  }[]
  today: number
  thisMonth: number
  total: number
  /** SCRUM-60: average stars of the rated deliveries, to one decimal; null with none. */
  averageRating?: number | null
  ratings?: number
}

export async function requestOffer(token: string): Promise<Offer | null> {
  return (await request<Offer | undefined>('/api/deliveries/offer', { method: 'POST', token })) ?? null
}

/** SCRUM-44: whether the courier gets order offers; {@code changedAt} is null when never switched. */
export interface Availability {
  available: boolean
  changedAt: string | null
}

export function fetchAvailability(token: string): Promise<Availability> {
  return request<Availability>('/api/couriers/me/availability', { token })
}

/** SCRUM-44: switching off also withdraws the order currently proposed to the courier. */
export function setAvailability(token: string, available: boolean): Promise<Availability> {
  return request<Availability>('/api/couriers/me/availability', { method: 'PUT', token, body: { available } })
}

/** US4.2: how many ready orders the courier can ask for. */
export async function fetchWaiting(token: string): Promise<number> {
  return (await request<{ count: number }>('/api/deliveries/waiting', { token })).count
}

export function acceptOffer(token: string, orderId: number): Promise<CourierOrder> {
  return request<CourierOrder>(path`/api/deliveries/${orderId}/accept`, { method: 'POST', token })
}

export function refuseOffer(token: string, orderId: number): Promise<void> {
  return request<void>(path`/api/deliveries/${orderId}/refuse`, { method: 'POST', token })
}

export function fetchCarrying(token: string): Promise<CourierOrder[]> {
  return request<CourierOrder[]>('/api/deliveries', { token })
}

export function deliverOrder(token: string, orderId: number, code: string): Promise<CourierOrder> {
  return request<CourierOrder>(path`/api/deliveries/${orderId}/deliver`, { method: 'POST', token, body: { code } })
}

export function reportIncident(
  token: string,
  orderId: number,
  kind: IncidentKind,
  description: string,
): Promise<CourierOrder> {
  return request<CourierOrder>(path`/api/deliveries/${orderId}/incident`, {
    method: 'POST',
    token,
    body: { kind, description },
  })
}

export function fetchAssisted(token: string): Promise<AssistedOrder[]> {
  return request<AssistedOrder[]>('/api/assistance/orders', { token })
}

/** Delivered without the customer's code. */
export function confirmAssisted(token: string, orderId: number, reason: string): Promise<AssistedOrder> {
  return request<AssistedOrder>(path`/api/assistance/orders/${orderId}/confirm`, { method: 'POST', token, body: { reason } })
}

/** Cancelled, with the customer refunded. */
export function cancelAssisted(token: string, orderId: number, reason: string): Promise<AssistedOrder> {
  return request<AssistedOrder>(path`/api/assistance/orders/${orderId}/cancel`, { method: 'POST', token, body: { reason } })
}

/** SCRUM-50: the manager puts an order back in the queue, before pickup, for another courier. */
export function releaseAssisted(token: string, orderId: number): Promise<AssistedOrder> {
  return request<AssistedOrder>(path`/api/assistance/orders/${orderId}/release`, { method: 'POST', token })
}

export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY'

/** US5.2: a stretch of weekly free time, times as `HH:mm`. */
export interface FreeTimeSlot {
  day: Weekday
  start: string
  end: string
}

export function fetchFreeTime(token: string): Promise<FreeTimeSlot[]> {
  return request<FreeTimeSlot[]>('/api/couriers/me/free-time', { token })
}

export function saveFreeTime(token: string, slots: FreeTimeSlot[]): Promise<FreeTimeSlot[]> {
  return request<FreeTimeSlot[]>('/api/couriers/me/free-time', { method: 'PUT', token, body: { slots } })
}

/** US5.3: couriers expected per weekday and hour, from their free time. */
export interface CourierCoverage {
  minimum: number
  hours: number[]
  days: { day: Weekday; counts: number[] }[]
}

export function fetchCourierCoverage(token: string): Promise<CourierCoverage> {
  return request<CourierCoverage>('/api/kpis/couriers-per-hour', { token })
}

export type PayoutPeriod = 'WEEK' | 'MONTH'

/** US9.3: one courier's payout in a run, as the manager sees it. */
export interface CourierPayout {
  courierId: number
  courierName: string
  deliveries: number
  fees: number
  tips: number
  total: number
}

export interface PayoutRun {
  id: number
  period: PayoutPeriod
  start: string
  end: string
  generatedAt: string
  generatedBy: string
  total: number
  payouts: CourierPayout[]
}

/** US9.3: a payout as the courier sees it. */
export interface MyPayout {
  id: number
  period: PayoutPeriod
  start: string
  end: string
  generatedAt: string
  deliveries: number
  fees: number
  tips: number
  total: number
}

export function fetchPayoutRuns(token: string): Promise<PayoutRun[]> {
  return request<PayoutRun[]>('/api/payouts', { token })
}

export function generatePayouts(token: string, period: PayoutPeriod, start: string): Promise<PayoutRun> {
  return request<PayoutRun>('/api/payouts', { method: 'POST', token, body: { period, start } })
}

export function fetchMyPayouts(token: string): Promise<MyPayout[]> {
  return request<MyPayout[]>('/api/payouts/me', { token })
}

export function fetchEarnings(token: string): Promise<Earnings> {
  return request<Earnings>('/api/earnings', { token })
}

export function pickUpOrder(token: string, orderId: number, pickupToken: string): Promise<QueuedOrder> {
  return request<QueuedOrder>(path`/api/orders/${orderId}/pickup`, { method: 'POST', token, body: { token: pickupToken } })
}

/** US11.3: uses of the fleet on one day. */
export interface DailyCount {
  date: string
  count: number
}

/** US11.3, BR9: a maintenance ticket closed after its SLA deadline. */
export interface LateTicket {
  id: number
  ebikeCode: string
  severity: Severity
  openedAt: string
  slaDeadline: string
  closedAt: string
}

/** US11.1 and US11.3: the service manager's indicators for a month. Rates are 0–1, null without data. */
export interface Kpis {
  month: string
  from: string
  to: string
  service: {
    deliveries: number
    averageDeliveryMinutes: number | null
    ordersCreated: number
    cancelled: number
    cancellationRate: number | null
  }
  fleet: {
    ebikes: number
    availableNow: number
    availabilityNow: number | null
    utilisation: number | null
    rentals: number
    rentalsPerDay: DailyCount[]
    ticketsClosed: number
    ticketsWithinSla: number
    slaCompliance: number | null
    averageRepairMinutes: number | null
    maxRepairMinutes: number | null
    lateTickets: LateTicket[]
  }
}

/** US11.1 and US11.3: the indicators for a month (YYYY-MM). */
export async function fetchKpis(token: string, month: string): Promise<Kpis> {
  return request<Kpis>(`/api/kpis?month=${month}`, { token })
}

export type CourierApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

/** A student's application to be a courier (US1.2), decided by the service manager (US1.3). */
export interface CourierApplication {
  id: number
  userId: number
  name: string
  email: string
  studentNumber: string
  status: CourierApplicationStatus
  appliedAt: string
  decidedAt: string | null
  rejectionReason: string | null
}

/** 204 means the user never applied. */
export async function fetchMyApplication(token: string): Promise<CourierApplication | null> {
  return (await request<CourierApplication | undefined>('/api/courier-applications/mine', { token })) ?? null
}

export function applyAsCourier(token: string, studentNumber: string): Promise<CourierApplication> {
  return request<CourierApplication>('/api/courier-applications', { method: 'POST', token, body: { studentNumber } })
}

export function fetchPendingApplications(token: string): Promise<CourierApplication[]> {
  return request<CourierApplication[]>('/api/courier-applications?status=PENDING', { token })
}

export function approveApplication(token: string, id: number, safetyTrainingDone: boolean): Promise<CourierApplication> {
  return request<CourierApplication>(path`/api/courier-applications/${id}/approve`, {
    method: 'POST',
    token,
    body: { safetyTrainingDone },
  })
}

export function rejectApplication(token: string, id: number, reason: string): Promise<CourierApplication> {
  return request<CourierApplication>(path`/api/courier-applications/${id}/reject`, { method: 'POST', token, body: { reason } })
}

/** A new token with the user's current roles, e.g. once a courier application is approved. */
export function refreshSession(token: string): Promise<Session> {
  return request<Session>('/api/auth/refresh', { method: 'POST', token })
}

/** Requests to one Spring route since the backend started (US11.4); SLO fields only on SLO routes. */
export interface EndpointStats {
  method: string
  path: string
  requests: number
  serverErrors: number
  errorRate: number | null
  p95Ms: number | null
  meanMs: number | null
  maxMs: number | null
  sloMs: number | null
  withinSlo: number | null
}

/** The platform's health since the backend started (US11.4): API latency and errors, telemetry delay. */
export interface TechnicalMetrics {
  since: string
  at: string
  api: {
    requests: number
    serverErrors: number
    errorRate: number | null
    clientErrors: number
    p95Ms: number | null
    meanMs: number | null
    maxMs: number | null
    endpoints: EndpointStats[]
  }
  telemetry: {
    readings: number
    p95Ms: number | null
    meanMs: number | null
    maxMs: number | null
    sloMs: number
    withinSlo: number | null
    lastReadingAt: string | null
  }
}

export function fetchTechnicalMetrics(token: string): Promise<TechnicalMetrics> {
  return request<TechnicalMetrics>('/api/kpis/technical', { token })
}

/** SCRUM-1133: an account created by the manager (operational roles) or the administrator (any role). */
export interface NewAccount {
  name: string
  email: string
  password: string
  roles: Role[]
}

export function createAccount(token: string, account: NewAccount): Promise<User> {
  return request<User>('/api/users', { method: 'POST', token, body: account })
}

/** SCRUM-1133: the accounts the logged-in user created. */
export function fetchCreatedAccounts(token: string): Promise<User[]> {
  return request<User[]>('/api/users/created', { token })
}

/** SCRUM-1133: one wrong line of an accounts file; line 0 is the whole file. */
export interface ImportError {
  line: number
  code: string
  message: string
}

/** SCRUM-1133: the administrator creates accounts in bulk from a CSV; all or nothing. */
export function importAccounts(token: string, file: File): Promise<User[]> {
  const form = new FormData()
  form.append('file', file)
  return request<User[]>('/api/users/import', { method: 'POST', token, body: form })
}

/** The lines of a refused accounts file, when the error is one. */
export function importErrorsOf(err: unknown): ImportError[] {
  if (!(err instanceof ApiError) || !Array.isArray(err.problem?.errors)) return []
  return err.problem.errors as ImportError[]
}
