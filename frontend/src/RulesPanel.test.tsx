import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import RulesPanel from './RulesPanel'

const rules = {
  maxRentalMinutes: 120,
  minBattery: 20,
  reservationMinutes: 15,
  deposit: 10,
  overtimeBlockMinutes: 15,
  overtimeBlockPrice: 0.5,
  safetyTrainingRequired: true,
}
const stations = [{ id: 4, name: 'Residências de Santiago', latitude: 40.63, longitude: -8.66, capacity: 12 }]

function mockApi() {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (url === '/api/rules' && method === 'GET') return Response.json(rules)
    if (url === '/api/rules' && method === 'PUT') return Response.json(JSON.parse(String(init?.body)))
    if (url === '/api/stations') return Response.json(stations)
    if (url === '/api/stations/4/capacity') return Response.json({ ...stations[0], ...JSON.parse(String(init?.body)) })
    return new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => vi.unstubAllGlobals())

describe('RulesPanel (US7.14)', () => {
  it('shows the current rules', async () => {
    mockApi()

    render(<RulesPanel token="t" />)

    expect(await screen.findByLabelText('Duração máxima de uso (min)')).toHaveValue(120)
    expect(screen.getByLabelText('Bateria mínima (%)')).toHaveValue(20)
    expect(screen.getByLabelText('Depósito (€)')).toHaveValue(10)
  })

  it('saves a new maximum duration with the token', async () => {
    const fetchMock = mockApi()
    const user = userEvent.setup()

    render(<RulesPanel token="t" />)
    const field = await screen.findByLabelText('Duração máxima de uso (min)')
    await user.clear(field)
    await user.type(field, '150')
    await user.click(screen.getByRole('button', { name: 'Guardar regras' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Regras guardadas')
    const put = fetchMock.mock.calls.find(([url, init]) => url === '/api/rules' && init?.method === 'PUT')
    expect(put).toBeDefined()
    const init = put![1]!
    expect(JSON.parse(String(init.body)).maxRentalMinutes).toBe(150)
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer t')
  })

  it('changes the capacity of a station', async () => {
    const fetchMock = mockApi()
    const user = userEvent.setup()

    render(<RulesPanel token="t" />)
    const field = await screen.findByLabelText('Capacidade de Residências de Santiago')
    await user.clear(field)
    await user.type(field, '6')
    await user.click(screen.getByRole('button', { name: 'Guardar capacidade de Residências de Santiago' }))

    expect(await screen.findByText('Capacidade de Residências de Santiago: 6')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/stations/4/capacity', expect.objectContaining({ method: 'PUT' }))
  })

  it('shows the problem detail when the rules are invalid', async () => {
    mockApi()
    const fetchMock = vi.mocked(fetch)
    fetchMock.mockImplementation(async (url, init) => {
      if (init?.method === 'PUT') {
        return Response.json({ status: 400, detail: 'minBattery must be between 0 and 100' }, { status: 400 })
      }
      return url === '/api/rules' ? Response.json(rules) : Response.json(stations)
    })
    const user = userEvent.setup()

    render(<RulesPanel token="t" />)
    await screen.findByLabelText('Bateria mínima (%)')
    await user.click(screen.getByRole('button', { name: 'Guardar regras' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('minBattery must be between 0 and 100')
  })
})
