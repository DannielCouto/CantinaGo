import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AssistancePanel from './AssistancePanel'

const order = (over: Record<string, unknown> = {}) => ({
  id: 101,
  vendorName: 'Cantina do Crasto',
  status: 'PICKED_UP',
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

describe('AssistancePanel (SCRUM-62)', () => {
  it('shows whose order it is and what the courier reported', async () => {
    const incident = { kind: 'CUSTOMER_ABSENT', description: 'Ninguém abre', reportedAt: '2026-11-24T13:10:00Z' }
    mockApi({ 'GET /api/assistance/orders': () => Response.json([order({ incident }), order({ id: 102 })]) })

    render(<AssistancePanel token="t" />)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(card).toHaveTextContent('Rui Matos')
    expect(card).toHaveTextContent('rui@ua.test')
    expect(card).toHaveTextContent('Tiago Almeida')
    expect(card).toHaveTextContent('Cliente ausente: Ninguém abre')
    expect(screen.getByRole('region', { name: 'Pedido 102' })).not.toHaveTextContent('Cliente ausente')
  })

  it.each([
    ['Confirmar entrega', 'confirm', 'Pedido 101 entregue.'],
    ['Cancelar e reembolsar', 'cancel', 'Pedido 101 cancelado. O cliente é reembolsado.'],
  ])('%s needs a reason and takes the order off the list', async (button, action, done) => {
    const fetchMock = mockApi({
      'GET /api/assistance/orders': () => Response.json([order()]),
      [`POST /api/assistance/orders/101/${action}`]: () => Response.json(order()),
    })
    const user = userEvent.setup()

    render(<AssistancePanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(within(card).getByRole('button', { name: button })).toBeDisabled()
    await user.type(within(card).getByLabelText('Motivo'), 'Cliente ausente')
    await user.click(within(card).getByRole('button', { name: button }))

    expect(await screen.findByRole('status')).toHaveTextContent(done)
    expect(screen.queryByRole('region', { name: 'Pedido 101' })).not.toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ reason: 'Cliente ausente' })
  })

  it('cannot confirm an order that was not picked up', async () => {
    mockApi({ 'GET /api/assistance/orders': () => Response.json([order({ status: 'ASSIGNED' })]) })

    render(<AssistancePanel token="t" />)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(within(card).queryByRole('button', { name: 'Confirmar entrega' })).not.toBeInTheDocument()
    expect(within(card).getByRole('button', { name: 'Cancelar e reembolsar' })).toBeInTheDocument()
  })

  it('says why an order could not be closed and keeps it', async () => {
    mockApi({
      'GET /api/assistance/orders': () => Response.json([order()]),
      'POST /api/assistance/orders/101/cancel': () =>
        Response.json({ status: 409, detail: 'Order 101 is DELIVERED' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<AssistancePanel token="t" />)
    await user.type(await screen.findByLabelText('Motivo'), 'x')
    await user.click(screen.getByRole('button', { name: 'Cancelar e reembolsar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Order 101 is DELIVERED')
    expect(screen.getByRole('region', { name: 'Pedido 101' })).toBeInTheDocument()
  })

  it('keeps itself up to date', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let list: unknown[] = []
      mockApi({ 'GET /api/assistance/orders': () => Response.json(list) })

      render(<AssistancePanel token="t" />)
      expect(await screen.findByText('Sem pedidos nas mãos de estafetas.')).toBeInTheDocument()
      list = [order()]
      await act(() => vi.advanceTimersByTimeAsync(5000))

      expect(await screen.findByRole('region', { name: 'Pedido 101' })).toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })
})
