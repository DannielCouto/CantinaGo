import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import CustomerPanel from './CustomerPanel'

const vendors = [{ id: 2, name: 'Cantina do Crasto', openNow: true, windows: [{ opensAt: '11:30:00', closesAt: '14:30:00' }] }]
const products = [
  { id: 20, vendorId: 2, name: 'Francesinha', description: '', price: 4.5, available: true },
  { id: 21, vendorId: 2, name: 'Sopa do dia', description: '', price: 0.8, available: true },
]
const buildings = [{ id: 4, name: 'Edifício 4 — DETI', latitude: 40.63, longitude: -8.66, rooms: ['4.1.08', '4.2.15'] }]
const order = {
  id: 101,
  vendorId: 2,
  vendorName: 'Cantina do Crasto',
  status: 'AWAITING_PAYMENT',
  lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 2 }],
  locationKind: 'CAMPUS',
  location: 'Edifício 4 — DETI, 4.2.15',
  deliverAt: '2026-11-24T13:05:00Z',
  createdAt: '2026-11-24T10:50:00Z',
  itemsTotal: 9,
  deliveryFee: 1.5,
  tip: 0,
  total: 10.5,
  paymentMethod: null,
  deliveryCode: '4821',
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
  'GET /api/vendors': () => Response.json(vendors),
  'GET /api/vendors/2/products': () => Response.json(products),
  'GET /api/buildings': () => Response.json(buildings),
  'GET /api/orders': () => Response.json([]),
  'GET /api/rules/orders': () =>
    Response.json({ serviceRadiusKm: 2.0, campusLatitude: 40.63128, campusLongitude: -8.65744 }),
}

afterEach(() => vi.unstubAllGlobals())

async function fillCartAndPlace(user: ReturnType<typeof userEvent.setup>) {
  const menu = await screen.findByRole('list', { name: 'Ementa' })
  await user.click(within(menu).getByRole('button', { name: 'Adicionar Francesinha' }))
  await user.click(within(menu).getByRole('button', { name: 'Adicionar Francesinha' }))
  await user.selectOptions(await screen.findByLabelText('Edifício'), '4')
  await user.selectOptions(screen.getByLabelText('Sala'), '4.2.15')
  await user.clear(screen.getByLabelText('Entregar às'))
  await user.type(screen.getByLabelText('Entregar às'), '2026-11-24T13:05')
  await user.click(screen.getByRole('button', { name: 'Encomendar' }))
}

/** Up to the address: dishes in the cart, "Numa morada perto", the address and the time. */
async function fillCartForAddress(user: ReturnType<typeof userEvent.setup>) {
  const menu = await screen.findByRole('list', { name: 'Ementa' })
  await user.click(within(menu).getByRole('button', { name: 'Adicionar Francesinha' }))
  await user.click(screen.getByLabelText('Numa morada perto'))
  await user.type(screen.getByLabelText('Morada'), 'Rua de Aveiro, 10')
  await user.clear(screen.getByLabelText('Entregar às'))
  await user.type(screen.getByLabelText('Entregar às'), '2026-11-24T13:05')
}

function postedOrder(fetchMock: ReturnType<typeof mockApi>) {
  const post = fetchMock.mock.calls.find(([url, init]) => url === '/api/orders' && init?.method === 'POST')
  return post ? JSON.parse(String(post[1]!.body)) : null
}

