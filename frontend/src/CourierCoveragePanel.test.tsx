import { render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CourierCoveragePanel from './CourierCoveragePanel'

const HOURS = [8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21]
const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']

function grid(minimum: number, monday: number[]) {
  return {
    minimum,
    hours: HOURS,
    days: DAYS.map((day) => ({ day, counts: day === 'MONDAY' ? monday : HOURS.map(() => minimum) })),
  }
}

function mockApi(body: unknown, status = 200) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) =>
      url === '/api/kpis/couriers-per-hour' ? Response.json(body, { status }) : new Response('not found', { status: 404 }),
    ),
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('CourierCoveragePanel (US5.3)', () => {
  it('shows the couriers expected per weekday and hour', async () => {
    mockApi(grid(2, [0, 0, 0, 1, 3, 2, 0, 0, 0, 0, 0, 0, 0, 0]))

    render(<CourierCoveragePanel token="t" />)

    const table = await screen.findByRole('table', { name: 'Estafetas previstos por hora' })
    const monday = within(table).getByRole('row', { name: /Segunda/ })
    const cells = within(monday).getAllByRole('cell')
    expect(cells).toHaveLength(14)
    expect(cells[4]).toHaveTextContent('3')
    expect(within(table).getAllByRole('columnheader')[1]).toHaveTextContent('08h')
  })

  it('marks the hours with fewer couriers than the minimum', async () => {
    mockApi(grid(2, [2, 2, 2, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 0]))

    render(<CourierCoveragePanel token="t" />)

    const table = await screen.findByRole('table', { name: 'Estafetas previstos por hora' })
    const cells = within(within(table).getByRole('row', { name: /Segunda/ })).getAllByRole('cell')
    expect(cells[3]).toHaveClass('short')
    expect(cells[3]).toHaveTextContent('1 em falta')
    expect(cells[4]).not.toHaveClass('short')
    expect(cells[13]).toHaveClass('short')
    expect(screen.getByText('2 horas com menos de 2 estafetas.')).toBeInTheDocument()
  })

  it('says when no hour is short', async () => {
    mockApi(grid(2, HOURS.map(() => 2)))

    render(<CourierCoveragePanel token="t" />)

    expect(await screen.findByText('Nenhuma hora com menos de 2 estafetas.')).toBeInTheDocument()
  })

  it('shows an error when it cannot load', async () => {
    mockApi({ detail: 'boom' }, 500)

    render(<CourierCoveragePanel token="t" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os estafetas previstos.')
  })
})
