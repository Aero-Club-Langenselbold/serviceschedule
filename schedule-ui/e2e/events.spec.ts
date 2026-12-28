import { sessionFor } from './support/mock-api'
import { expect, expectLogin, expectPath, test, toast } from './support/test'

test.describe('Veranstaltungen', () => {
  test('Mitglieder sehen jede gespeicherte mit Termin und Ort, aber nichts zum Verwalten', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/events')
    const card = page.locator('[data-event="ev1"]')
    await expect(card).toContainText('Jahreshauptversammlung')
    await expect(card).toContainText('05.03.2027')
    await expect(card).toContainText('19:00')
    await expect(card).toContainText('Vereinsheim')
    await expect(page.locator('[data-event="ev2"]')).toContainText('Sommerfest')
    await expect(page.locator('[data-manage-event], [data-add-event]')).toHaveCount(0)
    await page.goto('/events/ev1/manage')
    await expectPath(page, '/permission-denied')
  })

  test('führt eine Veranstaltung vom Anlegen bis zum Ende', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/events')
    await page.locator('[data-add-event]').click()
    await page.locator('[data-event-kind]').getByRole('radio', { name: 'Versammlung' }).click()
    await page.locator('[data-event-name]').fill('Mitgliederversammlung')
    await page.locator('[data-event-starts]').fill('2027-04-02T18:30')
    await page.getByRole('radio', { name: 'Auch aus der Liste' }).click()
    await expect(page.locator('[data-event-list-hint]')).toContainText('§ 32')
    await expect(page.locator('[data-event-add-hint]')).toContainText('alle Mitglieder')
    await page.locator('[data-save-event]').click()
    await expectPath(page, '/events/ev3/manage')
    // saved = planned, there is no draft
    await expect(page.locator('[data-event-progress] li')).toHaveText(['Geplant', 'Läuft', 'Beendet'])
    await expect(page.locator('[aria-current="step"]')).toHaveText('Geplant')

    await page.locator('[data-event-step]', { hasText: 'Starten' }).click()
    await page.locator('[data-confirm-step]').click()
    await expect(page.locator('[aria-current="step"]')).toHaveText('Läuft')
    await expect(page.getByRole('button', { name: 'Löschen' })).toHaveCount(0)

    // typed in but not saved: ending saves it
    await page.locator('[data-event-chairperson]').fill('Anna Albers')
    await page.locator('[data-event-step]', { hasText: 'Beenden' }).click()
    await page.locator('[data-confirm-step]').click()
    await expect(page.locator('[aria-current="step"]')).toHaveText('Beendet')
    await expect(page.locator('[data-event-chairperson]')).toBeDisabled()
    expect(api.state.events.at(-1)).toMatchObject({ status: 'ENDED', joinMode: 'LIST', chairperson: 'Anna Albers' })

    // not deleted before the minutes were downloaded
    await page.reload() // the messages of the quick steps cover the button on small screens
    const protocol = page.locator('[data-event-protocol]')
    await expect(protocol.locator('[data-protocol-missing]')).toBeVisible()
    const download = page.waitForEvent('download')
    await protocol.locator('[data-protocol-download]').click()
    expect((await download).suggestedFilename()).toBe('Protokoll-2027-04-02.pdf')
    await expect(protocol.locator('[data-protocol-secured]')).toContainText('Heruntergeladen')
    await expect(protocol.locator('[data-event-deletion]')).toHaveText('Die Veranstaltung wird nach dem 03.06.2027 automatisch gelöscht.')
  })

  test('auf das Protokoll verzichten: erst nach Rückfrage', async ({ page, api, loginAs }) => {
    Object.assign(api.state.events[0], { status: 'ENDED', endedAt: '2027-03-05T21:00:00Z' })
    await loginAs('admin')
    await page.goto('/events/ev1/manage')
    await page.getByRole('button', { name: 'Auf das Protokoll verzichten' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText('mit allen Ergebnissen gelöscht')
    expect(api.state.events[0].protocolWaivedAt).toBeUndefined()
    await dialog.getByRole('button', { name: 'Auf das Protokoll verzichten' }).click()
    await expect(page.locator('[data-protocol-secured]')).toContainText('verzichtet')
    await expect(page.locator('[data-protocol-missing]')).toHaveCount(0)
  })

  test('löscht eine geplante Veranstaltung nach Rückfrage', async ({ page, api, loginAs }) => {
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

  test('die Glocke führt zur Abstimmung und bei einer Erinnerung zur Verwaltung', async ({ page, api, loginAs }) => {
    api.state.events[0].status = 'RUNNING'
    const notification = { createdAt: '2027-03-05T18:10:00Z', read: false, actor: null, defect: null }
    const event = { id: 'ev1', name: 'Jahreshauptversammlung', startsAt: '2027-03-05T19:00:00' }
    api.state.notifications = [
      { ...notification, id: 'n-poll', type: 'EVENT_POLL_OPENED', event: { ...event, question: 'Soll der Vorstand entlastet werden?' } },
      { ...notification, id: 'n-published', type: 'EVENT_PUBLISHED', event: { ...event, question: null } },
      { ...notification, id: 'n-forgotten', type: 'EVENT_NOT_ENDED', event: { ...event, question: null } }
    ]
    await loginAs('admin')
    await page.goto('/events')
    await page.locator('[data-notification-bell]').click()
    await expect(page.locator('[data-notification="n-published"]')).toContainText('05.03.2027')
    await expect(page.locator('[data-notification="n-poll"]')).toContainText('Soll der Vorstand entlastet werden?')
    await page.locator('[data-notification="n-poll"]').click()
    await expectPath(page, '/events/ev1')
    expect(api.state.notifications[0].read).toBe(true)
    await page.locator('[data-notification-bell]').click()
    await page.locator('[data-notification="n-forgotten"]').click()
    await expectPath(page, '/events/ev1/manage')
  })

  test('eine Abstimmung vom Entwurf bis zum Ergebnis mit einer Stimme aus dem Raum', async ({ page, api, loginAs }) => {
    const attendee = { memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', joinedAt: '2027-03-05T18:05:00Z', leftAt: null, addedBy: null, representsYouth: false }
    Object.assign(api.state.events[0], { status: 'RUNNING', attendees: [{ ...attendee, id: 'att1', name: 'admin@example.org', selfJoined: true }, { ...attendee, id: 'att2', name: 'Albers, Anna', selfJoined: false }] })
    await loginAs('admin')
    await page.goto('/events/ev1/manage')
    await expect(page.locator('[data-remove-attendee]')).toHaveCount(1)
    await page.locator('[data-add-poll]').click()
    await page.locator('[data-poll-question]').fill('Soll der Vorstand entlastet werden?')
    await page.locator('[data-save-poll]').click()
    const poll = page.locator('[data-poll="poll1"]')
    await expect(poll.locator('[data-poll-status]')).toHaveText('Entwurf')
    await poll.locator('[data-open-poll]').click()
    await page.locator('[data-confirm-poll]').click()
    await expect(poll.locator('[data-external-voters]')).toContainText('1 Person')
    await expect(page.locator('[data-remove-attendee]')).toHaveCount(0)
    await expect(page.locator('[data-recheck]')).toBeDisabled()

    // the administrator takes part as well
    await page.locator('[data-member-view]').click()
    const ballot = page.locator('[data-poll="poll1"]')
    await ballot.getByRole('button', { name: 'Nein' }).click()
    await expect(ballot.locator('[data-voted]')).toContainText('Gespeichert: Nein')
    await ballot.getByRole('button', { name: 'Ja', exact: true }).click()
    await expect(ballot.locator('[data-voted]')).toContainText('Gespeichert: Ja')
    await page.locator('[data-manage-event]').click()

    await poll.locator('[data-close-poll]').click()
    await page.locator('[data-confirm-poll]').click()
    await expect(poll.locator('[data-external-missing]')).toBeVisible()
    await page.locator('[data-event-step]').click()
    await expect(page.locator('[data-confirm-step]')).toBeDisabled()
    await page.getByRole('dialog').getByRole('button', { name: 'Abbrechen' }).click()
    await poll.locator('[data-enter-external]').click()
    await page.locator('[data-external-option="o1"]').fill('2')
    await expect(page.locator('[data-save-external]')).toBeDisabled()
    await page.locator('[data-external-option="o1"]').fill('1')
    await page.locator('[data-save-external]').click()
    await expect(poll.locator('[data-result="o0"]')).toContainText('50,0 %')
    await poll.locator('[data-show-names]').click()
    await expect(poll.locator('[data-names]')).toContainText('admin@example.org')
  })

  test('ein Antrag mit Antragstellern und Datei, über den abgestimmt wird', async ({ page, api, loginAs }) => {
    const attendee = { memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', joinedAt: '2027-03-05T18:05:00Z', leftAt: null, addedBy: null, representsYouth: false, selfJoined: true }
    Object.assign(api.state.events[0], { status: 'RUNNING', attendees: [{ ...attendee, id: 'att1', name: 'admin@example.org' }] })
    await loginAs('admin')
    await page.goto('/events/ev1/manage')
    await page.locator('[data-add-motion]').click()
    await page.locator('[data-motion-title-field]').fill('Neue Winde')
    const form = page.getByRole('dialog')
    await form.locator('[data-member-search-field]').fill('Anna')
    await form.locator('[data-choose-candidate]').first().click()
    await page.locator('[data-mover-name]').fill('Vorstand')
    await page.locator('[data-add-mover-name]').click()
    await page.locator('[data-motion-file-input]').setInputFiles({ name: 'antrag.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 Antrag') })
    await page.locator('[data-save-motion]').click()
    const motion = page.locator('[data-motion="motion1"]')
    await expect(motion.locator('[data-motion-title]')).toHaveText('Antrag 1: Neue Winde')
    await expect(motion.locator('[data-motion-movers]')).toHaveText('Eingebracht von Anna Albers; Vorstand')
    await expect(motion.locator('[data-motion-download]')).toContainText('antrag.pdf')

    await page.locator('[data-add-poll]').click()
    await page.locator('[data-poll-motion-select]').click()
    await page.getByRole('option', { name: 'Antrag 1: Neue Winde' }).click()
    await expect(page.locator('[data-poll-question]')).toHaveValue('Zustimmung zum Antrag „Neue Winde“')
    await page.locator('[data-save-poll]').click()
    const poll = page.locator('[data-poll="poll1"]')
    await expect(poll.locator('[data-poll-motion]')).toHaveText('Antrag 1: Neue Winde')
    expect(api.state.events[0].polls[0].motionId).toBe('motion1')
    await poll.locator('[data-open-poll]').click()
    await page.locator('[data-confirm-poll]').click()
    await expect(motion.locator('[data-motion-locked]')).toBeVisible()
    await expect(motion.locator('[data-edit-motion]')).toHaveCount(0)

    // participants see the motion above the votes and download its file
    await page.locator('[data-member-view]').click()
    await expect(page.locator('[data-event-motions] [data-motion-title]')).toHaveText('Antrag 1: Neue Winde')
    await expect(page.locator('[data-poll="poll1"] [data-poll-motion]')).toHaveText('Antrag 1: Neue Winde')
    const download = page.waitForEvent('download')
    await page.locator('[data-event-motions] [data-motion-download]').click()
    expect((await download).suggestedFilename()).toBe('antrag.pdf')
  })

  test('anonym mit mehreren Antworten: erst nach Rückfrage und nur einmal', async ({ page, api, loginAs }) => {
    Object.assign(api.state.events[0], { status: 'RUNNING',
      attendees: [{ id: 'att1', name: 'user@example.org', memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', joinedAt: '2027-03-05T18:05:00Z', leftAt: null, selfJoined: true, addedBy: null, representsYouth: false }],
      polls: [{ id: 'poll1', position: 0, question: 'Wer soll in den Beirat?', description: null, type: 'ANONYMOUS', answerType: 'CUSTOM', maxChoices: 2, durationSeconds: 600, status: 'OPEN', openedAt: '2027-03-05T18:10:00Z',
        closesAt: new Date(Date.now() + 600_000).toISOString(), closedAt: null, closeReason: null, votes: {}, external: null, limit: 0, exclusions: [], version: 0,
        options: [...['Anna', 'Ben', 'Clara'].map((label, index) => ({ id: `o${index}`, kind: 'CUSTOM', label })), { id: 'o3', kind: 'ABSTAIN', label: null }] }] })
    await loginAs('user')
    await page.goto('/events/ev1')
    const poll = page.locator('[data-poll="poll1"]')
    await expect(poll.locator('[data-poll-countdown]')).toContainText('Noch')
    await poll.getByRole('checkbox', { name: 'Anna' }).click()
    await poll.getByRole('checkbox', { name: 'Ben' }).click()
    await expect(poll.getByRole('checkbox', { name: 'Clara' })).toBeDisabled()
    await poll.locator('[data-cast]').click()
    await expect(page.locator('[data-chosen]')).toHaveText('Anna, Ben')
    expect(api.state.events[0].polls[0].votes).toEqual({})
    await page.locator('[data-confirm-vote]').click()
    await expect(poll.locator('[data-voted]')).toHaveText('Deine Stimme ist abgegeben.')
    await expect(poll.getByRole('checkbox')).toHaveCount(0)
    expect(api.state.events[0].polls[0].votes).toEqual({ att1: ['o0', 'o1'] })
  })

  test('Abnahme: anlegen, beitreten, eintragen, abstimmen (auch im Raum und für die Jugend), beenden, Protokoll', async ({ page, api, loginAs, browser }) => {
    api.state.eventSettings = { ...api.state.eventSettings, votingStatuses: ['Aktiv'], youthAge: 18, privacyUrl: 'https://verein.de/datenschutz' }
    const anna = api.state.participants[0]
    const uta = api.state.participants.find(person => person.email === 'user@example.org')!
    await loginAs('admin')

    // the event administrator prepares it with a poll
    await page.goto('/events')
    await page.locator('[data-add-event]').click()
    await page.locator('[data-event-kind]').getByRole('radio', { name: 'Versammlung' }).click()
    await page.locator('[data-event-name]').fill('Mitgliederversammlung')
    await page.locator('[data-event-starts]').fill('2027-04-02T18:30')
    await page.locator('[data-save-event]').click()
    await expectPath(page, '/events/ev3/manage')
    await page.locator('[data-add-poll]').click()
    await page.locator('[data-poll-question]').fill('Soll der Vorstand entlastet werden?')
    await page.locator('[data-save-poll]').click()
    await page.locator('[data-event-step]', { hasText: 'Starten' }).click()
    await page.locator('[data-confirm-step]').click()
    await expect(page.locator('[aria-current="step"]')).toHaveText('Läuft')
    await expect(page.locator('[data-code]')).toHaveText('NEWC 2345')

    // a member joins with the code on a device of their own
    const device = await (await browser.newContext({ locale: 'de-DE', viewport: { width: 390, height: 844 } })).newPage()
    await api.install(device)
    await device.addInitScript(({ user, session }) => {
      localStorage.setItem('user', JSON.stringify(user))
      localStorage.setItem('session', JSON.stringify(session))
    }, sessionFor('user'))
    await device.goto('/events')
    await device.locator('[data-join-code]').fill('newc 2345')
    await device.locator('[data-join-submit]').click()
    await expectPath(device, '/events/ev3')
    await expect(device.locator('[data-voting-right]')).toContainText('Du bist stimmberechtigt')

    // somebody without a smartphone is entered, the member also casts the vote of the youth
    await page.reload()
    await page.locator('[data-member-search-field]').fill(anna.lastname)
    await page.locator(`[data-candidate="${anna.id}"] [data-choose-candidate]`).click()
    await expect(page.locator('[data-attendee]')).toHaveCount(2)
    await page.locator('[data-choose-youth]').click()
    await page.getByRole('dialog').locator('[data-member-search-field]').fill(uta.lastname)
    await page.getByRole('dialog').locator(`[data-candidate="${uta.id}"] [data-choose-candidate]`).click()
    await expect(page.locator('[data-youth]')).toContainText(uta.fullname)

    const poll = page.locator('[data-poll="poll1"]')
    await poll.locator('[data-open-poll]').click()
    await page.locator('[data-confirm-poll]').click()
    await expect(poll.locator('[data-external-voters]')).toContainText('1 Person')

    await device.reload()
    const ballot = device.locator('[data-poll="poll1"]')
    const own = ballot.locator('[data-ballot]:not([data-youth-ballot])')
    const youth = ballot.locator('[data-youth-ballot]')
    await own.getByRole('button', { name: 'Ja', exact: true }).click()
    await expect(own.locator('[data-voted]')).toContainText('Gespeichert: Ja')
    await youth.getByRole('button', { name: 'Nein' }).click()
    await expect(youth.locator('[data-voted]')).toContainText('Gespeichert: Nein')
    expect(api.state.events[2].polls[0].votes).toEqual({ att1: ['o0'], youth: ['o1'] })

    // closed: the vote from the room makes the result
    await poll.locator('[data-close-poll]').click()
    await page.locator('[data-confirm-poll]').click()
    await poll.locator('[data-enter-external]').click()
    await page.locator('[data-external-option="o0"]').fill('1')
    await page.locator('[data-save-external]').click()
    await expect(poll.locator('[data-result="o0"]')).toContainText('66,7 %')
    await poll.locator('[data-show-names]').click()
    await expect(poll.locator('[data-names]')).toContainText(`${uta.fullname} (für die Jugend)`)

    await page.locator('[data-event-step]', { hasText: 'Beenden' }).click()
    await page.locator('[data-confirm-step]').click()
    await expect(page.locator('[aria-current="step"]')).toHaveText('Beendet')
    await page.reload()
    const download = page.waitForEvent('download')
    await page.locator('[data-protocol-download]').click()
    expect((await download).suggestedFilename()).toBe('Protokoll-2027-04-02.pdf')
    await expect(page.locator('[data-protocol-secured]')).toContainText('Heruntergeladen')

    // the member sees the result too
    await device.reload()
    await expect(device.locator('[data-poll="poll1"] [data-result="o0"]')).toContainText('66,7 %')
    await device.context().close()
  })

  test('Abnahme einer Aktivität: anlegen, Organisator benennen, einladen, zusagen, Aufgabe erledigen, absagen', async ({ page, api, loginAs, browser }) => {
    api.state.eventTemplates = [{ id: 'tpl1', title: 'Essen bestellen', description: null, documents: [], durationMinutes: null, types: [], checklist: ['Brot'], taskCategory: null, prerequisites: [] }]
    await loginAs('admin')
    await page.goto('/events')
    await page.locator('[data-add-event]').click()
    await page.locator('[data-event-kind]').getByRole('radio', { name: 'Aktivität' }).click()
    await page.locator('[data-event-name]').fill('Sommerlager')
    await page.locator('[data-event-starts]').fill('2027-07-05T10:00')
    await page.getByRole('dialog').locator('[data-event-type]').click()
    await page.getByRole('option', { name: 'Fliegerlager' }).click()
    await page.locator('[data-max-participants]').fill('3')
    await page.locator('[data-save-event]').click()
    await expectPath(page, '/events/ev3/manage')
    await page.locator('[data-edit-organizers]').click()
    await page.locator('[data-organizer-select]').click()
    await page.getByRole('option', { name: 'User, Uta' }).click()
    await page.keyboard.press('Escape')
    await page.locator('[data-save-organizers]').click()
    await expect(page.locator('[data-organizer="u-user"]')).toContainText('User, Uta')
    expect(api.state.events[2]).toMatchObject({ kind: 'ACTIVITY', typeId: 'et1', maxParticipants: 3 })

    // the organizer, on a device of their own
    const device = await (await browser.newContext({ locale: 'de-DE', viewport: { width: 390, height: 844 } })).newPage()
    await api.install(device)
    await device.addInitScript(({ user, session }) => {
      localStorage.setItem('user', JSON.stringify(user))
      localStorage.setItem('session', JSON.stringify(session))
    }, sessionFor('user'))
    await device.goto('/events')
    await expect(device.locator('[data-event="ev3"] [data-event-type]')).toHaveText('Fliegerlager')
    await device.locator('[data-event="ev3"] [data-manage-event]').click()
    await expectPath(device, '/events/ev3/manage')
    await expect(device.locator('[data-invite]')).toBeVisible()
    await expect(device.locator('[data-edit-organizers]')).toHaveCount(0)
    await device.locator('[data-invite]').click()
    await device.getByRole('radio', { name: 'Alle Mitglieder' }).click()
    await device.locator('[data-confirm-invite]').click()
    await expect(device.locator('[data-registration]')).toHaveCount(4)
    await expect(device.locator('[data-unreachable]')).toContainText('1 Mitglied')

    // answering for oneself: there are only three places
    await device.goto('/events/ev3')
    await device.locator('input[data-companions], [data-companions] input').first().fill('3')
    await device.locator('[data-answer="ACCEPTED"]').click()
    await expect(device.locator('[data-answer-error]')).toBeVisible()
    await device.locator('input[data-companions], [data-companions] input').first().fill('1')
    await device.locator('[data-answer="ACCEPTED"]').click()
    await expect(device.locator('[data-own-status]')).toContainText('1 Begleitperson')
    await expect(device.locator('[data-places]')).toContainText('1')

    // the board: a task from a template, assigned and finished
    await device.goto('/events/ev3/board')
    await device.locator('[data-import-templates]').click()
    await device.locator('[data-template="tpl1"]').click()
    await device.locator('[data-import-submit]').click()
    await device.locator('[data-task="et-task1"]').click()
    await device.getByRole('dialog').getByRole('button', { name: 'Bearbeiten' }).click()
    await device.getByTestId('task-assignees').click()
    await device.getByRole('option', { name: 'User, Uta' }).click()
    await device.keyboard.press('Escape')
    await device.locator('#task-form').getByRole('button', { name: 'Speichern' }).or(device.getByRole('dialog').getByRole('button', { name: 'Speichern' })).first().click()
    await expect(device.locator('[data-detail-assignees]')).toContainText('User, Uta')
    await device.getByRole('dialog').getByRole('button', { name: 'Arbeit starten' }).click()
    await device.getByRole('dialog').getByRole('button', { name: 'Als erledigt melden' }).click()
    await expect.poll(() => api.state.events[2].tasks[0].status).toBe('DONE')
    expect(api.state.events[2].tasks[0].assignees).toEqual([{ id: 'u-user', name: 'User, Uta' }])

    // cancelled: everybody sees it, nobody answers any more
    await device.goto('/events/ev3/manage')
    await device.locator('[data-cancel-activity]').click()
    await device.locator('[data-confirm-cancel]').click()
    await expect(device.locator('[data-event-cancelled]').first()).toBeVisible()
    await page.reload()
    await expect(page.locator('[data-event-cancelled]').first()).toBeVisible()
    await device.goto('/events/ev3')
    await expect(device.locator('[data-activity-cancelled]')).toBeVisible()
    await expect(device.locator('[data-answer]')).toHaveCount(0)
    await device.context().close()
  })

  test('wer eine Aktivität nicht organisiert, kommt nicht zu Verwaltung und Aufgaben', async ({ page, api, loginAs }) => {
    api.state.events.push({ id: 'ev3', kind: 'ACTIVITY', name: 'Fly-In', startsAt: '2027-06-01T10:00:00', endsAt: null, location: null, status: 'PLANNED', version: 0, typeId: 'et2', description: 'Bringt Kuchen mit', selfRegistration: false,
      registrationUntil: null, maxParticipants: null, cancelledAt: null, organizers: [], registrations: [], tasks: [] })
    await loginAs('user')
    await page.goto('/events/ev3')
    await expect(page.locator('[data-event-description]')).toContainText('Kuchen')
    await expect(page.locator('[data-invited-only]')).toBeVisible()
    await expect(page.locator('[data-manage-event]')).toHaveCount(0)
    for (const path of ['/events/ev3/manage', '/events/ev3/board', '/events/templates']) {
      await page.goto(path)
      await expectPath(page, '/permission-denied')
    }
  })
})
