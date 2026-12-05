import { fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import KpiPanel from './KpiPanel'
import { lisbonMonth } from './time'

const kpis = {
  month: '2026-12',
  from: '2026-12-01T00:00:00Z',
  to: '2026-12-20T18:00:00Z',
  service: { deliveries: 2, averageDeliveryMinutes: 15, ordersCreated: 4, cancelled: 1, cancellationRate: 0.25 },
  fleet: {
    ebikes: 20,
    availableNow: 17,
    availabilityNow: 0.85,
    utilisation: 0.1234,
    rentals: 61,
    rentalsPerDay: [
      { date: '2026-12-01', count: 0 },
      { date: '2026-12-02', count: 4 },
    ],
    ticketsClosed: 9,
    ticketsWithinSla: 8,
    slaCompliance: 8 / 9,
    averageRepairMinutes: 190,
    maxRepairMinutes: 300,
    lateTickets: [
      {
        id: 7,
        ebikeCode: 'EB-12',
        severity: 'CRITICAL',
        openedAt: '2026-12-02T10:00:00Z',
        slaDeadline: '2026-12-02T14:00:00Z',
        closedAt: '2026-12-02T15:00:00Z',
      },
    ],
  },
}

function currentMonth() {
  return lisbonMonth(new Date())
}

/** A fetch whose KPI responses the test resolves by month, in any order. */
function deferredApi() {
  const pending = new Map<string, (body: unknown) => void>()
  vi.stubGlobal(
    'fetch',
    vi.fn(
      (url: string) =>
        new Promise<Response>((resolve) => {
          const month = new URL(url, 'http://x').searchParams.get('month') as string
          pending.set(month, (body) => resolve(Response.json(body)))
        }),
    ),
  )
  return async (month: string, body: unknown) => {
    await vi.waitFor(() => expect(pending.has(month)).toBe(true))
    pending.get(month)?.(body)
  }
}

function withDeliveries(deliveries: number) {
  return { ...kpis, service: { ...kpis.service, deliveries } }
}

function mockApi(body: unknown = kpis, status = 200) {
  const fetchMock = vi.fn(async (url: string) =>
    url.startsWith('/api/kpis') ? Response.json(body, { status }) : new Response('not found', { status: 404 }),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function card(label: string) {
  return screen.getByText(label).closest('li') as HTMLElement
}

afterEach(() => vi.unstubAllGlobals())

describe('KpiPanel (US11.1, US11.3)', () => {
  it('shows the service and fleet KPIs for the current month', async () => {
    const fetchMock = mockApi()

    render(<KpiPanel token="t" />)

    expect(await screen.findByText('Entregas')).toBeInTheDocument()
    expect(fetchMock.mock.calls[0][0]).toBe(`/api/kpis?month=${currentMonth()}`)
    expect(screen.getByLabelText('Mês')).toHaveValue(currentMonth())
    expect(card('Entregas')).toHaveTextContent('2')
    expect(card('Tempo médio de entrega')).toHaveTextContent('15 min')
    expect(card('Taxa de cancelamento')).toHaveTextContent('25 %')
    expect(card('Utilização da frota')).toHaveTextContent('12 %')
    expect(card('Disponibilidade agora')).toHaveTextContent('17 de 20 (85 %)')
    expect(card('Usos no mês')).toHaveTextContent('61')
    expect(card('Tempo médio de reparação')).toHaveTextContent('3 h 10 min')
    expect(card('Cumprimento do SLA')).toHaveTextContent('8 de 9 (89 %)')
    const days = within(screen.getByRole('list', { name: 'Usos por dia' })).getAllByRole('listitem')
    expect(days.map((d) => d.textContent)).toEqual(['1 dez: 0', '2 dez: 4'])
  })

  it('shows a dash when a rate has no data', async () => {
    mockApi({
      ...kpis,
      service: { deliveries: 0, averageDeliveryMinutes: null, ordersCreated: 0, cancelled: 0, cancellationRate: null },
      fleet: { ...kpis.fleet, ticketsClosed: 0, ticketsWithinSla: 0, slaCompliance: null, averageRepairMinutes: null, lateTickets: [] },
    })

    render(<KpiPanel token="t" />)

    expect(await screen.findByText('Taxa de cancelamento')).toBeInTheDocument()
    expect(card('Taxa de cancelamento')).toHaveTextContent('—')
    expect(card('Tempo médio de entrega')).toHaveTextContent('—')
    expect(card('Cumprimento do SLA')).toHaveTextContent('—')
    expect(card('Tempo médio de reparação')).toHaveTextContent('—')
    expect(screen.getByText('Todos os tickets cumpriram o SLA.')).toBeInTheDocument()
  })

  it('lists the tickets that missed the SLA, critical in Portuguese', async () => {
    mockApi()

    render(<KpiPanel token="t" />)

    const table = await screen.findByRole('table', { name: 'Tickets fora do SLA' })
    const row = within(table).getByRole('row', { name: /EB-12/ })
    expect(row).toHaveTextContent('Crítico')
  })

  it('loads another month when the manager picks it', async () => {
    const fetchMock = mockApi()

    render(<KpiPanel token="t" />)
    await screen.findByText('Entregas')
    fireEvent.change(screen.getByLabelText('Mês'), { target: { value: '2026-11' } })

    await vi.waitFor(() => expect(fetchMock).toHaveBeenLastCalledWith('/api/kpis?month=2026-11', expect.anything()))
  })

  it("hides the previous month's figures while another month loads", async () => {
    const respond = deferredApi()

    render(<KpiPanel token="t" />)
    await respond(currentMonth(), withDeliveries(2))
    expect(await screen.findByText('Entregas')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Mês'), { target: { value: '2026-11' } })

    expect(screen.queryByText('Entregas')).not.toBeInTheDocument()
    expect(screen.getByText('A carregar…')).toBeInTheDocument()
    await respond('2026-11', withDeliveries(5))
    await vi.waitFor(() => expect(card('Entregas')).toHaveTextContent('5'))
  })

  it('ignores a late response for a month the manager already left', async () => {
    const respond = deferredApi()

    render(<KpiPanel token="t" />)
    fireEvent.change(screen.getByLabelText('Mês'), { target: { value: '2026-11' } })
    await respond('2026-11', withDeliveries(5))
    await vi.waitFor(() => expect(card('Entregas')).toHaveTextContent('5'))
    await respond(currentMonth(), withDeliveries(2))
    // Let the late response settle: fetch, json() and then() take several microtasks.
    await new Promise((resolve) => setTimeout(resolve, 0))

    expect(card('Entregas')).toHaveTextContent('5')
  })

  it('shows an error when the KPIs cannot be loaded', async () => {
    mockApi({ detail: 'boom' }, 500)

    render(<KpiPanel token="t" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os indicadores.')
  })
})
