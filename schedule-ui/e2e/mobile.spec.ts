import type { Role } from './support/mock-api'
import { expect, expectPath, isMobile, test } from './support/test'

const pages: [Role, string][] = [
  ['user', '/'],
  ['user', '/plan/list'],
  ['user', '/plan/availabilities/me/plan-open'],
  ['user', '/plan/generated/plan-published'],
  ['user', '/request/list'],
  ['user', '/maintenance/defects'],
  ['admin', '/maintenance'],
  ['admin', '/maintenance/defect-overview'],
  ['admin', '/plan/list'],
  ['admin', '/plan/add'],
  ['admin', '/plan/details/plan-open'],
  ['admin', '/plan/availabilities/plan-open'],
  ['admin', '/statistics?tab=schedule&plan=plan-published'],
  ['admin', '/members/list'],
  ['admin', '/members/add'],
  ['admin', '/members/import'],
  ['admin', '/service/list'],
  ['admin', '/service/add'],
  ['admin', '/settings'],
  ['admin', '/settings?tab=winch&section=ropes'],
  ['admin', '/settings?tab=winch&section=texts'],
  ['super', '/platform'],
  ['super', '/platform?tab=admins'],
  ['super', '/platform?tab=log'],
  ['admin', '/alarm/list'],
  ['user', '/events'],
  ['admin', '/events'],
  ['admin', '/events/ev1/manage'],
  ['user', '/events/ev1'],
  ['user', '/events/join?code=ABCD2345'],
  ['admin', '/settings?tab=events'],
  ['admin', '/settings?tab=events&section=eventData'],
  ['user', '/permission-denied'],
  ['user', '/help'],
  ['user', '/help/operations/winch'],
]

