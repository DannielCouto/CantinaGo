import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { Role } from './api'
import { ALL_ROLES, OPERATIONAL_ROLES } from './roles'
import { saveSession } from './session'
import TeamAccountsPanel from './TeamAccountsPanel'

const rita = { id: 20, name: 'Rita Nunes', email: 'rita.nunes@ua.test', roles: ['TECHNICIAN'] }
const carlos = { id: 21, name: 'Carlos Dias', email: 'carlos.dias@ua.test', roles: ['STAFF', 'COURIER'] }

type Handler = (init?: RequestInit) => Response

function mockApi(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const handler = routes[`${init?.method ?? 'GET'} ${url}`]
    return handler ? handler(init) : new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const created = { 'GET /api/users/created': () => Response.json([]) }
const csv = () => new File(['name,email,password,roles\n'], 'contas.csv', { type: 'text/csv' })

async function upload() {
  const user = userEvent.setup()
  await user.upload(screen.getByLabelText('Ficheiro CSV'), csv())
  await user.click(screen.getByRole('button', { name: 'Importar' }))
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('AccountsImport (SCRUM-1133)', () => {
  it('uploads the CSV and adds the created accounts to the list', async () => {
    const fetchMock = mockApi({ ...created, 'POST /api/users/import': () => Response.json([rita, carlos], { status: 201 }) })
    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} canImport />)
    await screen.findByText('Ainda não criaste contas.')

    await upload()

    const [, init] = fetchMock.mock.calls.find(([u]) => u === '/api/users/import')!
    expect(init?.body).toBeInstanceOf(FormData)
    expect((init!.body as FormData).get('file')).toHaveProperty('name', 'contas.csv')
    expect(await screen.findByText('2 contas criadas.')).toBeInTheDocument()
    const list = screen.getByRole('list', { name: 'Contas criadas' })
    expect(within(list).getAllByRole('listitem').map((li) => li.querySelector('strong')?.textContent)).toEqual([
      'Carlos Dias',
      'Rita Nunes',
    ])
  })

  it('needs a file before importing', () => {
    mockApi(created)
    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} canImport />)

    expect(screen.getByRole('button', { name: 'Importar' })).toBeDisabled()
  })

  it('lists the wrong lines in Portuguese and creates nothing', async () => {
    mockApi({
      ...created,
      'POST /api/users/import': () =>
        Response.json(
          {
            status: 400,
            detail: 'The accounts file has 2 error(s); no account was created',
            errors: [
              { line: 3, code: 'PASSWORD_TOO_SHORT', message: 'The password needs at least 8 characters' },
              { line: 4, code: 'EMAIL_TAKEN', message: 'Email fernanda@ua.test is already in use' },
            ],
          },
          { status: 400 },
        ),
    })
    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} canImport />)
    await screen.findByText('Ainda não criaste contas.')

    await upload()

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Nenhuma conta foi criada')
    const lines = within(alert).getAllByRole('listitem').map((li) => li.textContent)
    expect(lines).toEqual([
      'Linha 3: a palavra-passe tem menos de 8 caracteres',
      'Linha 4: já existe uma conta com este email',
    ])
    expect(screen.getByText('Ainda não criaste contas.')).toBeInTheDocument()
  })

  it('reports a problem with the whole file without a line number', async () => {
    mockApi({
      ...created,
      'POST /api/users/import': () =>
        Response.json({ status: 400, errors: [{ line: 0, code: 'EMPTY', message: 'The file has no accounts' }] }, { status: 400 }),
    })
    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} canImport />)

    await upload()

    expect(await screen.findByRole('alert')).toHaveTextContent('Ficheiro: o ficheiro não tem contas')
  })

  it('offers a template to download', () => {
    mockApi(created)
    render(<TeamAccountsPanel token="t" assignable={ALL_ROLES} canImport />)

    const link = screen.getByRole('link', { name: 'Descarregar modelo' })
    expect(link).toHaveAttribute('download', 'contas-modelo.csv')
    expect(decodeURIComponent(link.getAttribute('href') ?? '')).toContain('name,email,password,roles')
  })

  it('is not offered to the manager', () => {
    mockApi(created)
    render(<TeamAccountsPanel token="t" assignable={OPERATIONAL_ROLES} />)

    expect(screen.queryByRole('form', { name: 'Importar contas' })).not.toBeInTheDocument()
    expect(screen.getByRole('form', { name: 'Criar conta' })).toBeInTheDocument()
  })
})

describe('Who can import accounts (SCRUM-1133)', () => {
  function openManagement(roles: Role[]) {
    saveSession({ token: 't', user: { id: 1, name: 'Administrador', email: 'admin@ua.test', roles } })
    mockApi(created)
    render(<App />)
  }

  it('the administrator', async () => {
    openManagement(['ADMIN'])
    expect(await screen.findByRole('form', { name: 'Importar contas' })).toBeInTheDocument()
  })

  it('not the manager', async () => {
    openManagement(['MANAGER'])
    await screen.findByRole('region', { name: 'Contas da equipa' })
    expect(screen.queryByRole('form', { name: 'Importar contas' })).not.toBeInTheDocument()
  })
})
