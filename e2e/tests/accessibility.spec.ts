import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'
import { logIn, type SpaceAction } from './session'

/**
 * Accessibility of the main pages (Quality Manual 3.4, practice T8): no critical or serious axe
 * violations against WCAG 2.1 A and AA. Couriers and staff use the app on the move and at rush
 * hour, so contrast and touch targets matter most.
 */

const WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']

async function expectNoSeriousViolations(page: Page) {
  const { violations } = await new AxeBuilder({ page }).withTags(WCAG).analyze()
  const serious = violations
    .filter((v) => v.impact === 'critical' || v.impact === 'serious')
    .map((v) => `${v.impact}: ${v.id} (${v.help}) at ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)
  expect(serious, serious.join('\n')).toEqual([])
}

test('home page: menus and e-bikes by station', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('region', { name: 'E-bikes por estação' })).toBeVisible()
  await expectNoSeriousViolations(page)
})

const pages: { name: string; email: string; space?: SpaceAction; ready: (p: Page) => ReturnType<Page['getByRole']> }[] = [
  {
    name: 'search e-bikes (courier)',
    email: 'tiago@ua.test',
    space: 'Fazer entregas',
    ready: (p) => p.getByRole('tablist', { name: 'Espaço do estafeta' }),
  },
  {
    name: 'place an order (customer)',
    email: 'ines@ua.test',
    ready: (p) => p.getByRole('tablist', { name: 'Espaço do cliente' }),
  },
  {
    name: 'canteen queue (staff)',
    email: 'fernanda@ua.test',
    ready: (p) => p.getByRole('region', { name: 'Ponto de venda' }),
  },
  {
    name: 'fleet dashboard (operator)',
    email: 'sofia@ua.test',
    ready: (p) => p.getByRole('region', { name: 'Frota' }),
  },
]

for (const { name, email, space, ready } of pages) {
  test(`${name} page`, async ({ page }) => {
    await logIn(page, email, space)
    await expect(ready(page)).toBeVisible()
    await expectNoSeriousViolations(page)
  })
}
