import type { Page } from '@playwright/test'
import type { MockApi } from './support/mock-api'
import { expect, expectPath, field, openAccountMenu, test } from './support/test'

const unlock = (api: MockApi, key: string) => {
  api.state.achievements.find(a => a.key === key)!.unlockedAt = '2026-12-01T10:00:00.000+00:00'
  api.state.unseenAchievements.push(key)
}

const toastOf = (page: Page, key: string) => page.locator(`[data-achievement-toast="${key}"]`)

test.describe('Trophäen', () => {
  test('zeigt eine neue Trophäe groß an und führt zur Übersicht', async ({ page, api, loginAs }) => {
    // icons must come from the client bundle, nothing may be loaded at runtime (Iconify API, icon endpoint)
    await page.route(/iconify\.design|simplesvg\.com|unisvg\.com|\/api\/_nuxt_icon\//, route => route.abort())
    api.state.unseenAchievements.push('FIRST_FLIGHT')
    await loginAs('user')
    await page.goto('/')

    const trophy = toastOf(page, 'FIRST_FLIGHT')
    await expect(trophy).toBeVisible()
    await expect(trophy).toContainText('Trophäe freigeschaltet!')
    await expect(trophy).toContainText('Erstflug')
    await expect(trophy).toContainText('Zum ersten Mal angemeldet')
    await expect(trophy).toContainText('Common')
    await expect(trophy).toContainText('80 % der Mitglieder')
    // the emoji of the backend catalog is shipped with the static build (no icon endpoint in production)
    const icon = trophy.locator('.iconify').first()
    await expect(icon).toBeVisible()
    await expect.poll(() => icon.evaluate(element => {
      const style = getComputedStyle(element)
      return `${style.backgroundImage} ${style.maskImage} ${style.getPropertyValue('--svg')} ${element.outerHTML}`
    })).toContain('svg')
    await expect.poll(() => api.sent('PUT', '/achievements/FIRST_FLIGHT/seen').length).toBe(1)

    await trophy.getByRole('button', { name: 'Alle Trophäen' }).click()
    await expectPath(page, '/achievements')
    await expect(toastOf(page, 'FIRST_FLIGHT')).toHaveCount(0)

    await expect(page.locator('[data-summary-unlocked]')).toHaveText('1 von 3')
    await expect(page.locator('[data-achievement="FIRST_FLIGHT"]')).toContainText('Erstflug')
    // locked trophies never tell what to do
    await expect(page.locator('[data-achievement="locked"]')).toHaveCount(2)
    await expect(page.locator('[data-achievement="locked"]').first()).toContainText('Versteckte Trophäe')
    await expect(page.locator('[data-achievement="locked"]').first()).toContainText('Ultra Rare')
    await expect(page.getByText('Nachteule')).toHaveCount(0)
    await expect(page.getByText('Mängeljäger')).toHaveCount(0)

    // shown once only
    await page.reload()
    await expect(page.locator('[data-achievement="FIRST_FLIGHT"]')).toBeVisible()
    await expect(page.locator('[data-achievement-toast]')).toHaveCount(0)
  })

  test('meldet den Klick auf die Datenschutzerklärung und zeigt die Trophäe', async ({ page, api, loginAs, context }) => {
    await context.route('https://ac-langenselbold.de/**', route => route.fulfill({ contentType: 'text/html', body: '<h1>Datenschutz</h1>' }))
    await loginAs('user')
    await page.goto('/')
    const link = page.locator('footer').getByRole('link', { name: 'Datenschutz' })
    await expect(link).toBeVisible()
    await expect(page.locator('[data-achievement-toast]')).toHaveCount(0)
    unlock(api, 'FIRST_FLIGHT')

    const opened = context.waitForEvent('page')
    await link.click()
    expect((await opened).url()).toBe('https://ac-langenselbold.de/verein/datenschutz/')
    await expect.poll(() => api.sent('POST', '/achievements/privacy-policy').length).toBe(1)
    await page.bringToFront()
    await expect(toastOf(page, 'FIRST_FLIGHT')).toBeVisible()
  })

  test('lädt Namen und Bedingungen in der Sprache der Oberfläche', async ({ page, api, loginAs }) => {
    // the backend answers in the language of Accept-Language (the mock does the same), the UI sends its own
    api.state.achievements.find(a => a.key === 'FIRST_FLIGHT')!.unlockedAt = '2026-12-01T10:00:00.000+00:00'
    await loginAs('user')
    await page.goto('/achievements')
    const trophy = page.locator('[data-achievement="FIRST_FLIGHT"]')
    await expect(trophy).toContainText('Erstflug')
    await expect(trophy).toContainText('Zum ersten Mal angemeldet')

    await page.getByRole('button', { name: 'Sprache wählen' }).click()
    await page.getByRole('menuitem', { name: 'English' }).click()
    await expect(trophy).toContainText('First flight')
    await expect(trophy).toContainText('Signed in for the first time')
  })

  test('meldet eine Trophäe direkt nach der Aktion, die sie freigeschaltet hat', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await expect(page.getByRole('button', { name: /Benachrichtigungen öffnen/ })).toBeVisible()
    await expect(page.locator('[data-achievement-toast]')).toHaveCount(0)

    // the backend unlocks it with the action, the toast asks right after the write request
    unlock(api, 'DEFECT_HUNTER')
    await page.getByRole('button', { name: /Benachrichtigungen öffnen/ }).click()
    await page.getByRole('button', { name: 'Alle als gelesen markieren' }).click()

    await expect(toastOf(page, 'DEFECT_HUNTER')).toBeVisible()
    await expect(toastOf(page, 'DEFECT_HUNTER')).toContainText('Mängeljäger')
    await expect(toastOf(page, 'DEFECT_HUNTER')).toContainText('Rare')
    await toastOf(page, 'DEFECT_HUNTER').getByRole('button', { name: 'Schließen' }).click()
    await expect(page.locator('[data-achievement-toast]')).toHaveCount(0)
  })

  test('zeigt die Rangliste ohne Namen, nur der eigene Platz ist markiert', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await openAccountMenu(page)
    await page.getByRole('menuitem', { name: 'Meine Trophäen' }).click()
    await expectPath(page, '/achievements')

    await expect(page.locator('[data-summary-rank]')).toHaveText('Platz 2 von 4')
    await page.getByRole('tab', { name: 'Rangliste' }).click()
    await expect(page).toHaveURL(/\/achievements\?tab=leaderboard$/)
    await expect(page.locator('[data-leaderboard-row]')).toHaveCount(4)
    await expect(page.locator('[data-leaderboard-me]')).toHaveCount(1)
    await expect(page.locator('[data-leaderboard-me]')).toContainText('Du')
    await expect(page.locator('[data-leaderboard]')).not.toContainText('@example.org')
  })

  test('Administratoren vergeben und entziehen Trophäen von Hand', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/users/list')

    await page.locator('[data-achievements-user="u-ben"]').locator('visible=true').click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Trophäen von Becker, Ben')
    // administrators see every condition
    await expect(dialog).toContainText('Nach Mitternacht gearbeitet')

    const nightOwl = dialog.locator('[data-admin-achievement="NIGHT_OWL"]')
    await nightOwl.getByRole('switch').click()
    await expect(nightOwl).toContainText('vergeben am')
    expect(api.sent('PUT', '/achievements/users/u-ben/NIGHT_OWL')).toHaveLength(1)

    await nightOwl.getByRole('switch').click()
    await expect(nightOwl).not.toContainText('vergeben am')
    expect(api.sent('DELETE', '/achievements/users/u-ben/NIGHT_OWL')).toHaveLength(1)
  })

  test('erscheint auch über einem offenen Modal und lässt es beim Schließen offen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/users/list')
    await page.locator('[data-achievements-user="u-ben"]').locator('visible=true').click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Trophäen von Becker, Ben')

    // an action inside the modal earns a trophy
    unlock(api, 'DEFECT_HUNTER')
    await dialog.locator('[data-admin-achievement="NIGHT_OWL"]').getByRole('switch').click()
    const trophy = toastOf(page, 'DEFECT_HUNTER')
    await expect(trophy).toBeVisible()

    // nothing covers the toast: the topmost element in its middle belongs to it
    const onTop = await trophy.evaluate((element) => {
      const box = element.getBoundingClientRect()
      return element.contains(document.elementFromPoint(box.left + box.width / 2, box.top + box.height / 2))
    })
    expect(onTop).toBe(true)

    await trophy.getByRole('button', { name: 'Schließen' }).click()
    await expect(page.locator('[data-achievement-toast]')).toHaveCount(0)
    await expect(dialog).toBeVisible()
  })

  test('gibt es auch im Kiosk-Modus', async ({ page, api }) => {
    api.state.unseenAchievements.push('FIRST_FLIGHT')
    await page.goto('/login')
    await page.getByRole('tab', { name: 'Kiosk' }).click()
    await page.locator('[data-kiosk-operation="flight"]').click()
    await field(page, 'E-Mail-Adresse').fill('user@example.org')
    await page.locator('[data-kiosk-pin] input[data-slot="base"]').first().click()
    await page.keyboard.type('123456')
    await expectPath(page, '/operations')

    await expect(toastOf(page, 'FIRST_FLIGHT')).toBeVisible()
    await page.locator('[data-kiosk-achievements]').click()
    await expectPath(page, '/achievements')
    await expect(page.locator('[data-achievement="FIRST_FLIGHT"]')).toBeVisible()
  })
})
