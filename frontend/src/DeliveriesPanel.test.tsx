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
  customerName: 'Rui Matos',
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
  'GET /api/couriers/me/availability': () => Response.json({ available: true, changedAt: '2026-11-24T11:00:00Z' }),
  'GET /api/deliveries': () => Response.json([]),
  'GET /api/deliveries/waiting': () => Response.json({ count: 0 }),
}

afterEach(() => vi.unstubAllGlobals())

describe('DeliveriesPanel (US6.1, US3.7)', () => {
  it('tells the courier when an order becomes ready (US4.2)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let count = 0
      mockApi({ ...base, 'GET /api/deliveries/waiting': () => Response.json({ count }) })

      render(<DeliveriesPanel token="t" />)
      await screen.findByRole('button', { name: 'Procurar pedido' })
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

  it('says when an offer goes in the same trip as an order in hand (SCRUM-48)', async () => {
    mockApi({ ...base, 'POST /api/deliveries/offer': () => Response.json({ ...offer, orderId: 102, groupsWith: 101 }) })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    const card = await screen.findByRole('region', { name: 'Proposta' })

    expect(card).toHaveTextContent('Mesmo destino que o pedido #101: leva os dois na mesma viagem.')
  })

  it('says nothing about grouping for an offer on its own', async () => {
    mockApi({ ...base, 'POST /api/deliveries/offer': () => Response.json({ ...offer, groupsWith: null }) })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    const card = await screen.findByRole('region', { name: 'Proposta' })

    expect(card).not.toHaveTextContent('Mesmo destino')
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

  it('leads to the entrance of the building once the order is picked up (SCRUM-52)', async () => {
    const directions = { latitude: 40.63311, longitude: -8.65942, note: 'Porta principal, junto ao parque de bicicletas' }
    mockApi({ ...base, 'GET /api/deliveries': () => Response.json([{ ...assigned, status: 'PICKED_UP', directions }]) })

    render(<DeliveriesPanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Entrega 101' })

    expect(card).toHaveTextContent('Entrada: Porta principal, junto ao parque de bicicletas')
    expect(within(card).getByRole('link', { name: 'Rota no OpenStreetMap' })).toHaveAttribute(
      'href',
      'https://www.openstreetmap.org/directions?engine=fossgis_osrm_bike&route=%3B40.63311%2C-8.65942',
    )
    expect(within(card).getByRole('link', { name: 'Rota no Google Maps' })).toHaveAttribute(
      'href',
      'https://www.google.com/maps/dir/?api=1&destination=40.63311%2C-8.65942&travelmode=bicycling',
    )
  })

  it('leads to the address itself when there is no entrance (SCRUM-52)', async () => {
    const directions = { latitude: 40.64, longitude: -8.65, note: null }
    mockApi({ ...base, 'GET /api/deliveries': () => Response.json([{ ...assigned, status: 'PICKED_UP', directions }]) })

    render(<DeliveriesPanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Entrega 101' })

    expect(card).not.toHaveTextContent('Entrada:')
    expect(within(card).getByRole('link', { name: 'Rota no Google Maps' }).getAttribute('href')).toContain(
      'destination=40.64%2C-8.65',
    )
  })

  it('shows no route before the pickup (SCRUM-52)', async () => {
    const directions = { latitude: 40.64, longitude: -8.65, note: 'Porta norte' }
    mockApi({ ...base, 'GET /api/deliveries': () => Response.json([{ ...assigned, directions }]) })

    render(<DeliveriesPanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Entrega 101' })

    expect(within(card).queryByRole('link', { name: 'Rota no Google Maps' })).not.toBeInTheDocument()
  })

  it.each(['ASSIGNED', 'PICKED_UP'])('shows who ordered while the order is %s (SCRUM-583)', async (status) => {
    mockApi({ ...base, 'GET /api/deliveries': () => Response.json([{ ...assigned, status }]) })

    render(<DeliveriesPanel token="t" />)

    expect(await screen.findByRole('region', { name: 'Entrega 101' })).toHaveTextContent('Cliente: Rui Matos')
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

  it('reports an incident to the assistance (SCRUM-62)', async () => {
    const incident = { kind: 'ACCIDENT', description: 'Furo na roda', reportedAt: '2026-11-24T13:10:00Z' }
    const fetchMock = mockApi({
      ...base,
      'GET /api/deliveries': () => Response.json([{ ...assigned, status: 'PICKED_UP', incident: null }]),
      'POST /api/deliveries/101/incident': () => Response.json({ ...assigned, status: 'PICKED_UP', incident }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Reportar problema com o pedido 101' }))
    await user.selectOptions(screen.getByLabelText('O que aconteceu?'), 'Acidente')
    await user.type(screen.getByLabelText('Detalhes (opcional)'), 'Furo na roda')
    await user.click(screen.getByRole('button', { name: 'Pedir ajuda' }))

    expect(await screen.findByText(/A assistência foi avisada/)).toHaveTextContent('Acidente')
    expect(screen.queryByRole('button', { name: /Reportar problema/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Confirmar entrega 101' })).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([url]) => url === '/api/deliveries/101/incident')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ kind: 'ACCIDENT', description: 'Furo na roda' })
  })

  it('tells the courier when the assistance closed the reported order (SCRUM-62)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      const incident = { kind: 'CUSTOMER_ABSENT', description: '', reportedAt: '2026-11-24T13:10:00Z' }
      let list: unknown[] = [{ ...assigned, status: 'PICKED_UP', incident }]
      mockApi({ ...base, 'GET /api/deliveries': () => Response.json(list) })

      render(<DeliveriesPanel token="t" />)
      await screen.findByRole('region', { name: 'Entrega 101' })
      list = []
      await act(() => vi.advanceTimersByTimeAsync(5000))

      expect(await screen.findByRole('status')).toHaveTextContent('A assistência fechou o pedido 101.')
      expect(screen.queryByRole('region', { name: 'Entrega 101' })).not.toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })
})

describe('DeliveriesPanel availability (US5.1)', () => {
  const off: Handler = () => Response.json({ available: false, changedAt: null })

  it('while unavailable, neither looks for orders nor counts the waiting ones', async () => {
    const fetchMock = mockApi({ ...base, 'GET /api/couriers/me/availability': off })

    render(<DeliveriesPanel token="t" />)

    expect(await screen.findByRole('switch', { name: 'Disponível para receber pedidos' })).not.toBeChecked()
    expect(screen.getByText(/Estás indisponível/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Procurar pedido' })).not.toBeInTheDocument()
    expect(fetchMock.mock.calls.some(([url]) => url === '/api/deliveries/waiting')).toBe(false)
  })

  it('switching on tells the API and lets the courier look for orders', async () => {
    const fetchMock = mockApi({
      ...base,
      'GET /api/couriers/me/availability': off,
      'PUT /api/couriers/me/availability': () => Response.json({ available: true, changedAt: '2026-11-24T12:00:00Z' }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('switch', { name: 'Disponível para receber pedidos' }))

    expect(await screen.findByRole('button', { name: 'Procurar pedido' })).toBeInTheDocument()
    expect(screen.getByRole('switch', { name: 'Disponível para receber pedidos' })).toBeChecked()
    const put = fetchMock.mock.calls.find(([url, init]) => url === '/api/couriers/me/availability' && init?.method === 'PUT')
    expect(JSON.parse(put![1]!.body as string)).toEqual({ available: true })
    await vi.waitFor(() =>
      expect(fetchMock.mock.calls.some(([url]) => url === '/api/deliveries/waiting')).toBe(true),
    )
  })

  it('switching off drops the offer but keeps the orders in hand', async () => {
    mockApi({
      ...base,
      'GET /api/deliveries': () => Response.json([assigned]),
      'POST /api/deliveries/offer': () => Response.json({ ...offer, orderId: 102 }),
      'PUT /api/couriers/me/availability': () => Response.json({ available: false, changedAt: '2026-11-24T12:00:00Z' }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    expect(await screen.findByRole('region', { name: 'Proposta' })).toBeInTheDocument()
    await user.click(screen.getByRole('switch', { name: 'Disponível para receber pedidos' }))

    expect(await screen.findByText(/Estás indisponível/)).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Proposta' })).not.toBeInTheDocument()
    expect(screen.getByText(/Rui Matos/)).toBeInTheDocument()
  })

  it('a failed switch shows why and keeps the previous state', async () => {
    mockApi({
      ...base,
      'GET /api/couriers/me/availability': off,
      'PUT /api/couriers/me/availability': () =>
        Response.json({ detail: 'Serviço indisponível' }, { status: 503, headers: { 'Content-Type': 'application/problem+json' } }),
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('switch', { name: 'Disponível para receber pedidos' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Serviço indisponível')
    expect(screen.getByRole('switch', { name: 'Disponível para receber pedidos' })).not.toBeChecked()
  })

  it('keeps asking for the availability until it loads (review fix)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let fail = true
      mockApi({
        ...base,
        'GET /api/couriers/me/availability': () =>
          fail ? new Response('down', { status: 503 }) : Response.json({ available: true, changedAt: null }),
      })

      render(<DeliveriesPanel token="t" />)
      expect(await screen.findByRole('alert')).toBeInTheDocument()
      fail = false
      await act(() => vi.advanceTimersByTimeAsync(5000))

      expect(await screen.findByRole('button', { name: 'Procurar pedido' })).toBeInTheDocument()
      expect(screen.getByRole('switch', { name: 'Disponível para receber pedidos' })).toBeEnabled()
    } finally {
      vi.useRealTimers()
    }
  })

  it('drops an offer that answers after the courier switched off (review fix)', async () => {
    let answer: (r: Response) => void = () => undefined
    mockApi({
      ...base,
      'POST /api/deliveries/offer': () => undefined as unknown as Response,
      'PUT /api/couriers/me/availability': () => Response.json({ available: false, changedAt: '2026-11-24T12:00:00Z' }),
    })
    const fetchMock = vi.mocked(fetch)
    const original = fetchMock.getMockImplementation()!
    fetchMock.mockImplementation((url, init) =>
      url === '/api/deliveries/offer' ? new Promise<Response>((resolve) => (answer = resolve)) : original(url, init),
    )
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Procurar pedido' }))
    await user.click(screen.getByRole('switch', { name: 'Disponível para receber pedidos' }))
    await screen.findByText(/Estás indisponível/)
    await act(async () => answer(Response.json(offer)))

    expect(screen.queryByRole('region', { name: 'Proposta' })).not.toBeInTheDocument()
  })

  it('after a failed switch, shows what the server has (review fix)', async () => {
    let serverOn = false
    mockApi({
      ...base,
      'GET /api/couriers/me/availability': () => Response.json({ available: serverOn, changedAt: null }),
      'PUT /api/couriers/me/availability': () => {
        serverOn = true // committed, but the answer is lost
        return new Response('gateway timeout', { status: 504 })
      },
    })
    const user = userEvent.setup()

    render(<DeliveriesPanel token="t" />)
    await user.click(await screen.findByRole('switch', { name: 'Disponível para receber pedidos' }))

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await vi.waitFor(() =>
      expect(screen.getByRole('switch', { name: 'Disponível para receber pedidos' })).toBeChecked(),
    )
  })
})
