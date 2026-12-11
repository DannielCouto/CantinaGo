import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DeliveryRulesPanel from './DeliveryRulesPanel'

const rules = {
  serviceRadiusKm: 2.0,
  campusLatitude: 40.63128,
  campusLongitude: -8.65744,
  campusFee: 1.5,
  addressFee: 2.5,
  minLeadMinutes: 30,
  maxOrdersNormalBike: 2,
  maxOrdersCargoBike: 4,
  acceptSeconds: 60,
  kmPerBatteryPercent: 0.5,
  rangeMarginPercent: 20,
  minCouriersPerHour: 2,
}

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function putBody(fetchMock: ReturnType<typeof mockApi>) {
  const call = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT') as unknown as [string, RequestInit]
  expect(call[0]).toBe('/api/rules/orders')
  return JSON.parse(String(call[1].body))
}

afterEach(() => vi.unstubAllGlobals())

describe('DeliveryRulesPanel', () => {
  it('shows the delivery rules in force', async () => {
    mockApi({ 'GET /api/rules/orders': () => Response.json(rules) })

    render(<DeliveryRulesPanel token="t" />)

    expect(await screen.findByLabelText('Taxa de entrega no campus (€)')).toHaveValue(1.5)
    expect(screen.getByLabelText('Taxa de entrega numa morada (€)')).toHaveValue(2.5)
    expect(screen.getByLabelText('Antecedência mínima do pedido (min)')).toHaveValue(30)
    expect(screen.getByLabelText('Pedidos em simultâneo, e-bike normal')).toHaveValue(2)
    expect(screen.getByLabelText('Pedidos em simultâneo, e-bike de carga')).toHaveValue(4)
    expect(screen.getByLabelText('Tempo para o estafeta aceitar (s)')).toHaveValue(60)
    expect(screen.getByLabelText('Autonomia (km por % de bateria)')).toHaveValue(0.5)
    expect(screen.getByLabelText('Margem de autonomia (%)')).toHaveValue(20)
    expect(screen.getByLabelText('Mínimo de estafetas por hora')).toHaveValue(2)
    // The service area is set on its map, not here.
    expect(screen.queryByLabelText(/Raio/)).not.toBeInTheDocument()
  })

  it('saves a new fee and keeps the service area as it is now', async () => {
    // The service area changed in its own panel after this one loaded.
    const moved = { ...rules, serviceRadiusKm: 3.5, campusLatitude: 40.64 }
    let reads = 0
    const fetchMock = mockApi({
      'GET /api/rules/orders': () => Response.json(reads++ === 0 ? rules : moved),
      'PUT /api/rules/orders': (init) => Response.json(JSON.parse(String(init!.body))),
    })
    const user = userEvent.setup()

    render(<DeliveryRulesPanel token="t" />)
    const fee = await screen.findByLabelText('Taxa de entrega numa morada (€)')
    await user.clear(fee)
    await user.type(fee, '3')
    await user.click(screen.getByRole('button', { name: 'Guardar regras dos pedidos' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Regras dos pedidos guardadas.')
    expect(putBody(fetchMock)).toEqual({ ...moved, addressFee: 3 })
    expect(screen.getByLabelText('Taxa de entrega numa morada (€)')).toHaveValue(3)
  })

  it('keeps the limits the backend accepts', async () => {
    mockApi({ 'GET /api/rules/orders': () => Response.json(rules) })

    render(<DeliveryRulesPanel token="t" />)

    expect(await screen.findByLabelText('Taxa de entrega no campus (€)')).toHaveAttribute('min', '0')
    expect(screen.getByLabelText('Pedidos em simultâneo, e-bike normal')).toHaveAttribute('min', '1')
    expect(screen.getByLabelText('Tempo para o estafeta aceitar (s)')).toHaveAttribute('min', '1')
    const range = screen.getByLabelText('Autonomia (km por % de bateria)')
    expect(range).toHaveAttribute('min', '0.01')
    expect(range).toHaveAttribute('max', '999.99')
  })

  it('says why the rules were not saved', async () => {
    mockApi({
      'GET /api/rules/orders': () => Response.json(rules),
      'PUT /api/rules/orders': () =>
        Response.json({ status: 400, detail: 'acceptSeconds: must be greater than or equal to 1' }, { status: 400 }),
    })
    const user = userEvent.setup()

    render(<DeliveryRulesPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Guardar regras dos pedidos' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('acceptSeconds: must be greater than or equal to 1')
  })

  it('says why the rules could not be read', async () => {
    mockApi({ 'GET /api/rules/orders': () => Response.json({ detail: 'Access Denied' }, { status: 403 }) })

    render(<DeliveryRulesPanel token="t" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Access Denied')
    expect(screen.queryByRole('button', { name: 'Guardar regras dos pedidos' })).not.toBeInTheDocument()
  })
})
