import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CourierApplicationsPanel from './CourierApplicationsPanel'

const ines = {
  id: 12,
  userId: 8,
  name: 'Inês Carvalho',
  email: 'ines@ua.test',
  studentNumber: '104512',
  status: 'PENDING',
  appliedAt: '2026-12-05T10:00:00Z',
  decidedAt: null,
  rejectionReason: null,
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

const list = { 'GET /api/courier-applications?status=PENDING': () => Response.json([ines]) }

const bodyOf = (fetchMock: ReturnType<typeof mockApi>, url: string) =>
  JSON.parse(String(fetchMock.mock.calls.find(([u]) => u === url)?.[1]?.body))

afterEach(() => vi.unstubAllGlobals())

describe('CourierApplicationsPanel (US1.3)', () => {
  it('lists the pending applications', async () => {
    mockApi(list)

    render(<CourierApplicationsPanel token="t" />)

    const item = await screen.findByRole('listitem', { name: 'Candidatura de Inês Carvalho' })
    expect(item).toHaveTextContent('104512')
  })

  it('approves with the safety training flag and removes the application', async () => {
    const fetchMock = mockApi({
      ...list,
      'POST /api/courier-applications/12/approve': () => Response.json({ ...ines, status: 'APPROVED' }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationsPanel token="t" />)
    const item = await screen.findByRole('listitem', { name: 'Candidatura de Inês Carvalho' })
    await user.click(within(item).getByLabelText('Formação de segurança concluída'))
    await user.click(within(item).getByRole('button', { name: 'Aprovar' }))

    expect(bodyOf(fetchMock, '/api/courier-applications/12/approve')).toEqual({ safetyTrainingDone: true })
    expect(screen.queryByRole('listitem', { name: 'Candidatura de Inês Carvalho' })).not.toBeInTheDocument()
    expect(screen.getByText('Inês Carvalho é agora estafeta.')).toBeInTheDocument()
  })

  it('shows the error and keeps the application when the training is missing', async () => {
    mockApi({
      ...list,
      'POST /api/courier-applications/12/approve': () =>
        Response.json({ status: 422, detail: 'Safety training must be completed before approval' }, { status: 422 }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationsPanel token="t" />)
    const item = await screen.findByRole('listitem', { name: 'Candidatura de Inês Carvalho' })
    await user.click(within(item).getByRole('button', { name: 'Aprovar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Safety training must be completed before approval')
    expect(screen.getByRole('listitem', { name: 'Candidatura de Inês Carvalho' })).toBeInTheDocument()
  })

  it('needs a reason to reject', async () => {
    const fetchMock = mockApi({
      ...list,
      'POST /api/courier-applications/12/reject': () => Response.json({ ...ines, status: 'REJECTED' }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationsPanel token="t" />)
    const item = await screen.findByRole('listitem', { name: 'Candidatura de Inês Carvalho' })
    await user.click(within(item).getByRole('button', { name: 'Recusar' }))
    const confirm = within(item).getByRole('button', { name: 'Confirmar recusa' })
    expect(confirm).toBeDisabled()
    await user.type(within(item).getByLabelText('Motivo da recusa'), 'Sem formação')
    await user.click(confirm)

    expect(bodyOf(fetchMock, '/api/courier-applications/12/reject')).toEqual({ reason: 'Sem formação' })
    expect(screen.queryByRole('listitem', { name: 'Candidatura de Inês Carvalho' })).not.toBeInTheDocument()
  })

  it('says when there is nothing to decide', async () => {
    mockApi({ 'GET /api/courier-applications?status=PENDING': () => Response.json([]) })

    render(<CourierApplicationsPanel token="t" />)

    expect(await screen.findByText('Não há candidaturas pendentes.')).toBeInTheDocument()
  })
  it('disables the buttons while a decision is being sent, so it is sent once', async () => {
    let finish: (r: Response) => void = () => undefined
    const fetchMock = mockApi(list)
    fetchMock.mockImplementation(async (url: string) =>
      url.endsWith('/approve') ? new Promise<Response>((resolve) => (finish = resolve)) : Response.json([ines]),
    )
    const user = userEvent.setup()

    render(<CourierApplicationsPanel token="t" />)
    const item = await screen.findByRole('listitem', { name: 'Candidatura de Inês Carvalho' })
    await user.click(within(item).getByRole('button', { name: 'Aprovar' }))

    expect(within(item).getByRole('button', { name: 'Aprovar' })).toBeDisabled()
    expect(within(item).getByRole('button', { name: 'Recusar' })).toBeDisabled()
    await user.click(within(item).getByRole('button', { name: 'Aprovar' }))
    expect(fetchMock.mock.calls.filter(([u]) => String(u).endsWith('/approve'))).toHaveLength(1)

    finish(Response.json({ detail: 'Falta a formação de segurança.' }, { status: 409 }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(within(item).getByRole('button', { name: 'Aprovar' })).toBeEnabled()
  })
})
