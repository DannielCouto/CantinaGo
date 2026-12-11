import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import AddressMapPicker from './AddressMapPicker'
import type { Point } from './geo'

const area = { serviceRadiusKm: 2.0, campusLatitude: 40.63128, campusLongitude: -8.65744 }

/** The latitude {@code km} north of the campus centre, as the backend builds its BR10 boundary cases. */
function northKm(km: number) {
  return String(area.campusLatitude + ((km / 6371.0) * 180) / Math.PI)
}

function Harness({ onChange = () => undefined }: { onChange?: (p: Point) => void }) {
  const [value, setValue] = useState<Point | null>(null)
  return (
    <AddressMapPicker
      area={area}
      buildings={[]}
      value={value}
      onChange={(p) => {
        setValue(p)
        onChange(p)
      }}
    />
  )
}

async function typeCoordinates(latitude: string, longitude: string) {
  const user = userEvent.setup()
  await user.click(screen.getByText('Indicar coordenadas'))
  await user.type(screen.getByLabelText('Latitude'), latitude)
  await user.type(screen.getByLabelText('Longitude'), longitude)
}

describe('AddressMapPicker (US3.1)', () => {
  it('marks the point the customer clicks', () => {
    const onChange = vi.fn()
    render(<Harness onChange={onChange} />)

    const map = screen.getByRole('img', { name: 'Local de entrega: por marcar' })
    map.getBoundingClientRect = () => ({ left: 0, top: 0, width: 400, height: 400 }) as DOMRect
    fireEvent.click(map, { clientX: 200, clientY: 150 }) // north of the centre

    const p = onChange.mock.calls[0][0] as Point
    expect(p.longitude).toBeCloseTo(area.campusLongitude, 5)
    expect(p.latitude).toBeGreaterThan(area.campusLatitude)
    expect(map.querySelector('[data-pin]')).not.toBeNull()
    expect(map).toHaveAccessibleName(`Local de entrega: ${p.latitude.toFixed(5)}, ${p.longitude.toFixed(5)}`)
  })

  it('ignores a click before the map has a size', () => {
    const onChange = vi.fn()
    render(<Harness onChange={onChange} />)

    fireEvent.click(screen.getByRole('img', { name: /Local de entrega/ }), { clientX: 200, clientY: 150 })

    expect(onChange).not.toHaveBeenCalled()
  })

  it('counts a point at exactly the radius as inside (BR10)', async () => {
    render(<Harness />)

    await typeCoordinates(northKm(2.0), String(area.campusLongitude))

    expect(screen.getByText('Dentro da área de entrega (2,00 km do campus).')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('warns about a point just past the radius (BR10)', async () => {
    render(<Harness />)

    await typeCoordinates(northKm(2.01), String(area.campusLongitude))

    expect(screen.getByRole('alert')).toHaveTextContent(
      'Fora da área de entrega: 2,01 km do campus, o máximo é 2,0 km.',
    )
  })

  it('waits for both coordinates', async () => {
    const onChange = vi.fn()
    render(<Harness onChange={onChange} />)

    const user = userEvent.setup()
    await user.click(screen.getByText('Indicar coordenadas'))
    await user.type(screen.getByLabelText('Latitude'), '40.64')

    expect(onChange).not.toHaveBeenCalled()
  })
})
