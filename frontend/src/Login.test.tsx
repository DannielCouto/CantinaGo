import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { User } from './api'
import { loadSession, saveSession } from './session'

const tiago: User = { id: 6, name: 'Tiago Almeida', email: 'tiago@ua.test', roles: ['COURIER', 'CUSTOMER'] }

function mockApi(login: (body: { email: string; password: string }) => Response) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    if (url === '/api/auth/login') return login(JSON.parse(String(init?.body)))
    if (url === '/api/stations') return Response.json([])
    if (url === '/api/vendors') return Response.json([])
    return new Response('not found', { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('Login (US1.1)', () => {
  it('logs in and shows who is logged in', async () => {
    const fetchMock = mockApi(() => Response.json({ token: 'jwt-token', user: tiago }))
    const user = userEvent.setup()

    render(<App />)
    await user.type(screen.getByLabelText('Email'), 'tiago@ua.test')
    await user.type(screen.getByLabelText('Palavra-passe'), 'segredo')
    await user.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Tiago Almeida')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/auth/login', expect.objectContaining({ method: 'POST' }))
    expect(screen.queryByLabelText('Palavra-passe')).not.toBeInTheDocument()
  })

  it('shows the problem detail when the password is wrong', async () => {
    mockApi(() =>
      Response.json({ status: 401, detail: 'Invalid email or password' }, { status: 401 }),
    )
    const user = userEvent.setup()

    render(<App />)
    await user.type(screen.getByLabelText('Email'), 'tiago@ua.test')
    await user.type(screen.getByLabelText('Palavra-passe'), 'errada')
    await user.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Email ou palavra-passe errados')
  })

  it('logs out', async () => {
    mockApi(() => Response.json({ token: 'jwt-token', user: tiago }))
    const user = userEvent.setup()

    render(<App />)
    await user.type(screen.getByLabelText('Email'), 'tiago@ua.test')
    await user.type(screen.getByLabelText('Palavra-passe'), 'segredo')
    await user.click(screen.getByRole('button', { name: 'Entrar' }))
    await user.click(await screen.findByRole('button', { name: 'Sair' }))

    expect(screen.getByLabelText('Palavra-passe')).toBeInTheDocument()
  })

  it('goes back to the login when the API no longer accepts the session', async () => {
    saveSession({ token: 'old', user: { ...tiago, roles: ['CUSTOMER'] } })
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        if (url === '/api/auth/login') return Response.json({ token: 'new', user: { ...tiago, roles: ['CUSTOMER'] } })
        if (url === '/api/stations' || url === '/api/vendors') return Response.json([])
        const { Authorization } = (init?.headers ?? {}) as Record<string, string>
        return Authorization === 'Bearer new' ? Response.json([]) : Response.json({ status: 401 }, { status: 401 })
      }),
    )
    const user = userEvent.setup()

    render(<App />)
    expect(await screen.findByRole('alert')).toHaveTextContent('A tua sessão expirou. Entra outra vez.')
    expect(loadSession()).toBeNull()
    await user.type(screen.getByLabelText('Email'), 'tiago@ua.test')
    await user.type(screen.getByLabelText('Palavra-passe'), 'segredo')
    await user.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Tiago Almeida')).toBeInTheDocument()
    expect(screen.queryByText(/sessão expirou/)).not.toBeInTheDocument()
  })

  it('keeps the new session when a request of the old one is refused late', async () => {
    let refuseOld: () => void = () => {}
    const held = new Promise<void>((resolve) => (refuseOld = resolve))
    saveSession({ token: 'old', user: { ...tiago, roles: ['CUSTOMER'] } })
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        if (url === '/api/auth/login') return Response.json({ token: 'new', user: { ...tiago, roles: ['CUSTOMER'] } })
        if (url === '/api/stations' || url === '/api/vendors') return Response.json([])
        const { Authorization } = (init?.headers ?? {}) as Record<string, string>
        if (Authorization === 'Bearer new') return Response.json([])
        await held
        return Response.json({ status: 401 }, { status: 401 })
      }),
    )
    const user = userEvent.setup()

    render(<App />)
    await user.click(screen.getByRole('button', { name: 'Sair' }))
    await user.type(screen.getByLabelText('Email'), 'tiago@ua.test')
    await user.type(screen.getByLabelText('Palavra-passe'), 'segredo')
    await user.click(screen.getByRole('button', { name: 'Entrar' }))
    await screen.findByText('Tiago Almeida')
    await act(async () => {
      refuseOld()
      await new Promise((resolve) => setTimeout(resolve, 20))
    })

    expect(screen.getByText('Tiago Almeida')).toBeInTheDocument()
  })
})
