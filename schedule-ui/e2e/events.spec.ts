import { expect, expectPath, test, toast } from './support/test'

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
})
