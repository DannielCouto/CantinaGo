import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { Role } from './api'
import { saveSession } from './session'
import { ALL_ROLES, OPERATIONAL_ROLES } from './roles'
import TeamAccountsPanel from './TeamAccountsPanel'

const fernanda = { id: 9, name: 'Fernanda Sousa', email: 'fernanda@ua.test', roles: ['STAFF'] }
const rita = { id: 20, name: 'Rita Nunes', email: 'rita@ua.test', roles: ['TECHNICIAN'] }

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const created = { 'GET /api/users/created': () => Response.json([fernanda]) }

async function fillIn(password = 'a-password') {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Nome'), 'Rita Nunes')
  await user.type(screen.getByLabelText('Email'), 'rita@ua.test')
  await user.type(screen.getByLabelText('Palavra-passe inicial'), password)
  await user.click(screen.getByRole('checkbox', { name: 'Técnico' }))
  return user
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('TeamAccountsPanel (SCRUM-1133)', () => {
  it('lists the accounts the manager created', async () => {
    mockApi(created)

    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    const list = await screen.findByRole('list', { name: 'Contas criadas' })
    expect(list).toHaveTextContent('Fernanda Sousa')
    expect(list).toHaveTextContent('Ponto de venda')
  })

  it('offers the manager only the operational roles', async () => {
    mockApi(created)

    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    const roles = within(screen.getByRole('group', { name: 'Papéis' })).getAllByRole('checkbox')
    expect(roles.map((r) => r.closest('label')?.textContent?.trim())).toEqual([
      'Ponto de venda',
      'Operação da frota',
      'Técnico',
      'Estafeta',
    ])
    expect(screen.queryByRole('checkbox', { name: 'Gestão do serviço' })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Administração' })).not.toBeInTheDocument()
  })

  it('offers the administrator every role', async () => {
    mockApi(created)

    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} />)

    expect(screen.getByRole('checkbox', { name: 'Administração' })).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: 'Gestão do serviço' })).toBeInTheDocument()
  })

  it('creates the account, adds it to the list and clears the form', async () => {
    const fetchMock = mockApi({ ...created, 'POST /api/users': () => Response.json(rita, { status: 201 }) })
    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)
    await screen.findByRole('list', { name: 'Contas criadas' })

    const user = await fillIn()
    await user.click(screen.getByRole('button', { name: 'Criar conta' }))

    const [, init] = fetchMock.mock.calls.find(([u, i]) => u === '/api/users' && i?.method === 'POST')!
    expect(JSON.parse(String(init?.body))).toEqual({
      name: 'Rita Nunes',
      email: 'rita@ua.test',
      password: 'a-password',
      roles: ['TECHNICIAN'],
    })
    expect(await screen.findByText(/Conta de Rita Nunes criada/)).toBeInTheDocument()
    expect(screen.getByRole('list', { name: 'Contas criadas' })).toHaveTextContent('Rita Nunes')
    expect(screen.getByLabelText('Nome')).toHaveValue('')
    expect(screen.getByRole('checkbox', { name: 'Técnico' })).not.toBeChecked()
  })

  it('needs a password of at least 8 characters and a role', async () => {
    mockApi(created)
    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)
    const submit = screen.getByRole('button', { name: 'Criar conta' })

    const user = await fillIn('1234567')
    expect(submit).toBeDisabled()

    await user.type(screen.getByLabelText('Palavra-passe inicial'), '8')
    expect(submit).toBeEnabled()

    await user.click(screen.getByRole('checkbox', { name: 'Técnico' }))
    expect(submit).toBeDisabled()
  })

  it('explains an email that is already registered', async () => {
    mockApi({
      ...created,
      'POST /api/users': () =>
        Response.json({ status: 409, detail: 'Email rita@ua.test is already in use' }, { status: 409 }),
    })
    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    const user = await fillIn()
    await user.click(screen.getByRole('button', { name: 'Criar conta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conta com o email rita@ua.test.')
    expect(screen.getByLabelText('Nome')).toHaveValue('Rita Nunes')
  })

  it('explains a role the manager cannot give', async () => {
    mockApi({ ...created, 'POST /api/users': () => Response.json({ status: 403 }, { status: 403 }) })
    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    const user = await fillIn()
    await user.click(screen.getByRole('button', { name: 'Criar conta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não podes atribuir esses papéis.')
  })

  it('says the list could not be loaded, not that a role cannot be given', async () => {
    mockApi({ 'GET /api/users/created': () => Response.json({ status: 403 }, { status: 403 }) })

    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Não foi possível carregar as contas criadas.')
    expect(alert).not.toHaveTextContent('papéis')
  })
})

describe('Who sees the team accounts (SCRUM-1133)', () => {
  function openManagement(roles: Role[]) {
    saveSession({ token: 't', user: { id: 2, name: 'Marta Ribeiro', email: 'marta@ua.test', roles } })
    // Only the accounts list answers; every other panel gets a 404 and shows its own error.
    mockApi(created)
    render(<App />)
  }

  it('shows the panel to the manager', async () => {
    openManagement(['MANAGER'])
    expect(await screen.findByRole('region', { name: 'Contas da equipa' })).toBeInTheDocument()
  })

  it('does not show it to the fleet operator', () => {
    openManagement(['OPERATOR'])
    expect(screen.queryByRole('region', { name: 'Contas da equipa' })).not.toBeInTheDocument()
  })
})
