import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CourierApplicationCard from './CourierApplicationCard'

const pending = {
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

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('CourierApplicationCard (US1.2)', () => {
  it('shows the form when the user never applied', async () => {
    mockApi({ 'GET /api/courier-applications/mine': () => new Response(null, { status: 204 }) })

    render(<CourierApplicationCard token="t" onApproved={async () => {}} />)

    expect(await screen.findByLabelText('Número de estudante')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Candidatar-me' })).toBeInTheDocument()
  })

  it('submits the student number and shows the application as pending', async () => {
    const fetchMock = mockApi({
      'GET /api/courier-applications/mine': () => new Response(null, { status: 204 }),
      'POST /api/courier-applications': () => Response.json(pending, { status: 201 }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationCard token="t" onApproved={async () => {}} />)
    await user.type(await screen.findByLabelText('Número de estudante'), '104512')
    await user.click(screen.getByRole('button', { name: 'Candidatar-me' }))

    expect(await screen.findByText(/Candidatura pendente/)).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ studentNumber: '104512' })
  })

  it('shows the server error when the number is invalid', async () => {
    mockApi({
      'GET /api/courier-applications/mine': () => new Response(null, { status: 204 }),
      'POST /api/courier-applications': () =>
        Response.json({ status: 400, detail: 'Student number must have 5 or 6 digits' }, { status: 400 }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationCard token="t" onApproved={async () => {}} />)
    await user.type(await screen.findByLabelText('Número de estudante'), '1234')
    await user.click(screen.getByRole('button', { name: 'Candidatar-me' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Student number must have 5 or 6 digits')
  })

  it('shows the reason and lets the user apply again when rejected', async () => {
    mockApi({
      'GET /api/courier-applications/mine': () =>
        Response.json({ ...pending, status: 'REJECTED', rejectionReason: 'Sem formação' }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationCard token="t" onApproved={async () => {}} />)

    expect(await screen.findByText('Recusada: Sem formação')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Candidatar-me outra vez' }))
    expect(screen.getByLabelText('Número de estudante')).toBeInTheDocument()
  })

  it('calls onApproved once when the application is approved', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let status = 'PENDING'
    mockApi({ 'GET /api/courier-applications/mine': () => Response.json({ ...pending, status }) })
    const onApproved = vi.fn(async () => {})

    render(<CourierApplicationCard token="t" onApproved={onApproved} />)
    await screen.findByText(/Candidatura pendente/)
    status = 'APPROVED'
    await act(() => vi.advanceTimersByTimeAsync(5000))
    await act(() => vi.advanceTimersByTimeAsync(5000))

    expect(onApproved).toHaveBeenCalledTimes(1)
  })

  it('says when the session could not be updated and lets the user try again', async () => {
    mockApi({ 'GET /api/courier-applications/mine': () => Response.json({ ...pending, status: 'APPROVED' }) })
    const onApproved = vi.fn().mockRejectedValueOnce(new Error('503')).mockResolvedValueOnce(undefined)
    const user = userEvent.setup()

    render(<CourierApplicationCard token="t" onApproved={onApproved} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Candidatura aprovada, mas não foi possível atualizar a sessão.')
    await user.click(screen.getByRole('button', { name: 'Tentar outra vez' }))
    expect(onApproved).toHaveBeenCalledTimes(2)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says when the application cannot be loaded and lets the user try again', async () => {
    let fail = true
    mockApi({
      'GET /api/courier-applications/mine': () =>
        fail ? Response.json({ detail: 'boom' }, { status: 503 }) : new Response(null, { status: 204 }),
    })
    const user = userEvent.setup()

    render(<CourierApplicationCard token="t" onApproved={async () => {}} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar a candidatura a estafeta.')
    fail = false
    await user.click(screen.getByRole('button', { name: 'Tentar outra vez' }))
    expect(await screen.findByLabelText('Número de estudante')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
