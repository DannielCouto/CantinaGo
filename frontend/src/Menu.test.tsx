import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MenuBrowser from './MenuBrowser'
import StaffPanel from './StaffPanel'

// The camera itself is covered by QrReader.test.tsx.
vi.mock('./QrReader', () => ({
  default: ({ onRead }: { onRead: (text: string) => void }) => (
    <button type="button" onClick={() => onRead('pickup-token-abc')}>
      câmara
    </button>
  ),
}))

const vendors = [
  { id: 2, name: 'Cantina do Crasto', openNow: true, windows: [{ opensAt: '11:30:00', closesAt: '14:30:00' }, { opensAt: '19:00:00', closesAt: '21:00:00' }] },
  { id: 4, name: 'Bar da Biblioteca', openNow: false, windows: [{ opensAt: '11:30:00', closesAt: '14:30:00' }] },
]
const products = [
  { id: 20, vendorId: 2, name: 'Francesinha', description: 'Com batata frita', price: 4.5, available: true },
  { id: 21, vendorId: 2, name: 'Prato de peixe', description: 'Prato do dia', price: 3.1, available: false },
]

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

describe('MenuBrowser (US2.1)', () => {
  it('shows the menu of the chosen point of sale with prices and availability', async () => {
    mockApi({
      'GET /api/vendors': () => Response.json(vendors),
      'GET /api/vendors/2/products': () => Response.json(products),
    })

    render(<MenuBrowser />)

    const list = await screen.findByRole('list', { name: 'Ementa' })
    const fr = within(list).getByText('Francesinha').closest('li')!
    expect(fr).toHaveTextContent('4,50 €')
    const peixe = within(list).getByText('Prato de peixe').closest('li')!
    expect(peixe).toHaveTextContent('Esgotado')
    expect(screen.getByText(/Aberto agora/)).toBeInTheDocument()
    expect(screen.getByText(/11:30–14:30 e 19:00–21:00/)).toBeInTheDocument()
  })

  it('shows when the point of sale takes orders, if narrower than its service (SCRUM-33)', async () => {
    mockApi({
      'GET /api/vendors': () =>
        Response.json([{ ...vendors[0], orderWindows: [{ opensAt: '12:00:00', closesAt: '13:30:00' }] }, vendors[1]]),
      'GET /api/vendors/2/products': () => Response.json(products),
    })

    render(<MenuBrowser />)

    expect(await screen.findByText(/encomendas para as 12:00–13:30/)).toBeInTheDocument()
  })

  it('says when the point of sale takes no orders (SCRUM-33)', async () => {
    mockApi({
      'GET /api/vendors': () => Response.json([{ ...vendors[0], orderWindows: [] }, vendors[1]]),
      'GET /api/vendors/2/products': () => Response.json(products),
    })

    render(<MenuBrowser />)

    expect(await screen.findByText(/não aceita encomendas/)).toBeInTheDocument()
  })

  it('says when the point of sale is closed', async () => {
    mockApi({
      'GET /api/vendors': () => Response.json(vendors),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/4/products': () => Response.json([]),
    })
    const user = userEvent.setup()

    render(<MenuBrowser />)
    await screen.findByRole('list', { name: 'Ementa' })
    await user.selectOptions(screen.getByLabelText('Ponto de venda'), '4')

    expect(await screen.findByText(/Fechado agora/)).toBeInTheDocument()
  })
})

describe('MenuBrowser by day (US2.1)', () => {
  afterEach(() => vi.useRealTimers())

  // 2026-11-27 is a Friday: the next working day is Monday, 30.
  it('shows the menu of today and of the next working day', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date(2026, 10, 27, 10, 0) })
    mockApi({
      'GET /api/vendors': () => Response.json(vendors),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/products?date=2026-11-30': () =>
        Response.json([{ ...products[0], id: 22, name: 'Frango assado' }]),
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    render(<MenuBrowser />)
    expect(await screen.findByText('Francesinha')).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Dia'), '2026-11-30')

    expect(await screen.findByText('Frango assado')).toBeInTheDocument()
    expect(screen.queryByText('Francesinha')).not.toBeInTheDocument()
  })

  it('says when there is no menu for the day', async () => {
    mockApi({
      'GET /api/vendors': () => Response.json(vendors),
      'GET /api/vendors/2/products': () => Response.json([]),
    })

    render(<MenuBrowser />)

    expect(await screen.findByText('Sem ementa para este dia.')).toBeInTheDocument()
  })
})

