import { expect, test } from '@playwright/test'
import { logIn } from './session'

/**
 * Core flow "maintenance" (US7.10, US7.11): the operator opens a ticket for an e-bike and assigns it
 * to a technician; the technician closes it with the intervention and the e-bike is back in service.
 */

// EB-27 (Reitoria) is available in the reference data and is not the one the e-bike flow uses.
const CODE = 'EB-27'

test('an operator opens a ticket, the technician closes it and the e-bike is back in service', async ({ page }) => {
  // --- 1. The operator opens the ticket -----------------------------------------------------------
  await logIn(page, 'sofia@ua.test')
  const tickets = page.getByRole('region', { name: 'Tickets de manutenção' })

  await tickets.getByLabel('E-bike').fill(CODE)
  await tickets.getByLabel('Gravidade').selectOption({ label: 'Crítico (4 h)' })
  await tickets.getByLabel('Descrição').fill('Bateria não carrega')
  await tickets.getByRole('button', { name: 'Abrir ticket' }).click()

  await tickets.getByLabel(`Técnico para ${CODE}`).selectOption({ label: 'João Pereira' })
  await expect(tickets.getByText('Atribuído a João Pereira')).toBeVisible()

  // --- 2. The technician closes it ----------------------------------------------------------------
  await page.getByRole('button', { name: 'Sair' }).click()
  await logIn(page, 'joao@ua.test')
  const mine = page.getByRole('region', { name: 'Os meus tickets' })

  await mine.getByLabel(`Intervenção em ${CODE}`).fill('troca de bateria')
  await mine.getByRole('button', { name: `Fechar ticket de ${CODE}` }).click()

  // --- 3. The e-bike is back in service -----------------------------------------------------------
  await expect(mine.getByRole('status')).toContainText(`${CODE} de volta ao serviço`)
})
