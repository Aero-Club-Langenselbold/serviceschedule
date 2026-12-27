import { expect, test } from './support/test'

test.describe('Einstellungen', () => {
  test('lädt Land, Bundesland und allgemeine Einstellungen', async ({ page, loginAs }) => {
    await loginAs('admin')
    // the administration keeps the common settings
    await page.goto('/settings?tab=club&section=signIn')
    await expect(page.getByText('Sicherheitsfrage', { exact: true })).toBeVisible()

    // country, state and the minimum number of days are in the tab of the service plans
    await page.goto('/settings?tab=schedule')
    await expect(page.getByRole('combobox').first()).toContainText('Deutschland')
    await expect(page.getByRole('combobox').nth(1)).toContainText('Berlin')
    await expect(page.getByText('Minimale Anzahl an verfügbaren Tagen')).toBeVisible()
    await expect(page.locator('[data-setting="min_participation_count"]')).toHaveValue('3')
  })

  test('hinterlegt das WhatsApp-Gateway', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=club&section=whatsapp')
    await page.locator('[data-whatsapp-input="appUrl"]').fill('http://localhost:8081')
    await expect(page.locator('[data-whatsapp-not-linkable]')).toBeVisible()
    await page.locator('[data-whatsapp-input="appUrl"]').fill('https://verein.example.org')
    await expect(page.locator('[data-whatsapp-not-linkable]')).toBeHidden()
    await page.locator('[data-whatsapp-input="url"]').fill('http://gateway:3000/client/sendMessage/ABCD')
    await page.locator('[data-whatsapp-input="apiKey"]').fill('geheim')
    await page.locator('[data-whatsapp-form] button[type="submit"]').click()
    await expect(page.getByText('Das Gateway wurde gespeichert.')).toBeVisible()
    await expect(page.locator('[data-whatsapp-input="apiKey"]')).toHaveValue('')
    expect(api.state.whatsapp).toMatchObject({ url: 'http://gateway:3000/client/sendMessage/ABCD', keySet: true })
  })

  test('ändert Name und Farbe des Vereins', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=admin')
    await expect(page.locator('[data-club-input="name"]')).toHaveValue('Segelflugverein')
    const button = page.locator('[data-club-form] button[type="submit"]')
    const before = await button.evaluate(element => getComputedStyle(element).backgroundColor)

    await page.locator('[data-club-input="name"]').fill('Flugverein Neustadt')
    await page.getByTitle('Himmelblau').click()
    await button.click()
    await expect(page.getByText('Einstellungen erfolgreich gespeichert')).toBeVisible()
    expect(api.state.clubs[0]).toMatchObject({ name: 'Flugverein Neustadt', primaryColor: 'sky' })
    // the application takes the colour at once and after loading it anew
    await expect.poll(() => button.evaluate(element => getComputedStyle(element).backgroundColor)).not.toBe(before)
    await page.reload()
    await expect(page.locator('[data-club-color="sky"]')).toBeChecked()
    await expect.poll(() => button.evaluate(element => getComputedStyle(element).backgroundColor)).not.toBe(before)
  })

  test('lädt die Daten des Vereins herunter', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=club&section=export')
    const download = page.waitForEvent('download')
    await page.locator('[data-export-button]').click()
    expect((await download).suggestedFilename()).toMatch(/^[a-z0-9-]+-\d{4}-\d{2}-\d{2}\.zip$/)
    expect(api.sent('GET', '/tenant/current/export')).toHaveLength(1)
  })

  test('speichert Änderungen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=schedule')
    const minimum = page.locator('[data-setting="min_participation_count"]')
    await expect(minimum).toHaveValue('3')

    await minimum.fill('5')
    await page.getByRole('combobox').nth(1).click()
    await page.getByRole('option', { name: 'Bayern' }).click()
    await page.getByRole('button', { name: 'Speichern', exact: true }).click()

    await expect(page.getByText('Einstellungen erfolgreich gespeichert')).toBeVisible()
    expect(api.sent('PUT', '/settings/schedule')[0]!.body[0]).toMatchObject({ settingKey: 'min_participation_count', settingValue: '5' })
    expect(api.sent('POST', '/settings/selected-state')[0]!.body).toEqual({ country: { id: 'de' }, state: { id: 'by' } })
  })

  test('meldet Fehler beim Speichern', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    api.fail('POST', /^\/settings\/common-settings$/)
    await page.goto('/settings')
    await page.locator('[data-settings-section="alarm"]').click()
    await expect(page).toHaveURL(/section=alarm/)
    await expect(page.locator('[data-setting="alarm_password"]')).toHaveValue('geheim')
    await page.locator('[data-admin-settings]').getByRole('button', { name: 'Speichern', exact: true }).click()
    await expect(page.getByText('Fehler beim Speichern der Einstellungen')).toBeVisible()
  })

  test('speichert den Vereinsflieger-API-Key nach Sicherheitsfrage und Testanmeldung und stellt die Anmeldung um', async ({ page, api, loginAs }) => {
    api.state.vfApiKey = { ...api.state.vfApiKey, securityQuestion: null, securityAnswer: null }
    await loginAs('admin')
    await page.goto('/settings?tab=club&section=signIn')
    const card = page.locator('[data-vf-api-key]')
    await expect(card.getByText('Kein API-Key: lokale Anmeldung')).toBeVisible()

    // the security question comes first
    await expect(card.getByText('Lege zuerst die Sicherheitsfrage fest', { exact: false })).toBeVisible()
    await expect(card.getByLabel('API-Key')).toHaveCount(0)
    await card.getByLabel('Frage', { exact: true }).fill('Wie heißt die Winde?')
    await card.getByLabel('Antwort', { exact: true }).fill('Herkules')
    await card.getByRole('button', { name: 'Sicherheitsfrage speichern' }).click()
    await expect(card.getByText('Die Sicherheitsfrage wurde gespeichert.')).toBeVisible()
    expect(api.sent('PUT', '/settings/vf-api-key/security-question').at(-1)!.body).toEqual({ question: 'Wie heißt die Winde?', answer: 'Herkules' })

    // a failed test sign in stores nothing
    await card.getByLabel('API-Key').fill('neuer-key')
    await card.getByLabel('Vereinsflieger-Passwort').fill('wrong')
    await card.getByRole('button', { name: 'Key prüfen und speichern' }).click()
    await expect(card.getByText('Die Testanmeldung bei Vereinsflieger ist fehlgeschlagen.', { exact: false })).toBeVisible()

    await card.getByLabel('Vereinsflieger-Passwort').fill('geheim')
    await card.getByRole('button', { name: 'Key prüfen und speichern' }).click()
    await expect(card.getByText('Der API-Key wurde geprüft und gespeichert.')).toBeVisible()
    await expect(card.getByText('API-Key gesetzt', { exact: true })).toBeVisible()
    expect(api.sent('PUT', '/settings/vf-api-key').at(-1)!.body).toMatchObject({ apiKey: 'neuer-key', password: 'geheim' })
    // the key is not shown again
    await expect(card.getByLabel('Neuer API-Key')).toHaveValue('')

    // the login page asks the security question now
    await page.evaluate(() => localStorage.clear())
    await page.goto('/login')
    await expect(page.getByText('Wie heißt die Winde?')).toBeVisible()
  })
})