test.describe('Darstellung', () => {
  for (const [role, path] of pages) {
    test(`${path} läuft für ${role} nicht seitlich über`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto(path)
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
      await page.waitForLoadState('networkidle')

      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(overflow).toBeLessThanOrEqual(0)
    })
  }

  test('eine laufende Veranstaltung mit langen Namen läuft nicht über', async ({ page, api, loginAs }) => {
    const name = 'Freifrau-von-Hohenstein-Wolkenburg, Maximiliane-Alexandra'
    const attendee = { memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', joinedAt: '2027-03-05T18:05:00Z', leftAt: null, selfJoined: false, addedBy: name, representsYouth: true }
    Object.assign(api.state.events[0], { status: 'RUNNING', attendees: [{ ...attendee, id: 'att1', name }, { ...attendee, id: 'att2', name: 'user@example.org', leftAt: '2027-03-05T19:05:00Z' }],
      youthRepresentative: { id: 'p9', name } })
    const poll = { position: 0, question: `Soll ${name} Ehrenmitglied werden?`, description: name, type: 'PUBLIC', answerType: 'CUSTOM', maxChoices: 1, durationSeconds: 600, openedAt: '2027-03-05T18:10:00Z', closesAt: null,
      closedAt: null, closeReason: null, version: 0, external: null, limit: 0, exclusions: ['att1'], votes: {}, options: [{ id: 'a', kind: 'CUSTOM', label: name.repeat(3) }, { id: 'b', kind: 'ABSTAIN', label: null }] }
    const closed = { status: 'CLOSED', closedAt: '2027-03-05T18:20:00Z', closeReason: 'TIME_LIMIT' }
    api.state.events[0].polls = [
      { ...poll, id: 'p1', status: 'OPEN', closesAt: '2099-01-01T00:00:00Z' }, { ...poll, id: 'p2', status: 'DRAFT' }, { ...poll, id: 'p3', status: 'DRAFT', maxChoices: 2 },
      { ...poll, ...closed, id: 'p4', votes: { att1: ['a'] } }, { ...poll, ...closed, id: 'p5', limit: 2 }
    ]
    api.state.eventSettings.youthAge = 18
    await loginAs('admin')
    for (const path of ['/events', '/events/ev1', '/events/ev1/manage']) {
      await page.goto(path)
      await page.waitForLoadState('networkidle')
      if (path !== '/events') await expect(page.locator('[data-poll]')).toHaveCount(path.endsWith('manage') ? 5 : 3)
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
    }
    await page.locator('[data-show-code]').click()
    await expect(page.locator('[data-code-large]')).toBeInViewport()
  })

  test('eine Aktivität mit Teilnehmern und Board läuft mit langen Namen nicht über', async ({ page, api, loginAs }) => {
    const name = 'Freifrau-von-Hohenstein-Wolkenburg, Maximiliane-Alexandra'
    const registration = { name, companions: 12, invited: false, answeredAt: '2027-03-05T18:05:00Z', reachable: false }
    const task = { aircraftId: null, aircraftLabel: null, workshopId: null, templateId: null, description: name, level: null, durationMinutes: 90, deadline: '2027-07-01', fromTemplate: false, defect: null, doneBy: null, doneAt: null,
      signedBy: null, signedAt: null, taskCategory: null, prerequisites: [], assignees: [{ id: 'u-ben', name }, { id: 'u-user', name }], documents: [], templateDocuments: [], materials: [], checklist: [], notes: [], history: [] }
    api.state.eventTemplates = [{ id: 'tpl1', title: `${name} abholen`, description: null, documents: [], durationMinutes: null, types: api.state.eventTypes, checklist: [], taskCategory: null, prerequisites: [] }]
    api.state.events.push({ id: 'ev3', kind: 'ACTIVITY', name: `Fliegerlager mit ${name}`, startsAt: '2027-07-05T10:00:00', endsAt: '2027-07-12T10:00:00', location: name, status: 'PLANNED', version: 0, typeId: 'et1', description: name,
      selfRegistration: true, registrationUntil: '2027-07-01', maxParticipants: 100, cancelledAt: null, organizers: [{ id: 'u-ben', name }, { id: 'u-user', name }],
      registrations: ['ACCEPTED', 'MAYBE', 'INVITED', 'DECLINED'].map((status, index) => ({ ...registration, id: `r${index}`, participantId: `x${index}`, status })),
      tasks: ['OPEN', 'IN_PROGRESS', 'DONE'].map((status, index) => ({ ...task, id: `k${index}`, title: `${name} abholen`, status })) })
    await loginAs('admin')
    for (const [path, shown] of [['/events', '[data-event="ev3"]'], ['/events/ev3', '[data-registration]'], ['/events/ev3/manage', '[data-registration]'], ['/events/ev3/board', '[data-task]'],
      ['/events/templates', '[data-template-group]'], ['/settings?tab=events&section=eventTypes', '[data-event-types] input']]) {
      await page.goto(path!)
      await expect(page.locator(shown!).first()).toBeVisible()
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), path).toBeLessThanOrEqual(0)
    }
  })

  test('auch mit wenigen Modulen und als Verein läuft nichts über', async ({ page, api, loginAs }) => {
    api.state.modules = ['WINCH']
    await loginAs('super')
    await page.goto('/platform')
    await page.getByRole('button', { name: 'Als Verein arbeiten' }).click()
    await page.getByRole('button', { name: 'Jetzt starten' }).click()
    await expectPath(page, '/')
    await page.waitForLoadState('networkidle')
    await expect(page.locator('[data-club-work]')).toBeVisible()
    for (const path of ['/', '/settings?tab=club', '/maintenance', '/maintenance/winch']) {
      await page.goto(path)
      await expect(page.locator('[data-club-work]')).toBeVisible()
      await page.waitForLoadState('networkidle')
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), path).toBeLessThanOrEqual(0)
    }
  })

  test('die Plattform mit gesperrten und zu löschenden Vereinen läuft nicht über', async ({ page, api, loginAs }) => {
    api.state.clubs.push(
      { id: 't2', slug: 'alpen', name: 'Alpenflieger', shortName: 'AF', vfLogin: false }, { id: 't3', slug: 'see', name: 'Seeflieger', shortName: 'SF', vfLogin: false })
    api.state.disabledClubs.push('t2')
    api.state.deletionDue.t3 = '2027-01-13T10:00:00Z'
    await loginAs('super')
    await page.goto('/platform')
    await expect(page.locator('[data-club="t3"]')).toContainText('Wird ab 13.01.2027 gelöscht')
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
  })

  test('Anmelde- und Registrierungsseite laufen nicht seitlich über', async ({ page }) => {
    for (const path of ['/login', '/register']) {
      await page.goto(path)
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(overflow).toBeLessThanOrEqual(0)
    }
  })

  test('das Admin-Menü passt auch auf die kleinste Desktop-Breite', async ({ page, loginAs }) => {
    await page.setViewportSize({ width: 1280, height: 768 })
    await loginAs('owner')
    await page.goto('/')
    await expect(page.getByRole('banner').getByText('Alarmanlage', { exact: true })).toBeVisible()
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    expect(overflow).toBeLessThanOrEqual(0)
  })

  test('das Menü lässt dem Logo auf jeder Desktop-Breite Platz', async ({ page, loginAs }) => {
    await page.setViewportSize({ width: 1280, height: 768 })
    await loginAs('owner')
    await page.goto('/')
    await expect(page.getByRole('banner').getByText('Alarmanlage', { exact: true })).toBeVisible()
    for (const width of [1280, 1440, 1536, 1920]) {
      await page.setViewportSize({ width, height: 768 })
      const gap = () => page.evaluate(() => {
        const edge = (selector: string) => document.querySelector(selector)!.getBoundingClientRect()
        return edge('header nav').left - edge('[data-club-logo]').right
      })
      await expect.poll(gap, { message: `${width}px` }).toBeGreaterThan(0)
    }
  })

  test('die Aktionen der Mitgliederliste bleiben ohne Scrollen sichtbar', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    const box = await page.locator('tbody tr', { hasText: 'Albers' }).getByRole('button', { name: 'Bearbeiten' }).boundingBox()
    expect(box!.x + box!.width).toBeLessThanOrEqual(page.viewportSize()!.width)
  })

  test('bleibt auch bei dunkler Systemeinstellung hell', async ({ page, loginAs }) => {
    await page.emulateMedia({ colorScheme: 'dark' })
    await loginAs('user')
    await page.goto('/plan/list')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()

    const { darkClass, background, scheme } = await page.evaluate(() => ({
      darkClass: document.documentElement.classList.contains('dark'),
      background: getComputedStyle(document.body).backgroundColor,
      scheme: getComputedStyle(document.documentElement).colorScheme,
    }))
    expect(darkClass).toBe(false)
    expect(scheme).toBe('light')
    const [r, g, b] = background.match(/[\d.]+/g)!.map(Number)
    // oklch()-Werte beginnen mit der Helligkeit, rgb()-Werte mit 0-255.
    expect(background.startsWith('oklch') ? r! > 0.9 : r! > 230 && g! > 230 && b! > 230).toBe(true)
  })
})

