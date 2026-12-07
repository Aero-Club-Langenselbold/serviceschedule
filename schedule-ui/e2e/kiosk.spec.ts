import type { Page } from '@playwright/test'
import { expect, expectPath, field, test } from './support/test'

const pinFields = (page: Page) => page.locator('[data-kiosk-pin] input[data-slot="base"]')

const chooseKiosk = (page: Page) => page.getByRole('tab', { name: 'Kiosk' }).click()

type Operation = 'winch' | 'flight' | 'workshop'

const chooseOperation = (page: Page, operation: Operation) => page.locator(`[data-kiosk-operation="${operation}"]`).click()

const signInKiosk = async (page: Page, username: string, pin: string, operation: Operation | null = 'flight') => {
  await page.goto('/login')
  await chooseKiosk(page)
  if (operation) {
    await chooseOperation(page, operation)
  }
  await field(page, 'E-Mail-Adresse').fill(username)
  await pinFields(page).first().click()
  await page.keyboard.type(pin)
}

test.describe('Kiosk-Modus', () => {
  test('ersetzt das Passwort durch die PIN und blendet alle anderen Felder aus, auch mit Vereinsflieger-Anmeldung', async ({ page, api }) => {
    api.state.vfLogin = true
    await page.goto('/login')
    await expect(field(page, 'Sicherheitscode (bei aktivierter 2FA)')).toBeVisible()
    await expect(field(page, 'Antwort auf Sicherheitsfrage')).toBeVisible()

    await chooseKiosk(page)
    await expect(field(page, 'E-Mail-Adresse')).toBeVisible()
    await expect(pinFields(page)).toHaveCount(6)
    await expect(page.getByLabel('Passwort', { exact: true })).toHaveCount(0)
    await expect(field(page, 'Sicherheitscode (bei aktivierter 2FA)')).toHaveCount(0)
    await expect(field(page, 'Antwort auf Sicherheitsfrage')).toHaveCount(0)
  })

  test('merkt sich die Auswahl auf dem Gerät', async ({ page }) => {
    await page.goto('/login')
    await chooseKiosk(page)
    await page.reload()
    await expect(pinFields(page)).toHaveCount(6)

    await page.getByRole('tab', { name: 'Regulär' }).click()
    await page.reload()
    await expect(page.getByLabel('Passwort', { exact: true })).toBeVisible()
  })

  test('meldet sich mit E-Mail und PIN an und zeigt nur Wartung und Betrieb', async ({ page, api }) => {
    await signInKiosk(page, 'admin@example.org', '123456', 'flight')

    // the PIN submits by itself once complete; the flight operation starts with the checklists
    await expectPath(page, '/operations')
    await page.locator('[data-kiosk-header] a[href="/kiosk"]').click()
    await expectPath(page, '/kiosk')
    expect(api.sent('POST', '/auth/kiosk/signin')[0]!.body).toEqual({ username: 'admin@example.org', pin: '123456' })
    const header = page.locator('[data-kiosk-header]')
    await expect(header.getByRole('link', { name: 'Checklisten' })).toBeVisible()
    await expect(header.getByRole('link', { name: 'Mängelbuch' })).toBeVisible()
    // no bug list, notifications, personal settings or administration, although this user is an administrator
    await expect(page.locator('a[href="/request/list"]')).toHaveCount(0)
    await expect(page.locator('a[href="/users/list"]')).toHaveCount(0)
    await expect(page.locator('a[href="/profile"]')).toHaveCount(0)
    await expect(page.locator('[data-notification-bell]')).toHaveCount(0)

    await page.locator('[data-kiosk-tiles]').getByRole('link', { name: /Checklisten/ }).click()
    await expectPath(page, '/operations')
    await expect(page.locator('[data-aircraft="a1"]')).toBeVisible()
  })

  test('führt von allen anderen Seiten zurück zur Startseite des Betriebs', async ({ page }) => {
    await signInKiosk(page, 'user@example.org', '123456', 'flight')
    await expectPath(page, '/operations')

    for (const path of ['/request/list', '/profile', '/', '/plan/mine', '/maintenance/templates', '/statistics', '/maintenance/schedule', '/maintenance/winch']) {
      await page.goto(path)
      await expectPath(page, '/operations')
    }
    await page.goto('/maintenance/defects')
    await expectPath(page, '/maintenance/defects')
  })

  test('lehnt falsche PINs und Konten ohne PIN ab', async ({ page }) => {
    await signInKiosk(page, 'user@example.org', '000000')
    await expect(page.getByText('E-Mail-Adresse oder PIN falsch')).toBeVisible()
    await expectPath(page, '/login')

    await field(page, 'E-Mail-Adresse').fill('nobody@example.org')
    await pinFields(page).first().click()
    await page.keyboard.type('123456')
    await expect(page.getByText('keine Kiosk-PIN festgelegt')).toBeVisible()
  })

  test('meldet gesperrte Konten', async ({ page }) => {
    await signInKiosk(page, 'user@example.org', '999999')
    await expect(page.getByText('für 15 Minuten gesperrt')).toBeVisible()
  })

  test('meldet sich über die Schaltfläche ab', async ({ page }) => {
    await signInKiosk(page, 'user@example.org', '123456')
    await expectPath(page, '/operations')
    await page.locator('[data-kiosk-logout]').click()
    await expectPath(page, '/login')
    // the tablet stays in kiosk mode
    await expect(pinFields(page)).toHaveCount(6)
  })

  test('startet je nach Betrieb im Windenbuch, bei den Checklisten oder im Werkstattplan', async ({ page }) => {
    // user@example.org is a winch driver
    await signInKiosk(page, 'user@example.org', '123456', 'winch')
    await expectPath(page, '/maintenance/winch')
    const header = page.locator('[data-kiosk-header]')
    // no bar of areas in the winch operation: the winch book links logbook and inventory, the logo leads back
    await expect(header.locator('nav')).toHaveCount(0)
    await page.locator('[data-winch-inventory]').click()
    await expectPath(page, '/maintenance/inventory')
    await header.locator('[data-kiosk-home]').click()
    await expectPath(page, '/maintenance/winch')
    await page.locator('[data-kiosk-logout]').click()

    await signInKiosk(page, 'user@example.org', '123456', 'workshop')
    await expectPath(page, '/maintenance/schedule')
    await expect(header.locator('nav a')).toHaveText(['Werkstattplan', 'Flugzeuge & Aufgaben', 'Mängelbuch', 'Logbuch', 'Inventar'])
  })

  test('merkt sich den Betrieb auf dem Gerät in einem Cookie, nicht beim Benutzer', async ({ page, context }) => {
    await page.goto('/login')
    await chooseKiosk(page)
    // nothing chosen yet: the PIN alone does not sign in
    await field(page, 'E-Mail-Adresse').fill('user@example.org')
    await pinFields(page).first().click()
    await page.keyboard.type('123456')
    await expect(page.getByText('Wähle zuerst, für welchen Betrieb dieses Gerät genutzt wird.')).toBeVisible()
    await expectPath(page, '/login')

    await chooseOperation(page, 'workshop')
    const cookie = (await context.cookies()).find(item => item.name === 'kioskOperation')
    expect(cookie?.value).toBe('workshop')
    expect(cookie!.expires).toBeGreaterThan(Date.now() / 1000 + 300 * 24 * 3600)

    // preselected after a reload and for another member on the same device
    await page.reload()
    await expect(page.locator('[data-kiosk-operation="workshop"]')).toHaveAttribute('aria-checked', 'true')
    await signInKiosk(page, 'admin@example.org', '123456', null)
    await expectPath(page, '/maintenance/schedule')
  })

  test('wechselt den Betrieb über die Kopfzeile', async ({ page, context }) => {
    await signInKiosk(page, 'user@example.org', '123456', 'flight')
    await expectPath(page, '/operations')

    await page.locator('[data-kiosk-operation-menu]').click()
    await page.getByRole('menuitemcheckbox', { name: 'Windenbetrieb' }).click()
    await expectPath(page, '/maintenance/winch')
    expect((await context.cookies()).find(item => item.name === 'kioskOperation')?.value).toBe('winch')
    await expect(page.locator('[data-kiosk-operation-menu]')).toContainText('Windenbetrieb')
  })

  test('zeigt Mitgliedern ohne Windenfahrer-Dienst im Windenbetrieb die Kacheln mit Hinweis', async ({ page }) => {
    // admin@example.org is no winch driver, and the rights of an administrator do not count on the tablet
    await signInKiosk(page, 'admin@example.org', '123456', 'winch')
    await expectPath(page, '/kiosk')
    await expect(page.locator('[data-kiosk-winch-closed]')).toContainText('nur Windenfahrern')
    await expect(page.locator('[data-kiosk-tiles] a')).toHaveCount(4)
    await expect(page.locator('a[href="/maintenance/winch"]')).toHaveCount(0)

    await page.goto('/maintenance/winch')
    await expectPath(page, '/kiosk')
  })
})