describe('CustomerPanel: an address marked on the map (US3.1)', () => {
  it('sends the address with the point clicked on the map', async () => {
    const fetchMock = mockApi({ ...base, 'POST /api/orders': () => Response.json(order, { status: 201 }) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartForAddress(user)
    const map = await screen.findByRole('img', { name: 'Local de entrega: por marcar' })
    map.getBoundingClientRect = () => ({ left: 0, top: 0, width: 400, height: 400 }) as DOMRect
    fireEvent.click(map, { clientX: 200, clientY: 150 }) // north of the campus centre, inside the area
    expect(screen.getByText(/Dentro da área de entrega/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Encomendar' }))

    await screen.findByRole('region', { name: 'Pedido 101' })
    const { location } = postedOrder(fetchMock)
    expect(location.address).toBe('Rua de Aveiro, 10')
    expect(location.longitude).toBeCloseTo(-8.65744, 5)
    expect(location.latitude).toBeGreaterThan(40.63128)
    expect(location).not.toHaveProperty('buildingId')
  })

  it('asks for the point before ordering', async () => {
    const fetchMock = mockApi({ ...base, 'POST /api/orders': () => Response.json(order, { status: 201 }) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartForAddress(user)
    await user.click(screen.getByRole('button', { name: 'Encomendar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Marca no mapa onde entregar.')
    expect(postedOrder(fetchMock)).toBeNull()
  })

  it('marks the customer location when they ask for it', async () => {
    mockApi(base)
    // jsdom has no Geolocation API.
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (ok: PositionCallback) =>
          ok({ coords: { latitude: 40.635, longitude: -8.655 } } as GeolocationPosition),
      },
    })
    const user = userEvent.setup()

    try {
      render(<CustomerPanel token="t" />)
      await fillCartForAddress(user)
      await user.click(screen.getByRole('button', { name: 'Usar a minha localização' }))

      expect(await screen.findByRole('img', { name: 'Local de entrega: 40.63500, -8.65500' })).toBeInTheDocument()
    } finally {
      Reflect.deleteProperty(navigator, 'geolocation')
    }
  })
})

describe('CustomerPanel (US3.1, US3.2, US3.3, US3.5)', () => {
  it('orders from the menu to a room on campus', async () => {
    const fetchMock = mockApi({ ...base, 'POST /api/orders': () => Response.json(order, { status: 201 }) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartAndPlace(user)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(card).toHaveTextContent('Por pagar')
    expect(card).toHaveTextContent('10,50 €')
    const post = fetchMock.mock.calls.find(([url, init]) => url === '/api/orders' && init?.method === 'POST')!
    const body = JSON.parse(String(post[1]!.body))
    expect(body.vendorId).toBe(2)
    expect(body.lines).toEqual([{ productId: 20, quantity: 2 }])
    expect(body.location).toEqual({ buildingId: 4, room: '4.2.15' })
    expect(new Date(body.deliverAt).getTime()).toBe(new Date('2026-11-24T13:05').getTime())
  })

  it('pays with MB WAY and shows the delivery code', async () => {
    mockApi({
      ...base,
      'POST /api/orders': () => Response.json(order, { status: 201 }),
      'POST /api/orders/101/payment': () => Response.json({ ...order, status: 'PAID', paymentMethod: 'MBWAY' }),
    })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartAndPlace(user)
    await user.click(await screen.findByRole('button', { name: 'Pagar com MB WAY' }))

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(await within(card).findByText('Pago')).toBeInTheDocument()
    expect(card).toHaveTextContent('Código de entrega: 4821')
  })

  it('shows why an order is refused', async () => {
    mockApi({
      ...base,
      'POST /api/orders': () =>
        Response.json({ status: 422, detail: 'Cantina do Crasto does not serve at the requested time' }, { status: 422 }),
    })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartAndPlace(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('does not serve at the requested time')
  })

  it('lists the customer orders with their state', async () => {
    mockApi({ ...base, 'GET /api/orders': () => Response.json([{ ...order, status: 'READY' }]) })

    render(<CustomerPanel token="t" />)
    await userEvent.click(screen.getByRole('tab', { name: /Os meus pedidos/ }))

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(card).toHaveTextContent('Pronto')
  })

  it('cancels a paid order before it is prepared (US3.4)', async () => {
    const fetchMock = mockApi({
      ...base,
      'GET /api/orders': () => Response.json([{ ...order, status: 'PAID' }]),
      'POST /api/orders/101/cancel': () => Response.json({ ...order, status: 'CANCELLED' }),
    })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(screen.getByRole('tab', { name: /Os meus pedidos/ }))
    await user.click(await screen.findByRole('button', { name: 'Cancelar pedido 101' }))

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(await within(card).findByText('Cancelado')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/orders/101/cancel', expect.objectContaining({ method: 'POST' }))
  })
})

describe('Customer space (SCRUM-575)', () => {
  it('keeps the menu and the orders in separate tabs', async () => {
    mockApi({ ...base, 'GET /api/orders': () => Response.json([order]) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    expect(await screen.findByRole('list', { name: 'Ementa' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Os meus pedidos' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: /Os meus pedidos/ }))

    expect(await screen.findByRole('region', { name: 'Pedido 101' })).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Ementa' })).not.toBeInTheDocument()
  })

  it('opens the orders after ordering', async () => {
    mockApi({ ...base, 'POST /api/orders': () => Response.json(order, { status: 201 }) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await fillCartAndPlace(user)

    expect(await screen.findByRole('tab', { name: /Os meus pedidos/, selected: true })).toBeInTheDocument()
  })

  it('counts only the orders in progress', async () => {
    mockApi({
      ...base,
      'GET /api/orders': () =>
        Response.json([
          { ...order, id: 1, status: 'PAID' },
          { ...order, id: 2, status: 'PICKED_UP' },
          { ...order, id: 3, status: 'DELIVERED' },
          { ...order, id: 4, status: 'CANCELLED' },
        ]),
    })

    render(<CustomerPanel token="t" />)

    expect(await screen.findByRole('tab', { name: 'Os meus pedidos 2' })).toBeInTheDocument()
  })

  it('keeps the cart when the tab changes', async () => {
    mockApi(base)
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Adicionar Francesinha' }))
    await user.click(screen.getByRole('tab', { name: /Os meus pedidos/ }))
    expect(screen.getByText('Ainda não tens pedidos.')).toBeVisible()
    await user.click(screen.getByRole('tab', { name: 'Encomendar' }))

    expect(screen.getByRole('region', { name: 'Carrinho' })).toHaveTextContent('Francesinha')
  })
})

describe('Suggested delivery time (US3.2)', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date('2026-12-04T09:00') }) // a Friday
    mockApi({
      ...base,
      'GET /api/vendors/2/products?date=2026-12-07': () => Response.json(products),
    })
  })

  afterEach(() => vi.useRealTimers())

  const setup = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

  it('fills in the delivery time for the day already chosen', async () => {
    const user = setup()
    render(<CustomerPanel token="t" />)

    await user.selectOptions(await screen.findByLabelText('Dia'), '2026-12-07')
    await user.click(await screen.findByRole('button', { name: 'Adicionar Francesinha' }))

    expect(screen.getByLabelText('Entregar às')).toHaveValue('2026-12-07T11:30')
  })

  it('suggests a time within the ordering hours (SCRUM-33)', async () => {
    mockApi({
      ...base,
      'GET /api/vendors': () => Response.json([{ ...vendors[0], orderWindows: [{ opensAt: '12:15:00', closesAt: '13:00:00' }] }]),
      'GET /api/vendors/2/products?date=2026-12-07': () => Response.json(products),
    })
    const user = setup()
    render(<CustomerPanel token="t" />)

    await user.selectOptions(await screen.findByLabelText('Dia'), '2026-12-07')
    await user.click(await screen.findByRole('button', { name: 'Adicionar Francesinha' }))

    expect(screen.getByLabelText('Entregar às')).toHaveValue('2026-12-07T12:15')
  })

  it('follows the day when it changes with dishes in the cart', async () => {
    const user = setup()
    render(<CustomerPanel token="t" />)

    await user.click(await screen.findByRole('button', { name: 'Adicionar Francesinha' }))
    expect(screen.getByLabelText('Entregar às')).toHaveValue('2026-12-04T11:30')
    await user.selectOptions(screen.getByLabelText('Dia'), '2026-12-07')

    expect(screen.getByLabelText('Entregar às')).toHaveValue('2026-12-07T11:30')
  })

  it('keeps the time the customer picked when they add another dish', async () => {
    const user = setup()
    render(<CustomerPanel token="t" />)

    await user.click(await screen.findByRole('button', { name: 'Adicionar Francesinha' }))
    fireEvent.change(screen.getByLabelText('Entregar às'), { target: { value: '2026-12-04T13:00' } })
    await user.click(screen.getByRole('button', { name: 'Adicionar Sopa do dia' }))

    expect(screen.getByLabelText('Entregar às')).toHaveValue('2026-12-04T13:00')
  })

  it.each([
    [null, 'Reportar problema com o pedido 101'],
    [{ id: 9, status: 'PENDING', refundAmount: 0.8, rejectionReason: null, hasPhoto: true }, 'Problema reportado: em análise (0,80 €).'],
    [{ id: 9, status: 'APPROVED', refundAmount: 0.8, rejectionReason: null, hasPhoto: true }, 'Reembolso de 0,80 € aprovado.'],
    [{ id: 9, status: 'REJECTED', refundAmount: 0.8, rejectionReason: 'A sopa foi entregue', hasPhoto: false }, 'Reembolso recusado: A sopa foi entregue'],
  ])('shows a delivered order with its problem report %# (SCRUM-61)', async (problem, text) => {
    mockApi({ ...base, 'GET /api/orders': () => Response.json([{ ...order, status: 'DELIVERED', problem }]) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
    const card = await screen.findByRole('region', { name: 'Pedido 101' })

    if (problem) expect(card).toHaveTextContent(text)
    else expect(within(card).getByRole('button', { name: text })).toBeInTheDocument()
    if (problem) expect(within(card).queryByRole('button', { name: /Reportar problema/ })).not.toBeInTheDocument()
  })

  it('offers no problem report before delivery (SCRUM-61)', async () => {
    mockApi({ ...base, 'GET /api/orders': () => Response.json([{ ...order, status: 'PICKED_UP', problem: null }]) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
    const card = await screen.findByRole('region', { name: 'Pedido 101' })

    expect(within(card).queryByRole('button', { name: /Reportar problema/ })).not.toBeInTheDocument()
  })

  it('asks for a rating once the order is delivered (SCRUM-60)', async () => {
    mockApi({ ...base, 'GET /api/orders': () => Response.json([{ ...order, status: 'DELIVERED', problem: null, rating: null }]) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
    const card = await screen.findByRole('region', { name: 'Pedido 101' })

    expect(within(card).getByRole('radiogroup', { name: 'Avalia a entrega' })).toBeInTheDocument()
  })

  it('offers a tip once the order is delivered, and shows it after (SCRUM-58)', async () => {
    mockApi({
      ...base,
      'GET /api/orders': () => Response.json([{ ...order, status: 'DELIVERED', problem: null, rating: null, tip: 0 }]),
      'POST /api/orders/101/tip': () => Response.json({ ...order, status: 'DELIVERED', problem: null, rating: null, tip: 1, total: 7 }),
    })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    await user.click(within(card).getByRole('button', { name: /^Dar 1,00\s€ de gorjeta$/ }))

    expect(await within(card).findByText(/Deste 1,00\s€ de gorjeta ao estafeta/)).toBeInTheDocument()
    expect(within(card).getByText(/Total 7,00\s€/)).toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Dar gorjeta' })).not.toBeInTheDocument()
  })

  it('shows the rating given instead of the form (SCRUM-60)', async () => {
    const rating = { stars: 4, comment: 'Chegou quente', ratedAt: '2026-11-24T14:00:00Z' }
    mockApi({ ...base, 'GET /api/orders': () => Response.json([{ ...order, status: 'DELIVERED', problem: null, rating }]) })
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
    const card = await screen.findByRole('region', { name: 'Pedido 101' })

    expect(card).toHaveTextContent('A tua avaliação: 4 de 5 estrelas')
    expect(within(card).queryByRole('radiogroup')).not.toBeInTheDocument()
  })
})
