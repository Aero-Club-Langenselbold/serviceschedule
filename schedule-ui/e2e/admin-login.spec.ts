import { expect, expectPath, field, test } from './support/test'

const PASSWORD = 'korrekt pferd batterie'

test.describe('Admin-Anmeldung', () => {
  test('ist auf der Login-Seite verlinkt und meldet mit Passwort und Code an', async ({ page, api }) => {
    api.state.vfLogin = true
    await page.goto('/login')
    await page.getByRole('link', { name: 'Zugang für Vereins-Admins' }).click()
    await expectPath(page, '/login/admin')

    await field(page, 'E-Mail-Adresse').fill('admin@example.org')
    await field(page, 'Passwort').fill(PASSWORD)
    await field(page, 'Code der Authenticator-App').fill('123 456')
    await page.getByRole('button', { name: 'Anmelden' }).click()

    await expectPath(page, '/')
    expect(api.sent('POST', '/auth/admin/signin')[0]!.body).toEqual({ username: 'admin@example.org', password: PASSWORD, totp: '123456' })
  })

  test('bleibt bei falschen Zugangsdaten auf der Seite', async ({ page }) => {
    await page.goto('/login/admin')
    await field(page, 'E-Mail-Adresse').fill('admin@example.org')
    await field(page, 'Passwort').fill('wrong')
    await field(page, 'Code der Authenticator-App').fill('123456')
    await page.getByRole('button', { name: 'Anmelden' }).click()

    await expect(page.getByText('E-Mail-Adresse, Passwort oder Code falsch')).toBeVisible()
    await expectPath(page, '/login/admin')
  })

  test('richtet den Zugang über einen Einmal-Link ein', async ({ page, api }) => {
    await page.goto('/login/setup#token=setup')
    await expect(page.getByText('admin@example.org')).toBeVisible()
    await expect(page.locator('[data-authenticator-qr] svg')).toBeVisible()
    await field(page, 'Neues Passwort').fill(PASSWORD)
    await field(page, 'Passwort wiederholen').fill(PASSWORD)
    await field(page, 'Code aus der App').fill('123456')
    await page.getByRole('button', { name: 'Speichern und anmelden' }).click()

    await expectPath(page, '/')
    expect(api.sent('POST', '/auth/admin/setup')[0]!.body.token).toBe('setup')
  })

  test('meldet einen ungültigen Link', async ({ page }) => {
    await page.goto('/login/setup#token=alt')
    await expect(page.getByText('Dieser Link ist ungültig')).toBeVisible()
  })

  test('wird unter „Meine Einstellungen“ eingerichtet', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/profile')
    const section = page.locator('[data-admin-access]')
    await section.getByRole('button', { name: 'Einrichten' }).click()
    await field(page, 'Neues Passwort').fill(PASSWORD)
    await field(page, 'Passwort wiederholen').fill(PASSWORD)
    await field(page, 'Code aus der App').fill('123456')
    await section.getByRole('button', { name: 'Admin-Zugang speichern' }).click()
    await expect(page.locator('[data-admin-access-state]')).toHaveText('Eingerichtet')
  })

  test('erstellt einen Link für einen anderen Administrator', async ({ page, api, loginAs }) => {
    api.state.users.find((user: any) => user.username === 'ben@example.org').roles = ['ROLE_USER', 'ROLE_ADMIN']
    await loginAs('admin')
    await page.goto('/users/list')
    // nicht für Mitglieder und nicht für sich selbst
    await expect(page.getByRole('button', { name: 'Admin-Zugang' })).toHaveCount(1)
    await page.getByRole('button', { name: 'Admin-Zugang' }).click()
    await page.getByRole('button', { name: 'Link erstellen' }).click()
    await expect(field(page, 'Einmal-Link')).toHaveValue(/\/login\/setup#token=setup$/)
  })
})
