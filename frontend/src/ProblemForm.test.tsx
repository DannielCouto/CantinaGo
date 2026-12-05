import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ProblemForm from './ProblemForm'

const order = {
  id: 101,
  lines: [
    { productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 2 },
    { productId: 21, productName: 'Sopa do dia', unitPrice: 0.8, quantity: 1 },
  ],
}
const created = {
  id: 9,
  orderId: 101,
  status: 'PENDING',
  description: 'Faltou a sopa',
  lines: [{ productId: 21, productName: 'Sopa do dia', quantity: 1, amount: 0.8 }],
  refundAmount: 0.8,
  hasPhoto: true,
  reportedAt: '2026-11-24T14:00:00Z',
  rejectionReason: null,
}

afterEach(() => vi.unstubAllGlobals())

describe('ProblemForm (SCRUM-61)', () => {
  it('sends the dishes, what happened and the photo', async () => {
    const fetchMock = vi.fn(async () => Response.json(created, { status: 201 }))
    vi.stubGlobal('fetch', fetchMock)
    const onReported = vi.fn()
    const user = userEvent.setup()

    render(<ProblemForm token="t" order={order} onReported={onReported} />)
    await user.click(screen.getByRole('button', { name: 'Reportar problema com o pedido 101' }))
    await user.click(screen.getByRole('checkbox', { name: 'Sopa do dia' }))
    expect(screen.getByText('Pedes 0,80 € de reembolso.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('O que aconteceu?'), 'Faltou a sopa')
    const photo = new File(['png'], 'saco.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText('Fotografia (opcional)'), photo)
    await user.click(screen.getByRole('button', { name: 'Pedir reembolso' }))

    expect(onReported).toHaveBeenCalledWith(expect.objectContaining({ id: 9, status: 'PENDING' }))
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/orders/101/problem')
    expect(new Headers(init.headers).get('Content-Type')).toBeNull()
    const body = init.body as FormData
    expect(JSON.parse(await (body.get('report') as Blob).text())).toEqual({
      description: 'Faltou a sopa',
      items: [{ productId: 21, quantity: 1 }],
    })
    expect((body.get('photo') as File).name).toBe('saco.png')
  })

  it('asks how many when more than one was ordered', async () => {
    const user = userEvent.setup()

    render(<ProblemForm token="t" order={order} onReported={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Reportar problema com o pedido 101' }))
    await user.click(screen.getByRole('checkbox', { name: 'Francesinha' }))
    await user.selectOptions(screen.getByLabelText('Quantas Francesinha?'), '2')

    expect(screen.getByText('Pedes 9,00 € de reembolso.')).toBeInTheDocument()
  })

  it('needs at least one dish', async () => {
    const user = userEvent.setup()

    render(<ProblemForm token="t" order={order} onReported={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Reportar problema com o pedido 101' }))
    await user.type(screen.getByLabelText('O que aconteceu?'), 'Veio frio')

    expect(screen.getByRole('button', { name: 'Pedir reembolso' })).toBeDisabled()
  })

  it('refuses a photo over 5 MB before sending it', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    render(<ProblemForm token="t" order={order} onReported={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Reportar problema com o pedido 101' }))
    await user.click(screen.getByRole('checkbox', { name: 'Sopa do dia' }))
    await user.type(screen.getByLabelText('O que aconteceu?'), 'Faltou')
    const big = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'grande.jpg', { type: 'image/jpeg' })
    await user.upload(screen.getByLabelText('Fotografia (opcional)'), big)
    await user.click(screen.getByRole('button', { name: 'Pedir reembolso' }))

    expect(screen.getByRole('alert')).toHaveTextContent('A fotografia tem de ter até 5 MB.')
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
