import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DeliveriesPanel from './DeliveriesPanel'

const offer = {
  orderId: 101,
  vendorName: 'Cantina do Crasto',
  location: 'Edifício 4 — DETI, 4.2.15',
  deliverAt: '2026-11-24T13:05:00Z',
  fee: 1.5,
  expiresAt: new Date(Date.now() + 60_000).toISOString(),
}
const assigned = {
  id: 101,
  vendorName: 'Cantina do Crasto',
  status: 'ASSIGNED',
  lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 1 }],
  location: 'Edifício 4 — DETI, 4.2.15',
  latitude: 40.63,
  longitude: -8.66,
  deliverAt: '2026-11-24T13:05:00Z',
  fee: 1.5,
  tip: 0,
  pickupToken: 'pickup-token-abc',
}
const earnings = { deliveries: [], today: 4, thisMonth: 5.5, total: 7 }

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const base: Record<string, Handler> = {
  'GET /api/deliveries': () => Response.json([]),
  'GET /api/earnings': () => Response.json(earnings),
  'GET /api/deliveries/waiting': () => Response.json({ count: 0 }),
}

afterEach(() => vi.unstubAllGlobals())

describe('DeliveriesPanel (US6.1, US3.7, US9.1)', () => {
  it('shows the earnings of today and this month', async () => {
    mockApi(base)

    render(<DeliveriesPanel token="t" />)

    const e = await screen.findByRole('list', { name: 'Ganhos' })
    expect(e).toHaveTextContent('Hoje4,00 €')
    expect(e).toHaveTextContent('Este mês5,50 €')
  })

  it('lists what each delivery earned, with the tip', async () => {
    mockApi({
      ...base,
      'GET /api/earnings': () =>
        Response.json({
          ...earnings,
          deliveries: [
            { orderId: 101, vendorName: 'Cantina do Crasto', deliveredAt: '2026-11-24T13:05:00Z', fee: 1.5, tip: 0.5, earning: 2 },
            { orderId: 98, vendorName: 'Bar da Biblioteca', deliveredAt: '2026-11-23T12:10:00Z', fee: 2.5, tip: 0, earning: 2.5 },
          ],
        }),
    })

    render(<DeliveriesPanel token="t" />)

    const list = await screen.findByRole('list', { name: 'Ganhos por entrega' })
    const [first, second] = within(list).getAllByRole('listitem')
    expect(first).toHaveTextContent('#101 · Cantina do Crasto')
    expect(first).toHaveTextContent('2,00 €')
    expect(first).toHaveTextContent('gorjeta 0,50 €')
    expect(second).toHaveTextContent('#98 · Bar da Biblioteca')
    expect(second).toHaveTextContent('2,50 €')
    expect(second).not.toHaveTextContent('gorjeta')
  })

  it('tells the courier when an order becomes ready (US4.2)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let count = 0
      mockApi({ ...base, 'GET /api/deliveries/waiting': () => Response.json({ count }) })

      render(<DeliveriesPanel token="t" />)
      await screen.findByRole('list', { name: 'Ganhos' })
      expect(screen.queryByText(/pronto para recolher/)).not.toBeInTheDocument()
      count = 1
      await act(() => vi.advanceTimersByTimeAsync(5000))

      expect(await screen.findByText('Há 1 pedido pronto para recolher.')).toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })

  it('takes an offer and shows the pickup QR', async () => {
    mockApi({
      ...base,
      'POST /api/deliveries/offer': () => Response.json(offer),
      'POST /api/deliveries/101/accept': () => Response.json(assigned),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    const card = await screen.findByRole('region', { name: 'Proposta' })
    expect(card).toHaveTextContent('Cantina do Crasto')
    expect(card).toHaveTextContent('1,50 €')
    await user.click(within(card).getByRole('button', { name: 'Aceitar' }))

    expect(await screen.findByRole('img', { name: 'QR de recolha do pedido 101' })).toBeInTheDocument()
  })

  it('keeps a taken order when an older list request answers after the accept', async () => {
    let answerFirstList: () => void = () => {}
    const firstListHeld = new Promise<void>((resolve) => (answerFirstList = resolve))
    let listCalls = 0
    mockApi({
      ...base,
      'GET /api/deliveries': () => {
        listCalls += 1
        return Response.json([])
      },
      'POST /api/deliveries/offer': () => Response.json(offer),
      'POST /api/deliveries/101/accept': () => Response.json(assigned),
    })
    const realFetch = globalThis.fetch
    vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
      const response = await realFetch(url, init)
      // Hold the list requested on mount until the accept has answered.
      if (url === '/api/deliveries' && listCalls === 1) await firstListHeld
      if (url.endsWith('/accept')) setTimeout(answerFirstList, 0)
      return response
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    const card = await screen.findByRole('region', { name: 'Proposta' })
    await user.click(within(card).getByRole('button', { name: 'Aceitar' }))
    await screen.findByRole('img', { name: 'QR de recolha do pedido 101' })
    await act(() => firstListHeld)

    expect(screen.getByRole('img', { name: 'QR de recolha do pedido 101' })).toBeInTheDocument()
  })

  it('says why an order cannot be taken (BR8)', async () => {
    mockApi({
      ...base,
      'POST /api/deliveries/offer': () =>
        Response.json({ status: 409, detail: 'Unlock an e-bike before taking orders' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Unlock an e-bike before taking orders')
  })

  it('confirms a delivery with the customer code', async () => {
    const fetchMock = mockApi({
      ...base,
      'GET /api/deliveries': () => Response.json([{ ...assigned, status: 'PICKED_UP' }]),
      'POST /api/deliveries/101/deliver': () => Response.json({ ...assigned, status: 'DELIVERED' }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.type(await screen.findByLabelText('Código do cliente para o pedido 101'), '4821')
    await user.click(screen.getByRole('button', { name: 'Confirmar entrega 101' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Pedido 101 entregue')
    const post = fetchMock.mock.calls.find(([url]) => url === '/api/deliveries/101/deliver')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ code: '4821' })
  })
})
