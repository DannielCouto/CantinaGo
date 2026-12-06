import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CustomerPanel from './CustomerPanel'

const pickedUp = {
  id: 101,
  vendorId: 2,
  vendorName: 'Cantina do Crasto',
  status: 'PICKED_UP',
  lines: [{ productId: 20, productName: 'Francesinha', unitPrice: 4.5, quantity: 1 }],
  locationKind: 'CAMPUS',
  location: 'Edifício 4 — DETI, 4.2.15',
  deliverAt: '2026-11-24T13:05:00Z',
  createdAt: '2026-11-24T10:50:00Z',
  itemsTotal: 4.5,
  deliveryFee: 1.5,
  tip: 0,
  total: 6,
  paymentMethod: 'MBWAY',
  deliveryCode: '4821',
  courierArriving: false,
}

type Handler = () => Response

function mockApi(orders: () => unknown[]) {
  const routes: Record<string, Handler> = {
    'GET /api/vendors': () => Response.json([]),
    'GET /api/buildings': () => Response.json([]),
    'GET /api/orders': () => Response.json(orders()),
  }
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const handler = routes[`${init?.method ?? 'GET'} ${url}`]
      return handler ? handler() : new Response('not found', { status: 404 })
    }),
  )
}

/** A stand-in for the browser's Notification API, which jsdom does not have. */
function stubNotifications(permission: NotificationPermission) {
  const shown: { title: string; body?: string }[] = []
  const instances: { onclick: (() => void) | null }[] = []
  class FakeNotification {
    onclick: (() => void) | null = null
    static permission = permission
    static requestPermission = vi.fn(async () => {
      FakeNotification.permission = 'granted'
      return 'granted' as NotificationPermission
    })
    constructor(title: string, options?: NotificationOptions) {
      shown.push({ title, body: options?.body })
      instances.push(this)
    }
  }
  vi.stubGlobal('Notification', FakeNotification)
  return { shown, instances, requestPermission: FakeNotification.requestPermission }
}

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

async function openMyOrders(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole('tab', { name: /Os meus pedidos/ }))
}

describe('Arrival notice (SCRUM-39)', () => {
  it('tells the customer on the order that the courier is arriving', async () => {
    stubNotifications('denied')
    mockApi(() => [{ ...pickedUp, courierArriving: true }])
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await openMyOrders(user)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(await within(card).findByText(/O estafeta está a chegar/)).toBeInTheDocument()
    expect(card).toHaveTextContent('Código de entrega: 4821')
  })

  it('says nothing while the courier is still away', async () => {
    stubNotifications('denied')
    mockApi(() => [pickedUp])
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await openMyOrders(user)

    const card = await screen.findByRole('region', { name: 'Pedido 101' })
    expect(within(card).queryByText(/O estafeta está a chegar/)).not.toBeInTheDocument()
  })

  it('notifies once when the courier starts arriving, even on another tab', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const { shown, instances } = stubNotifications('granted')
    const focus = vi.spyOn(window, 'focus').mockImplementation(() => undefined)
    let arriving = false
    mockApi(() => [{ ...pickedUp, courierArriving: arriving }])

    render(<CustomerPanel token="t" />)
    await act(async () => {
      await vi.advanceTimersByTimeAsync(0)
    })
    expect(shown).toHaveLength(0)

    arriving = true
    await act(async () => {
      await vi.advanceTimersByTimeAsync(5000)
    })
    await act(async () => {
      await vi.advanceTimersByTimeAsync(5000)
    })

    expect(shown).toEqual([{ title: 'O estafeta está a chegar', body: 'Pedido #101 · Cantina do Crasto' }])
    instances[0].onclick?.()
    expect(focus).toHaveBeenCalled()
  })

  it('asks for permission only when the customer chooses to', async () => {
    const { requestPermission, shown } = stubNotifications('default')
    mockApi(() => [{ ...pickedUp, courierArriving: true }])
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await openMyOrders(user)
    expect(requestPermission).not.toHaveBeenCalled()
    expect(shown).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Avisar-me quando o estafeta estiver a chegar' }))

    expect(requestPermission).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('button', { name: /Avisar-me/ })).not.toBeInTheDocument()
  })

  it('works without the Notification API', async () => {
    mockApi(() => [{ ...pickedUp, courierArriving: true }])
    vi.stubGlobal('Notification', undefined)
    const user = userEvent.setup()

    render(<CustomerPanel token="t" />)
    await openMyOrders(user)

    expect(await screen.findByText(/O estafeta está a chegar/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Avisar-me/ })).not.toBeInTheDocument()
  })
})
