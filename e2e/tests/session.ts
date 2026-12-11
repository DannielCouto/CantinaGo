import { expect, type Page } from '@playwright/test'

/** Password of the seeded synthetic accounts (*@ua.test); docker-compose.yml defaults it to "cantinago". */
export const DEMO_PASSWORD = process.env.E2E_DEMO_PASSWORD ?? 'cantinago'

/** What a user with several roles came to do: the buttons of the space chooser (frontend/src/spaces.ts). */
export type SpaceAction = 'Encomendar' | 'Fazer entregas' | 'Gerir o ponto de venda' | 'Gerir o serviço'

/**
 * Logs in from the home page. When the account has more than one space, picks the given one;
 * an account with a single space goes straight into it.
 */
export async function logIn(page: Page, email: string, space?: SpaceAction) {
  await page.goto('/')
  const form = page.getByRole('form', { name: 'Entrar' })
  await form.getByLabel('Email').fill(email)
  await form.getByLabel('Palavra-passe').fill(DEMO_PASSWORD)
  await form.getByRole('button', { name: 'Entrar' }).click()
  await expect(form).toBeHidden()
  if (space) {
    await page.getByRole('region', { name: 'Escolher o espaço' }).getByRole('button', { name: new RegExp(`^${space}`) }).click()
  }
}
