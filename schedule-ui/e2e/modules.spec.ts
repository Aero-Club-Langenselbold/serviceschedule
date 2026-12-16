import { expect, expectPath, openNavigation, test } from './support/test'

test.describe('Module des Vereins', () => {
  test('blendet aus, was der Verein nicht nutzt', async ({ page, api, loginAs }) => {
    api.state.modules = ['WINCH', 'DEFECTS']
    await loginAs('admin')
    await page.goto('/')
    const main = page.getByRole('main')
    await expect(main.getByRole('link', { name: /Windenbuch/ })).toBeVisible()
    await expect(main.getByRole('link', { name: /Alarmanlage|Dienstpläne/ })).toHaveCount(0)
    await openNavigation(page)
    await expect(page.getByRole('link', { name: 'Alarmanlage' })).toHaveCount(0)

    await page.goto('/plan/list')
    await expectPath(page, '/permission-denied')
    await expect(page.getByText('dein Verein nutzt diesen Bereich nicht')).toBeVisible()
    expect(api.sent('GET', '/plan/list')).toHaveLength(0)
  })

  test('zeigt den Admins des Vereins das Protokoll', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=club&section=log')
    const log = page.locator('[data-club-log]')
    await expect(log).toContainText('ein: Windenbuch')
    await expect(log).not.toContainText('/participant/page')
    await log.getByRole('switch', { name: 'Einzelne Zugriffe zeigen' }).click()
    await expect(log).toContainText('GET /participant/page')
  })
})
