import type { Page } from '@playwright/test'
import { expect, field, test, toast } from './support/test'

const row = (page: Page, text: string) => page.locator('tr', { hasText: text })

test.describe('Mitgliederliste', () => {
  test('zeigt Mitglieder mit Status, Dienstplan-Antwort und Diensten', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await expect(row(page, 'Albers')).toContainText('anna@example.org')
    await expect(row(page, 'Albers')).toContainText('15.03.1990')
    await expect(row(page, 'Albers')).toContainText('Aktiv')
    await expect(row(page, 'Albers')).toContainText('Ich kann')
    await expect(row(page, 'Albers').locator('[data-service-badge]')).toHaveText(['Frühdienst · 2–5', 'Spätdienst · 2–5'])
    await expect(row(page, 'Becker')).toContainText('Passiv')
    await expect(row(page, 'Becker')).toContainText('Ich kann nicht')
    // members without services are in the list, but not on the plans
    await expect(row(page, 'Förder')).toContainText('Fördernd')
    await expect(row(page, 'Förder')).toContainText('nicht im Dienstplan')
  })

  test('filtert serverseitig', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    await expect(row(page, 'Albers')).toBeVisible()

    await page.getByPlaceholder('Filter').fill('becker')
    await expect(row(page, 'Albers')).toHaveCount(0)
    await expect(row(page, 'Becker')).toBeVisible()
    expect(api.sent('GET', '/participant/page').at(-1)!.query.get('search')).toBe('becker')
  })

  test('sortiert serverseitig', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    await expect(row(page, 'Albers')).toBeVisible()

    await page.getByRole('button', { name: 'Vorname', exact: true }).click()
    await expect.poll(() => api.sent('GET', '/participant/page').at(-1)!.query.get('sort')).toBe('firstname,asc')
  })

  test('bearbeitet ein Mitglied', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await row(page, 'Albers').getByRole('button', { name: 'Bearbeiten' }).click()
    const editing = page.locator('tr').filter({ has: page.getByRole('button', { name: 'Speichern' }) })
    await editing.locator('input').first().fill('Ahrens')
    await editing.getByRole('button', { name: 'Speichern' }).click()

    await expect(page.getByText('Mitglied erfolgreich aktualisiert')).toBeVisible()
    await expect(row(page, 'Ahrens')).toBeVisible()
    expect(api.sent('POST', '/participant/save')[0]!.body).toMatchObject({ id: 'p1', lastname: 'Ahrens' })
  })

  test('überschreibt die Standardantwort eines Mitglieds', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await row(page, 'Albers').getByRole('button', { name: 'Bearbeiten' }).click()
    const editing = page.locator('tr').filter({ has: page.getByRole('button', { name: 'Speichern' }) })
    await editing.getByRole('combobox', { name: 'Dienstplan' }).click()
    await page.getByRole('option', { name: 'Ich kann nicht' }).click()
    await editing.getByRole('button', { name: 'Speichern' }).click()

    await expect(page.getByText('Mitglied erfolgreich aktualisiert')).toBeVisible()
    expect(api.sent('POST', '/participant/save')[0]!.body).toMatchObject({ id: 'p1', memberStatus: 'Aktiv', availabilityOverride: 'UNAVAILABLE' })
    await expect(row(page, 'Albers')).toContainText('überschrieben')
  })

  test('stellt die Anzahl der Dienste je Dienst ein und wählt Dienste ab', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    await expect(row(page, 'Albers').locator('[data-service-badge="s1"]')).toHaveText('Frühdienst · 2–5')

    await row(page, 'Albers').getByRole('button', { name: 'Bearbeiten' }).click()
    const editing = page.locator('tr').filter({ has: page.getByRole('button', { name: 'Speichern' }) })
    const service = editing.getByRole('checkbox', { name: 'Frühdienst', exact: true })

    await expect(service).toBeChecked()
    await service.click()
    await expect(service).not.toBeChecked()
    await expect(editing.getByRole('textbox', { name: 'Frühdienst: Mindestens' })).toHaveCount(0)
    // ticked again: the default range of the settings
    await service.click()
    await expect(editing.getByRole('textbox', { name: 'Frühdienst: Mindestens' })).toHaveValue('2')
    await expect(editing.getByRole('textbox', { name: 'Frühdienst: Höchstens' })).toHaveValue('5')

    // Spätdienst: 3 to no limit, minimum above maximum is refused at the field
    await editing.getByRole('textbox', { name: 'Spätdienst: Mindestens' }).fill('3')
    await editing.getByRole('textbox', { name: 'Spätdienst: Höchstens' }).fill('2')
    await expect(editing.getByText('Das Minimum darf nicht über dem Maximum liegen.')).toBeVisible()
    await editing.getByRole('textbox', { name: 'Spätdienst: Höchstens' }).fill('')
    // Frühdienst only on request
    await editing.getByRole('switch', { name: 'Frühdienst: Nur auf Wunsch' }).click()

    await editing.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByText('Mitglied erfolgreich aktualisiert')).toBeVisible()
    const saved = api.sent('POST', '/participant/save')[0]!.body.participantServices
    expect(saved.map((ps: any) => [ps.service.id, ps.minAssignments, ps.maxAssignments])).toEqual([['s2', 3, null], ['s1', 0, 0]])
    await expect(row(page, 'Albers').locator('[data-service-badge="s1"]')).toHaveText('Frühdienst · Nur auf Wunsch')
    await expect(row(page, 'Albers').locator('[data-service-badge="s2"]')).toHaveText('Spätdienst · mind. 3')
  })

  test('setzt die Anzahl eines Dienstes für alle Mitglieder', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await page.getByRole('button', { name: 'Dienstanzahl für alle setzen' }).click()
    const dialog = page.getByRole('dialog')
    await dialog.getByRole('combobox').click()
    await page.getByRole('option', { name: 'Spätdienst' }).click()
    await dialog.getByRole('textbox', { name: 'Mindestens' }).fill('1')
    await dialog.getByRole('textbox', { name: 'Höchstens' }).fill('3')
    await dialog.getByRole('button', { name: 'Für alle übernehmen' }).click()

    await expect(page.getByText(/Bei \d+ Mitgliedern geändert\.|Bei einem Mitglied geändert\./)).toBeVisible()
    expect(api.sent('PUT', '/participant/service-range')[0]!.body).toEqual({ serviceId: 's2', minAssignments: 1, maxAssignments: 3 })
  })

  test('bricht die Bearbeitung ohne Speichern ab', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await row(page, 'Albers').getByRole('button', { name: 'Bearbeiten' }).click()
    await page.getByRole('button', { name: 'Abbrechen' }).click()

    await expect(page.getByRole('button', { name: 'Speichern' })).toHaveCount(0)
    expect(api.sent('POST', '/participant/save')).toHaveLength(0)
  })

  test('löscht ein Mitglied', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')

    await row(page, 'Becker').getByRole('button', { name: 'Löschen' }).click()
    await expect(page.getByText('Mitglied erfolgreich gelöscht')).toBeVisible()
    await expect(row(page, 'Becker')).toHaveCount(0)
    expect(api.sent('DELETE', '/participant/delete/p2')).toHaveLength(1)
  })

  test('meldet Fehler beim Löschen', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    api.fail('DELETE', /^\/participant\/delete\//)
    await page.goto('/members/list')
    await row(page, 'Becker').getByRole('button', { name: 'Löschen' }).click()
    await expect(page.getByText('Fehler beim Löschen des Mitglieds')).toBeVisible()
  })

  test('kopiert den Registrierungsschlüssel', async ({ page, loginAs }) => {
    await page.addInitScript(() => {
      Object.defineProperty(navigator, 'clipboard', {
        configurable: true,
        value: { writeText: (text: string) => { (window as any).copied = text; return Promise.resolve() } },
      })
    })
    await loginAs('schedule')
    await page.goto('/members/list')

    await row(page, 'Albers').getByRole('button', { name: 'Kopieren' }).click()
    await expect(toast(page, 'Der Registrierungsschlüssel wurde in die Zwischenablage kopiert.')).toBeVisible()
    expect(await page.evaluate(() => (window as any).copied)).toBe('KEY-p1')
  })

  test('blendet den Schlüssel mit Vereinsflieger-Anmeldung aus', async ({ page, api, loginAs }) => {
    api.state.vfLogin = true
    await loginAs('schedule')
    await page.goto('/members/list')
    await expect(row(page, 'Albers')).toBeVisible()
    await expect(page.getByText('KEY-p1')).toHaveCount(0)
  })

  test('blendet Mitglieder mit gewähltem Status aus und merkt sich die Wahl', async ({ page, api, loginAs }) => {
    await loginAs('members')
    await page.goto('/members/list')
    await expect(row(page, 'Förder')).toBeVisible()

    await page.getByRole('button', { name: 'Status ausblenden' }).click()
    await page.getByRole('option', { name: 'Fördernd' }).click()
    await page.keyboard.press('Escape')

    await expect(row(page, 'Förder')).toHaveCount(0)
    await expect(row(page, 'Albers')).toBeVisible()
    expect(api.sent('GET', '/participant/page').at(-1)!.query.getAll('hideStatus')).toEqual(['Fördernd'])

    await page.reload()
    await expect(row(page, 'Albers')).toBeVisible()
    await expect(row(page, 'Förder')).toHaveCount(0)
  })

  test('blättert durch die Seiten', async ({ page, api, loginAs }) => {
    const template = api.state.participants[0]!
    for (let i = 0; i < 25; i++) {
      api.state.participants.push({ ...template, id: `x${i}`, lastname: `Zimmer${String(i).padStart(2, '0')}`, email: `z${i}@example.org` })
    }
    await loginAs('schedule')
    await page.goto('/members/list')
    await expect(row(page, 'Albers')).toBeVisible()

    await page.getByRole('button', { name: 'Seite 2', exact: true }).click()
    await expect.poll(() => api.sent('GET', '/participant/page').at(-1)!.query.get('page')).toBe('1')
    await expect(row(page, 'Zimmer24')).toBeVisible()
  })
})

