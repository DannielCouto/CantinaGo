import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ProblemsPanel from './ProblemsPanel'

const pending = (over: Record<string, unknown> = {}) => ({
  id: 9,
  orderId: 101,
  vendorName: 'Cantina do Crasto',
  customerName: 'Inês Carvalho',
  customerEmail: 'ines@ua.test',
  deliveredAt: '2026-11-24T13:05:00Z',
  description: 'Faltou a sopa',
  lines: [{ productId: 21, productName: 'Sopa do dia', quantity: 1, amount: 0.8 }],
  refundAmount: 0.8,
  hasPhoto: false,
  reportedAt: '2026-11-24T14:00:00Z',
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

beforeEach(() => {
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:photo-9'), revokeObjectURL: vi.fn() }))
})

afterEach(() => vi.unstubAllGlobals())

describe('ProblemsPanel (SCRUM-61)', () => {
  it('shows whose order it is, the dishes and the amount', async () => {
    mockApi({ 'GET /api/assistance/problems': () => Response.json([pending()]) })

    render(<ProblemsPanel token="t" />)

    const card = await screen.findByRole('region', { name: 'Problema do pedido 101' })
    expect(card).toHaveTextContent('Inês Carvalho (ines@ua.test)')
    expect(card).toHaveTextContent('Faltou a sopa')
    expect(card).toHaveTextContent('1× Sopa do dia')
    expect(within(card).getByRole('button', { name: /^Aprovar reembolso de 0,80\s€$/ })).toBeInTheDocument()
  })

  it('shows the photo, loaded with the session', async () => {
    const fetchMock = mockApi({
      'GET /api/assistance/problems': () => Response.json([pending({ hasPhoto: true })]),
      'GET /api/problems/9/photo': () => new Response('png', { headers: { 'Content-Type': 'image/png' } }),
    })

    render(<ProblemsPanel token="t" />)

    const img = await screen.findByRole('img', { name: 'Fotografia do problema do pedido 101' })
    expect(img).toHaveAttribute('src', 'blob:photo-9')
    const call = fetchMock.mock.calls.find(([url]) => url === '/api/problems/9/photo')!
    expect(new Headers(call[1]!.headers).get('Authorization')).toBe('Bearer t')
  })

  it('approves and takes the report off the list', async () => {
    mockApi({
      'GET /api/assistance/problems': () => Response.json([pending()]),
      'POST /api/assistance/problems/9/approve': () => Response.json({ ...pending(), status: 'APPROVED' }),
    })
    const user = userEvent.setup()

    render(<ProblemsPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: /^Aprovar reembolso de 0,80\s€$/ }))

    expect(await screen.findByRole('status')).toHaveTextContent('Reembolso de 0,80 € aprovado para o pedido 101.')
    expect(screen.queryByRole('region', { name: 'Problema do pedido 101' })).not.toBeInTheDocument()
  })

  it('rejects only with a reason', async () => {
    const fetchMock = mockApi({
      'GET /api/assistance/problems': () => Response.json([pending()]),
      'POST /api/assistance/problems/9/reject': () => Response.json({ ...pending(), status: 'REJECTED' }),
    })
    const user = userEvent.setup()

    render(<ProblemsPanel token="t" />)
    const card = await screen.findByRole('region', { name: 'Problema do pedido 101' })
    expect(within(card).getByRole('button', { name: 'Recusar' })).toBeDisabled()
    await user.type(within(card).getByLabelText('Motivo da recusa'), 'A sopa foi entregue')
    await user.click(within(card).getByRole('button', { name: 'Recusar' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Pedido 101: reembolso recusado.')
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ reason: 'A sopa foi entregue' })
  })

  it('says when there is nothing to decide', async () => {
    mockApi({ 'GET /api/assistance/problems': () => Response.json([]) })

    render(<ProblemsPanel token="t" />)

    expect(await screen.findByText('Sem problemas por decidir.')).toBeInTheDocument()
  })
})
