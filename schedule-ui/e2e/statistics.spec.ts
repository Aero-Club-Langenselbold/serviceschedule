import { expect, expectPath, isMobile, openNavigation, test } from './support/test'

const year = new Date().getFullYear()

test.describe('Statistik', () => {
  test('ist für Administratoren über das Menü erreichbar und zeigt alle Bereiche mit Diagrammen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/')
    await openNavigation(page)
    await page.getByRole('link', { name: 'Statistik' }).locator('visible=true').first().click()
    await expect(page).toHaveURL(new RegExp(`/statistics\\?tab=operations&from=${year}-01-01&to=${year}-12-31$`))

    await expect(page.getByRole('tab')).toHaveText(['Betrieb', 'Wartung', 'Mängel & Inventar', 'Alarmanlage', 'Dienstpläne'])
    await expect(page.locator('[data-statistics-tile="winch-launches"]')).toContainText('340')
    // Chart.js draws into a canvas
    await expect(page.locator('[data-statistics-card="winch-launch-months"] canvas')).toBeVisible()
    expect(api.sent('GET', '/statistics/winch')[0]!.query.get('from')).toBe(`${year}-01-01`)

    await page.getByRole('tab', { name: 'Alarmanlage' }).click()
    await expect(page.locator('[data-statistics-heatmap]')).toBeVisible()
    await expect(page.locator('[data-statistics-tile="alarm-armings"]')).toContainText('25')
    await expect(page).toHaveURL(/tab=alarm/)
  })

  test('wechselt den Zeitraum über die Vorauswahl', async ({ page, api, loginAs }) => {
    await loginAs('alarm')
    await page.goto('/statistics')
    await expect(page.locator('[data-statistics-tile="alarm-armings"]')).toBeVisible()

    await page.locator('[data-period-preset]').click()
    await page.getByRole('option', { name: 'Letztes Jahr' }).click()
    await expect(page).toHaveURL(new RegExp(`from=${year - 1}-01-01&to=${year - 1}-12-31`))
    await expect.poll(() => api.sent('GET', '/statistics/alarm').at(-1)?.query.get('from')).toBe(`${year - 1}-01-01`)
  })

  test('zeigt Betriebsadmins nur Betrieb sowie Mängel & Inventar', async ({ page, api, loginAs }) => {
    await loginAs('operations')
    await page.goto('/statistics')

    await expect(page.getByRole('tab')).toHaveText(['Betrieb', 'Mängel & Inventar'])
    await page.getByRole('tab', { name: 'Mängel & Inventar' }).click()
    await expect(page.locator('[data-statistics-tile="defects-reported"]')).toContainText('6')
    await expect(page.locator('[data-statistics-tile="inventory-items"]')).toContainText('4')
    expect(api.sent('GET', /^\/statistics\/(alarm|schedule|maintenance)$/)).toHaveLength(0)
  })

  test('ist für normale Mitglieder gesperrt und nicht im Menü', async ({ page, loginAs }) => {
    test.skip(isMobile(page), 'das Menü wird auf kleinen Bildschirmen anders geöffnet')
    await loginAs('user')
    await page.goto('/')
    // the menu has to be there before something can be missing in it, and the next page must not interrupt the first one
    await expect(page.getByRole('navigation').getByRole('link').first()).toBeVisible()
    await page.waitForLoadState('networkidle')
    await expect(page.getByRole('navigation').getByRole('link', { name: 'Statistik' })).toHaveCount(0)
    await page.goto('/statistics')
    await expectPath(page, '/permission-denied')
  })
})
