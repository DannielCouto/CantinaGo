import { render, screen } from '@testing-library/react'
import QRCode from 'qrcode'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import QrReader from './QrReader'

/** What the camera would see: the QR the courier shows, drawn as pixels. */
function picture(text: string) {
  const { modules } = QRCode.create(text)
  const scale = 4
  const margin = 4
  const size = (modules.size + 2 * margin) * scale
  const data = new Uint8ClampedArray(size * size * 4).fill(255)
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const row = Math.floor(y / scale) - margin
      const col = Math.floor(x / scale) - margin
      const inside = row >= 0 && col >= 0 && row < modules.size && col < modules.size
      if (inside && modules.get(row, col)) data.fill(0, (y * size + x) * 4, (y * size + x) * 4 + 3)
    }
  }
  return { data, width: size, height: size }
}

const stop = vi.fn()
let seen = picture('t')

function cameraSees(text: string) {
  seen = picture(text)
  vi.stubGlobal('navigator', {
    mediaDevices: { getUserMedia: vi.fn(async () => ({ getTracks: () => [{ stop }] })) },
  })
}

beforeEach(() => {
  stop.mockClear()
  vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
  vi.spyOn(HTMLVideoElement.prototype, 'videoWidth', 'get').mockImplementation(() => seen.width)
  vi.spyOn(HTMLVideoElement.prototype, 'videoHeight', 'get').mockImplementation(() => seen.height)
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(
    () => ({ drawImage: () => undefined, getImageData: () => seen }) as unknown as null,
  )
})

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('QrReader (US4.3)', () => {
  it('reads the pickup QR once and turns the camera off', async () => {
    cameraSees('Zk3_pickup-token-abc')
    const onRead = vi.fn()

    render(<QrReader onRead={onRead} />)

    await vi.waitFor(() => expect(onRead).toHaveBeenCalledWith('Zk3_pickup-token-abc'))
    expect(stop).toHaveBeenCalled()
    await new Promise((resolve) => setTimeout(resolve, 500))
    expect(onRead).toHaveBeenCalledTimes(1)
  })

  it('turns the camera off when closed before reading', async () => {
    cameraSees('t')
    seen = { data: new Uint8ClampedArray(40 * 40 * 4).fill(255), width: 40, height: 40 }
    const onRead = vi.fn()

    const { unmount } = render(<QrReader onRead={onRead} />)
    await vi.waitFor(() => expect(HTMLMediaElement.prototype.play).toHaveBeenCalled())
    unmount()

    expect(stop).toHaveBeenCalled()
    expect(onRead).not.toHaveBeenCalled()
  })

  it('says so when the camera cannot be used', async () => {
    vi.stubGlobal('navigator', {
      mediaDevices: { getUserMedia: vi.fn(async () => Promise.reject(new Error('NotAllowedError'))) },
    })

    render(<QrReader onRead={vi.fn()} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível abrir a câmara')
  })

  it('says so when the browser gives no camera access (no HTTPS)', async () => {
    vi.stubGlobal('navigator', {})

    render(<QrReader onRead={vi.fn()} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível abrir a câmara')
  })
})
