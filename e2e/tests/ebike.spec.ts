import { expect, test, type Page } from '@playwright/test'
import { logIn } from './session'

/**
 * Core flow "e-bike" (US7.1, US7.5, US7.6): a courier reserves an e-bike, unlocks it and returns it
 * at a station with a free dock, and gets the deposit back.
 */

/** Picks the first station that has a reservable e-bike and returns its name and the bike's code. */
async function stationWithAReservableBike(page: Page) {
  const browser = page.getByRole('region', { name: 'E-bikes por estação' })
  const station = browser.getByLabel('Estação')
  const names = await station.locator('option').allTextContents()
  for (const name of names) {
    await station.selectOption({ label: name })
    const bikes = browser.getByRole('list', { name: 'E-bikes reserváveis' })
    const none = browser.getByText('Nenhuma e-bike reservável nesta estação.')
    await expect(bikes.or(none)).toBeVisible()
    if (await bikes.isVisible()) {
      const code = (await bikes.locator('.code').first().textContent())?.trim()
      if (code) return { name, code }
    }
  }
  throw new Error('No station has a reservable e-bike (BR1: available and battery >= 20 %)')
}

test('a courier reserves, unlocks and returns an e-bike', async ({ page }) => {
  await logIn(page, 'tiago@ua.test', 'Fazer entregas')
  await page.getByRole('tab', { name: 'E-bike' }).click()

  const mine = page.getByRole('region', { name: 'A minha e-bike' })
  await expect(mine.getByText('Sem e-bike reservada nem em uso.')).toBeVisible()

  const { name: station, code } = await stationWithAReservableBike(page)

  // Reserve (US7.1, BR1).
  await page.getByRole('button', { name: `Reservar ${code}` }).click()
  await expect(mine.getByText(`Reserva ativa: ${code}`)).toBeVisible()

  // Unlock the reserved bike: the rental starts and the deposit is charged (BR4).
  await mine.getByRole('button', { name: `Desbloquear ${code}` }).click()
  await expect(mine.getByText(`Em uso: ${code}`)).toBeVisible()

  // Return it at the same station, which now has a free dock (US7.5, BR3).
  await mine.getByLabel('Estação de devolução').selectOption({ label: station })
  await mine.getByRole('button', { name: 'Devolver' }).click()

  const summary = mine.getByRole('status')
  await expect(summary).toContainText(`Devolveste a ${code}`)
  await expect(summary).toContainText('depósito devolvido')
  await expect(mine.getByText('Sem e-bike reservada nem em uso.')).toBeVisible()

  // The rental shows in the history (US9.4).
  await expect(page.getByRole('list', { name: 'Usos anteriores' })).toContainText(code)
})
