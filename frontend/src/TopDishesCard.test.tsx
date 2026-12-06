import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import TopDishesCard from './TopDishesCard'

afterEach(() => vi.unstubAllGlobals())

const week = [
  { productId: 21, name: 'Sopa do dia', quantity: 3, orders: 3 },
  { productId: 20, name: 'Francesinha', quantity: 2, orders: 1 },
]
const month = [{ productId: 20, name: 'Francesinha', quantity: 6, orders: 2 }]

describe('TopDishesCard (SCRUM-64)', () => {
  it('shows the most ordered dishes of the last week, in order', async () => {
    const fetchMock = vi.fn(async () => Response.json(week))
    vi.stubGlobal('fetch', fetchMock)

    render(<TopDishesCard token="t" vendorId={2} />)

    const list = await screen.findByRole('list', { name: 'Pratos mais pedidos' })
    const items = within(list).getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Sopa do dia')
    expect(items[0]).toHaveTextContent('3 pratos em 3 pedidos')
    expect(items[1]).toHaveTextContent('2 pratos em 1 pedido')
    expect(fetchMock).toHaveBeenCalledWith('/api/vendors/2/top-dishes?days=7', expect.anything())
  })

  it('switches to the last month', async () => {
    const fetchMock = vi.fn(async (url: string) => Response.json(url.endsWith('days=30') ? month : week))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    render(<TopDishesCard token="t" vendorId={2} />)
    await screen.findByText('Sopa do dia')
    await user.selectOptions(screen.getByLabelText('Período'), '30')

    expect(await screen.findByText('6 pratos em 2 pedidos')).toBeInTheDocument()
    expect(screen.queryByText('Sopa do dia')).not.toBeInTheDocument()
  })

  it('says when nothing was ordered', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json([])))

    render(<TopDishesCard token="t" vendorId={2} />)

    expect(await screen.findByText('Sem pedidos neste período.')).toBeInTheDocument()
  })
})
