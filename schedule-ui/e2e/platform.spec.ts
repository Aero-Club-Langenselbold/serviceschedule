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
    await page.getByRole('button', { name: 'Speichern', exact: true }).click()
    await expect(toast(page, 'Der Verein ist angelegt')).toBeVisible()
    expect(api.sent('POST', '/platform/tenants')[0]!.body).toEqual({ name: 'Alpenflieger Süd', shortName: 'AFS', slug: 'alpenflieger-sued' })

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
