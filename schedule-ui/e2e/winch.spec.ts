import type { Page } from '@playwright/test'
import { expect, expectPath, field, isMobile, openNavigation, test, toast } from './support/test'

const rope = (page: Page, id: string) => page.locator(`[data-rope="${id}"]`)
const year = new Date().getFullYear()

/** On phones the toasts cover the page, so they are closed before going on. */
const dismissToasts = async (page: Page) => {
  const close = page.getByRole('region', { name: /Benachrichtigungen/ }).getByRole('button', { name: /Schließen|Close/ })
  while (await close.count()) {
    await close.first().click()
  }
}

const pinFields = (page: Page) => page.locator('[data-kiosk-pin] input[data-slot="base"]')

test.describe('Windenbuch', () => {
  test('ist über das Menü „Betrieb“ erreichbar, nicht mehr über „Wartung“', async ({ page, loginAs }) => {
    test.skip(isMobile(page), 'auf kleinen Bildschirmen steht der Eintrag direkt im ausgeklappten Menü')
    await loginAs('user')
    // the home page links the winch book as a tile, so the menu is checked elsewhere
    await page.goto('/plan/list')
    await openNavigation(page)
    await page.getByRole('navigation').getByRole('button', { name: 'Wartung' }).click()
    await expect(page.getByRole('link', { name: 'Mängelbuch' }).locator('visible=true')).toHaveCount(1)
    await expect(page.getByRole('link', { name: 'Windenbuch', exact: true }).locator('visible=true')).toHaveCount(0)
    await page.keyboard.press('Escape')

    await page.getByRole('navigation').getByRole('button', { name: 'Betrieb' }).click()
    await expect(page.getByRole('link', { name: 'Windenbuch-Einstellungen' })).toHaveCount(0)
    await page.getByRole('link', { name: 'Windenbuch', exact: true }).locator('visible=true').first().click()
    await expectPath(page, '/maintenance/winch')
    await expect(page.getByRole('heading', { name: 'Windenbuch', exact: true })).toBeVisible()
  })

  test('der Windenfahrer legt die Betriebsrichtung fest und nimmt sie wieder zurück', async ({ page, api, loginAs }) => {
    api.state.winch.directions = [{ id: 'dir-25', name: '25' }, { id: 'dir-07', name: '07' }]
    api.state.winch.flightDirection = '25'
    await loginAs('user')
    await page.goto('/maintenance/winch')
    const value = page.locator('[data-winch-direction-value]')
    await expect(value).toHaveText('25')
    await expect(page.locator('[data-winch-direction-source]')).toHaveText('Vom Betriebsleiter festgelegt')

    await page.getByRole('button', { name: 'Auf 07 festlegen' }).click()
    await expect(value).toHaveText('07')
    await expect(page.locator('[data-winch-direction-differs]')).toContainText('Der Betriebsleiter hat 25 festgelegt.')

    await page.getByRole('button', { name: 'Festlegung zurücknehmen' }).click()
    await expect(value).toHaveText('25')
  })

  test('zeigt Betriebs-Admins die Windenbuch-Einstellungen als Tab der Einstellungen', async ({ page, loginAs }) => {
    await loginAs('operations')
    await page.goto('/')
    await openNavigation(page)
    await page.getByRole('navigation').getByRole('link', { name: 'Einstellungen', exact: true }).locator('visible=true').first().click()
    await expectPath(page, '/settings')
    // the winch book and the operations, the administration is for administrators
    await expect(page.getByRole('tab')).toHaveText(['Windenbuch', 'Betrieb'])
    await page.locator('[data-settings-section="ropes"]').click()
    await expect(page.locator('[data-option-list="ropes"]')).toBeVisible()

    // the former address leads there too
    await page.goto('/maintenance/winch/settings')
    await expect(page).toHaveURL(/\/settings\?tab=winch$/)
    await expect(page.getByRole('tab', { name: 'Windenbuch' })).toHaveAttribute('aria-selected', 'true')
  })

  test('die Startseite führt direkt zum Windenbuch', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await page.locator('main').getByRole('link', { name: /Windenbuch/ }).first().click()
    await expectPath(page, '/maintenance/winch')
  })

  test('ein Windenfahrer erfasst Vorfälle, Fotos und Bemerkungen für heute', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/maintenance/winch')
    await expect(page.locator('[data-drivers]')).toContainText('Noch niemand')
    await expect(rope(page, 'r1').locator('[data-add-incident]')).toHaveCount(5)

    // a rope break with a comment
    await rope(page, 'r1').getByRole('button', { name: 'Seilriss', exact: true }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Seilriss an Seil 1 erfassen')
    // the required question of the rope break has to be answered first
    await dialog.getByRole('textbox').fill('kurz vor dem Ausklinken')
    await dialog.getByRole('button', { name: 'Erfassen' }).click()
    await expect(dialog).toContainText('Bitte beantworten.')
    await dialog.getByRole('radio', { name: 'Ja' }).click()
    await dialog.getByRole('button', { name: 'Erfassen' }).click()
    await expect(toast(page, 'Seilriss erfasst.')).toBeVisible()
    await expect(rope(page, 'r1').locator('[data-incidents]')).toContainText('kurz vor dem Ausklinken')
    await expect(rope(page, 'r1').locator('[data-incidents]')).toContainText('Windenfahrer: user@example.org')
    await expect(page.locator('[data-drivers]')).toContainText('user@example.org')
    await expect(rope(page, 'r1').locator('[data-incident-answers]')).toContainText('Wurde der Seilriss behoben?')
    expect(api.sent('POST', '/maintenance/winch/incidents')[0]!.body).toEqual({
      ropeId: 'r1', typeId: 't1', comment: 'kurz vor dem Ausklinken', answers: [{ questionId: 'q-t1', answer: 'YES' }], materials: []
    })

    // any number of incidents of any kind, the comment is optional
    await rope(page, 'r1').getByRole('button', { name: 'Seilriss', exact: true }).click()
    await page.getByRole('dialog').getByRole('radio', { name: 'Nein' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Erfassen' }).click()
    await rope(page, 'r2').getByRole('button', { name: 'Schlaufe', exact: true }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Erfassen' }).click()
    await expect(rope(page, 'r1').locator('[data-incident-counts]')).toContainText('Seilriss × 2')
    await expect(rope(page, 'r2').locator('[data-incident-counts]')).toContainText('Schlaufe × 1')
    await dismissToasts(page)

    // a photo of rope 2
    // (phones open the camera, other devices the file dialog; both end in an input of the picker)
    await expect(rope(page, 'r2').getByRole('button', { name: isMobile(page) ? 'Foto aufnehmen' : 'Foto hochladen' })).toBeVisible()
    await rope(page, 'r2').locator('[data-photo-input]').setInputFiles({ name: 'spleiss.png', mimeType: 'image/png', buffer: Buffer.from('iVBORw0KGgo=', 'base64') })
    await expect(rope(page, 'r2').locator('[data-photo]')).toHaveCount(1)
    expect(api.sent('POST', '/maintenance/winch/ropes/r2/photos')).toHaveLength(1)

    // remarks of the day and of a rope
    await page.locator('[data-day-remark-input]').fill('48 Starts, Winde nachgetankt')
    await page.locator('[data-save-day-remark]').click()
    await expect(page.locator('[data-day-remark]')).toContainText('Zuletzt geändert von user@example.org')
    await rope(page, 'r1').locator('[data-rope-remark-input]').fill('Seil an der Kausch neu gespleißt')
    await rope(page, 'r1').locator('[data-save-rope-remark]').click()
    await expect(rope(page, 'r1')).toContainText('Zuletzt geändert von user@example.org')

    // everything is still there after a reload
    await page.reload()
    await expect(rope(page, 'r1').locator('[data-incident]')).toHaveCount(2)
    await expect(page.locator('[data-day-remark-input]')).toHaveValue('48 Starts, Winde nachgetankt')
    await expect(rope(page, 'r1').locator('[data-rope-remark-input]')).toHaveValue('Seil an der Kausch neu gespleißt')
  })

  test('Windenfahrer zählen die Starts je Seil, der Gesamtzähler zählt mit', async ({ page, api, loginAs }) => {
    // 1000 Starts vor dem Windenbuch, 25 an einem früheren Tag
    api.state.winch.ropes[0].launchOffset = 1000
    api.state.winch.days[`${year}-05-01`].launches = { r1: { count: 25, by: { id: 'u-ben', name: 'Becker, Ben' } } }
    await loginAs('user')
    await page.goto('/maintenance/winch')
    const launches = (id: string) => rope(page, id).locator('[data-launches]')
    await expect(launches('r1')).toContainText('Starts heute')
    await expect(launches('r1').locator('[data-launches-input]')).toHaveValue('0')
    await expect(launches('r1').locator('[data-launch-total]')).toHaveText('Gesamt: 1025')

    // "+" zählt jeweils einen Start, wer zählt, ist Windenfahrer
    const plus = rope(page, 'r1').getByRole('button', { name: 'Einen Start an Seil 1 zählen' })
    await plus.click()
    await expect(launches('r1').locator('[data-launches-input]')).toHaveValue('1')
    await plus.click()
    await expect(launches('r1').locator('[data-launches-input]')).toHaveValue('2')
    await expect(launches('r1').locator('[data-launch-total]')).toHaveText('Gesamt: 1027')
    await expect(page.locator('[data-drivers]')).toContainText('user@example.org')
    await expect(launches('r1')).toContainText('Zuletzt gezählt von user@example.org')
    expect(api.sent('POST', '/maintenance/winch/ropes/r1/launches')).toHaveLength(2)
    await expect(launches('r2').locator('[data-launch-total]')).toHaveText('Gesamt: 0')

    // von Hand eingetragen
    await launches('r2').locator('[data-launches-input]').fill('12')
    await launches('r2').getByRole('button', { name: 'Speichern' }).click()
    await expect(launches('r2').locator('[data-launch-total]')).toHaveText('Gesamt: 12')
    expect(api.sent('PUT', /^\/maintenance\/winch\/days\/[\d-]+\/ropes\/r2\/launches$/)[0]!.body).toEqual({ launches: 12 })
    await launches('r1').locator('[data-launches-input]').fill('10000')
    await expect(launches('r1').locator('[data-launches-invalid]')).toBeVisible()

    // bleibt nach dem Neuladen
    await page.reload()
    await expect(launches('r1').locator('[data-launches-input]')).toHaveValue('2')
    await expect(launches('r2').locator('[data-launches-input]')).toHaveValue('12')

    // frühere Tage: nur lesen
    await page.goto(`/maintenance/winch/days/${year}-05-01`)
    await expect(launches('r1')).toContainText('Starts an diesem Tag')
    await expect(launches('r1').locator('[data-launches-value]')).toHaveText('25')
    await expect(page.locator('[data-count-launch]')).toHaveCount(0)
  })

  test('Betriebs-Admins buchen ein verschlissenes Seil aus, ein neues gleichen Namens tritt an seine Stelle', async ({ page, api, loginAs }) => {
    // 300 Starts vor dem Windenbuch, 25 am früheren Tag im Mai (mit einem Seilriss)
    api.state.winch.ropes[0].launchOffset = 300
    api.state.winch.days[`${year}-05-01`].launches = { r1: { count: 25, by: { id: 'u-ben', name: 'Becker, Ben' } } }
    await loginAs('operations')
    await page.goto('/maintenance/winch')
    await rope(page, 'r1').getByRole('button', { name: 'Seil 1 ausbuchen' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Starts gesamt: 325')
    await expect(dialog).toContainText('An seine Stelle tritt ein neues Seil „Seil 1“ ohne Starts und ohne Vorfälle.')
    await dialog.getByLabel('Grund').fill('Verschlissen, ersetzt')
    await dialog.getByRole('button', { name: 'Ausbuchen und neues Seil anlegen' }).click()
    await expect(toast(page, 'Seil 1 ausgebucht, neues Seil angelegt')).toBeVisible()
    expect(api.sent('POST', '/maintenance/winch/settings/ropes/r1/retire')[0]!.body).toEqual({ comment: 'Verschlissen, ersetzt' })

    // heute steht nur noch das neue Seil 1 da, bei null
    await expect(page.locator('[data-rope]')).toHaveCount(2)
    const fresh = page.locator('[data-rope]').first()
    await expect(fresh).not.toHaveAttribute('data-rope', 'r1')
    await expect(fresh.locator('h2')).toContainText('Seil 1')
    await expect(fresh.locator('[data-launch-total]')).toHaveText('Gesamt: 0')

    // der frühere Tag zeigt das alte Seil als ausgebucht
    await page.goto(`/maintenance/winch/days/${year}-05-01`)
    await expect(rope(page, 'r1').locator('[data-retired]')).toContainText('Ausgebucht am')
    await expect(page.locator('[data-retire-rope]')).toHaveCount(0)

    // die Statistik hält den Stand beim Ausbuchen fest
    await page.goto('/statistics')
    const retired = page.locator('[data-statistics-card="winch-retired-ropes"]')
    await expect(retired).toContainText('Seil 1')
    await expect(retired).toContainText('325')
    await expect(retired).toContainText('Seilriss 1')
    await expect(retired).toContainText('Verschlissen, ersetzt')
  })

  test('frühere Tage stehen im Logbuch der Winde und sind nur zu lesen', async ({ page, api, loginAs }) => {
    api.state.winch.days[`${year - 1}-08-15`] = { remark: null, remarkVersion: 0, remarkUpdatedBy: null, ropeRemarks: {}, photos: [],
      drivers: [{ id: 'u-ben', name: 'Becker, Ben' }],
      incidents: [{ id: 'wi-last-year', ropeId: 'r2', typeId: 't4', driver: { id: 'u-ben', name: 'Becker, Ben' }, createdAt: `${year - 1}-08-15T10:00:00Z`, comment: null }] }
    await loginAs('user')
    await page.goto('/maintenance/winch')
    // no list of earlier days any more; without a linked winch the page explains where they went
    await expect(page.getByRole('link', { name: 'Vorige Einträge' })).toHaveCount(0)
    await expect(page.locator('[data-winch-unlinked]')).toContainText('Logbuch der Winde')

    await page.goto(`/maintenance/winch/days/${year - 1}-08-15`)
    await expect(rope(page, 'r2')).toContainText('Schlaufe')
    await expect(page.locator('[data-add-incident]')).toHaveCount(0)
    await expect(page.locator('[data-day-remark-input]')).toHaveCount(0)
    await expect(page.locator('[data-rope="r1"]')).toHaveCount(0)
  })

  test('das Inventar öffnet sich auf das gefiltert, was zur Winde passt', async ({ page, api, loginAs }) => {
    api.state.winch.defectAircraft = { id: 'w1', label: 'Winde 1 · Winde' }
    await loginAs('user')
    await page.goto('/maintenance/winch')
    await page.locator('[data-winch-inventory]').click()
    // the link names the winch, the page turns it into the filter of its category and type
    await expect(page).toHaveURL(/\/maintenance\/inventory\?fits=OTHER(%7C|\|)Winde$/)
    const items = page.locator('[data-item]')
    // the grease of the winch and the consumables for everything, not the canopy polish of the aircraft
    await expect(items).toHaveCount(3)
    await expect(page.locator('[data-item="i3"]')).toContainText('Sonstiges Gerät · Winde')
    await expect(page.locator('[data-item="i4"]')).toHaveCount(0)
  })

  test('Windenbuch-Admins legen Pflichtfragen je Vorfallart fest', async ({ page, api, loginAs }) => {
    await loginAs('operations')
    await page.goto('/settings?tab=winch&section=incidentTypes')
    const types = page.locator('[data-option-list="incident-types"]')
    await expect(types.locator('[data-option="t1"] [data-questions]')).toContainText('Wurde der Seilriss behoben?')

    await types.locator('[data-option="t4"]').getByRole('button', { name: 'Fragen' }).click()
    const dialog = page.getByRole('dialog')
    await dialog.getByRole('button', { name: 'Frage hinzufügen' }).click()
    await dialog.locator('[data-question-text]').fill('Schlaufe entfernt?')
    await dialog.getByRole('button', { name: 'Speichern' }).click()
    await expect(toast(page, 'Fragen gespeichert')).toBeVisible()
    await expect(types.locator('[data-option="t4"] [data-questions]')).toContainText('Schlaufe entfernt?')
    expect(api.sent('PUT', '/maintenance/winch/settings/incident-types/t4/questions')[0]!.body).toEqual({
      questions: [{ id: null, question: 'Schlaufe entfernt?', answerType: 'YES_NO', required: true, options: [] }]
    })

    // the winch driver has to answer it
    await page.goto('/maintenance/winch')
    await rope(page, 'r1').getByRole('button', { name: 'Schlaufe', exact: true }).click()
    await expect(page.getByRole('dialog')).toContainText('Schlaufe entfernt?')
    await page.getByRole('dialog').getByRole('radio', { name: 'Ja' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Erfassen' }).click()
    await expect(rope(page, 'r1').locator('[data-incident-answers]')).toContainText('Schlaufe entfernt?')
  })

  test('Wartungs-Admins legen Seile und Vorfälle fest und korrigieren ältere Tage', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/maintenance/winch')
    await page.getByRole('link', { name: 'Windenbuch-Einstellungen' }).click()
    await expect(page).toHaveURL(/\/settings\?tab=winch$/)
    await expect(page.getByRole('tab', { name: 'Windenbuch' })).toHaveAttribute('aria-selected', 'true')

    const ropes = page.locator('[data-option-list="ropes"]')
    await page.locator('[data-settings-section="ropes"]').click()
    await ropes.locator('[data-new-option]').fill('Seil 3')
    await ropes.getByRole('button', { name: 'Hinzufügen' }).click()
    await expect(ropes.locator('[data-option-name]')).toHaveCount(3)
    await ropes.locator('[data-new-option]').fill('seil 3')
    await ropes.getByRole('button', { name: 'Hinzufügen' }).click()
    await expect(toast(page, 'Diese Bezeichnung gibt es schon.')).toBeVisible()

    const types = page.locator('[data-option-list="incident-types"]')
    await page.locator('[data-settings-section="incidentTypes"]').click()
    await types.locator('[data-new-option]').fill('Seilverschleiß')
    await types.getByRole('button', { name: 'Hinzufügen' }).click()
    await expect(types.locator('[data-option-name]')).toHaveCount(6)

    // a used incident type is only taken out of use
    await types.locator('[data-option="t1"]').getByRole('button', { name: 'Nicht mehr verwenden' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Nicht mehr verwenden' }).click()
    await expect(types.locator('[data-option="t1"] [data-inactive]')).toBeVisible()
    expect(api.state.winch.incidentTypes.find((type: any) => type.id === 't1').active).toBe(false)

    // the counter of a rope is set here, e.g. to 0 after the rope was replaced
    api.state.winch.days[`${year}-04-01`] = { remark: null, remarkVersion: 0, remarkUpdatedBy: null, ropeRemarks: {}, photos: [], incidents: [],
      drivers: [{ id: 'u-ben', name: 'Becker, Ben' }], launches: { r1: { count: 25, by: { id: 'u-ben', name: 'Becker, Ben' } } } }
    await page.reload()
    await page.locator('[data-settings-section="ropes"]').click()
    await expect(ropes.locator('[data-option="r1"] [data-launch-total-input]')).toHaveValue('25')
    await ropes.locator('[data-option="r1"] [data-launch-total-input]').fill('0')
    await ropes.locator('[data-option="r1"]').getByRole('button', { name: 'Speichern' }).click()
    await expect(toast(page, 'Zählerstand gespeichert')).toBeVisible()
    await expect(ropes.locator('[data-option="r1"] [data-launch-total-input]')).toHaveValue('0')
    expect(api.sent('PUT', '/maintenance/winch/settings/ropes/r1/launch-total')[0]!.body).toEqual({ launchTotal: 0 })
    // the launches of that day stay in the book
    expect(api.state.winch.days[`${year}-04-01`].launches.r1.count).toBe(25)

    await page.goto('/maintenance/winch')
    await expect(rope(page, 'ropes-3')).toContainText('Seil 3')
    await expect(rope(page, 'r1').getByRole('button', { name: 'Seilverschleiß' })).toBeVisible()
    await expect(rope(page, 'r1').getByRole('button', { name: 'Seilriss', exact: true })).toHaveCount(0)

    // earlier days: correct the remark, delete an incident
    await page.goto(`/maintenance/winch/days/${year}-05-01`)
    await expect(page.locator('[data-day-remark-input]')).toHaveValue('Böiger Westwind')
    await page.locator('[data-day-remark-input]').fill('Böiger Westwind, 25 Starts')
    await page.locator('[data-save-day-remark]').click()
    await expect(page.locator('[data-day-remark]')).toContainText('Zuletzt geändert von admin@example.org')
    await rope(page, 'r1').getByRole('button', { name: 'Vorfall löschen' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Löschen' }).click()
    // an earlier day only shows the ropes it has entries of
    await expect(rope(page, 'r1')).toHaveCount(0)
    await expect(page.locator('[data-no-ropes]')).toContainText('An diesem Tag wurde zu keinem Seil etwas eingetragen.')
    await expect(page.locator('[data-day-remark-input]')).toHaveValue('Böiger Westwind, 25 Starts')
  })

  test('ist im Kiosk-Modus benutzbar, ohne Einstellungen', async ({ page, api }) => {
    await page.goto('/login')
    await page.getByRole('tab', { name: 'Kiosk' }).click()
    // the winch operation starts in the winch book (user@example.org is a winch driver)
    await page.locator('[data-kiosk-operation="winch"]').click()
    await field(page, 'E-Mail-Adresse').fill('user@example.org')
    await pinFields(page).first().click()
    await page.keyboard.type('123456')
    await expectPath(page, '/maintenance/winch')
    await expect(page.locator('[data-settings-link]')).toHaveCount(0)

    await rope(page, 'r2').getByRole('button', { name: 'Vorseilriss' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Erfassen' }).click()
    await expect(rope(page, 'r2').locator('[data-incident]')).toHaveCount(1)
    expect(api.sent('POST', '/maintenance/winch/incidents')).toHaveLength(1)

    // the settings are not open in the kiosk
    await page.goto('/maintenance/winch/settings')
    await expectPath(page, '/maintenance/winch')
  })

  test('ist nur für Windenfahrer und Wartungs-/Betriebs-Admins da', async ({ page, api, loginAs }) => {
    // nobody@example.org has no member with the service of the winch drivers
    await loginAs('nobody')
    await page.goto('/')
    // wait for the tiles before checking one is missing (and before the next goto, the starting app still replaces the URL)
    await expect(page.locator('main a[href="/maintenance"]')).toBeVisible()
    await expect(page.locator('main a[href="/maintenance/winch"]')).toHaveCount(0)
    await page.goto('/maintenance/winch')
    await expectPath(page, '/permission-denied')
    expect(api.sent('GET', '/maintenance/winch/days/today')).toHaveLength(0)
    await expect(page.locator('main')).toBeVisible()

    // checklists, defect book and logbook stay open
    await page.goto('/maintenance/logbook')
    await expectPath(page, '/maintenance/logbook')
    // wait for the page itself: the router still replaces the URL while the app starts, which would interrupt the next goto
    await expect(page.getByRole('heading', { name: 'Logbuch', level: 1 })).toBeVisible()
    await page.goto('/operations')
    await expectPath(page, '/operations')
  })
})
