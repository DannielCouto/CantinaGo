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
})
