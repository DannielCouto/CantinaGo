import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { Role } from './api'
import { saveSession } from './session'

function logIn(name: string, roles: Role[]) {
  saveSession({ token: 't', user: { id: 6, name, email: 'someone@ua.test', roles } })
}

beforeEach(() => {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) =>
      ['/api/stations', '/api/vendors', '/api/buildings', '/api/orders', '/api/deliveries'].includes(url)
        ? Response.json([])
        : new Response('not found', { status: 404 }),
    ),
  )
})

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

const customerTabs = () => screen.queryByRole('tablist', { name: 'Espaço do cliente' })
const courierTabs = () => screen.queryByRole('tablist', { name: 'Espaço do estafeta' })
const bikes = () => screen.queryByRole('region', { name: 'E-bikes por estação' })

describe('Spaces (SCRUM-574)', () => {
  it('asks a customer who is also a courier what they came to do', async () => {
    logIn('Tiago Almeida', ['COURIER', 'CUSTOMER'])
    const user = userEvent.setup()

    render(<App />)
    expect(screen.getByRole('heading', { name: 'Olá, Tiago. O que vais fazer?' })).toBeInTheDocument()
    expect(customerTabs()).not.toBeInTheDocument()
    expect(courierTabs()).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Fazer entregas/ }))

    expect(courierTabs()).toBeInTheDocument()
    expect(customerTabs()).not.toBeInTheDocument()
    expect(screen.getByRole('banner')).toHaveTextContent('Estafeta')
  })

  it('changes space without logging out', async () => {
    logIn('Tiago Almeida', ['COURIER', 'CUSTOMER'])
    const user = userEvent.setup()

    render(<App />)
    await user.click(screen.getByRole('button', { name: /^Fazer entregas/ }))
    await user.click(screen.getByRole('button', { name: 'Mudar de espaço' }))
    await user.click(screen.getByRole('button', { name: /^Encomendar/ }))

    expect(customerTabs()).toBeInTheDocument()
    expect(courierTabs()).not.toBeInTheDocument()
    expect(screen.getByRole('banner')).toHaveTextContent('Cliente')
  })

  it('takes someone with a single space straight to it', () => {
    logIn('Inês Carvalho', ['CUSTOMER'])

    render(<App />)

    expect(customerTabs()).toBeInTheDocument()
    expect(bikes()).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mudar de espaço' })).not.toBeInTheDocument()
  })

  it('keeps the space when the page reloads', async () => {
    logIn('Tiago Almeida', ['COURIER', 'CUSTOMER'])
    const user = userEvent.setup()

    const { unmount } = render(<App />)
    await user.click(screen.getByRole('button', { name: /^Fazer entregas/ }))
    unmount()
    render(<App />)

    expect(courierTabs()).toBeInTheDocument()
  })

  it('forgets the space on logout', async () => {
    logIn('Tiago Almeida', ['COURIER', 'CUSTOMER'])
    const user = userEvent.setup()

    const { unmount } = render(<App />)
    await user.click(screen.getByRole('button', { name: /^Fazer entregas/ }))
    await user.click(screen.getByRole('button', { name: 'Sair' }))
    unmount()
    logIn('Tiago Almeida', ['COURIER', 'CUSTOMER'])
    render(<App />)

    expect(screen.getByRole('heading', { name: /O que vais fazer/ })).toBeInTheDocument()
  })

  it('ignores a remembered space the user has no role for', () => {
    localStorage.setItem('cantinago.space', 'courier')
    logIn('Inês Carvalho', ['CUSTOMER'])

    render(<App />)

    expect(customerTabs()).toBeInTheDocument()
    expect(courierTabs()).not.toBeInTheDocument()
  })

  it.each<[Role, string]>([
    ['STAFF', 'Ponto de venda'],
    ['MANAGER', 'Gestão'],
    ['OPERATOR', 'Gestão'],
    ['TECHNICIAN', 'Gestão'],
    ['ADMIN', 'Gestão'],
  ])('takes %s to the %s space', (role, label) => {
    logIn('Marta Ribeiro', [role])

    render(<App />)

    expect(screen.getByRole('banner')).toHaveTextContent(label)
    expect(customerTabs()).not.toBeInTheDocument()
    expect(courierTabs()).not.toBeInTheDocument()
    expect(bikes()).toBeInTheDocument()
  })

  it.each<[Role, boolean]>([
    ['OPERATOR', true],
    ['MANAGER', false],
  ])('shows the assistance to %s: %s (SCRUM-62)', (role, shown) => {
    logIn('Sofia Martins', [role])

    render(<App />)

    expect(screen.queryByRole('region', { name: 'Assistência às entregas' }) !== null).toBe(shown)
    expect(screen.queryByRole('region', { name: 'Problemas reportados' }) !== null).toBe(shown)
  })

  it('shows the service manager the KPIs (SCRUM-585)', async () => {
    logIn('Marta Ribeiro', ['MANAGER'])

    render(<App />)

    expect(await screen.findByRole('region', { name: 'Indicadores' })).toBeInTheDocument()
  })

  it('does not show the KPIs to the fleet operator (SCRUM-585)', () => {
    logIn('Sofia Martins', ['OPERATOR'])

    render(<App />)

    expect(bikes()).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Indicadores' })).not.toBeInTheDocument()
  })

  it('keeps a newly approved courier in the customer space and offers the courier one (SCRUM-30)', async () => {
    logIn('Inês Carvalho', ['CUSTOMER'])
    const approved = { id: 12, userId: 6, name: 'Inês Carvalho', email: 'someone@ua.test', studentNumber: '104512',
      status: 'APPROVED', appliedAt: '2026-12-05T10:00:00Z', decidedAt: '2026-12-05T11:00:00Z', rejectionReason: null }
    const refreshed = { token: 't2', user: { id: 6, name: 'Inês Carvalho', email: 'someone@ua.test', roles: ['CUSTOMER', 'COURIER'] } }
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        if (url === '/api/courier-applications/mine') return Response.json(approved)
        if (url === '/api/auth/refresh' && init?.method === 'POST') return Response.json(refreshed)
        return ['/api/stations', '/api/vendors', '/api/buildings', '/api/orders'].includes(url)
          ? Response.json([])
          : new Response('not found', { status: 404 })
      }),
    )

    render(<App />)

    expect(await screen.findByRole('button', { name: 'Mudar de espaço' })).toBeInTheDocument()
    expect(customerTabs()).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Quero ser estafeta' })).not.toBeInTheDocument()
  })

  it('stays logged out when the refresh after an approval answers after logout (SCRUM-30)', async () => {
    logIn('Inês Carvalho', ['CUSTOMER'])
    const approved = { id: 12, userId: 6, name: 'Inês Carvalho', email: 'someone@ua.test', studentNumber: '104512',
      status: 'APPROVED', appliedAt: '2026-12-05T10:00:00Z', decidedAt: '2026-12-05T11:00:00Z', rejectionReason: null }
    const refreshed = { token: 't2', user: { id: 6, name: 'Inês Carvalho', email: 'someone@ua.test', roles: ['CUSTOMER', 'COURIER'] } }
    let answerRefresh: () => void = () => undefined
    let refreshAsked = false
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        if (url === '/api/courier-applications/mine') return Response.json(approved)
        if (url === '/api/auth/refresh' && init?.method === 'POST') {
          refreshAsked = true
          return new Promise<Response>((resolve) => (answerRefresh = () => resolve(Response.json(refreshed))))
        }
        return ['/api/stations', '/api/vendors', '/api/buildings', '/api/orders'].includes(url)
          ? Response.json([])
          : new Response('not found', { status: 404 })
      }),
    )
    const user = userEvent.setup()

    render(<App />)
    await vi.waitFor(() => expect(refreshAsked).toBe(true))
    await user.click(screen.getByRole('button', { name: 'Sair' }))
    answerRefresh()
    await new Promise((resolve) => setTimeout(resolve, 0))

    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument()
    expect(localStorage.getItem('cantinago.session')).toBeNull()
  })

  it('shows the service manager the courier applications to decide (SCRUM-30)', async () => {
    logIn('Marta Ribeiro', ['MANAGER'])

    render(<App />)

    expect(await screen.findByRole('region', { name: 'Candidaturas a estafeta' })).toBeInTheDocument()
  })

  it.each<Role>(['MANAGER', 'ADMIN'])('shows %s the technical metrics (SCRUM-586)', (role) => {
    logIn('Marta Ribeiro', [role])

    render(<App />)

    expect(screen.getByRole('region', { name: 'Métricas técnicas' })).toBeInTheDocument()
  })

  it('hides the technical metrics from an operator (SCRUM-586)', () => {
    logIn('Sofia Martins', ['OPERATOR'])

    render(<App />)

    expect(screen.queryByRole('region', { name: 'Métricas técnicas' })).not.toBeInTheDocument()
  })

  it.each<Role>(['MANAGER', 'ADMIN'])('shows %s the courier payouts (SCRUM-59)', (role) => {
    logIn('Marta Ribeiro', [role])

    render(<App />)

    expect(screen.getByRole('region', { name: 'Pagamentos aos estafetas' })).toBeInTheDocument()
  })

  it('hides the courier payouts from an operator (SCRUM-59)', () => {
    logIn('Sofia Martins', ['OPERATOR'])

    render(<App />)

    expect(screen.queryByRole('region', { name: 'Pagamentos aos estafetas' })).not.toBeInTheDocument()
  })

  it('shows the service manager the delivery rules (SCRUM-53)', () => {
    logIn('Marta Ribeiro', ['MANAGER'])

    render(<App />)

    expect(screen.getByRole('region', { name: 'Regras dos pedidos' })).toBeInTheDocument()
  })

  it.each<Role>(['OPERATOR', 'ADMIN'])('hides the delivery rules from %s (SCRUM-53)', (role) => {
    logIn('Sofia Martins', [role])

    render(<App />)

    expect(screen.queryByRole('region', { name: 'Regras dos pedidos' })).not.toBeInTheDocument()
  })

  it.each<Role>(['MANAGER', 'ADMIN'])('shows %s the couriers expected per hour (SCRUM-46)', (role) => {
    logIn('Marta Ribeiro', [role])

    render(<App />)

    expect(screen.getByRole('region', { name: 'Estafetas previstos por hora' })).toBeInTheDocument()
  })

  it('hides the couriers expected per hour from an operator (SCRUM-46)', () => {
    logIn('Sofia Martins', ['OPERATOR'])

    render(<App />)

    expect(screen.queryByRole('region', { name: 'Estafetas previstos por hora' })).not.toBeInTheDocument()
  })
})
