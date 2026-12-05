import { render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import EarningsPanel from './EarningsPanel'

const earnings = { deliveries: [], today: 4, thisMonth: 5.5, total: 7 }

type Handler = () => Response

function mockApi(routes: Record<string, Handler>) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => routes[`GET ${url}`]?.() ?? new Response('not found', { status: 404 })),
  )
}

const base: Record<string, Handler> = { 'GET /api/earnings': () => Response.json(earnings) }

afterEach(() => vi.unstubAllGlobals())

describe('EarningsPanel (US9.1)', () => {
  it('shows the earnings of today and this month', async () => {
    mockApi(base)

    render(<EarningsPanel token="t" />)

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

    render(<EarningsPanel token="t" />)

    const list = await screen.findByRole('list', { name: 'Ganhos por entrega' })
    const [first, second] = within(list).getAllByRole('listitem')
    expect(first).toHaveTextContent('#101 · Cantina do Crasto')
    expect(first).toHaveTextContent('2,00 €')
    expect(first).toHaveTextContent('gorjeta 0,50 €')
    expect(second).toHaveTextContent('#98 · Bar da Biblioteca')
    expect(second).toHaveTextContent('2,50 €')
    expect(second).not.toHaveTextContent('gorjeta')
  })

  it('says so when there are no deliveries yet', async () => {
    mockApi(base)

    render(<EarningsPanel token="t" />)

    expect(await screen.findByText('Ainda não fizeste entregas.')).toBeInTheDocument()
  })

  it('shows how customers rated the deliveries (SCRUM-60)', async () => {
    mockApi({
      ...base,
      'GET /api/earnings': () =>
        Response.json({
          ...earnings,
          averageRating: 4.5,
          ratings: 2,
          deliveries: [
            { orderId: 101, vendorName: 'Cantina do Crasto', deliveredAt: '2026-11-24T13:05:00Z', fee: 1.5, tip: 0, earning: 1.5, stars: 5 },
            { orderId: 98, vendorName: 'Bar da Biblioteca', deliveredAt: '2026-11-23T12:10:00Z', fee: 2.5, tip: 0, earning: 2.5, stars: null },
          ],
        }),
    })

    render(<EarningsPanel token="t" />)

    expect(await screen.findByRole('list', { name: 'Ganhos' })).toHaveTextContent('Avaliação média4,5 ★ (2)')
    const rows = within(screen.getByRole('list', { name: 'Ganhos por entrega' })).getAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('5 ★')
    expect(rows[1]).not.toHaveTextContent('★')
  })

  it('shows no average before any rating (SCRUM-60)', async () => {
    mockApi({ ...base, 'GET /api/earnings': () => Response.json({ ...earnings, averageRating: null, ratings: 0 }) })

    render(<EarningsPanel token="t" />)

    expect(await screen.findByRole('list', { name: 'Ganhos' })).toHaveTextContent('Avaliação médiasem avaliações')
  })

  it('lists the payouts generated for the courier (US9.3)', async () => {
    mockApi({
      ...base,
      'GET /api/payouts/me': () =>
        Response.json([
          { id: 11, period: 'MONTH', start: '2026-11-01', end: '2026-11-30', generatedAt: '2026-12-01T09:00:00Z', deliveries: 2, fees: 4, tips: 0.5, total: 4.5 },
          { id: 7, period: 'WEEK', start: '2026-10-19', end: '2026-10-25', generatedAt: '2026-10-26T09:00:00Z', deliveries: 1, fees: 1.5, tips: 0, total: 1.5 },
        ]),
    })

    render(<EarningsPanel token="t" />)

    const list = await screen.findByRole('list', { name: 'Pagamentos' })
    const [month, week] = within(list).getAllByRole('listitem')
    expect(month).toHaveTextContent('novembro de 2026')
    expect(month).toHaveTextContent('2 entregas · gorjetas 0,50 €')
    expect(month).toHaveTextContent('4,50 €')
    expect(week).toHaveTextContent('semana de 19/10 a 25/10')
    expect(week).toHaveTextContent('1 entrega')
  })

  it('says when no payout was generated yet (US9.3)', async () => {
    mockApi({ ...base, 'GET /api/payouts/me': () => Response.json([]) })

    render(<EarningsPanel token="t" />)

    expect(await screen.findByText('Ainda não foram gerados pagamentos.')).toBeInTheDocument()
  })
})
