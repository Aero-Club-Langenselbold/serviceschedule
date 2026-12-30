import { today } from './support/mock-api'
import { expect, expectPath, isMobile, openNavigation, test, toast } from './support/test'

test.describe('Windenausbildung', () => {
  test('Mitglieder-Admins vergeben die Rollen und sehen die Schlepps der Schüler', async ({ page, api, loginAs }) => {
    await loginAs('members')
    await page.goto('/members/list')
    await openNavigation(page)
    if (!isMobile(page)) {
      await page.getByRole('navigation').getByRole('button', { name: 'Betrieb' }).click()
    }
    await page.getByRole('navigation').getByRole('link', { name: 'Windenausbildung' }).locator('visible=true').first().click()
    await expectPath(page, '/winch-training')

    // Ben learns with Uta: 5 launches on one day
    const ben = page.locator('[data-student="p2"]')
    await expect(ben.locator('[data-student-totals]')).toHaveText('5 Schlepps an 1 Tag')
    await ben.getByRole('button', { name: 'Einträge anzeigen' }).click()
    await expect(ben.locator('[data-entry]')).toContainText('mit User, Uta')
    await expect(page.locator('[data-instructor="p3"]')).toContainText('Betreut: 5 Schlepps an 1 Tag')

    // Frieda does not drive the winch: student yes, instructor no
    const grant = page.locator('[data-grant]')
    await grant.locator('[data-grant-member]').click()
    await page.getByRole('option', { name: 'Förder, Frieda' }).click()
    await expect(grant.locator('[data-grant-hint]')).toHaveText('Windenausbilder brauchen den Dienst „Windenfahrer“.')
    await expect(grant.getByRole('button', { name: 'Als Windenausbilder' })).toBeDisabled()
    await grant.getByRole('button', { name: 'Als Windenschüler' }).click()
    await expect(toast(page, 'Rolle gespeichert')).toBeVisible()
    await expect(page.locator('[data-student="p4"] [data-student-totals]')).toHaveText('keine Schlepps an keinem Tag')

    // Anna drives the winch and becomes instructor
    await grant.locator('[data-grant-member]').click()
    await page.getByRole('option', { name: 'Albers, Anna' }).click()
    await grant.getByRole('button', { name: 'Als Windenausbilder' }).click()
    await expect(page.locator('[data-instructor="p1"]')).toBeVisible()
    expect(api.sent('PUT', '/winch-training/members/p1/roles')[0]!.body).toEqual({ instructor: true, student: false })

    // revoking Ben's student role deletes his launches
    await ben.getByRole('button', { name: 'Schülerrolle entziehen' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Schülerrolle von Becker, Ben entziehen? Alle eingetragenen Schlepps (5) werden gelöscht.')
    await dialog.getByRole('button', { name: 'Schülerrolle entziehen' }).click()
    await expect(ben).toHaveCount(0)
    expect(api.state.winchTraining.trainings).toHaveLength(0)
  })

  test('Betriebs-Admins übernehmen den Stand eines Schülers aus dem alten System und setzen ihn zurück', async ({ page, api, loginAs }) => {
    await loginAs('operations')
    await page.goto('/winch-training')
    const ben = page.locator('[data-student="p2"]')
    await expect(ben.locator('[data-student-totals]')).toHaveText('5 Schlepps an 1 Tag')

    // Ben made 40 launches on 12 days in the old system, the day in May included
    await ben.getByRole('button', { name: 'Stand setzen oder zurücksetzen' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('Im Windenbuch eingetragen: 5 Schlepps an 1 Tag')
    await dialog.getByLabel('Schlepps gesamt').fill('40')
    await dialog.getByLabel('Tage gesamt').fill('12')
    await dialog.getByRole('button', { name: 'Speichern' }).click()
    await expect(toast(page, 'Stand gespeichert')).toBeVisible()
    await expect(ben.locator('[data-student-totals]')).toHaveText('40 Schlepps an 12 Tagen')
    await expect(ben.locator('[data-totals-set]')).toContainText('Stand gesetzt am')
    expect(api.sent('PUT', '/winch-training/students/p2/totals')[0]!.body).toEqual({ launches: 40, days: 12 })
    // the entries of the winch book stay
    await ben.getByRole('button', { name: 'Einträge anzeigen' }).click()
    await expect(ben.locator('[data-entry]')).toHaveCount(1)

    // after a long break the totals start anew
    await ben.getByRole('button', { name: 'Stand setzen oder zurücksetzen' }).click()
    await expect(dialog.getByLabel('Schlepps gesamt')).toHaveValue('40')
    await dialog.getByRole('button', { name: 'Auf 0 zurücksetzen' }).click()
    await dialog.getByRole('button', { name: 'Speichern' }).click()
    await expect(ben.locator('[data-student-totals]')).toHaveText('keine Schlepps an keinem Tag')
    expect(api.sent('PUT', '/winch-training/students/p2/totals')[1]!.body).toEqual({ launches: 0, days: 0 })
  })

  test('ein Windenausbilder trägt seinen Schüler mit den Schlepps im Windenbuch ein', async ({ page, api, loginAs }) => {
    await loginAs('user')
    await page.goto('/maintenance/winch')
    const section = page.locator('[data-training]')
    await expect(section).toContainText('Noch kein Schüler eingetragen.')

    await section.locator('[data-training-student-select]').click()
    await page.getByRole('option', { name: 'Becker, Ben' }).click()
    await section.locator('input[data-training-new-launches]').fill('3')
    await section.locator('input[data-training-new-launches]').press('Tab')
    await section.getByRole('button', { name: 'Schüler eintragen' }).click()
    await expect(toast(page, 'Schüler eingetragen')).toBeVisible()
    const entry = section.locator('[data-training-entry]')
    await expect(entry.locator('[data-training-student]')).toHaveText('Becker, Ben')
    await expect(entry).toContainText('Ausbilder: User, Uta')
    expect(api.sent('POST', `/maintenance/winch/days/${today()}/trainings`)[0]!.body).toEqual({ studentId: 'p2', instructorId: 'p3', launches: 3 })
    // the instructor is a winch driver of the day
    await expect(page.locator('[data-drivers]')).toContainText('user@example.org')

    // the same student again for the same instructor
    await section.locator('[data-training-student-select]').click()
    await page.getByRole('option', { name: 'Becker, Ben' }).click()
    await section.getByRole('button', { name: 'Schüler eintragen' }).click()
    await expect(toast(page, 'Dieser Schüler ist für diesen Ausbilder schon eingetragen.')).toBeVisible()
    await expect(entry).toHaveCount(1)

    // corrected later the same day
    await entry.locator('input[data-training-launches]').fill('4')
    await entry.locator('input[data-training-launches]').press('Tab')
    await entry.getByRole('button', { name: 'Speichern' }).click()
    await expect.poll(() => api.state.winchTraining.trainings.find((row: any) => row.date === today())?.launches).toBe(4)
  })

  test('Windenfahrer ohne Ausbilderrolle sehen die Schüler nur', async ({ page, api, loginAs }) => {
    api.state.winchTraining.trainings.push({ id: 'wtr-today', date: today(), instructorId: 'p3', studentId: 'p2', launches: 2 })
    // nobody@example.org is Anna, a winch driver without instructor role (the winch book is for winch drivers only)
    api.state.participants.find((member: any) => member.id === 'p1')!.email = 'nobody@example.org'
    await loginAs('nobody')
    await page.goto('/maintenance/winch')
    const entry = page.locator('[data-training-entry="wtr-today"]')
    await expect(entry.locator('[data-training-count]')).toHaveText('2 Schlepps')
    await expect(page.locator('[data-add-training]')).toHaveCount(0)
    await expect(entry.locator('input')).toHaveCount(0)
  })

  test('ist nicht für Dienstplan-Admins', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/winch-training')
    await expectPath(page, '/permission-denied')
  })

  test('ist für Betriebs-Admins', async ({ page, loginAs }) => {
    await loginAs('operations')
    await page.goto('/winch-training')
    await expect(page.getByRole('heading', { name: 'Windenausbildung', exact: true })).toBeVisible()
    await expect(page.locator(`[data-student="p2"] [data-student-totals]`)).toHaveText('5 Schlepps an 1 Tag')
  })

  test('Windenbuch-Admins wählen den Dienst der Windenfahrer, ohne ihn wirkt keine Ausbilderrolle', async ({ page, api, loginAs }) => {
    await loginAs('operations')
    await page.goto('/settings?tab=winch')
    const section = page.locator('[data-winch-driver-service]')
    await section.locator('[data-winch-driver-service-select]').click()
    await page.getByRole('option', { name: 'Kein Dienst gewählt' }).click()
    await expect(toast(page, 'Dienst der Windenfahrer gespeichert')).toBeVisible()
    expect(api.sent('PUT', '/maintenance/winch/settings/winch-driver-service')[0]!.body).toEqual({ serviceId: null })

    await page.goto('/winch-training')
    await expect(page.locator('[data-no-service]')).toContainText('Es ist kein Dienst der Windenfahrer gewählt')
    await expect(page.locator('[data-instructor="p3"] [data-no-winch-driver]')).toBeVisible()
    await page.locator('[data-no-service]').getByRole('link', { name: 'Zu den Einstellungen' }).click()
    await expect(page).toHaveURL(/\/settings\?tab=winch$/)

    await section.locator('[data-winch-driver-service-select]').click()
    await page.getByRole('option', { name: 'Windenfahrer' }).click()
    await expect(toast(page, 'Dienst der Windenfahrer gespeichert')).toBeVisible()
    await page.goto('/winch-training')
    await expect(page.locator('[data-instructor="p3"]')).toBeVisible()
    await expect(page.locator('[data-no-service]')).toHaveCount(0)
    await expect(page.locator('[data-instructor="p3"] [data-no-winch-driver]')).toHaveCount(0)
  })

  test('Windenbuch-Admins legen die Texte im Logbuch mit Platzhaltern fest', async ({ page, api, loginAs }) => {
    await loginAs('operations')
    await page.goto('/settings?tab=winch&section=texts')
    await page.locator('[data-logbook-group="training"]').click()
    const training = page.locator('[data-logbook-text="TRAINING"]')
    await expect(training.locator('[data-placeholder="student"]')).toContainText('Pflicht')
    await expect(training.locator('[data-placeholder="instructor"]')).toContainText('optional')
    await expect(training.locator('[data-logbook-preview]')).toContainText('• Schüler, Sven – 2 Schlepps (Ausbilder: Ausbilder, Ina)')

    const input = training.locator('input[data-logbook-text-input="TRAINING"]')
    await input.fill('{student}')
    await expect(training).toContainText('Pflicht: {launches}')
    await expect(page.locator('[data-save-logbook-texts]')).toBeDisabled()
    await input.fill('{student}: ')
    await training.getByRole('button', { name: '{launches} einfügen' }).click()
    await expect(input).toHaveValue('{student}: {launches}')
    await expect(training.locator('[data-logbook-preview]')).toContainText('Schüler, Sven: 2')
    await page.locator('[data-save-logbook-texts]').click()
    await expect(toast(page, 'Texte gespeichert, die Einträge im Logbuch wurden neu geschrieben')).toBeVisible()
    expect(api.sent('PUT', '/maintenance/winch/settings/logbook-texts')[0]!.body.texts.TRAINING).toBe('{student}: {launches}')
    await expect(page.locator('[data-save-logbook-texts]')).toBeDisabled()
  })
})
