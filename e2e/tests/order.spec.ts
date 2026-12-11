import { expect, test, type Page } from '@playwright/test'
import { logIn } from './session'

/**
 * Core flow "order" (US3.1-US3.3, US4.2, US4.3, US6.1, US3.7): the customer orders and pays, the
 * staff marks the order ready, the courier (on an e-bike, BR8) accepts it, the staff hands it over
 * with the courier's pickup QR, and the courier delivers it with the customer's code.
 * Each person has their own browser session, as in real life.
 */

/** The token of the session logged in on this page (frontend/src/session.ts). */
async function apiToken(page: Page): Promise<string> {
  const session = await page.evaluate(() => localStorage.getItem('cantinago.session'))
  return JSON.parse(session ?? '{}').token
}

test('an order goes from the customer to the canteen, the courier and back to the customer', async ({ browser }) => {
  const customer = await (await browser.newContext()).newPage()
  const staff = await (await browser.newContext()).newPage()
  const courier = await (await browser.newContext()).newPage()

  // --- The customer orders from the Cantina do Crasto for the next day, and pays ------------------
  await logIn(customer, 'ines@ua.test')
  const menus = customer.getByRole('region', { name: 'Ementas' })
  // The accessible name of these selects also holds their options, so find them by their label's text.
  await menus.locator('label', { hasText: /^\s*Ponto de venda/ }).locator('select').selectOption({ label: 'Cantina do Crasto' })
  // The next day, so the delivery time is always inside the ordering hours (BR15, BR16).
  await menus.locator('label', { hasText: /^\s*Dia/ }).locator('select').selectOption({ index: 1 })
  await menus.getByRole('list', { name: 'Ementa' }).getByRole('button', { name: /^Adicionar / }).first().click()

  const cart = customer.getByRole('region', { name: 'Carrinho' })
  await cart.getByLabel('No campus').check()
  await cart.getByLabel('Edifício').selectOption({ index: 1 })
  await cart.getByLabel('Sala').selectOption({ index: 1 })
  await expect(cart.getByLabel('Entregar às')).not.toHaveValue('')
  await cart.getByRole('button', { name: 'Encomendar' }).click()

  const placed = customer.getByRole('region', { name: /^Pedido \d+$/ }).first()
  const orderId = Number((await placed.getAttribute('aria-label'))?.replace('Pedido ', ''))
  const order = customer.getByRole('region', { name: `Pedido ${orderId}` })
  await order.getByRole('button', { name: 'Pagar com MB WAY' }).click()
  await expect(order.getByText('Pago', { exact: true })).toBeVisible()
  const deliveryCode = (await order.locator('.code-line strong').textContent())?.trim() ?? ''
  expect(deliveryCode).toMatch(/^\d{4}$/)

  // --- The staff marks it ready (US4.2) -----------------------------------------------------------
  await logIn(staff, 'fernanda@ua.test')
  await staff.getByRole('list', { name: 'Fila de pedidos' }).getByRole('button', { name: `Pronto #${orderId}` }).click()

  // --- The courier takes an e-bike (BR8) and accepts the order (US6.1) -----------------------------
  await logIn(courier, 'tiago@ua.test', 'Fazer entregas')
  await courier.getByRole('tab', { name: 'E-bike' }).click()
  const mine = courier.getByRole('region', { name: 'A minha e-bike' })
  await courier.getByRole('list', { name: 'E-bikes reserváveis' }).getByRole('button', { name: /^Desbloquear / }).first().click()
  await expect(mine.getByText(/^Em uso: /)).toBeVisible()

  await courier.getByRole('tab', { name: 'Entregas' }).click()
  const deliveries = courier.getByRole('region', { name: 'Entregas' })
  const available = deliveries.getByRole('switch', { name: 'Disponível para receber pedidos' })
  await expect(available).toBeEnabled()
  if (!(await available.isChecked())) await available.click()
  await deliveries.getByRole('button', { name: 'Procurar pedido' }).click()
  const offer = deliveries.getByRole('region', { name: 'Proposta' })
  await expect(offer).toContainText(`#${orderId}`)
  await offer.getByRole('button', { name: 'Aceitar' }).click()
  const delivery = deliveries.getByRole('region', { name: `Entrega ${orderId}` })
  await expect(delivery).toContainText('Recolher no balcão')

  // --- The staff reads the courier's pickup QR (US4.3) ---------------------------------------------
  // A browser test cannot point a camera at the screen, so it types what the QR holds, as the
  // staff page also allows.
  const res = await courier.request.get('/api/deliveries', {
    headers: { Authorization: `Bearer ${await apiToken(courier)}` },
  })
  const carried = (await res.json()) as { id: number; pickupToken: string }[]
  const pickupToken = carried.find((o) => o.id === orderId)?.pickupToken ?? ''
  expect(pickupToken).not.toBe('')
  await staff.reload()
  await staff.getByLabel(`QR do estafeta para #${orderId}`).fill(pickupToken)
  await staff.getByRole('button', { name: `Entregar #${orderId} ao estafeta` }).click()

  // --- The courier delivers it with the customer's code (US3.7) -------------------------------------
  await courier.reload()
  await expect(delivery).toContainText('A caminho do cliente')
  await delivery.getByLabel(`Código do cliente para o pedido ${orderId}`).fill(deliveryCode)
  await delivery.getByRole('button', { name: `Confirmar entrega ${orderId}` }).click()
  await expect(delivery).toBeHidden()

  // --- The customer sees it delivered (US3.5) ------------------------------------------------------
  await customer.reload()
  await customer.getByRole('tab', { name: /^Os meus pedidos/ }).click()
  await expect(customer.getByRole('region', { name: `Pedido ${orderId}` }).getByText('Entregue', { exact: true })).toBeVisible()

  // --- Leave the courier as found: return the e-bike ----------------------------------------------
  await courier.getByRole('tab', { name: 'E-bike' }).click()
  await mine.getByLabel('Estação de devolução').selectOption({ index: 1 })
  await mine.getByRole('button', { name: 'Devolver' }).click()
  await expect(mine.getByText('Sem e-bike reservada nem em uso.')).toBeVisible()
})