test.describe('Mitglied anlegen', () => {
  const fillNames = async (page: Page) => {
    await field(page, 'Vorname').fill('Clara')
    await field(page, 'Nachname').fill('Conrad')
    await field(page, 'Email').fill('clara@example.org')
  }

  test('speichert mit Status und Diensten', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/add')
    await expect(page.getByText('Frühdienst')).toBeVisible()

    await fillNames(page)
    await page.locator('[data-member-status] input, input[data-member-status]').first().fill('Passiv')
    await page.getByRole('checkbox', { name: 'Frühdienst' }).click()
    await page.getByRole('button', { name: 'Speichern' }).click()

    await expect(page.getByText('Mitglied erfolgreich gespeichert')).toBeVisible()
    const body = api.sent('POST', '/participant/save')[0]!.body
    expect(body).toMatchObject({ firstname: 'Clara', lastname: 'Conrad', email: 'clara@example.org', memberStatus: 'Passiv', availabilityOverride: null })
    expect(body.participantServices.map((ps: any) => ps.service.id)).toEqual(['s1'])
    await expect(field(page, 'Vorname')).toHaveValue('')
  })

  test('meldet bereits vorhandene Mitglieder', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    api.fail('POST', /^\/participant\/save$/, 409)
    await page.goto('/members/add')
    await fillNames(page)
    await page.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByText('Mitglied existiert bereits')).toBeVisible()
  })

  test('meldet sonstige Fehler', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    api.fail('POST', /^\/participant\/save$/, 500)
    await page.goto('/members/add')
    await fillNames(page)
    await page.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByText('Fehler beim Speichern des Mitglieds')).toBeVisible()
  })
})

