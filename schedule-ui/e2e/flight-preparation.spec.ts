import { mockMaps } from './support/mock-maps'
import { expect, expectPath, test } from './support/test'

const middle = async (page: import('@playwright/test').Page) => {
  const box = (await page.locator('[data-flight-map]').boundingBox())!
  return { position: { x: box.width / 2, y: box.height / 2 } }
}

test.describe('Flugvorbereitung', () => {
  test('lädt die Karte erst nach der Zustimmung und zeigt Klasse, Grenzen und Stand', async ({ page, loginAs }) => {
    const asked = await mockMaps(page)
    await loginAs('user')
    await page.goto('/')
    await page.locator('main').getByRole('link', { name: 'Flugvorbereitung' }).click()
    await expectPath(page, '/flight-preparation')
    await expect(page.locator('[data-map-consent]')).toContainText('tiles.openfreemap.org')
    await expect(page.locator('[data-aviation-loaded]')).toContainText('01.12.2026, 04:20 (03:20 UTC)')
    expect(asked).toEqual([])

    // the notice is there before anything is loaded
    await page.locator('[data-privacy-link]').click()
    await expect(page.locator('[data-map-hosts] li')).toHaveText(['tiles.openfreemap.org', 'tiles.mapterhorn.com'])
    expect(asked).toEqual([])
    await page.goBack()

    const points = page.waitForResponse(/flight-preparation\/airspaces/)
    await page.locator('[data-load-map]').click()
    await points
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    expect(asked).toContain('tiles.openfreemap.org')
    await expect(page.locator('.maplibregl-ctrl-attrib a', { hasText: 'openAIP' })).toHaveAttribute('href', 'https://www.openaip.net')

    // both airspaces above the middle of the map, the lower one first
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airspace]')).toHaveCount(2, { timeout: 1000 })
    }).toPass()
    const zone = page.locator('[data-airspace]').first()
    await expect(zone).toContainText('Kontrollzone (CTR) · Klasse D')
    await expect(zone.locator('[data-limit="lower"]')).toHaveText('GND')
    await expect(zone.locator('[data-limit="upper"]')).toContainText('2500 ft MSL ≈ 760 m')
    await expect(page.locator('[data-airspace="tma"] [data-limit="lower"]')).toContainText('FL 65')
  })

  test('findet einen Flugplatz und zeigt ihn', async ({ page, loginAs }) => {
    // the map jumps instead of flying: a click on the way would stop it
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    await page.locator('[data-place-search] input').fill('edxx')
    await page.locator('[data-place="field"]').click()
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airfield="field"]')).toContainText('Bahn 07/25: 950 m, Gras', { timeout: 1000 })
    }).toPass()
    // nothing sticks out on a phone
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('zeigt die Lufträume auch ohne Grundkarte', async ({ page, loginAs }) => {
    await mockMaps(page, { reachable: false })
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-map-no-base]')).toBeVisible()
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airspace="ctr"]')).toBeVisible({ timeout: 1000 })
    }).toPass()
  })

  test('ohne das Recht bleiben die Einstellungen zu', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/settings?tab=flightPreparation')
    await expectPath(page, '/permission-denied')
  })

  test('mit dem Recht lassen sich Adressen ändern und zurücksetzen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=flightPreparation&section=weather')
    const weather = page.locator('[data-interface="DWD"]')
    await weather.locator('[data-interface-address]').fill('https://spiegel.example.org/')
    await weather.locator('[data-interface-save]').click()
    await expect(weather.getByRole('status')).toContainText('Gespeichert.')
    expect(api.state.flightPrep.interfaces.find(item => item.kind === 'DWD')!.address).toBe('https://spiegel.example.org/')
    await weather.locator('[data-interface-reset]').click()
    await expect(weather.locator('[data-interface-address]')).toHaveValue('https://opendata.dwd.de/weather/nwp/v1/m/')
  })

  test('fehlt ohne das Modul überall', async ({ page, api, loginAs }) => {
    api.state.modules = ['SCHEDULE', 'EVENTS']
    await loginAs('admin')
    await page.goto('/')
    await expect(page.locator('main').getByRole('link', { name: 'Dienstpläne' })).toBeVisible()
    await expect(page.locator('main').getByRole('link', { name: 'Flugvorbereitung' })).toHaveCount(0)
    await page.goto('/flight-preparation')
    await expectPath(page, '/permission-denied')
    await page.goto('/settings')
    await expect(page.getByRole('tab', { name: 'Flugvorbereitung' })).toHaveCount(0)
  })
})
