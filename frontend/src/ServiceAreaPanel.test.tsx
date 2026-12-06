import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ServiceAreaPanel from './ServiceAreaPanel'

const rules = { serviceRadiusKm: 2.0, campusLatitude: 40.63128, campusLongitude: -8.65744 }
const buildings = [
  { id: 1, name: 'Edifício 1 — Reitoria', latitude: 40.63128, longitude: -8.65744, rooms: [] },
  { id: 4, name: 'Edifício 4 — DETI', latitude: 40.63331, longitude: -8.65954, rooms: [] },
  { id: 9, name: 'Residências de Santiago', latitude: 40.66, longitude: -8.65744, rooms: [] },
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
  'GET /api/rules/orders': () => Response.json(rules),
  'GET /api/buildings': () => Response.json(buildings),
}

afterEach(() => vi.unstubAllGlobals())

function savedBody(fetchMock: ReturnType<typeof mockApi>) {
  const call = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT') as unknown as [string, RequestInit]
  expect(call[0]).toBe('/api/rules/orders/service-area')
  return JSON.parse(String(call[1].body))
}

describe('ServiceAreaPanel (SCRUM-53)', () => {
  it('draws the area and the buildings, and tells which are inside', async () => {
    mockApi(base)

    render(<ServiceAreaPanel token="t" />)

    const map = await screen.findByRole('img', { name: /Área de serviço: 2,0 km/ })
    expect(map.querySelectorAll('[data-building]')).toHaveLength(3)
    expect(screen.getByText('2 de 3 edifícios dentro da área.')).toBeInTheDocument()
  })

  it('moves the centre to a building and saves a new radius', async () => {
    const fetchMock = mockApi({
      ...base,
      'PUT /api/rules/orders/service-area': () =>
        Response.json({ ...rules, serviceRadiusKm: 1.0, campusLatitude: 40.63331, campusLongitude: -8.65954 }),
    })
    const user = userEvent.setup()

    render(<ServiceAreaPanel token="t" />)
    await user.selectOptions(await screen.findByLabelText('Centro no edifício'), '4')
    const radius = screen.getByLabelText('Raio (km)')
    await user.clear(radius)
    await user.type(radius, '1')
    await user.click(screen.getByRole('button', { name: 'Guardar área' }))

    expect(savedBody(fetchMock)).toEqual({ radiusKm: 1, latitude: 40.63331, longitude: -8.65954 })
    expect(await screen.findByRole('status')).toHaveTextContent('Área de serviço guardada.')
  })

  it('moves the centre where the manager clicks on the map', async () => {
    const fetchMock = mockApi({ ...base, 'PUT /api/rules/orders/service-area': () => Response.json(rules) })
    const user = userEvent.setup()

    render(<ServiceAreaPanel token="t" />)
    const map = await screen.findByRole('img', { name: /Área de serviço/ })
    map.getBoundingClientRect = () => ({ left: 0, top: 0, width: 400, height: 400 }) as DOMRect
    fireEvent.click(map, { clientX: 200, clientY: 100 }) // straight north of the centre
    await user.click(screen.getByRole('button', { name: 'Guardar área' }))

    const body = savedBody(fetchMock)
    expect(body.longitude).toBeCloseTo(-8.65744, 5)
    expect(body.latitude).toBeGreaterThan(40.63128)
  })

  it('keeps the radius from 0,5 to 10 km', async () => {
    const fetchMock = mockApi(base)
    const user = userEvent.setup()

    render(<ServiceAreaPanel token="t" />)
    const radius = await screen.findByLabelText('Raio (km)')
    expect(radius).toHaveAttribute('min', '0.5')
    expect(radius).toHaveAttribute('max', '10')
    await user.clear(radius)
    await user.type(radius, '0.4')

    expect(screen.getByRole('button', { name: 'Guardar área' })).toBeDisabled()
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false)
  })

  it('says why the area was not saved', async () => {
    mockApi({
      ...base,
      'PUT /api/rules/orders/service-area': () => Response.json({ detail: 'Access Denied' }, { status: 403 }),
    })
    const user = userEvent.setup()

    render(<ServiceAreaPanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Guardar área' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Access Denied')
  })
})