test.describe('Mitglieder importieren', () => {
  const upload = async (page: Page) => {
    await page.locator('input[type="file"]').setInputFiles({
      name: 'teilnehmer.csv', mimeType: 'text/csv', buffer: Buffer.from('a;b'),
    })
    await page.getByRole('button', { name: 'Mitglieder importieren' }).click()
  }

  test('verlangt eine Datei', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/import')
    await page.getByRole('button', { name: 'Mitglieder importieren' }).click()
    await expect(page.getByText('Please select a file to upload')).toBeVisible()
  })

  test('zeigt nur Mitglieder mit Änderungen und blendet die übrigen auf Wunsch ein', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/import')
    await upload(page)

    await expect(row(page, 'Neu')).toContainText('Neu im Import')
    await expect(row(page, 'Albers')).toContainText('Änderungen')
    // the changed field shows the old and the new value
    await expect(row(page, 'Albers').locator('[data-changed-field="firstname"]')).toContainText('Anna')
    await expect(row(page, 'Albers').locator('[data-changed-field="firstname"]')).toContainText('Annika')
    await expect(row(page, 'Becker')).toContainText('Fehlend im Import')
    await expect(row(page, 'User')).toHaveCount(0)

    await page.getByRole('button', { name: 'Unveränderte Mitglieder anzeigen (1)' }).click()
    await expect(row(page, 'User')).toContainText('Keine Änderungen')
  })

  test('übernimmt neue, geänderte und fehlende Mitglieder einzeln', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/import')
    await upload(page)

    await row(page, 'Albers').getByRole('button', { name: 'Änderung übernehmen' }).click()
    await expect(toast(page, 'Mitglied erfolgreich aktualisiert')).toBeVisible()
    expect(api.sent('POST', '/participant/import/accept')[0]!.body.participants).toMatchObject([{ email: 'anna@example.org', firstname: 'Annika' }])
    await expect(row(page, 'Albers')).toHaveCount(0)

    await row(page, 'Neu').getByRole('button', { name: 'Teilnehmer hinzufügen' }).click()
    await expect(toast(page, 'Mitglied erfolgreich importiert')).toBeVisible()
    expect(api.sent('POST', '/participant/import/accept')[1]!.body.participants).toMatchObject([{ lastname: 'Neu', memberStatus: 'Aktiv', serviceIds: ['s1'] }])

    await row(page, 'Becker').getByRole('button', { name: 'Teilnehmer entfernen' }).click()
    await expect(toast(page, 'Mitglied erfolgreich gelöscht')).toBeVisible()
    expect(api.sent('DELETE', '/participant/delete/p2')).toHaveLength(1)
    expect(api.sent('POST', '/participant/save')).toHaveLength(0)
  })

  test('übernimmt alle Änderungen erst nach Bestätigung', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/import')
    await upload(page)

    await page.getByRole('button', { name: 'Alle übernehmen (2)' }).click()
    await expect(page.getByText('auch von Hand geänderte Dienste werden ersetzt')).toBeVisible()
    expect(api.sent('POST', '/participant/import/accept')).toHaveLength(0)

    await page.getByRole('dialog').getByRole('button', { name: 'Alle übernehmen' }).click()
    await expect(toast(page, '1 Mitglieder angelegt, 1 aktualisiert')).toBeVisible()
    expect(api.sent('POST', '/participant/import/accept')[0]!.body.participants.map((p: any) => p.lastname).sort()).toEqual(['Albers', 'Neu'])
  })

  test('meldet Fehler beim Hochladen', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    api.fail('POST', /^\/participant\/import$/)
    await page.goto('/members/import')
    await upload(page)
    await expect(page.getByText('An error occurred while uploading the file')).toBeVisible()
  })
})
