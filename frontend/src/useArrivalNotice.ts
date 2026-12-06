import { useEffect, useRef, useState } from 'react'
import type { Order } from './api'

/** The browser's notifications, when it has them (not in every browser, nor in jsdom). */
function notifications(): typeof Notification | null {
  return typeof Notification === 'function' ? Notification : null
}

/**
 * SCRUM-39 (US3.6): a browser notification, once per order, when its courier starts arriving.
 * {@code canAsk}: the customer has not yet allowed or refused them.
 */
export function useArrivalNotice(orders: Order[]) {
  const notified = useRef(new Set<number>())
  const [permission, setPermission] = useState(() => notifications()?.permission ?? 'denied')

  useEffect(() => {
    const api = notifications()
    for (const o of orders) {
      if (!o.courierArriving || notified.current.has(o.id)) continue
      notified.current.add(o.id)
      if (api?.permission === 'granted') {
        const notice = new api('O estafeta está a chegar', {
          body: `Pedido #${o.id} · ${o.vendorName}`,
          tag: `arriving-${o.id}`,
        })
        // Clicking it brings the order back on screen.
        notice.onclick = () => window.focus()
      }
    }
  }, [orders])

  async function ask() {
    const api = notifications()
    if (!api) return
    setPermission(await api.requestPermission())
  }

  return { canAsk: permission === 'default', ask }
}