describe('StaffPanel (US2.2)', () => {
  it('lets the staff set the ordering hours (SCRUM-33)', async () => {
    mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () => Response.json([]),
    })

    render(<StaffPanel token="t" />)

    expect(await screen.findByRole('group', { name: 'Horário de encomendas' })).toBeInTheDocument()
  })

  it('gives the hours form and the top dishes keys of their own', async () => {
    // Both reset when the point of sale changes; with the same key React cannot tell them apart.
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () => Response.json([]),
    })

    try {
      render(<StaffPanel token="t" />)
      await screen.findByRole('group', { name: 'Horário de encomendas' })

      const duplicateKeys = error.mock.calls.filter((args) => args.some((a) => String(a).includes('same key')))
      expect(duplicateKeys).toEqual([])
    } finally {
      error.mockRestore()
    }
  })

  it('marks a dish as sold out', async () => {
    const fetchMock = mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'PUT /api/vendors/2/products/20/sold-out': () => Response.json({ ...products[0], available: false }),
    })
    const user = userEvent.setup()

    render(<StaffPanel token="t" />)
    const toggle = await screen.findByRole('checkbox', { name: 'Francesinha esgotado' })
    expect(toggle).not.toBeChecked()
    await user.click(toggle)

    expect(await screen.findByRole('checkbox', { name: 'Francesinha esgotado' })).toBeChecked()
    const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')!
    expect(JSON.parse(String(put[1]!.body))).toEqual({ soldOut: true })
  })
})

describe('StaffPanel queue (US4.1, US4.2)', () => {
  const queued = {
    id: 101,
    status: 'PAID',
    lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 2 }],
    location: 'Edifício 4 — DETI, 4.2.15',
    deliverAt: '2026-11-24T13:05:00Z',
    createdAt: '2026-11-24T10:50:00Z',
    readyAt: null,
    courierId: null,
    soldOut: [],
  }

  it('shows the queue and marks an order ready', async () => {
    const fetchMock = mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () => Response.json([queued]),
      'POST /api/orders/101/ready': () => Response.json({ ...queued, status: 'READY' }),
    })
    const user = userEvent.setup()

    render(<StaffPanel token="t" />)
    const queue = await screen.findByRole('list', { name: 'Fila de pedidos' })
    expect(await within(queue).findByText(/2× Francesinha/)).toBeInTheDocument()
    await user.click(within(queue).getByRole('button', { name: 'Pronto #101' }))

    expect(await within(queue).findByText('Pronto')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/orders/101/ready', expect.objectContaining({ method: 'POST' }))
  })
})

describe('StaffPanel sold-out orders (US2.2)', () => {
  it('flags the paid orders that have the dish just marked as sold out', async () => {
    let soldOut: string[] = []
    mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () =>
        Response.json([
          {
            id: 101,
            status: 'PAID',
            lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 1 }],
            location: 'Edifício 4 — DETI, 4.2.15',
            deliverAt: '2026-11-24T13:05:00Z',
            createdAt: '2026-11-24T10:50:00Z',
            readyAt: null,
            courierId: null,
            soldOut,
          },
        ]),
      'PUT /api/vendors/2/products/20/sold-out': () => {
        soldOut = ['Francesinha']
        return Response.json({ ...products[0], available: false })
      },
    })
    const user = userEvent.setup()

    render(<StaffPanel token="t" />)
    const queue = await screen.findByRole('list', { name: 'Fila de pedidos' })
    await within(queue).findByText(/1× Francesinha/)
    expect(within(queue).queryByText(/Esgotado/)).not.toBeInTheDocument()
    await user.click(await screen.findByRole('checkbox', { name: 'Francesinha esgotado' }))

    expect(await within(queue).findByText('Esgotado: Francesinha')).toBeInTheDocument()
  })
})

describe('StaffPanel pickup (US4.3)', () => {
  const assigned = {
    id: 101,
    status: 'ASSIGNED',
    lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 1 }],
    location: 'Edifício 4 — DETI, 4.2.15',
    deliverAt: '2026-11-24T13:05:00Z',
    createdAt: '2026-11-24T10:50:00Z',
    readyAt: '2026-11-24T12:50:00Z',
    courierId: 6,
    soldOut: [],
  }

  it('reads the courier QR to hand over the bag', async () => {
    const fetchMock = mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () => Response.json([assigned]),
      'POST /api/orders/101/pickup': () => Response.json({ ...assigned, status: 'PICKED_UP' }),
    })
    const user = userEvent.setup()

    render(<StaffPanel token="t" />)
    await user.type(await screen.findByLabelText('QR do estafeta para #101'), 'pickup-token-abc')
    await user.click(screen.getByRole('button', { name: 'Entregar #101 ao estafeta' }))

    const post = await vi.waitFor(() => {
      const call = fetchMock.mock.calls.find(([url]) => url === '/api/orders/101/pickup')
      if (!call) throw new Error('not yet')
      return call
    })
    expect(JSON.parse(String(post[1]!.body))).toEqual({ token: 'pickup-token-abc' })
  })

  it('hands over the bag as soon as the camera reads the QR', async () => {
    const fetchMock = mockApi({
      'GET /api/vendors/mine': () => Response.json([vendors[0]]),
      'GET /api/vendors/2/products': () => Response.json(products),
      'GET /api/vendors/2/orders': () => Response.json([assigned]),
      'POST /api/orders/101/pickup': () => Response.json({ ...assigned, status: 'PICKED_UP' }),
    })
    const user = userEvent.setup()

    render(<StaffPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Ler com a câmara o QR de #101' }))
    await user.click(await screen.findByRole('button', { name: 'câmara' }))

    await vi.waitFor(() => expect(screen.queryByText(/#101/)).not.toBeInTheDocument())
    const post = fetchMock.mock.calls.find(([url]) => url === '/api/orders/101/pickup')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ token: 'pickup-token-abc' })
  })
})
