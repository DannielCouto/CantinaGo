import { render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import PickupQr from './PickupQr'

describe('PickupQr (US4.3)', () => {
  it('draws the pickup token as a QR in the element shown from the start', async () => {
    render(<PickupQr orderId={101} token="pickup-token-abc" />)
    const qr = screen.getByRole('img', { name: 'QR de recolha do pedido 101' })

    await waitFor(() => expect(qr).toHaveAttribute('src', expect.stringMatching(/^data:image\/png;base64,/)))
    expect(qr).toBeInTheDocument()
    expect(screen.getByText(/pickup-token-abc/)).toBeInTheDocument()
  })
})
