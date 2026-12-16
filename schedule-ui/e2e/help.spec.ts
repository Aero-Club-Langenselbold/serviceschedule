import type { Page } from '@playwright/test'
import type { Role } from './support/mock-api'
import { expect, expectLogin, expectPath, isMobile, test } from './support/test'

const panel = (page: Page) => page.getByRole('dialog').filter({ has: page.locator('[data-help-content], [data-help-topics]') })

/** The "?" of the header, the only one without a fixed topic. */
const openHelp = (page: Page) => page.locator('header').first().getByRole('button', { name: 'Hilfe öffnen', exact: true }).click()

const PAGES: [Role, string, string][] = [
  ['user', '/', 'Startseite und Menü'],
  ['user', '/plan/availabilities/me/plan-open', 'Verfügbarkeiten eintragen'],
  ['user', '/maintenance/defects', 'Mängelbuch'],
  ['admin', '/members/list', 'Mitgliederliste'],
  ['admin', '/settings?tab=schedule', 'Dienstplan-Administration'],
]

test.describe('Hilfe', () => {
  for (const [role, path, title] of PAGES) {
    test(`öffnet auf ${path} das passende Thema`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto(path)
      await openHelp(page)
      await expect(panel(page).getByRole('heading', { name: title, exact: true }).first()).toBeVisible()
      await expect(panel(page).locator('[data-help-content]')).toBeVisible()
      await expect(page).toHaveURL(url => url.pathname === path.split('?')[0])
    })
  }

  test('öffnet im Dialog den passenden Abschnitt und lässt die Eingaben stehen', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/maintenance/defects')
    await page.getByRole('button', { name: 'Mangel melden' }).first().click()
    const form = page.locator('#defect-form')
    const title = form.locator('input[type="text"], input:not([type])').first()
    await title.fill('Haube klemmt')

    await page.getByRole('button', { name: 'Hilfe dazu öffnen' }).click()
    const section = panel(page).getByRole('heading', { name: 'Mangel melden' })
    // at the top of the panel, also once the picture above it has loaded
    await expect.poll(() => page.locator('[data-help-content] img').first().evaluate((image: HTMLImageElement) => image.naturalWidth)).toBeGreaterThan(0)
    await expect.poll(async () => (await section.boundingBox())!.y).toBeLessThan(150)

    // only the help closes
    await page.keyboard.press('Escape')
    await expect(page.locator('[data-help-content]')).toHaveCount(0)
    await expect(title).toHaveValue('Haube klemmt')

    await page.getByRole('button', { name: 'Hilfe dazu öffnen' }).click()
    await panel(page).getByRole('button', { name: 'Schließen' }).click()
    await expect(page.locator('[data-help-content]')).toHaveCount(0)
    await expect(title).toHaveValue('Haube klemmt')
  })

  test('springt in der Leiste zu anderen Themen und zur Übersicht', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/maintenance/defects')
    await openHelp(page)
    await panel(page).getByRole('button', { name: 'Logbuch' }).first().click()
    await expect(panel(page).getByRole('heading', { name: 'Logbuch', exact: true })).toBeVisible()
    await panel(page).getByRole('button', { name: 'Alle Themen' }).click()
    await expect(panel(page).locator('[data-help-topic="schedules/availabilities"]')).toBeVisible()
    await expectPath(page, '/maintenance/defects')
  })

  test('zeigt Bilder und findet Themen über die Suche', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/help')
    await page.locator('[data-help-search] input, input[data-help-search]').fill('seilriss')
    await expect(page.locator('[data-help-topic="operations/winch"]')).toBeVisible()
    await expect(page.locator('[data-help-topic="alarm/log"]')).toHaveCount(0)
    await page.locator('[data-help-topic="operations/winch"]').click()
    await expectPath(page, '/help/operations/winch')
    await expect.poll(() => page.locator('[data-help-content] img').first().evaluate((image: HTMLImageElement) => image.naturalWidth)).toBeGreaterThan(0)

    await page.goto('/help/operations/winch#training')
    await expect(page.locator('#training')).toBeInViewport()

    await page.goto('/help/gibt/es/nicht')
    await expect(page.locator('[data-help-not-found]')).toBeVisible()
  })

  test('wechselt mit der Sprache der Oberfläche', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/help/maintenance/defects')
    await expect(page.getByRole('heading', { level: 1, name: 'Mängelbuch' })).toBeVisible()
    await page.getByRole('button', { name: 'Sprache' }).click()
    await page.getByRole('menuitem').filter({ hasText: /eng/i }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Defect book' })).toBeVisible()
    await expect(page.locator('[data-help-content] img').first()).toHaveAttribute('src', /\/help\/en\//)
  })

  test('zeigt ohne Anmeldung nur die Themen zur Anmeldung', async ({ page }) => {
    await page.goto('/login')
    await openHelp(page)
    await expect(panel(page).locator('[data-help-content]')).toBeVisible()
    await panel(page).getByRole('button', { name: 'Alle Themen' }).click()
    const topics = panel(page).locator('[data-help-topic]')
    await expect(topics.first()).toBeVisible()
    expect((await topics.evaluateAll(items => items.map(item => item.getAttribute('data-help-topic')))).every(id => id!.startsWith('login/'))).toBe(true)

    await page.goto('/help/login/regular')
    await expect(page.locator('[data-help-content]')).toBeVisible()
    await page.goto('/help/maintenance/defects')
    await expectLogin(page, '/help/maintenance/defects')
  })

  test('ist im Kiosk erreichbar, ohne einen zweiten Tab zu öffnen', async ({ page }) => {
    await page.goto('/login')
    await page.getByRole('tab', { name: 'Kiosk' }).click()
    await page.locator('[data-kiosk-operation="flight"]').click()
    await page.getByRole('textbox', { name: 'E-Mail-Adresse', exact: true }).fill('user@example.org')
    await page.locator('[data-kiosk-pin] input[data-slot="base"]').first().click()
    await page.keyboard.type('123456')
    await expectPath(page, '/operations')
    await openHelp(page)
    await expect(panel(page).locator('[data-help-content]')).toBeVisible()
    await expect(page.locator('[data-help-page]')).toHaveCount(0)

    await page.goto('/help/operations/checklists')
    await expect(page.locator('[data-help-content]')).toBeVisible()
    await expect(page.locator('[data-help-print]')).toHaveCount(0)
  })

  test('das Inhaltsverzeichnis steht neben dem Thema, auf kleinen Bildschirmen führt ein Link zur Übersicht', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/help/start/home')
    await expect(page.locator('[data-help-contents]')).toBeVisible({ visible: !isMobile(page) })
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    expect(overflow).toBeLessThanOrEqual(0)
  })
})
