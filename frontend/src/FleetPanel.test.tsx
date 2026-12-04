import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import FleetPanel from './FleetPanel'

const bike = (over: Record<string, unknown> = {}) => ({
  code: 'EB-01',
  type: 'NORMAL',
  status: 'AVAILABLE',
  battery: 92,
  latitude: 40.633,
  longitude: -8.659,
  locked: true,
  stationId: 1,
  stationName: 'DETI (edifício 4)',
  lastTelemetryAt: '2026-11-24T12:00:00Z',
  maintenancePending: false,
  ...over,
})
const stations = [
  { id: 1, name: 'DETI (edifício 4)', latitude: 40.63, longitude: -8.66, capacity: 10 },
  { id: 3, name: 'Cantina do Crasto', latitude: 40.62, longitude: -8.66, capacity: 8 },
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

const base: Record<string, Handler> = {
  'GET /api/stations': () => Response.json(stations),
  'GET /api/ebikes': () =>
    Response.json([
      bike(),
      bike({ code: 'EB-05', status: 'MAINTENANCE', battery: 55 }),
      bike({ code: 'EB-12', status: 'IN_USE', stationId: null, stationName: null, battery: 15 }),
    ]),
}

afterEach(() => vi.unstubAllGlobals())

describe('FleetPanel (US7.3, US7.7, US7.8)', () => {
  it('shows counts by state and each bike with battery and station', async () => {
    mockApi(base)

    render(<FleetPanel token="t" canManage={false} />)

    const counts = await screen.findByRole('list', { name: 'E-bikes por estado' })
    expect(within(counts).getByText('Disponíveis').parentElement).toHaveTextContent('1')
    expect(within(counts).getByText('Em manutenção').parentElement).toHaveTextContent('1')
    const row = screen.getByRole('row', { name: /EB-05/ })
    expect(row).toHaveTextContent('Manutenção')
    expect(row).toHaveTextContent('55 %')
    expect(row).toHaveTextContent('DETI (edifício 4)')
    expect(screen.getByRole('row', { name: /EB-12/ })).toHaveTextContent('em circulação')
    expect(screen.queryByRole('button', { name: /Retirar/ })).not.toBeInTheDocument()
  })

  it('shows where each bike is, with a link to the map', async () => {
    mockApi({
      ...base,
      'GET /api/ebikes': () =>
        Response.json([bike(), bike({ code: 'EB-31', latitude: null, longitude: null, lastTelemetryAt: null })]),
    })

    render(<FleetPanel token="t" canManage={false} />)

    const row = await screen.findByRole('row', { name: /EB-01/ })
    const link = within(row).getByRole('link', { name: 'Ver EB-01 no mapa' })
    expect(link).toHaveTextContent('40.63300, -8.65900')
    expect(link).toHaveAttribute('href', expect.stringContaining('mlat=40.633&mlon=-8.659'))
    const unknown = screen.getByRole('row', { name: /EB-31/ })
    expect(unknown).toHaveTextContent('sem posição')
    expect(within(unknown).queryByRole('link')).not.toBeInTheDocument()
  })

  it('keeps the fleet up to date without reloading the page', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let latitude = 40.633
      mockApi({ ...base, 'GET /api/ebikes': () => Response.json([bike({ latitude })]) })

      render(<FleetPanel token="t" canManage={false} />)
      expect(await screen.findByText(/40\.63300/)).toBeInTheDocument()
      latitude = 40.64
      await vi.advanceTimersByTimeAsync(5000)

      expect(await screen.findByText(/40\.64000/)).toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })

  it('filters by station', async () => {
    mockApi(base)
    const user = userEvent.setup()

    render(<FleetPanel token="t" canManage={false} />)
    await screen.findByRole('row', { name: /EB-05/ })
    await user.selectOptions(screen.getByLabelText('Filtrar por estação'), '3')

    expect(screen.queryByRole('row', { name: /EB-05/ })).not.toBeInTheDocument()
  })

  it('lets the operator deactivate a bike', async () => {
    const fetchMock = mockApi({
      ...base,
      'POST /api/ebikes/EB-01/deactivate': () => Response.json(bike({ status: 'MAINTENANCE' })),
    })
    const user = userEvent.setup()

    render(<FleetPanel token="t" canManage />)
    await user.click(await screen.findByRole('button', { name: 'Desativar EB-01' }))

    expect(await screen.findByRole('button', { name: 'Ativar EB-01' })).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/ebikes/EB-01/deactivate', expect.objectContaining({ method: 'POST' }))
  })

  it('registers a new e-bike', async () => {
    const fetchMock = mockApi({
      ...base,
      'POST /api/ebikes': () => Response.json(bike({ code: 'EB-31', type: 'CARGO', battery: 100 }), { status: 201 }),
    })
    const user = userEvent.setup()

    render(<FleetPanel token="t" canManage />)
    await user.type(await screen.findByLabelText('Código'), 'EB-31')
    await user.selectOptions(screen.getByLabelText('Tipo de e-bike'), 'CARGO')
    await user.selectOptions(screen.getByLabelText('Estação inicial'), '1')
    await user.click(screen.getByRole('button', { name: 'Registar e-bike' }))

    expect(await screen.findByRole('row', { name: /EB-31/ })).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([url, init]) => url === '/api/ebikes' && init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ code: 'EB-31', type: 'CARGO', stationId: 1 })
  })

  it('shows why a bike in use cannot be retired', async () => {
    mockApi({
      ...base,
      'POST /api/ebikes/EB-12/retire': () =>
        Response.json({ status: 409, detail: 'E-bike EB-12 cannot be retired while IN_USE' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<FleetPanel token="t" canManage />)
    await user.click(await screen.findByRole('button', { name: 'Retirar EB-12' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('cannot be retired while IN_USE')
  })
})
