import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import TicketsPanel from './TicketsPanel'
import TechnicianPanel from './TechnicianPanel'

const ticket = (over: Record<string, unknown> = {}) => ({
  id: 1,
  ebikeCode: 'EB-12',
  severity: 'CRITICAL',
  description: 'Telemetria: battery',
  source: 'TELEMETRY',
  openedAt: '2026-11-24T11:40:00Z',
  slaDeadline: '2026-11-24T15:40:00Z',
  technicianId: null,
  status: 'OPEN',
  closedAt: null,
  intervention: null,
  repairMinutes: null,
  overdue: false,
  ...over,
})

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => vi.unstubAllGlobals())

describe('TicketsPanel (US7.10, US7.3)', () => {
  it('lists open tickets and highlights the overdue ones', async () => {
    mockApi({
      'GET /api/tickets': () =>
        Response.json([ticket({ overdue: true }), ticket({ id: 2, ebikeCode: 'EB-05', severity: 'NORMAL' })]),
    })

    render(<TicketsPanel token="t" canManage={false} />)

    const rows = await screen.findAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('EB-12')
    expect(within(rows[0]).getByText('SLA ultrapassado')).toBeInTheDocument()
    expect(within(rows[1]).queryByText('SLA ultrapassado')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Abrir ticket' })).not.toBeInTheDocument()
  })

  it('opens a ticket', async () => {
    const fetchMock = mockApi({
      'GET /api/tickets': () => Response.json([]),
      'GET /api/tickets/technicians': () => Response.json([{ id: 3, name: 'João Pereira' }]),
      'POST /api/tickets': () => Response.json(ticket({ source: 'OPERATOR' }), { status: 201 }),
    })
    const user = userEvent.setup()

    render(<TicketsPanel token="t" canManage />)
    await user.type(await screen.findByLabelText('E-bike'), 'EB-12')
    await user.selectOptions(screen.getByLabelText('Gravidade'), 'CRITICAL')
    await user.type(screen.getByLabelText('Descrição'), 'bateria')
    await user.click(screen.getByRole('button', { name: 'Abrir ticket' }))

    expect(await screen.findByText('EB-12')).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ ebikeCode: 'EB-12', severity: 'CRITICAL', description: 'bateria' })
  })

  it('assigns a ticket to a technician', async () => {
    const fetchMock = mockApi({
      'GET /api/tickets': () => Response.json([ticket()]),
      'GET /api/tickets/technicians': () => Response.json([{ id: 3, name: 'João Pereira' }]),
      'PUT /api/tickets/1/technician': () => Response.json(ticket({ technicianId: 3, status: 'ASSIGNED' })),
    })
    const user = userEvent.setup()

    render(<TicketsPanel token="t" canManage />)
    await user.selectOptions(await screen.findByLabelText('Técnico para EB-12'), '3')

    expect(await screen.findByText(/Atribuído a João Pereira/)).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/tickets/1/technician', expect.objectContaining({ method: 'PUT' }))
  })
})

describe('TechnicianPanel (US7.11)', () => {
  it('closes a ticket with the intervention', async () => {
    const fetchMock = mockApi({
      'GET /api/tickets/mine': () => Response.json([ticket({ technicianId: 3, status: 'ASSIGNED' })]),
      'POST /api/tickets/1/close': () =>
        Response.json(ticket({ status: 'CLOSED', intervention: 'troca de bateria', repairMinutes: 95 })),
    })
    const user = userEvent.setup()

    render(<TechnicianPanel token="t" />)
    await user.type(await screen.findByLabelText('Intervenção em EB-12'), 'troca de bateria')
    await user.click(screen.getByRole('button', { name: 'Fechar ticket de EB-12' }))

    expect(await screen.findByRole('status')).toHaveTextContent('EB-12 de volta ao serviço (reparação em 95 min)')
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ intervention: 'troca de bateria' })
  })

  it('shows when there is nothing to do', async () => {
    mockApi({ 'GET /api/tickets/mine': () => Response.json([]) })

    render(<TechnicianPanel token="t" />)

    expect(await screen.findByText('Sem tickets atribuídos.')).toBeInTheDocument()
  })
})
