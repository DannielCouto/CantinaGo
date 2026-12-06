import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import RebalancePanel from './RebalancePanel'

const bike = (code: string, stationId: number | null, status = 'AVAILABLE') => ({
  code,
  type: 'NORMAL',
  status,
  battery: 80,
  latitude: null,
  longitude: null,
  locked: true,
  stationId,
  stationName: stationId === 1 ? 'Biblioteca' : stationId === 2 ? 'Reitoria' : null,
  lastTelemetryAt: null,
  maintenancePending: false,
})

const stations = [
  { id: 1, name: 'Biblioteca', latitude: 40.631, longitude: -8.659, capacity: 10 },
  { id: 2, name: 'Reitoria', latitude: 40.631, longitude: -8.657, capacity: 2 },
]
const fleet = [bike('EB-01', 1), bike('EB-02', 2), bike('EB-03', 2, 'MAINTENANCE'), bike('EB-04', null, 'IN_USE')]
const moved = { ebikeCode: 'EB-01', from: 'Biblioteca', to: 'Reitoria', movedAt: '2026-12-06T10:00:00Z' }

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
  'GET /api/ebikes': () => Response.json(fleet),
  'GET /api/stations': () => Response.json(stations),
  'GET /api/ebikes/moves': () => Response.json([moved]),
}

afterEach(() => vi.unstubAllGlobals())

describe('RebalancePanel (SCRUM-1130)', () => {
  it('lists the latest moves', async () => {
    mockApi(base)

    render(<RebalancePanel token="t" canMove={false} />)

    const log = await screen.findByRole('list', { name: 'Últimas redistribuições' })
    expect(within(log).getByText(/EB-01: Biblioteca → Reitoria/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Registar redistribuição' })).not.toBeInTheDocument()
  })

  it('offers only docked bikes, and stations with free docks other than its own', async () => {
    mockApi(base)
    const user = userEvent.setup()

    render(<RebalancePanel token="t" canMove />)
    const bikeSelect = await screen.findByLabelText('E-bike')
    await screen.findByRole('option', { name: 'EB-01 · Biblioteca' })

    expect(within(bikeSelect).queryByRole('option', { name: /EB-04/ })).not.toBeInTheDocument()
    expect(within(bikeSelect).getByRole('option', { name: 'EB-03 · Reitoria' })).toBeInTheDocument()

    await user.selectOptions(bikeSelect, 'EB-02')
    const to = screen.getByLabelText('Para a estação')
    expect(within(to).queryByRole('option', { name: /Reitoria/ })).not.toBeInTheDocument()
    expect(within(to).getByRole('option', { name: 'Biblioteca (9 lugares livres)' })).toBeInTheDocument()

    // BR3: Reitoria has 2 of 2 docks taken.
    await user.selectOptions(bikeSelect, 'EB-01')
    expect(within(to).getByRole('option', { name: 'Reitoria (cheia)' })).toBeDisabled()
  })

  it('records a move and shows it on top', async () => {
    const fetchMock = mockApi({
      ...base,
      'GET /api/stations': () => Response.json([...stations, { id: 3, name: 'Crasto', latitude: 0, longitude: 0, capacity: 8 }]),
      'POST /api/ebikes/EB-01/moves': () =>
        Response.json({ ...moved, to: 'Crasto', movedAt: '2026-12-06T11:00:00Z' }, { status: 201 }),
    })
    const user = userEvent.setup()

    render(<RebalancePanel token="t" canMove />)
    await screen.findByRole('option', { name: 'EB-01 · Biblioteca' })
    await user.selectOptions(screen.getByLabelText('E-bike'), 'EB-01')
    await user.selectOptions(screen.getByLabelText('Para a estação'), '3')
    await user.click(screen.getByRole('button', { name: 'Registar redistribuição' }))

    const call = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST') as unknown as [string, RequestInit]
    expect(JSON.parse(String(call[1].body))).toEqual({ toStationId: 3 })
    const log = screen.getByRole('list', { name: 'Últimas redistribuições' })
    expect(within(log).getAllByRole('listitem')[0]).toHaveTextContent('EB-01: Biblioteca → Crasto')
    expect(screen.getByRole('status')).toHaveTextContent('EB-01 levada para Crasto.')
  })

  it('says why a move was refused', async () => {
    const reitoriaWithRoom = stations.map((s) => (s.id === 2 ? { ...s, capacity: 10 } : s))
    mockApi({
      ...base,
      'GET /api/stations': () => Response.json(reitoriaWithRoom),
      'POST /api/ebikes/EB-01/moves': () => Response.json({ detail: 'Station Reitoria is full' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<RebalancePanel token="t" canMove />)
    await screen.findByRole('option', { name: 'EB-01 · Biblioteca' })
    await user.selectOptions(screen.getByLabelText('E-bike'), 'EB-01')
    await user.selectOptions(screen.getByLabelText('Para a estação'), '2')
    await user.click(screen.getByRole('button', { name: 'Registar redistribuição' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Station Reitoria is full')
  })
})
