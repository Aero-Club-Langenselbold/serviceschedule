import type { Page } from '@playwright/test'
import { expect, field, test, toast } from './support/test'

const row = (page: Page, text: string) => page.locator('tr', { hasText: text })

test.describe('Bug- und Feature-Liste', () => {
  test('listet Einträge mit Status, Typ und Autor', async ({ page, loginAs }) => {
    await loginAs('super')
    await page.goto('/request/list')

    await expect(row(page, 'Kalender hakt')).toContainText('Offen')
    await expect(row(page, 'Kalender hakt')).toContainText('Bug')
    await expect(row(page, 'Kalender hakt')).toContainText('Uta User')
    await expect(row(page, 'Kalender hakt')).toContainText('01.11.2026')
    await expect(row(page, 'Dunkles Logo')).toContainText('In Bearbeitung')
    await expect(row(page, 'Dunkles Logo')).toContainText('Feature')
    await expect(row(page, 'Dunkles Logo')).toContainText('Ben Becker')
  })

  test('zeigt Mitgliedern und Administratoren des Vereins nur ihre eigenen Einträge', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')
    await expect(row(page, 'Kalender hakt')).toBeVisible()
    await expect(row(page, 'Dunkles Logo')).toHaveCount(0)
    await expect(row(page, 'Kalender hakt').getByRole('button', { name: 'Bearbeiten' })).toBeVisible()
    await expect(row(page, 'Kalender hakt').getByRole('button', { name: 'Löschen' })).toBeVisible()
  })

  test('klappt die Beschreibung auf', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).click()
    await expect(page.getByText('Der Kalender reagiert nicht.')).toBeVisible()
  })

  test('zeigt Kommentare und ergänzt einen neuen', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    await expect(page.getByText('Tritt bei mir auch auf.')).toBeVisible()
    await expect(page.getByText(/Becker, Ben · 03\.11\.2026/)).toBeVisible()

    const submit = page.getByRole('button', { name: 'Kommentieren' })
    await expect(submit).toBeDisabled()
    await page.getByRole('textbox', { name: 'Neuer Kommentar' }).fill('Bei mir hilft ein Neuladen.')
    await submit.click()

    await expect(page.getByText('Bei mir hilft ein Neuladen.')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Neuer Kommentar' })).toHaveValue('')
    expect(api.sent('POST', '/request/r1/comments')[0]!.body).toEqual({ content: 'Bei mir hilft ein Neuladen.' })
  })

  test('hält den Kommentarbereich bei langen Texten innerhalb der Tabelle', async ({ page, api, loginAs }) => {
    await loginAs('user')
    api.state.requests[0]!.headline = 'Kalender hakt ' + 'beim Wechsel zwischen den Monaten '.repeat(5)
    api.state.requests[0]!.description = 'x'.repeat(600)
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    const submit = page.getByRole('button', { name: 'Kommentieren' })
    await expect(submit).toBeVisible()

    const horizontal = async (element: { boundingBox: () => Promise<{ x: number, width: number } | null> }) => {
      const box = (await element.boundingBox())!
      return { left: box.x, right: box.x + box.width }
    }
    const area = await horizontal(page.locator('table').locator('..'))
    const textbox = await horizontal(page.getByRole('textbox', { name: 'Neuer Kommentar' }))
    expect(textbox.right - textbox.left).toBeGreaterThan((area.right - area.left) * 0.8)
    for (const element of [submit, page.getByRole('textbox', { name: 'Neuer Kommentar' }), page.getByText('xxxx')]) {
      const { left, right } = await horizontal(element)
      expect(left).toBeGreaterThanOrEqual(area.left)
      expect(right).toBeLessThanOrEqual(area.right)
    }
  })

  test('erlaubt keine Kommentare zu geschlossenen Einträgen', async ({ page, api, loginAs }) => {
    await loginAs('user')
    api.state.requests[0]!.status = 'CLOSED'
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    await expect(page.getByText('Tritt bei mir auch auf.')).toBeVisible()
    await expect(page.getByText('Nur offene Einträge können kommentiert werden.')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Neuer Kommentar' })).toHaveCount(0)
  })

  test('lässt Super-Administratoren mit einem Kommentar schließen', async ({ page, api, loginAs }) => {
    await loginAs('super')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    await page.getByRole('textbox', { name: 'Neuer Kommentar' }).fill('Mit dem letzten Update behoben.')
    await page.getByRole('button', { name: 'Weitere Aktionen' }).click()
    await expect(page.getByRole('menuitem', { name: 'Kommentieren und abweisen' })).toBeVisible()
    await page.getByRole('menuitem', { name: 'Kommentieren und schließen' }).click()

    await expect(toast(page, 'Eintrag geschlossen')).toBeVisible()
    expect(api.sent('POST', '/request/r1/comments')[0]!.body).toEqual({ content: 'Mit dem letzten Update behoben.', status: 'CLOSED' })
    await expect(row(page, 'Kalender hakt')).toContainText('Geschlossen')
    await expect(page.getByText('Mit dem letzten Update behoben.')).toBeVisible()
    await expect(page.getByText('Nur offene Einträge können kommentiert werden.')).toBeVisible()
  })

  test('bietet Benutzern kein Schließen an, auch nicht ihrem Autor', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    await expect(page.getByRole('button', { name: 'Kommentieren' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Weitere Aktionen' })).toHaveCount(0)
  })

  test('meldet Fehler beim Kommentieren und behält den Text', async ({ page, api, loginAs }) => {
    await loginAs('user')
    api.fail('POST', /^\/request\/r1\/comments$/)
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Details ein-/ausblenden' }).locator('visible=true').click()
    await page.getByRole('textbox', { name: 'Neuer Kommentar' }).fill('Geht nicht')
    await page.getByRole('button', { name: 'Kommentieren' }).click()

    await expect(toast(page, 'Kommentar konnte nicht gespeichert werden')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Neuer Kommentar' })).toHaveValue('Geht nicht')
  })

  test('legt einen neuen Eintrag an', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')
    await expect(row(page, 'Kalender hakt')).toBeVisible()

    await page.getByRole('button', { name: 'Neu erstellen' }).click()
    const dialog = page.getByRole('dialog')
    const save = dialog.getByRole('button', { name: 'Speichern' })
    await expect(save).toBeDisabled()

    await field(page, 'Thema').fill('Neuer Fehler')
    await dialog.getByRole('textbox', { name: 'Beschreibung' }).fill('Geht nicht.')
    await dialog.getByRole('radio', { name: /Feature/ }).click()
    await save.click()

    await expect(toast(page, 'Bug/Feature erfolgreich erstellt')).toBeVisible()
    // the server sets author and status
    await expect(row(page, 'Neuer Fehler')).toContainText('Uta User')
    await expect(row(page, 'Neuer Fehler')).toContainText('Offen')
    expect(api.sent('POST', '/request/save')[0]!.body).toMatchObject({ headline: 'Neuer Fehler', description: 'Geht nicht.', type: 'FEATURE' })
  })

  test('lässt den Autor bearbeiten, aber nicht den Status ändern', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Bearbeiten' }).click()
    const dialog = page.getByRole('dialog')
    await expect(field(page, 'Thema')).toHaveValue('Kalender hakt')
    await expect(dialog.getByRole('combobox')).toHaveCount(0)
    await field(page, 'Thema').fill('Kalender hakt manchmal')
    await dialog.getByRole('button', { name: 'Speichern' }).click()

    await expect(row(page, 'Kalender hakt manchmal')).toContainText('Offen')
    expect(api.sent('POST', '/request/save')[0]!.body).toMatchObject({ id: 'r1', headline: 'Kalender hakt manchmal' })
    expect(api.sent('PUT', /^\/request\/r1\/status$/)).toHaveLength(0)
  })

  test('lässt Super-Administratoren den Status ändern', async ({ page, api, loginAs }) => {
    await loginAs('super')
    await page.goto('/request/list')

    await row(page, 'Dunkles Logo').getByRole('button', { name: 'Bearbeiten' }).click()
    const dialog = page.getByRole('dialog')
    await expect(field(page, 'Thema')).toHaveValue('Dunkles Logo')
    await dialog.getByRole('combobox').click()
    await page.getByRole('option', { name: 'Geschlossen' }).click()
    await dialog.getByRole('button', { name: 'Speichern' }).click()

    await expect(row(page, 'Dunkles Logo')).toContainText('Geschlossen')
    expect(api.sent('PUT', '/request/r2/status')[0]!.body).toEqual({ status: 'CLOSED' })
  })

  test('löscht einen eigenen Eintrag nach Rückfrage', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')

    await row(page, 'Kalender hakt').getByRole('button', { name: 'Löschen' }).click()
    await expect(page.getByText('„Kalender hakt“ wirklich löschen?')).toBeVisible()
    await page.getByRole('dialog').getByRole('button', { name: 'Löschen' }).click()

    await expect(toast(page, 'Eintrag gelöscht')).toBeVisible()
    await expect(row(page, 'Kalender hakt')).toHaveCount(0)
    expect(api.sent('DELETE', '/request/delete/r1')).toHaveLength(1)
  })

  test('verwirft Eingaben beim Abbrechen', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/request/list')
    await expect(row(page, 'Kalender hakt')).toBeVisible()

    await page.getByRole('button', { name: 'Neu erstellen' }).click()
    await field(page, 'Thema').fill('Doch nicht')
    await page.getByRole('dialog').getByRole('button', { name: 'Abbrechen' }).click()
    await expect(page.getByRole('dialog')).toHaveCount(0)
    expect(api.sent('POST', '/request/save')).toHaveLength(0)
  })

  test('meldet Fehler beim Speichern', async ({ page, api, loginAs }) => {
    await loginAs('user')
    api.fail('POST', /^\/request\/save$/)
    await page.goto('/request/list')
    await expect(row(page, 'Kalender hakt')).toBeVisible()

    await page.getByRole('button', { name: 'Neu erstellen' }).click()
    await field(page, 'Thema').fill('Neu')
    await page.getByRole('dialog').getByRole('textbox', { name: 'Beschreibung' }).fill('Text')
    await page.getByRole('dialog').getByRole('button', { name: 'Speichern' }).click()
    await expect(toast(page, 'Fehler beim Erstellen')).toBeVisible()
  })
})
