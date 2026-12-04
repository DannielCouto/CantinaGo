import QRCode from 'qrcode'
import { useEffect, useState } from 'react'

interface Props {
  orderId: number
  token: string
}

/** US4.3: the courier shows this QR at the counter; the staff's reader types the token. */
export default function PickupQr({ orderId, token }: Props) {
  const [src, setSrc] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    QRCode.toDataURL(token, { margin: 1, width: 160 })
      .then((url) => active && setSrc(url))
      .catch(() => active && setSrc(null))
    return () => {
      active = false
    }
  }, [token])

  return (
    <figure className="qr">
      {/* One element throughout: the src arrives once the QR is drawn, without swapping nodes. */}
      <img src={src ?? undefined} alt={`QR de recolha do pedido ${orderId}`} width={160} height={160} />
      <figcaption className="muted">Mostra no balcão · {token}</figcaption>
    </figure>
  )
}
