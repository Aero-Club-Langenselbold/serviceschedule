import type { Page } from '@playwright/test'
import { expect, field, test } from './support/test'

const card = (page: Page, text: string) => page.locator('[data-service]', { hasText: text })

// picks a day of the year in the setting editor: the selects are labelled "Von: Tag", "Von: Monat" …
const pickDay = async (page: Page, setting: number, label: 'Von' | 'Bis', day: string, month: string) => {
  const editor = page.locator('[data-setting]').nth(setting)
  await editor.getByRole('combobox', { name: `${label}: Tag` }).click()
  await page.getByRole('option', { name: day, exact: true }).click()
  await editor.getByRole('combobox', { name: `${label}: Monat` }).click()
  await page.getByRole('option', { name: month, exact: true }).click()
}

const fillSetting = async (page: Page, setting: number) => {
  await pickDay(page, setting, 'Von', '1', 'April')
  await pickDay(page, setting, 'Bis', '15', 'Oktober')
  const editor = page.locator('[data-setting]').nth(setting)
  await editor.getByLabel('Startzeit').fill('09:00')
  await editor.getByLabel('Endzeit').fill('17:00')
  await editor.getByRole('checkbox', { name: 'Samstage' }).check()
}

test.describe('Dienst anlegen', () => {
  test('speichert einen Dienst mit tagesgenauem Zeitraum', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/add')

    await field(page, 'Dienst').fill('Nachtdienst')
    await fillSetting(page, 0)
    await page.getByRole('spinbutton', { name: 'Teilnehmer' }).fill('3')
    await expect(page.getByRole('spinbutton', { name: 'Mindestalter' })).toHaveValue('18')
    await page.getByRole('spinbutton', { name: 'Mindestalter' }).fill('16')
    await expect(page.getByText('01.04. – 15.10.')).toBeVisible()
    await page.getByRole('button', { name: 'Speichern' }).click()

    await expect(page.getByText('Dienst erfolgreich gespeichert')).toBeVisible()
    const body = api.sent('POST', '/service/save')[0]!.body
    expect(body.servicename).toBe('Nachtdienst')
    expect(body.minimumAge).toBe(16)
    expect(body.settings).toHaveLength(1)
    expect(body.settings[0]).toMatchObject({ rangeFrom: '04-01', rangeTo: '10-15', startTime: '09:00', endTime: '17:00', saturdays: true, mandatoryAssignees: 3 })
  })

  test('speichert keine unvollständige Einstellung', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/add')

    await field(page, 'Dienst').fill('Nachtdienst')
    await page.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByText('Einstellung 1 ist unvollständig')).toBeVisible()
    expect(api.sent('POST', '/service/save')).toHaveLength(0)
  })

  test('fügt Einstellungen hinzu und entfernt sie', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/add')
    const remove = page.getByRole('button', { name: 'Einstellung entfernen' })

    await expect(remove).toHaveCount(1)
    await page.getByRole('button', { name: 'Einstellung hinzufügen' }).click()
    await expect(remove).toHaveCount(2)
    await remove.first().click()
    await expect(remove).toHaveCount(1)
  })

  test('meldet bereits vorhandene Dienste', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    api.fail('POST', /^\/service\/save$/, 409)
    await page.goto('/service/add')
    await field(page, 'Dienst').fill('Frühdienst')
    await page.getByRole('button', { name: 'Einstellung entfernen' }).click()
    await page.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByText('Dienst existiert bereits')).toBeVisible()
  })
})

test.describe('Dienstliste', () => {
  test('zeigt alle Einstellungen ohne Aufklappen', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/list')

    const early = card(page, 'Frühdienst')
    await expect(early.getByText('Alleine ab 16 Jahren')).toBeVisible()
    await expect(early).toBeVisible()
    await expect(early.getByText('01.01. – 30.11.')).toBeVisible()
    await expect(early.getByText('09:00 – 17:00')).toBeVisible()
    await expect(early.getByText('2 Teilnehmer')).toBeVisible()
    await expect(early.getByText('Wird beim Import zugewiesen')).toBeVisible()
    await expect(card(page, 'Spätdienst').getByText('13:00 – 20:00')).toBeVisible()
  })

  test('filtert die Dienste', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/list')

    await page.getByRole('textbox', { name: 'Dienst suchen' }).fill('spät')
    await expect(card(page, 'Spätdienst')).toBeVisible()
    await expect(card(page, 'Frühdienst')).toHaveCount(0)
  })

  test('bearbeitet einen Dienst', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/list')

    await card(page, 'Frühdienst').getByRole('link', { name: 'Bearbeiten' }).click()
    await expect(page).toHaveURL(/\/service\/edit\/s1$/)
    await field(page, 'Dienst').fill('Morgendienst')
    await page.getByRole('button', { name: 'Einstellung hinzufügen' }).click()
    await fillSetting(page, 1)
    await page.getByRole('button', { name: 'Speichern' }).click()

    await expect(card(page, 'Morgendienst')).toBeVisible()
    const body = api.sent('POST', '/service/save')[0]!.body
    expect(body).toMatchObject({ id: 's1', servicename: 'Morgendienst' })
    expect(body.settings).toHaveLength(2)
    // both settings cover Saturdays in April: the overview warns
    await expect(card(page, 'Morgendienst').getByText('Einstellungen überschneiden sich')).toBeVisible()
  })

  test('löscht einen Dienst nach Rückfrage', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/service/list')

    await card(page, 'Spätdienst').getByRole('button', { name: 'Löschen' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Löschen' }).click()
    await expect(card(page, 'Spätdienst')).toHaveCount(0)
    expect(api.sent('DELETE', '/service/delete/s2')).toHaveLength(1)
  })
})
