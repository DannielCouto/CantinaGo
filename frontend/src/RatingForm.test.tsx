import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import RatingForm from './RatingForm'

afterEach(() => vi.unstubAllGlobals())

describe('RatingForm (SCRUM-60)', () => {
  it('sends the stars and the comment', async () => {
    const rated = { id: 101, status: 'DELIVERED', rating: { stars: 4, comment: 'Chegou quente', ratedAt: '2026-11-24T14:00:00Z' } }
    const fetchMock = vi.fn(async () => Response.json(rated))
    vi.stubGlobal('fetch', fetchMock)
    const onRated = vi.fn()
    const user = userEvent.setup()

    render(<RatingForm token="t" orderId={101} onRated={onRated} />)
    expect(screen.getByRole('button', { name: 'Avaliar' })).toBeDisabled()
    await user.click(screen.getByRole('radio', { name: '4 estrelas' }))
    await user.type(screen.getByLabelText('Comentário (opcional)'), 'Chegou quente')
    await user.click(screen.getByRole('button', { name: 'Avaliar' }))

    expect(onRated).toHaveBeenCalledWith(expect.objectContaining({ rating: expect.objectContaining({ stars: 4 }) }))
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/orders/101/rating')
    expect(JSON.parse(String(init.body))).toEqual({ stars: 4, comment: 'Chegou quente' })
  })

  it('says why a rating was refused', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json({ detail: 'Order 101 was already rated' }, { status: 409 })))
    const user = userEvent.setup()

    render(<RatingForm token="t" orderId={101} onRated={vi.fn()} />)
    await user.click(screen.getByRole('radio', { name: '5 estrelas' }))
    await user.click(screen.getByRole('button', { name: 'Avaliar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Order 101 was already rated')
  })
})
