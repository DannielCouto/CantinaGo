import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import FreeTimePanel from './FreeTimePanel'

type Handler = (init?: RequestInit) => Response

const monday = { day: 'MONDAY', start: '14:00', end: '18:00' }

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(
    async (url: string, init?: RequestInit) =>
      routes[`${init?.method ?? 'GET'} ${url}`]?.(init) ?? new Response('not found', { status: 404 }),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => vi.unstubAllGlobals())

async function addSlot(user: ReturnType<typeof userEvent.setup>, day: string, start: string, end: string) {
  await user.selectOptions(screen.getByLabelText('Dia'), day)
  await user.clear(screen.getByLabelText('Das'))
  await user.type(screen.getByLabelText('Das'), start)
  await user.clear(screen.getByLabelText('Às'))
  await user.type(screen.getByLabelText('Às'), end)
  await user.click(screen.getByRole('button', { name: 'Acrescentar' }))
}

describe('FreeTimePanel (US5.2)', () => {
  it('lists the free time saved for the week', async () => {
    mockApi({ 'GET /api/couriers/me/free-time': () => Response.json([monday]) })

    render(<FreeTimePanel token="t" />)

    const list = await screen.findByRole('list', { name: 'Tempos livres' })
    expect(within(list).getByRole('listitem')).toHaveTextContent('Segunda-feira · 14:00–18:00')
  })

  it('adds a slot and saves the week, in order', async () => {
    let body: unknown
    mockApi({
      'GET /api/couriers/me/free-time': () => Response.json([monday]),
      'PUT /api/couriers/me/free-time': (init) => {
        body = JSON.parse(String(init?.body))
        return Response.json((body as { slots: unknown[] }).slots)
      },
    })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByRole('list', { name: 'Tempos livres' })
    await addSlot(user, 'WEDNESDAY', '10:00', '12:00')
    await addSlot(user, 'MONDAY', '09:00', '11:00')
    await user.click(screen.getByRole('button', { name: 'Guardar' }))

    expect(body).toEqual({
      slots: [{ day: 'MONDAY', start: '09:00', end: '11:00' }, monday, { day: 'WEDNESDAY', start: '10:00', end: '12:00' }],
    })
    expect(await screen.findByRole('status')).toHaveTextContent('Tempos livres guardados.')
  })

  it('removes a slot', async () => {
    let body: unknown
    mockApi({
      'GET /api/couriers/me/free-time': () => Response.json([monday]),
      'PUT /api/couriers/me/free-time': (init) => {
        body = JSON.parse(String(init?.body))
        return Response.json([])
      },
    })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Remover Segunda-feira 14:00–18:00' }))
    expect(screen.getByText('Ainda não indicaste tempos livres.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Guardar' }))

    expect(body).toEqual({ slots: [] })
  })

  it('refuses a slot that overlaps another on the same day', async () => {
    mockApi({ 'GET /api/couriers/me/free-time': () => Response.json([monday]) })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByRole('list', { name: 'Tempos livres' })
    await addSlot(user, 'MONDAY', '17:00', '19:00')

    expect(screen.getByRole('alert')).toHaveTextContent('Sobrepõe-se a segunda-feira 14:00–18:00.')
    expect(within(screen.getByRole('list', { name: 'Tempos livres' })).getAllByRole('listitem')).toHaveLength(1)
  })

  it('accepts a slot that only touches another', async () => {
    mockApi({ 'GET /api/couriers/me/free-time': () => Response.json([monday]) })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByRole('list', { name: 'Tempos livres' })
    await addSlot(user, 'MONDAY', '18:00', '19:00')

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'Tempos livres' })).getAllByRole('listitem')).toHaveLength(2)
  })

  it.each([
    ['18:00', '14:00', 'A hora de fim tem de ser depois da de início.'],
    ['14:10', '18:00', 'Usa horas certas ou quartos de hora (14:00, 14:15, …).'],
  ])('refuses %s–%s', async (start, end, text) => {
    mockApi({ 'GET /api/couriers/me/free-time': () => Response.json([]) })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByText('Ainda não indicaste tempos livres.')
    await addSlot(user, 'TUESDAY', start, end)

    expect(screen.getByRole('alert')).toHaveTextContent(text)
  })

  it('keeps the changes and says so when saving fails', async () => {
    mockApi({
      'GET /api/couriers/me/free-time': () => Response.json([monday]),
      'PUT /api/couriers/me/free-time': () => new Response('down', { status: 503 }),
    })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByRole('list', { name: 'Tempos livres' })
    await addSlot(user, 'FRIDAY', '10:00', '12:00')
    await user.click(screen.getByRole('button', { name: 'Guardar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível guardar os tempos livres.')
    expect(within(screen.getByRole('list', { name: 'Tempos livres' })).getAllByRole('listitem')).toHaveLength(2)
  })

  it('says when there are changes not saved yet, until they are saved (review fix)', async () => {
    mockApi({
      'GET /api/couriers/me/free-time': () => Response.json([monday]),
      'PUT /api/couriers/me/free-time': (init) => Response.json(JSON.parse(String(init?.body)).slots),
    })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await screen.findByRole('list', { name: 'Tempos livres' })
    expect(screen.queryByText(/Alterações por guardar/)).not.toBeInTheDocument()
    await addSlot(user, 'FRIDAY', '10:00', '12:00')
    expect(screen.getByText(/Alterações por guardar/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Guardar' }))

    await screen.findByRole('status')
    expect(screen.queryByText(/Alterações por guardar/)).not.toBeInTheDocument()
  })

  it('a removal undone by adding the slot back is not a change (review fix)', async () => {
    mockApi({ 'GET /api/couriers/me/free-time': () => Response.json([monday]) })
    const user = userEvent.setup()

    render(<FreeTimePanel token="t" />)
    await user.click(await screen.findByRole('button', { name: 'Remover Segunda-feira 14:00–18:00' }))
    expect(screen.getByText(/Alterações por guardar/)).toBeInTheDocument()
    await addSlot(user, 'MONDAY', '14:00', '18:00')

    expect(screen.queryByText(/Alterações por guardar/)).not.toBeInTheDocument()
  })
})
