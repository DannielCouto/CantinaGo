import { act, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import TechnicalMetricsPanel from './TechnicalMetricsPanel'

const endpoint = (over: object) => ({
  method: 'GET',
  path: '/api/vendors',
  requests: 300,
  serverErrors: 0,
  errorRate: 0,
  p95Ms: 100,
  meanMs: 15,
  maxMs: 120,
  sloMs: null,
  withinSlo: null,
  ...over,
})

const metrics = {
  since: '2026-12-05T09:00:00Z',
  at: '2026-12-05T11:30:00Z',
  api: {
    requests: 1520,
    serverErrors: 3,
    errorRate: 0.00197,
    clientErrors: 41,
    p95Ms: 250,
    meanMs: 38.2,
    maxMs: 1210,
    endpoints: [
      endpoint({ method: 'POST', path: '/api/orders', requests: 120, p95Ms: 600, meanMs: 180.4, sloMs: 800, withinSlo: 0.983 }),
      endpoint({}),
    ],
  },
  telemetry: { readings: 5400, p95Ms: 100, meanMs: 21, maxMs: 2300, sloMs: 5000, withinSlo: 1, lastReadingAt: '2026-12-05T11:29:58Z' },
}

function mockApi(body: unknown = metrics, status = 200) {
  const fetchMock = vi.fn(async (url: string) =>
    url === '/api/kpis/technical' ? Response.json(body, { status }) : new Response('not found', { status: 404 }),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function card(label: string) {
  return screen.getByText(label).closest('li') as HTMLElement
}

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('TechnicalMetricsPanel (US11.4)', () => {
  it('shows the API and telemetry cards', async () => {
    mockApi()

    render(<TechnicalMetricsPanel token="t" />)

    expect(await screen.findByText('Pedidos à API')).toBeInTheDocument()
    expect(card('Pedidos à API')).toHaveTextContent('1520')
    expect(card('Latência p95')).toHaveTextContent('≤ 250 ms')
    expect(card('Taxa de erros')).toHaveTextContent('0,2 %')
    expect(card('Erros 4xx')).toHaveTextContent('41')
    expect(card('Atraso da telemetria p95')).toHaveTextContent('≤ 100 ms')
    expect(card('Leituras dentro do SLO')).toHaveTextContent('100 %')
    expect(screen.getByText(/desde 05\/12, 09:00/)).toBeInTheDocument()
  })

  it('lists the routes with their SLO', async () => {
    mockApi()

    render(<TechnicalMetricsPanel token="t" />)

    const table = await screen.findByRole('table', { name: 'Rotas da API' })
    const orders = within(table).getByRole('row', { name: /POST \/api\/orders/ })
    expect(orders).toHaveTextContent('≤ 600 ms')
    expect(orders).toHaveTextContent('≤ 800 ms: 98 %')
    const vendors = within(table).getByRole('row', { name: /GET \/api\/vendors/ })
    expect(within(vendors).getAllByRole('cell').at(-1)).toHaveTextContent('—')
  })

  it('shows a dash without data', async () => {
    mockApi({
      ...metrics,
      api: { ...metrics.api, requests: 0, errorRate: null, p95Ms: null, meanMs: null, maxMs: null },
      telemetry: { ...metrics.telemetry, readings: 0, p95Ms: null, meanMs: null, maxMs: null, withinSlo: null, lastReadingAt: null },
    })

    render(<TechnicalMetricsPanel token="t" />)

    expect(await screen.findByText('Latência p95')).toBeInTheDocument()
    expect(card('Latência p95')).toHaveTextContent('—')
    expect(card('Taxa de erros')).toHaveTextContent('—')
    expect(card('Atraso da telemetria p95')).toHaveTextContent('—')
    expect(card('Leituras dentro do SLO')).toHaveTextContent('—')
  })

  it('refreshes every 10 seconds', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const fetchMock = mockApi()

    render(<TechnicalMetricsPanel token="t" />)
    await screen.findByText('Pedidos à API')
    expect(fetchMock).toHaveBeenCalledTimes(1)
    await act(() => vi.advanceTimersByTimeAsync(10_000))

    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('shows an error when the metrics cannot be loaded', async () => {
    mockApi({ detail: 'boom' }, 500)

    render(<TechnicalMetricsPanel token="t" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as métricas técnicas.')
  })
})
