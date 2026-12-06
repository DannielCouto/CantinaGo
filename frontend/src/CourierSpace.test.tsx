import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import CourierSpace from './CourierSpace'

const carried = {
  id: 101,
  vendorName: 'Cantina do Crasto',
  status: 'PICKED_UP',
  lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 1 }],
  location: 'Edifício 4 — DETI, 4.2.15',
  latitude: 40.63,
  longitude: -8.66,
  deliverAt: '2026-11-24T13:05:00Z',
  fee: 1.5,
  tip: 0,
  pickupToken: 'pickup-token-abc',
}
const offer = {
  orderId: 102,
  vendorName: 'Bar da Biblioteca',
  location: 'Edifício 4 — DETI, 4.2.15',
  deliverAt: '2026-11-24T13:05:00Z',
  fee: 1.5,
  expiresAt: new Date(Date.now() + 60_000).toISOString(),
}

beforeEach(() => {
  const routes: Record<string, () => Response> = {
    'GET /api/couriers/me/availability': () => Response.json({ available: true, changedAt: '2026-11-24T11:00:00Z' }),
    'GET /api/deliveries': () => Response.json([carried]),
    'GET /api/deliveries/waiting': () => Response.json({ count: 0 }),
    'POST /api/deliveries/offer': () => Response.json(offer),
    'GET /api/earnings': () => Response.json({ deliveries: [], today: 4, thisMonth: 5.5, total: 7 }),
    'GET /api/stations': () => Response.json([]),
    'GET /api/couriers/me/free-time': () => Response.json([]),
    'GET /api/reservations/active': () => new Response(null, { status: 204 }),
    'GET /api/rentals/active': () => new Response(null, { status: 204 }),
  }
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async (url: string, init?: RequestInit) =>
        routes[`${init?.method ?? 'GET'} ${url}`]?.() ?? new Response('not found', { status: 404 }),
    ),
  )
})

afterEach(() => vi.unstubAllGlobals())

describe('Courier space (SCRUM-576)', () => {
  it('shows deliveries, e-bike and earnings one at a time', async () => {
    const user = userEvent.setup()
    render(<CourierSpace token="t" />)

    expect(screen.getByRole('region', { name: 'Entregas' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'A minha e-bike' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Ganhos' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'E-bike' }))
    expect(screen.getByRole('region', { name: 'A minha e-bike' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Entregas' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Ganhos' }))
    expect(screen.getByRole('region', { name: 'Ganhos' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'A minha e-bike' })).not.toBeInTheDocument()
  })

  it('counts the deliveries in progress on the tab', async () => {
    render(<CourierSpace token="t" />)

    expect(await screen.findByRole('tab', { name: 'Entregas 1' })).toBeInTheDocument()
  })

  it('keeps an offer while the courier looks at another tab', async () => {
    const user = userEvent.setup()
    render(<CourierSpace token="t" />)

    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    await screen.findByRole('region', { name: 'Proposta' })
    await user.click(screen.getByRole('tab', { name: 'E-bike' }))
    await user.click(screen.getByRole('tab', { name: /Entregas/ }))

    expect(screen.getByRole('region', { name: 'Proposta' })).toHaveTextContent('Bar da Biblioteca')
  })

  it('has a tab for the free time of the week (US5.2)', async () => {
    const user = userEvent.setup()
    render(<CourierSpace token="t" />)

    await user.click(screen.getByRole('tab', { name: 'Tempos livres' }))

    expect(screen.getByRole('region', { name: 'Tempos livres' })).toBeInTheDocument()
  })
})
