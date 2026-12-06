import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import OrderHoursForm from './OrderHoursForm'

const crasto = {
  id: 2,
  name: 'Cantina do Crasto',
  openNow: true,
  windows: [
    { opensAt: '11:30:00', closesAt: '14:30:00' },
    { opensAt: '19:00:00', closesAt: '21:00:00' },
  ],
  orderWindows: [
    { opensAt: '11:30:00', closesAt: '14:30:00' },
    { opensAt: '19:00:00', closesAt: '21:00:00' },
  ],
}

function stubSave(response: () => Response) {
  const fetchMock = vi.fn(async () => response())
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function sentBody(fetchMock: ReturnType<typeof stubSave>) {
  const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
  return { url, method: init.method, body: JSON.parse(String(init.body)) }
}

afterEach(() => vi.unstubAllGlobals())

describe('OrderHoursForm (SCRUM-33)', () => {
  it('shows the ordering hours of each service period', () => {
    render(<OrderHoursForm token="t" vendor={crasto} onSaved={vi.fn()} />)

    expect(screen.getByRole('checkbox', { name: 'Aceitar encomendas entre 11:30 e 14:30' })).toBeChecked()
    expect(screen.getByLabelText('Desde (11:30–14:30)')).toHaveValue('11:30')
    expect(screen.getByLabelText('Até (11:30–14:30)')).toHaveValue('14:30')
    expect(screen.getByLabelText('Até (19:00–21:00)')).toHaveValue('21:00')
  })

  it('saves narrower hours and no dinner orders', async () => {
    const saved = { ...crasto, orderWindows: [{ opensAt: '12:00:00', closesAt: '13:30:00' }] }
    const fetchMock = stubSave(() => Response.json(saved))
    const onSaved = vi.fn()
    const user = userEvent.setup()

    render(<OrderHoursForm token="t" vendor={crasto} onSaved={onSaved} />)
    await user.clear(screen.getByLabelText('Desde (11:30–14:30)'))
    await user.type(screen.getByLabelText('Desde (11:30–14:30)'), '12:00')
    await user.clear(screen.getByLabelText('Até (11:30–14:30)'))
    await user.type(screen.getByLabelText('Até (11:30–14:30)'), '13:30')
    await user.click(screen.getByRole('checkbox', { name: 'Aceitar encomendas entre 19:00 e 21:00' }))
    await user.click(screen.getByRole('button', { name: 'Guardar horário' }))

    expect(sentBody(fetchMock)).toEqual({
      url: '/api/vendors/2/order-hours',
      method: 'PUT',
      body: { windows: [{ opensAt: '12:00', closesAt: '13:30' }] },
    })
    expect(onSaved).toHaveBeenCalledWith(saved)
    expect(await screen.findByRole('status')).toHaveTextContent('Horário de encomendas guardado.')
  })

  it('disables the times of a period without orders', async () => {
    const user = userEvent.setup()
    render(<OrderHoursForm token="t" vendor={crasto} onSaved={vi.fn()} />)

    await user.click(screen.getByRole('checkbox', { name: 'Aceitar encomendas entre 19:00 e 21:00' }))

    expect(screen.getByLabelText('Desde (19:00–21:00)')).toBeDisabled()
    expect(screen.getByLabelText('Até (19:00–21:00)')).toBeDisabled()
  })

  it('a period with no ordering window starts unchecked', () => {
    render(
      <OrderHoursForm token="t" vendor={{ ...crasto, orderWindows: [crasto.orderWindows[0]] }} onSaved={vi.fn()} />,
    )

    expect(screen.getByRole('checkbox', { name: 'Aceitar encomendas entre 19:00 e 21:00' })).not.toBeChecked()
  })

  it('says why the hours were refused', async () => {
    stubSave(() => Response.json({ detail: 'Orders are taken only within the service hours' }, { status: 400 }))
    const user = userEvent.setup()

    render(<OrderHoursForm token="t" vendor={crasto} onSaved={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Guardar horário' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Orders are taken only within the service hours')
  })
})
