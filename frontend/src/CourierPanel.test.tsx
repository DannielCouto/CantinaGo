import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CourierPanel from './CourierPanel'

const stations = [
  { id: 1, name: 'DETI (edifício 4)', latitude: 40.63, longitude: -8.66, capacity: 10 },
  { id: 2, name: 'Biblioteca', latitude: 40.63, longitude: -8.66, capacity: 10 },
]
const bikes = [{ code: 'EB-01', type: 'NORMAL', status: 'AVAILABLE', battery: 92 }]
const reservation = {
  id: 11,
  ebikeCode: 'EB-01',
  createdAt: '2026-11-24T12:00:00Z',
  expiresAt: '2026-11-24T12:15:00Z',
  status: 'ACTIVE',
}
const rental = {
  id: 21,
  ebikeCode: 'EB-01',
  startStationId: 1,
  startedAt: '2026-11-24T12:05:00Z',
  maxRentalMinutes: 120,
  endStationId: null,
  endedAt: null,
  status: 'ACTIVE',
  durationMinutes: null,
  deposit: 10,
  depositRefunded: null,
  overtime: null,
  overtimeStatus: null,
}

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`
    const handler = routes[key]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const base: Record<string, Handler> = {
  'GET /api/stations': () => Response.json(stations),
  'GET /api/stations/1/ebikes': () => Response.json(bikes),
  'GET /api/reservations/active': () => new Response(null, { status: 204 }),
  'GET /api/rentals/active': () => new Response(null, { status: 204 }),
  'GET /api/rentals': () => Response.json([]),
}

afterEach(() => vi.unstubAllGlobals())

describe('CourierPanel (US7.1)', () => {
  it('reserves an e-bike from the list', async () => {
    const fetchMock = mockApi({ ...base, 'POST /api/reservations': () => Response.json(reservation, { status: 201 }) })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    const list = await screen.findByRole('list', { name: 'E-bikes reserváveis' })
    await user.click(within(list).getByRole('button', { name: 'Reservar EB-01' }))

    const card = await screen.findByRole('region', { name: 'A minha e-bike' })
    expect(within(card).getByText(/Reserva ativa: EB-01/)).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ ebikeCode: 'EB-01' })
    expect((post[1]!.headers as Record<string, string>).Authorization).toBe('Bearer t')
  })

  it('unlocks the reserved e-bike', async () => {
    mockApi({
      ...base,
      'GET /api/reservations/active': () => Response.json(reservation),
      'POST /api/rentals': () => Response.json(rental, { status: 201 }),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Desbloquear EB-01' }))

    expect(await screen.findByText(/Em uso: EB-01/)).toBeInTheDocument()
    expect(screen.getByText(/duração máxima 120 min/)).toBeInTheDocument()
  })

  it('cancels the reservation', async () => {
    const fetchMock = mockApi({
      ...base,
      'GET /api/reservations/active': () => Response.json(reservation),
      'DELETE /api/reservations/11': () => new Response(null, { status: 204 }),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Cancelar reserva' }))

    expect(await screen.findByText('Sem e-bike reservada nem em uso.')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/reservations/11', expect.objectContaining({ method: 'DELETE' }))
  })

  it('shows why a reservation is refused', async () => {
    mockApi({
      ...base,
      'POST /api/reservations': () =>
        Response.json({ status: 409, detail: 'You already have an e-bike in use' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    const list = await screen.findByRole('list', { name: 'E-bikes reserváveis' })
    await user.click(within(list).getByRole('button', { name: 'Reservar EB-01' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('You already have an e-bike in use')
  })

  it('offers no actions while an e-bike is in use', async () => {
    mockApi({ ...base, 'GET /api/rentals/active': () => Response.json(rental) })

    render(<CourierPanel token="t" />)

    expect(await screen.findByText(/Em uso: EB-01/)).toBeInTheDocument()
    const list = await screen.findByRole('list', { name: 'E-bikes reserváveis' })
    expect(within(list).queryByRole('button')).not.toBeInTheDocument()
  })

  it('returns the e-bike at a station and shows what was charged (US7.5, US7.6)', async () => {
    const ended = {
      ...rental,
      status: 'ENDED',
      endStationId: 2,
      endedAt: '2026-11-24T14:25:00Z',
      durationMinutes: 140,
      depositRefunded: 10,
      overtime: 1,
      overtimeStatus: 'ACCEPTED',
    }
    const fetchMock = mockApi({
      ...base,
      'GET /api/rentals/active': () => Response.json(rental),
      'PATCH /api/rentals/21': () => Response.json(ended),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await screen.findByText(/Em uso: EB-01/)
    await user.selectOptions(screen.getByLabelText('Estação de devolução'), '2')
    await user.click(screen.getByRole('button', { name: 'Devolver' }))

    const summary = await screen.findByRole('status')
    expect(summary).toHaveTextContent('Devolveste a EB-01 ao fim de 140 min')
    expect(summary).toHaveTextContent('depósito devolvido: 10,00 €')
    expect(summary).toHaveTextContent('overtime: 1,00 €')
    const patch = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')!
    expect(JSON.parse(String(patch[1]!.body))).toEqual({ endStationId: 2 })
  })

  it('lists the past uses with deposits and overtime (US9.4)', async () => {
    const ended = {
      ...rental,
      id: 20,
      ebikeCode: 'EB-07',
      status: 'ENDED',
      endStationId: 2,
      endedAt: '2026-11-23T14:25:00Z',
      durationMinutes: 140,
      depositRefunded: 10,
      overtime: 1,
      overtimeStatus: 'DECLINED',
    }
    const faulty = { ...rental, id: 19, ebikeCode: 'EB-03', status: 'CANCELLED', durationMinutes: 2, depositRefunded: 10 }
    mockApi({ ...base, 'GET /api/rentals': () => Response.json([rental, ended, faulty]) })

    render(<CourierPanel token="t" />)

    const list = await screen.findByRole('list', { name: 'Usos anteriores' })
    const items = within(list).getAllByRole('listitem')
    expect(items).toHaveLength(2) // the use still going is not history yet
    expect(items[0]).toHaveTextContent('EB-07')
    expect(items[0]).toHaveTextContent('140 min')
    expect(items[0]).toHaveTextContent('devolvida em Biblioteca')
    expect(items[0]).toHaveTextContent('depósito 10,00 €, devolvido 10,00 €')
    expect(items[0]).toHaveTextContent('overtime por cobrar: 1,00 €')
    expect(items[1]).toHaveTextContent('EB-03')
    expect(items[1]).toHaveTextContent('cancelado por avaria')
  })

  it('says when there are no past uses yet (US9.4)', async () => {
    mockApi(base)

    render(<CourierPanel token="t" />)

    expect(await screen.findByText('Ainda não usaste nenhuma e-bike.')).toBeInTheDocument()
  })

  it('adds the use just returned to the past uses (US9.4)', async () => {
    const ended = { ...rental, status: 'ENDED', endStationId: 2, endedAt: '2026-11-24T13:05:00Z', durationMinutes: 60, depositRefunded: 10 }
    let returned = false
    mockApi({
      ...base,
      'GET /api/rentals/active': () => Response.json(rental),
      'GET /api/rentals': () => Response.json(returned ? [ended] : [rental]),
      'PATCH /api/rentals/21': () => {
        returned = true
        return Response.json(ended)
      },
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await screen.findByText(/Em uso: EB-01/)
    expect(await screen.findByText('Ainda não usaste nenhuma e-bike.')).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Estação de devolução'), '2')
    await user.click(screen.getByRole('button', { name: 'Devolver' }))

    const list = await screen.findByRole('list', { name: 'Usos anteriores' })
    expect(list).toHaveTextContent('EB-01')
    expect(list).toHaveTextContent('60 min')
  })

  it('shows that a full station refuses the return (BR3)', async () => {
    mockApi({
      ...base,
      'GET /api/rentals/active': () => Response.json(rental),
      'PATCH /api/rentals/21': () =>
        Response.json({ status: 409, detail: 'Station Biblioteca has no free dock' }, { status: 409 }),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await screen.findByText(/Em uso: EB-01/)
    await user.selectOptions(screen.getByLabelText('Estação de devolução'), '2')
    await user.click(screen.getByRole('button', { name: 'Devolver' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Station Biblioteca has no free dock')
    expect(screen.getByText(/Em uso: EB-01/)).toBeInTheDocument()
  })

  it('reports a fault during the use (US7.2)', async () => {
    const cancelled = { ...rental, status: 'CANCELLED', endStationId: 1, endedAt: '2026-11-24T12:07:00Z', durationMinutes: 2, depositRefunded: 10 }
    const fetchMock = mockApi({
      ...base,
      'GET /api/rentals/active': () => Response.json(rental),
      'POST /api/rentals/21/fault': () => Response.json(cancelled),
    })
    const user = userEvent.setup()

    render(<CourierPanel token="t" />)
    await screen.findByText(/Em uso: EB-01/)
    await user.type(screen.getByLabelText('O que avariou?'), 'pedal partido')
    await user.click(screen.getByRole('button', { name: 'Reportar avaria' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Avaria reportada: o uso da EB-01 foi cancelado sem custos')
    const post = fetchMock.mock.calls.find(([url]) => url === '/api/rentals/21/fault')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ description: 'pedal partido' })
  })
})

