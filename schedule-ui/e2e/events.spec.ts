import { expect, expectLogin, expectPath, test, toast } from './support/test'

test.describe('Veranstaltungen', () => {
  test('Mitglieder sehen veröffentlichte mit Termin und Ort, aber keine Entwürfe', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/events')
    const card = page.locator('[data-event="ev1"]')
    await expect(card).toContainText('Jahreshauptversammlung')
    await expect(card).toContainText('05.03.2027')
    await expect(card).toContainText('19:00')
    await expect(card).toContainText('Vereinsheim')
    await expect(page.getByText('Sommerfest')).toHaveCount(0)
    await expect(page.locator('[data-manage-event], [data-add-event]')).toHaveCount(0)
    await page.goto('/events/ev1/manage')
    await expectPath(page, '/permission-denied')
  })

  test('führt eine Veranstaltung vom Entwurf bis zum Ende', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/events')
    await page.locator('[data-add-event]').click()
    await page.locator('[data-event-name]').fill('Mitgliederversammlung')
    await page.locator('[data-event-starts]').fill('2027-04-02T18:30')
    await page.getByRole('radio', { name: 'Auch aus der Liste' }).click()
    await expect(page.locator('[data-event-list-hint]')).toContainText('§ 32')
    await page.locator('[data-save-event]').click()
    await expectPath(page, '/events/ev3/manage')
    await expect(page.locator('[aria-current="step"]')).toHaveText('Entwurf')

    for (const [button, status] of [['Veröffentlichen', 'Geplant'], ['Starten', 'Läuft']] as const) {
      await page.locator('[data-event-step]', { hasText: button }).click()
      await page.locator('[data-confirm-step]').click()
      await expect(page.locator('[aria-current="step"]')).toHaveText(status)
    }
    await expect(page.getByRole('button', { name: 'Löschen' })).toHaveCount(0)

    // typed in but not saved: ending saves it
    await page.locator('[data-event-chairperson]').fill('Anna Albers')
    await page.locator('[data-event-step]', { hasText: 'Beenden' }).click()
    await page.locator('[data-confirm-step]').click()
    await expect(page.locator('[aria-current="step"]')).toHaveText('Beendet')
    await expect(page.locator('[data-event-chairperson]')).toBeDisabled()
    expect(api.state.events.at(-1)).toMatchObject({ status: 'ENDED', joinMode: 'LIST', chairperson: 'Anna Albers' })
  })

  test('löscht einen Entwurf nach Rückfrage', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/events/ev2/manage')
    await page.getByRole('button', { name: 'Löschen' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Löschen' }).click()
    await expectPath(page, '/events')
    await expect(toast(page, 'Veranstaltung gelöscht')).toBeVisible()
    expect(api.state.events.map(event => event.id)).toEqual(['ev1'])
  })

  test('das Stimmrecht wird in den Einstellungen festgelegt', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/events/ev1/manage')
    await page.locator('[data-no-voting-status] a').click()
    await expect(page).toHaveURL(/\/settings\?tab=events$/)
    await page.getByRole('switch', { name: 'Aktiv', exact: true }).click()
    await page.locator('[data-save-event-settings]').click()
    await expect(page.getByText('Die Einstellungen der Veranstaltungen sind gespeichert.')).toBeVisible()
    expect(api.state.eventSettings.votingStatuses).toEqual(['Aktiv'])
    await page.goto('/events/ev1/manage')
    await expect(page.locator('[data-event-progress]')).toBeVisible()
    await expect(page.locator('[data-no-voting-status]')).toHaveCount(0)
  })

  test('QR-Code ohne Sitzung: erst anmelden, dann beitreten, danach auf der Liste', async ({ page, api }) => {
    api.state.events[0].status = 'RUNNING'
    api.state.eventSettings.privacyUrl = 'https://verein.de/datenschutz'
    await page.goto('/events/join?club=t1&code=ABCD2345')
    await expectLogin(page, '/events/join?club=t1&code=ABCD2345')
    await page.getByRole('textbox', { name: 'Benutzername' }).fill('user@example.org')
    await page.getByRole('textbox', { name: 'Passwort' }).fill('geheim')
    await page.getByRole('main').getByRole('button', { name: 'Anmelden' }).click()
    await expect(page.locator('[data-join-code]')).toHaveValue('ABCD 2345')
    await expect(page.locator('[data-join-privacy] a')).toHaveAttribute('href', 'https://verein.de/datenschutz')
    await page.locator('[data-join-submit]').click()
    await expectPath(page, '/events/ev1')
    await expect(page.locator('[data-participation]')).toContainText('Du bist dabei')
    await expect(page.locator('[data-event-description]')).toContainText('Berichte')
    expect(api.state.events[0].attendees).toHaveLength(1)
    // the code does not stay in the history
    await page.goBack()
    await expect(page).not.toHaveURL(/code=/)
  })

  test('QR-Code eines anderen Vereins: wechseln und dann beitreten', async ({ page, api, loginAs }) => {
    api.state.clubs.push({ id: 't2', slug: 'alpen', name: 'Alpenflieger', shortName: 'AF', vfLogin: false })
    api.state.events[0].status = 'RUNNING'
    await loginAs('user')
    await page.goto('/events/join?club=t2&code=ABCD2345')
    await expect(page.locator('[data-other-club]')).toContainText('Alpenflieger')
    await page.locator('[data-change-club]').click()
    await page.locator('[data-join-submit]').click()
    await expectPath(page, '/events/ev1')
    expect(api.state.currentClub).toBe('t2')
  })

  test('Mitglied tritt mit dem Code bei und verlässt die Veranstaltung', async ({ page, api, loginAs }) => {
    api.state.events[0].status = 'RUNNING'
    await loginAs('user')
    await page.goto('/events')
    await page.locator('[data-join-code]').fill('falsch')
    await page.locator('[data-join-submit]').click()
    await expect(page.locator('[data-join-error]')).toContainText('Diesen Code gibt es nicht')
    await page.locator('[data-join-code]').fill('abcd-2345')
    await page.locator('[data-join-submit]').click()
    await expectPath(page, '/events/ev1')
    await expect(page.locator('[data-voting-right]')).toContainText('Du bist stimmberechtigt')
    await page.locator('[data-leave]').click()
    await page.locator('[data-confirm-leave]').click()
    await expect(page.locator('[data-participation]')).toContainText('Du hast die Veranstaltung verlassen')
    expect(api.state.events[0].attendees[0].leftAt).not.toBeNull()
  })

  test('Veranstaltungs-Admin trägt Anwesende ein, legt die Vertretung der Jugend fest und erneuert den Code', async ({ page, api, loginAs }) => {
    api.state.events[0].status = 'RUNNING'
    api.state.eventSettings.youthAge = 18
    const person = api.state.participants[0]
    await loginAs('admin')
    await page.goto('/events/ev1/manage')
    await expect(page.locator('[data-quorum]')).toContainText('Nicht beschlussfähig')
    await page.locator('[data-member-search-field]').fill(person.lastname)
    await page.locator(`[data-candidate="${person.id}"] [data-choose-candidate]`).click()
    await expect(page.locator('[data-attendee]')).toContainText(person.fullname)
    await expect(page.locator('[data-quorum]')).toContainText('Beschlussfähig')

    await page.locator('[data-choose-youth]').click()
    await page.getByRole('dialog').locator('[data-member-search-field]').fill(person.lastname)
    await page.getByRole('dialog').locator(`[data-candidate="${person.id}"] [data-choose-candidate]`).click()
    await expect(page.locator('[data-youth]')).toContainText(person.fullname)
    await expect(page.locator('[data-youth-warning]')).toHaveCount(0)

    await page.locator('[data-left]').click()
    await expect(page.locator('[data-present]')).toContainText('0')
    await expect(page.locator('[data-youth-warning]')).toBeVisible()

    await page.locator('[data-renew-code]').click()
    await page.locator('[data-confirm-renew]').click()
    await expect(page.locator('[data-code]')).toHaveText('WXYZ 6789')
  })
})
