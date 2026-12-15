import { expect, expectPath, field, openAccountMenu, toast, test } from './support/test'

test.describe('Plattform', () => {
  test('legt einen Verein an und lädt den ersten Admin ein', async ({ page, api, loginAs }) => {
    await loginAs('super')
    await page.goto('/platform')
    await expect(page.locator('[data-club="t1"]')).toContainText('Segelflugverein')

    await page.getByRole('button', { name: 'Verein anlegen' }).click()
    await page.locator('[data-club-name]').fill('Alpenflieger Süd')
    await expect(page.locator('[data-club-slug]')).toHaveValue('alpenflieger-sued')
    await page.locator('[data-club-short-name]').fill('AFS')
    await expect(page.getByRole('button', { name: 'Speichern', exact: true })).toBeDisabled()
    await page.getByRole('switch', { name: 'Windenbuch' }).click()
    await page.getByRole('button', { name: 'Speichern', exact: true }).click()
    await expect(toast(page, 'Der Verein ist angelegt')).toBeVisible()
    expect(api.sent('POST', '/platform/tenants')[0]!.body).toEqual({ name: 'Alpenflieger Süd', shortName: 'AFS', slug: 'alpenflieger-sued', modules: ['WINCH'] })

    const club = page.locator('[data-club="t2"]')
    await expect(club).toContainText('Noch kein Admin')
    await club.getByRole('button', { name: 'Admin einladen' }).click()
    await page.locator('[data-administrator-email]').fill('chef@example.org')
    await page.getByRole('button', { name: 'Link erstellen' }).click()
    await expect(page.locator('[data-invitation-link]')).toHaveValue(/\/login\/setup#token=first$/)
  })

  test('sperrt einen Verein nach Rückfrage und entsperrt ihn', async ({ page, api, loginAs }) => {
    api.state.clubs.push({ id: 't2', slug: 'alpen', name: 'Alpenflieger', shortName: 'AF', vfLogin: false })
    await loginAs('super')
    await page.goto('/platform')
    const club = page.locator('[data-club="t2"]')
    await club.getByRole('button', { name: 'Sperren' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Sperren' }).click()
    await expect(club).toContainText('Gesperrt')
    await club.getByRole('button', { name: 'Entsperren' }).click()
    await expect(club).toContainText('Aktiv')
  })

  test('plant die Löschung eines gesperrten Vereins und nimmt sie zurück', async ({ page, api, loginAs }) => {
    api.state.clubs.push({ id: 't2', slug: 'alpen', name: 'Alpenflieger', shortName: 'AF', vfLogin: false })
    api.state.disabledClubs.push('t2')
    await loginAs('super')
    await page.goto('/platform')
    await expect(page.locator('[data-club="t1"]').getByRole('button', { name: 'Löschen' })).toHaveCount(0)
    const club = page.locator('[data-club="t2"]')
    await club.getByRole('button', { name: 'Löschen' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('in 30 Tagen endgültig gelöscht')
    await expect(dialog.getByRole('button', { name: 'Löschung einplanen' })).toBeDisabled()
    await page.locator('[data-deletion-name]').fill('alpenflieger')
    await dialog.getByRole('button', { name: 'Löschung einplanen' }).click()
    await expect(club).toContainText('Wird ab 13.01.2027 gelöscht')
    expect(api.sent('POST', '/platform/tenants/t2/deletion')[0]!.body).toEqual({ name: 'alpenflieger' })

    await club.getByRole('button', { name: 'Löschung zurücknehmen' }).click()
    await expect(club).toContainText('Gesperrt')
  })

  test('ernennt Super-Admins und zeigt das Protokoll', async ({ page, loginAs }) => {
    await loginAs('super')
    await page.goto('/platform?tab=admins')
    await expect(page.locator('[data-super-admin="u-ben"]')).toContainText('Kein Admin-Zugang')
    await page.locator('[data-grant-email]').fill('user@example.org')
    await page.getByRole('button', { name: 'Ernennen' }).click()
    await expect(page.locator('[data-super-admin="u-user"]')).toContainText('User, Uta')
    await page.getByRole('tab', { name: 'Protokoll' }).click()
    await expect(page.getByText('Super-Admin ernannt').first()).toBeVisible()
    await expect(page).toHaveURL(/tab=log/)
  })

  test('schaltet Module nach einem Blick auf die Folgen ab', async ({ page, api, loginAs }) => {
    await loginAs('super')
    await page.goto('/platform')
    await page.locator('[data-club="t1"]').getByRole('button', { name: 'Module' }).click()
    await page.getByRole('switch', { name: 'Dienstpläne' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Speichern' }).click()
    await expect(page.locator('[data-modules-preview]')).toContainText('Dienstpläne verwalten: 2 Mitglieder')
    expect(api.sent('PUT', '/platform/tenants/t1/modules')).toHaveLength(0)
    await page.getByRole('button', { name: 'Abschalten' }).click()
    await expect(toast(page, 'Die Module von Segelflugverein sind gespeichert')).toBeVisible()
    expect(api.sent('PUT', '/platform/tenants/t1/modules')[0]!.body.modules).not.toContain('SCHEDULE')
  })

  test('arbeitet als Verein und kehrt auf die Plattform zurück', async ({ page, loginAs }) => {
    await loginAs('super')
    await page.goto('/platform')
    await page.locator('[data-club="t1"]').getByRole('button', { name: 'Als Verein arbeiten' }).click()
    await expect(page.getByRole('dialog')).toContainText('Jeder Zugriff wird protokolliert')
    await page.getByRole('button', { name: 'Jetzt starten' }).click()
    const banner = page.locator('[data-club-work]')
    await expect(banner).toContainText('Du arbeitest als „Segelflugverein“')
    await expectPath(page, '/')

    await page.goto('/members/list')
    await expect(page.getByText('anna@example.org').first()).toBeVisible()
    await page.goto('/platform')
    await expectPath(page, '/permission-denied')

    await banner.getByRole('button', { name: 'Beenden' }).click()
    await expectPath(page, '/platform')
    await expect(page.locator('[data-club="t1"]')).toBeVisible()
    await expect(banner).toHaveCount(0)
  })

  test('ist für andere gesperrt, die eigene Rolle steht im Kontomenü', async ({ page, loginAs }) => {
    await loginAs('super')
    await page.goto('/')
    await openAccountMenu(page)
    await expect(page.getByRole('menu')).toContainText('Super-Admin')
  })

  test('lässt Vereins-Admins nicht hinein', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/platform')
    await expectPath(page, '/permission-denied')
  })
})
