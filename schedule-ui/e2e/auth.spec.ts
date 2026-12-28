import { expect, expectLogin, expectPath, field, openAccountMenu, test } from './support/test'

test.describe('Anmeldung', () => {
  const fill = async (page: any, username: string, password: string) => {
    await field(page, 'Benutzername').fill(username)
    await field(page, 'Passwort').fill(password)
    await page.getByRole('button', { name: 'Anmelden' }).click()
  }

  test('meldet Benutzer an und zeigt die Startseite', async ({ page, api }) => {
    await page.goto('/login')
    await fill(page, 'user@example.org', 'geheim')

    await expectPath(page, '/')
    await expect(page.getByText('Uta User')).toBeVisible()
    expect(api.sent('POST', '/auth/signin')[0]!.body).toMatchObject({ username: 'user@example.org', password: 'geheim' })
  })

  test('zeigt eine Fehlermeldung bei falschen Zugangsdaten', async ({ page }) => {
    await page.goto('/login')
    await fill(page, 'user@example.org', 'wrong')

    await expect(page.getByText('Ungültige Anmeldeinformationen')).toBeVisible()
    await expectPath(page, '/login')
  })

  test('schaltet die Passwortanzeige um', async ({ page }) => {
    await page.goto('/login')
    await expect(field(page, 'Passwort')).toHaveAttribute('type', 'password')
    await page.getByRole('button', { name: 'Passwort anzeigen' }).click()
    await expect(field(page, 'Passwort')).toHaveAttribute('type', 'text')
  })

  test('bleibt nach einem Neuladen angemeldet', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await expect(page.getByText('Uta User')).toBeVisible()
    await page.reload()
    await expect(page.getByText('Uta User')).toBeVisible()
    await expectPath(page, '/')
  })

  test('meldet ab und entfernt die Sitzung', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await openAccountMenu(page)
    await page.getByRole('menuitem', { name: 'Abmelden' }).click()

    await expectPath(page, '/login')
    expect(await page.evaluate(() => localStorage.getItem('session'))).toBeNull()
    await page.goto('/plan/list')
    await expectLogin(page, '/plan/list')
  })

  test('führt nach der Anmeldung zur aufgerufenen Seite, auch nach einem falschen Passwort', async ({ page }) => {
    await page.goto('/maintenance/defects?status=all')
    await expectLogin(page, '/maintenance/defects?status=all')
    await fill(page, 'user@example.org', 'wrong')
    await expect(page.getByText('Ungültige Anmeldeinformationen')).toBeVisible()
    await page.reload()
    await fill(page, 'user@example.org', 'geheim')
    await expect(page).toHaveURL(/\/maintenance\/defects\?status=all$/)
  })

  test('führt nie zu einer fremden Adresse', async ({ page }) => {
    for (const target of ['//example.org/x', 'https://example.org/x', '/%5Cexample.org/x']) {
      await page.goto('/login')
      await page.evaluate(() => localStorage.removeItem('session'))
      await page.goto(`/login?redirect=${target}`)
      await fill(page, 'user@example.org', 'geheim')
      await expect(page).toHaveURL(/^http:\/\/[^/]+\/$/)
    }
  })

  test('behält das Ziel über Registrierung und Admin-Anmeldung', async ({ page }) => {
    await page.goto('/plan/mine')
    await page.getByRole('link', { name: 'Registrieren' }).click()
    await expect(page).toHaveURL(/\/register\?redirect=\/plan\/mine$/)
    await page.getByRole('banner').getByRole('link', { name: 'Anmelden' }).click()
    await expectLogin(page, '/plan/mine')
    await page.locator('[data-admin-login-link]').click()
    await expect(page).toHaveURL(/\/login\/admin\?redirect=\/plan\/mine$/)
    await page.locator('[data-admin-login-back]').click()
    await expectLogin(page, '/plan/mine')
  })

  test('leitet ohne Sitzung auf die Anmeldung um', async ({ page }) => {
    for (const path of ['/', '/plan/list', '/members/list', '/service/list', '/alarm/list', '/settings', '/request/list']) {
      await page.goto(path)
      await expectLogin(page, path)
    }
  })

  test('leitet bei einer abgelaufenen Sitzung (401) auf die Anmeldung um', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    api.fail('GET', /^\/plan\/list$/, 401)
    await page.goto('/plan/list')
    await expectLogin(page, '/plan/list')
  })

  test('leitet auf die Anmeldung um, wenn der Zugang zum Verein endet, aber nicht bei einem fehlenden Recht', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    api.fail('GET', /^\/plan\/list$/, 403)
    await page.goto('/plan/list')
    await page.waitForLoadState('networkidle')
    await expectPath(page, '/plan/list')

    api.fail('GET', /^\/service\/list$/, 403, { error: 'No access to the club', code: 'TENANT_ACCESS' })
    await page.goto('/service/list')
    await expectLogin(page, '/service/list')
  })

  test('fragt ohne Vereinsflieger-API-Key weder Sicherheitsfrage noch 2FA-Code ab', async ({ page }) => {
    await page.goto('/login')
    await expect(page.getByRole('link', { name: 'Registrieren' })).toBeVisible()
    await expect(page.getByText('Wie heißt dein Haustier?')).toHaveCount(0)
    await expect(field(page, 'Antwort auf Sicherheitsfrage')).toHaveCount(0)
    await expect(field(page, 'Sicherheitscode (bei aktivierter 2FA)')).toHaveCount(0)
  })

  test('fragt mit Vereinsflieger-API-Key die Sicherheitsfrage ab', async ({ page, api }) => {
    api.state.vfLogin = true
    await page.goto('/login')

    await expect(page.getByText('Wie heißt dein Haustier?')).toBeVisible()
    await field(page, 'Antwort auf Sicherheitsfrage').fill('Bello')
    await fill(page, 'user@example.org', 'geheim')

    await expectPath(page, '/')
    expect(api.sent('POST', '/auth/signin')[0]!.body.securityAnswer).toBe('Bello')
  })

  test('verlangt mit Vereinsflieger-API-Key den 2FA-Code und blendet die Registrierung aus', async ({ page, api }) => {
    api.state.vfLogin = true
    await page.goto('/login')

    await expect(field(page, 'Sicherheitscode (bei aktivierter 2FA)')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Registrieren' })).toHaveCount(0)
    await expect(page.getByText('Passwort vergessen?')).toHaveCount(0)
  })
})

test.describe('Startseite', () => {
  test('begrüßt Mitglieder mit Namen und nennt ihre Rolle', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await expect(page.getByText('Uta User')).toBeVisible()
    await expect(page.locator('[data-own-role]')).toHaveText(['Mitglied'])
    await expect(page.locator('[data-not-linked]')).toHaveCount(0)
  })

  test('nennt Administratoren ihre Rolle', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/')
    await expect(page.locator('[data-own-role="admin"]')).toHaveText('Administrator')
  })

  test('weist Benutzer ohne zugeordnetes Mitglied darauf hin', async ({ page, loginAs }) => {
    await loginAs('nobody')
    await page.goto('/')
    await expect(page.getByText('Du bist noch keinem Mitglied der Mitgliederliste zugeordnet')).toBeVisible()
  })
})
