import jsQR from 'jsqr'
import { useEffect, useRef, useState } from 'react'

interface Props {
  /** Called once, with the text of the first QR seen. */
  onRead: (text: string) => void
}

const SCAN_MS = 200

/** US4.3: reads a QR with the device's camera. Browsers only give the camera on HTTPS or localhost. */
export default function QrReader({ onRead }: Props) {
  const video = useRef<HTMLVideoElement>(null)
  // The panel renders again on every refresh; the camera must not restart with it.
  const onReadRef = useRef(onRead)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    onReadRef.current = onRead
  }, [onRead])

  useEffect(() => {
    let active = true
    let stream: MediaStream | null = null
    let timer: ReturnType<typeof setInterval> | undefined
    const canvas = document.createElement('canvas')

    function stop() {
      active = false
      clearInterval(timer)
      stream?.getTracks().forEach((t) => t.stop())
    }

    function scan() {
      const v = video.current
      const context = canvas.getContext('2d', { willReadFrequently: true })
      if (!v || !context || v.videoWidth === 0) return
      canvas.width = v.videoWidth
      canvas.height = v.videoHeight
      context.drawImage(v, 0, 0)
      const image = context.getImageData(0, 0, canvas.width, canvas.height)
      const found = jsQR(image.data, image.width, image.height)
      if (!found?.data) return
      stop()
      onReadRef.current(found.data)
    }

    async function start() {
      const opened = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
      stream = opened
      if (!active || !video.current) {
        stop()
        return
      }
      video.current.srcObject = opened
      await video.current.play()
      if (active) timer = setInterval(scan, SCAN_MS)
    }

    start().catch(() => {
      if (!active) return
      stop()
      setFailed(true)
    })
    return stop
  }, [])

  if (failed) {
    return (
      <p role="alert" className="error">
        Não foi possível abrir a câmara. Escreve o código que está por baixo do QR.
      </p>
    )
  }
  return <video ref={video} className="qr-reader" aria-label="Câmara a ler o QR" muted playsInline />
}
