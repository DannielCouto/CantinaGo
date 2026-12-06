import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ReassignPanel from './ReassignPanel'

const order = (over: Record<string, unknown> = {}) => ({
  id: 101,
  vendorName: 'Cantina do Crasto',
  status: 'ASSIGNED',
  customerName: 'Rui Matos',
  customerEmail: 'rui@ua.test',
  courierName: 'Tiago Almeida',
  location: 'Edifício 4 — DETI, 4.2.15',
  deliverAt: '2026-11-24T13:05:00Z',
  total: 6,
  incident: null,
  ...over,
})

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => vi.unstubAllGlobals())

describe('ReassignPanel (SCRUM-50)', () => {
  it('lists only the orders still to pick up, with the courier and their incident', async () => {
    const incident = { kind: 'OTHER', description: 'Furo no pneu', reportedAt: '2026-11-24T13:10:00Z' }
    mockApi({
      'GET /api/assistance/orders': () =>
        Response.json([order({ incident }), order({ id: 102, status: 'PICKED_UP', courierName: 'Ana Costa' })]),
    })

    render(<ReassignPanel token="t" />)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(card).toHaveTextContent('Tiago Almeida')
    expect(card).toHaveTextContent('Furo no pneu')
    expect(screen.queryByRole('region', { name: 'Pedido 102' })).not.toBeInTheDocument()
  })

  it('puts an order back in the queue', async () => {
    const fetchMock = mockApi({
      'GET /api/assistance/orders': () => Response.json([order()]),
      'POST /api/assistance/orders/101/release': () => Response.json(order({ status: 'READY', courierName: '' })),
    })
    const user = userEvent.setup()

    render(<ReassignPanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    await user.click(within(card).getByRole('button', { name: 'Devolver à fila' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Pedido 101 devolvido à fila')
    expect(screen.queryByRole('region', { name: 'Pedido 101' })).not.toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/assistance/orders/101/release', expect.objectContaining({ method: 'POST' }))
  })

  it('says why an order was not put back', async () => {
    mockApi({
      'GET /api/assistance/orders': () => Response.json([order()]),
      'POST /api/assistance/orders/101/release': () =>
        Response.json({ detail: 'Order 101 is PICKED_UP, not ASSIGNED' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<ReassignPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Devolver à fila' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Order 101 is PICKED_UP, not ASSIGNED')
  })

  it('says when no order is waiting for pickup', async () => {
    mockApi({ 'GET /api/assistance/orders': () => Response.json([order({ status: 'PICKED_UP' })]) })

    render(<ReassignPanel token="t" />)

    expect(await screen.findByText('Sem pedidos por recolher.')).toBeInTheDocument()
  })
})
