import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import TipForm from './TipForm'

afterEach(() => vi.unstubAllGlobals())

describe('TipForm (SCRUM-58)', () => {
  it('sends a quick amount', async () => {
    const tipped = { id: 101, status: 'DELIVERED', tip: 1, total: 7 }
    const fetchMock = vi.fn(async () => Response.json(tipped))
    vi.stubGlobal('fetch', fetchMock)
    const onTipped = vi.fn()
    const user = userEvent.setup()

    render(<TipForm token="t" orderId={101} onTipped={onTipped} />)
    await user.click(screen.getByRole('button', { name: /^Dar 1,00\s€ de gorjeta$/ }))

    expect(onTipped).toHaveBeenCalledWith(expect.objectContaining({ tip: 1 }))
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/orders/101/tip')
    expect(JSON.parse(String(init.body))).toEqual({ amount: 1 })
  })

  it('sends another amount from 0,50 to 10,00 €', async () => {
    const fetchMock = vi.fn(async () => Response.json({ id: 101, tip: 1.13 }))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    render(<TipForm token="t" orderId={101} onTipped={vi.fn()} />)
    const other = screen.getByLabelText('Outro valor (€)')
    expect(other).toHaveAttribute('min', '0.5')
    expect(other).toHaveAttribute('max', '10')
    await user.type(other, '1.13')
    await user.click(screen.getByRole('button', { name: 'Dar gorjeta' }))

    const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(JSON.parse(String(init.body))).toEqual({ amount: 1.13 })
  })

  it('does not send another amount out of range', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    render(<TipForm token="t" orderId={101} onTipped={vi.fn()} />)
    await user.type(screen.getByLabelText('Outro valor (€)'), '10.01')

    expect(screen.getByRole('button', { name: 'Dar gorjeta' })).toBeDisabled()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('says why a tip was refused', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json({ detail: 'Payment declined: no funds' }, { status: 402 })))
    const user = userEvent.setup()

    render(<TipForm token="t" orderId={101} onTipped={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: /^Dar 0,50\s€ de gorjeta$/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Payment declined: no funds')
  })
})