test.describe('Mobile Bedienung', () => {
  test.beforeEach(({ page }) => {
    test.skip(!isMobile(page), 'nur auf kleinen Bildschirmen')
  })

  test('das Menü lässt sich öffnen und schließt nach der Navigation', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await page.getByRole('button', { name: 'Menü öffnen' }).click()

    const dialog = page.getByRole('dialog')
    await dialog.getByRole('link', { name: 'Dienstpläne' }).click()

    await expect(page).toHaveURL(/\/plan\/list$/)
    await expect(dialog).toHaveCount(0)
  })

  test('Tabellenzeilen werden zu beschrifteten Karten', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    const row = page.locator('tbody tr', { hasText: 'Albers' })
    await expect(row).toBeVisible()

    const { display, label } = await row.evaluate((element) => {
      const labelled = element.querySelector('td.cell-labelled')!
      return {
        display: getComputedStyle(element).display,
        label: getComputedStyle(labelled, '::before').content,
      }
    })
    expect(display).toBe('block')
    expect(label).toContain('Nachname')
  })

  test('Sortierung bleibt ohne Kopfzeile erreichbar', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/members/list')
    await page.getByRole('button', { name: 'Vorname', exact: true }).click()
    await expect.poll(() => api.sent('GET', '/participant/page').at(-1)!.query.get('sort')).toBe('firstname,asc')
  })

  test('Bedienelemente sind groß genug für Touch', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/plan/availabilities/me/plan-open')
    await expect(page.getByTestId('availability').first()).toBeVisible()

    const buttons = page.getByRole('main').getByRole('button')
    for (const button of await buttons.all()) {
      const box = await button.boundingBox()
      expect(box!.height).toBeGreaterThanOrEqual(44)
    }
  })

  test('die Verfügbarkeitsmatrix scrollt mit fixierter Datumsspalte', async ({ page, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/plan/availabilities/plan-open')
    const dateCell = page.locator('tbody tr').first().locator('td').first()
    await expect(dateCell).toBeVisible()
    expect(await dateCell.evaluate(element => getComputedStyle(element).position)).toBe('sticky')
  })
})
