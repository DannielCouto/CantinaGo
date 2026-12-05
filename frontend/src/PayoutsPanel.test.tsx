import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import PayoutsPanel from './PayoutsPanel'

type Handler = (init?: RequestInit) => Response

const november = {
  id: 1,
  period: 'MONTH',
  start: '2026-11-01',
  end: '2026-11-30',
  generatedAt: '2026-12-01T09:00:00Z',
  generatedBy: 'Marta Ribeiro',
  total: 7,
  payouts: [
    { courierId: 6, courierName: 'Tiago Silva', deliveries: 2, fees: 4, tips: 0.5, total: 4.5 },
    { courierId: 9, courierName: 'Rita Lopes', deliveries: 1, fees: 1.5, tips: 1, total: 2.5 },
  ],
}

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(
    async (url: string, init?: RequestInit) =>
      routes[`${init?.method ?? 'GET'} ${url}`]?.(init) ?? new Response('not found', { status: 404 }),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true, toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-05T10:00:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('PayoutsPanel (US9.3)', () => {
  it('lists the payouts already generated, one row per courier', async () => {
    mockApi({ 'GET /api/payouts': () => Response.json([november]) })

    render(<PayoutsPanel token="t" />)

    const run = await screen.findByRole('table', { name: 'Pagamentos de novembro de 2026' })
    const tiago = within(run).getByRole('row', { name: /Tiago Silva/ })
    expect(tiago).toHaveTextContent('2')
    expect(tiago).toHaveTextContent('4,00 €')
    expect(tiago).toHaveTextContent('0,50 €')
    expect(tiago).toHaveTextContent('4,50 €')
    expect(screen.getByText(/Total: 7,00 €/)).toBeInTheDocument()
    expect(screen.getByText(/gerado por Marta Ribeiro/)).toBeInTheDocument()
  })

  it('suggests last month and generates it', async () => {
    let body: unknown
    mockApi({
      'GET /api/payouts': () => Response.json([]),
      'POST /api/payouts': (init) => {
        body = JSON.parse(String(init?.body))
        return Response.json(november, { status: 201 })
      },
    })
    const user = userEvent.setup()

    render(<PayoutsPanel token="t" />)
    expect(await screen.findByText('Ainda não foram gerados pagamentos.')).toBeInTheDocument()
    expect(screen.getByLabelText('Início')).toHaveValue('2026-11-01')
    await user.click(screen.getByRole('button', { name: 'Gerar pagamentos' }))

    expect(body).toEqual({ period: 'MONTH', start: '2026-11-01' })
    expect(await screen.findByRole('table', { name: 'Pagamentos de novembro de 2026' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Pagamentos de novembro de 2026 gerados.')
  })

  it('suggests last week for a weekly payout', async () => {
    let body: unknown
    mockApi({
      'GET /api/payouts': () => Response.json([]),
      'POST /api/payouts': (init) => {
        body = JSON.parse(String(init?.body))
        return Response.json({ ...november, period: 'WEEK', start: '2026-11-23', end: '2026-11-29', payouts: [], total: 0 }, { status: 201 })
      },
    })
    const user = userEvent.setup()

    render(<PayoutsPanel token="t" />)
    await screen.findByText('Ainda não foram gerados pagamentos.')
    await user.selectOptions(screen.getByLabelText('Período'), 'WEEK')
    expect(screen.getByLabelText('Início')).toHaveValue('2026-11-23')
    await user.click(screen.getByRole('button', { name: 'Gerar pagamentos' }))

    expect(body).toEqual({ period: 'WEEK', start: '2026-11-23' })
    expect(await screen.findByText('Nenhum estafeta fez entregas neste período.')).toBeInTheDocument()
  })

  it('shows why the server refused, without losing the list', async () => {
    mockApi({
      'GET /api/payouts': () => Response.json([november]),
      'POST /api/payouts': () =>
        Response.json({ status: 409, detail: 'The payouts for 2026-11-01 – 2026-11-30 were already generated' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<PayoutsPanel token="t" />)
    await screen.findByRole('table', { name: 'Pagamentos de novembro de 2026' })
    await user.click(screen.getByRole('button', { name: 'Gerar pagamentos' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Os pagamentos deste período já foram gerados.')
    expect(screen.getAllByRole('table')).toHaveLength(1)
  })

  it('refuses a start that is not a Monday or the 1st, in Portuguese, without asking the server (review fix)', async () => {
    const fetchMock = mockApi({ 'GET /api/payouts': () => Response.json([]) })
    const user = userEvent.setup()

    render(<PayoutsPanel token="t" />)
    await screen.findByText('Ainda não foram gerados pagamentos.')
    await user.selectOptions(screen.getByLabelText('Período'), 'WEEK')
    await user.clear(screen.getByLabelText('Início'))
    await user.type(screen.getByLabelText('Início'), '2026-11-24')
    await user.click(screen.getByRole('button', { name: 'Gerar pagamentos' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Uma semana começa à segunda-feira.')
    expect(fetchMock).not.toHaveBeenCalledWith('/api/payouts', expect.objectContaining({ method: 'POST' }))
  })

  it('says in Portuguese that a period still running cannot be paid (review fix)', async () => {
    mockApi({
      'GET /api/payouts': () => Response.json([]),
      'POST /api/payouts': () =>
        Response.json({ status: 400, detail: 'The period 2026-11-30 – 2026-12-06 is not over yet' }, { status: 400 }),
    })
    const user = userEvent.setup()

    render(<PayoutsPanel token="t" />)
    await screen.findByText('Ainda não foram gerados pagamentos.')
    await user.selectOptions(screen.getByLabelText('Período'), 'WEEK')
    await user.clear(screen.getByLabelText('Início'))
    await user.type(screen.getByLabelText('Início'), '2026-11-30')
    await user.click(screen.getByRole('button', { name: 'Gerar pagamentos' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Esse período ainda não acabou.')
  })
})
