import type { Page } from '@playwright/test'
import { expect, expectPath, field, openAccountMenu, test } from './support/test'
import type { MockApi } from './support/mock-api'

const second = { id: 't2', slug: 'alpen', name: 'Alpenflieger', shortName: 'AF', vfLogin: false }
const withVf = { id: 't3', slug: 'kueste', name: 'Küstenflieger', shortName: 'KF', vfLogin: true }
const addClubs = (api: MockApi, ...clubs: typeof second[]) => { api.state.clubs = [...api.state.clubs, ...clubs] }

const fill = async (page: Page) => {
  await field(page, 'Benutzername').fill('user@example.org')
  await field(page, 'Passwort').fill('geheim')
  await page.getByRole('button', { name: 'Anmelden', exact: true }).click()
}
const chooseClub = async (page: Page, name: string) => {
  await page.locator('[data-club-select]').click()
  await page.getByRole('option', { name }).click()
}

test.describe('Mehrere Vereine', () => {
  test('mit einem Verein fragt niemand nach dem Verein', async ({ page, loginAs }) => {
    await page.goto('/login')
    await expect(field(page, 'Benutzername')).toBeVisible()
    await expect(page.locator('[data-club-select], [data-login-method]')).toHaveCount(0)
    await loginAs('user')
    await page.goto('/')
    await openAccountMenu(page)
    await expect(page.getByRole('menuitem', { name: 'Abmelden' })).toBeVisible()
    await expect(page.locator('[data-own-club]')).toHaveCount(0)
  })

  test('nennt Anwendung und Verein auf der Anmeldeseite und im Fenstertitel', async ({ page, loginAs }) => {
    await page.goto('/login')
    await expect(page.locator('[data-app-brand]')).toHaveText('ACL Club Management Tool · Segelflugverein')
    await expect(page).toHaveTitle('Anmelden · SFV · ACL CMT')
    await loginAs('user')
    await page.goto('/maintenance/defects')
    await expect(page).toHaveTitle('Mängelbuch · SFV · ACL CMT')
    await page.goto('/')
    await expect(page).toHaveTitle('SFV · ACL CMT')
  })

  test('wählt den Verein nach dem Passwort', async ({ page, api }) => {
    addClubs(api, second)
    await page.goto('/login')
    await fill(page)
    await page.getByRole('button', { name: 'Alpenflieger' }).click()
    await expectPath(page, '/')
    expect(api.sent('POST', '/auth/signin').map(request => request.query.get('tenant'))).toEqual([null, 't2'])
  })

  test('meldet mit Vereinsflieger am gewählten Verein an', async ({ page, api }) => {
    addClubs(api, withVf)
    await page.goto('/login')
    await page.getByRole('button', { name: 'Mit Vereinsflieger anmelden' }).click()
    await chooseClub(page, 'Küstenflieger')
    await expect(page.getByText('Wie heißt dein Haustier?')).toBeVisible()
    await fill(page)
    await expectPath(page, '/')
    expect(api.sent('POST', '/auth/signin')[0]!.query.get('tenant')).toBe('t3')
  })

  test('wechselt den Verein im Kontomenü und lädt die Anwendung neu', async ({ page, api, loginAs }) => {
    addClubs(api, second)
    await loginAs('user')
    await page.goto('/plan/mine')
    await openAccountMenu(page)
    const started = api.sent('GET', '/auth/tenants').length
    await page.getByRole('menuitem', { name: 'Alpenflieger' }).click()
    await expectPath(page, '/')
    await expect.poll(() => api.sent('GET', '/auth/tenants').length).toBeGreaterThan(started)
    expect(api.sent('POST', '/auth/switch-tenant/t2')).toHaveLength(1)
    await openAccountMenu(page)
    await expect(page.locator('[data-own-club="t2"]')).toBeDisabled()
  })

  test('führt für einen Verein mit eigener Anmeldung zum Login', async ({ page, api, loginAs }) => {
    addClubs(api, withVf)
    await loginAs('user')
    await page.goto('/')
    await openAccountMenu(page)
    await page.getByRole('menuitem', { name: 'Küstenflieger' }).click()
    await expect(page).toHaveURL(/\/login\?club=t3$/)
    await expect(page.locator('[data-club-select]')).toContainText('Küstenflieger')
    expect(api.sent('POST', /switch-tenant/)).toHaveLength(0)
  })

  test('verlangt am Kiosk den Verein', async ({ page, api }) => {
    addClubs(api, withVf)
    await page.goto('/login')
    await page.getByRole('tab', { name: 'Kiosk' }).click()
    await chooseClub(page, 'Küstenflieger')
    await page.locator('[data-kiosk-operation="flight"]').click()
    await field(page, 'E-Mail-Adresse').fill('user@example.org')
    await page.locator('[data-kiosk-pin] input[data-slot="base"]').first().click()
    await page.keyboard.type('123456')
    await expectPath(page, '/operations')
    expect(api.sent('POST', '/auth/kiosk/signin')[0]!.query.get('tenant')).toBe('t3')
  })
})
