import type { Page } from '@playwright/test'
import { expect, expectPath, openAccountMenu, openMembers, openNavigation, openSchedules, test } from './support/test'
import type { Role } from './support/mock-api'

const nav = (page: Page) => page.locator('nav, [role="dialog"]')

test.describe('Rollen und Menü', () => {
  const visibility: [Role, string[], string[]][] = [
    ['admin', ['Dienstpläne', 'Mitglieder', 'Alarmanlage', 'Bugs & Wünsche', 'Einstellungen', 'Benutzer'], []],
    // schedule administrators have their own tab of the settings
    ['schedule', ['Dienstpläne', 'Mitglieder', 'Bugs & Wünsche', 'Einstellungen'], ['Alarmanlage', 'Benutzer']],
    // member administrators see the member list, but not the settings of the service plans
    ['members', ['Dienstpläne', 'Mitglieder', 'Bugs & Wünsche'], ['Alarmanlage', 'Einstellungen', 'Benutzer']],
    // a right comes on top of the user role, so everybody sees the service plans and the operations checklists
    ['alarm', ['Alarmanlage', 'Dienstpläne', 'Betrieb', 'Bugs & Wünsche'], ['Einstellungen', 'Benutzer']],
    ['user', ['Dienstpläne', 'Betrieb', 'Bugs & Wünsche'], ['Mitglieder', 'Alarmanlage', 'Einstellungen', 'Benutzer']],
  ]

  for (const [role, shown, hidden] of visibility) {
    test(`zeigt die passenden Einträge für ${role}`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto('/')
      await openNavigation(page)
      for (const label of shown) {
        await expect(nav(page).getByText(label, { exact: true }).locator('visible=true').first()).toBeVisible()
      }
      for (const label of hidden) {
        await expect(nav(page).getByText(label, { exact: true })).toHaveCount(0)
      }
    })
  }

  const guarded: [Role, string, boolean][] = [
    ['user', '/members/list', false],
    ['user', '/service/list', false],
    ['user', '/plan/add', false],
    ['user', '/settings', false],
    ['user', '/alarm/list', false],
    ['alarm', '/members/list', false],
    ['schedule', '/alarm/list', false],
    ['schedule', '/members/list', true],
    ['alarm', '/alarm/list', true],
    ['admin', '/alarm/list', true],
    ['admin', '/settings', true],
    // the winch book tab of the settings
    ['operations', '/settings', true],
    ['schedule', '/settings', true],
    ['alarm', '/settings', false],
    ['user', '/plan/list', true],
    ['user', '/request/list', true],
    ['user', '/users/list', false],
    ['schedule', '/users/list', false],
    ['delegate', '/users/list', false],
    ['admin', '/users/list', true],
    // Rights open a module without a matching role
    ['delegate', '/members/list', true],
    ['delegate', '/alarm/list', false],
    ['members', '/members/list', true],
    ['members', '/members/add', true],
    ['members', '/members/import', true],
    ['members', '/service/list', false],
    ['members', '/settings', false],
  ]

  for (const [role, path, allowed] of guarded) {
    test(`${role} ${allowed ? 'darf' : 'darf nicht'} auf ${path}`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto(path)
      if (allowed) {
        await expectPath(page, path)
        await expect(page.getByText('Zugang verweigert')).toHaveCount(0)
      } else {
        await expectPath(page, '/permission-denied')
        await expect(page.getByText('Zugang verweigert')).toBeVisible()
      }
    })
  }
})

test.describe('Benutzermenü', () => {
  test('zeigt den Benutzernamen', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await openAccountMenu(page)
    await expect(page.getByRole('menu').getByText('user@example.org')).toBeVisible()
  })

  test('enthält weder Einstellungen noch Bug-Liste', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/')
    await openAccountMenu(page)
    await expect(page.getByRole('menuitem', { name: 'Abmelden' })).toBeVisible()
    // the personal settings ("Meine Einstellungen") are there, the settings of the application are not
    await expect(page.getByRole('menuitem', { name: 'Einstellungen', exact: true })).toHaveCount(0)
    await expect(page.getByRole('menuitem', { name: /Meine Einstellungen/ })).toBeVisible()
    await expect(page.getByRole('menuitem', { name: 'Bugs & Wünsche' })).toHaveCount(0)
  })
})

test.describe('Hauptmenü', () => {
  for (const role of ['schedule', 'members'] as const) {
    test(`führt ${role} über das Menü Mitglieder zur Mitgliederliste`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto('/')
      await openNavigation(page)
      await openMembers(page)
      await nav(page).getByRole('link', { name: 'Mitgliederliste' }).locator('visible=true').first().click()
      await expectPath(page, '/members/list')
    })
  }

  const scheduleEntries: [Role, string[], string[]][] = [
    // adding and importing are only reached through the list pages
    // the member list has its own menu "Mitglieder" (on mobile every group is expanded, so it is not checked here)
    ['admin', ['Dienste anzeigen', 'Dienstpläne anzeigen'],
      ['Mitglied hinzufügen', 'Mitglieder importieren', 'Dienst hinzufügen', 'Dienstplan hinzufügen']],
    ['schedule', ['Dienste anzeigen', 'Dienstpläne anzeigen'], []],
    ['delegate', ['Dienste anzeigen'], []],
    ['user', ['Dienstpläne anzeigen'], ['Mitgliederliste', 'Dienste anzeigen', 'Dienstplan hinzufügen']],
  ]

  for (const [role, shown, hidden] of scheduleEntries) {
    test(`fasst die Seiten für ${role} unter Dienstpläne zusammen`, async ({ page, loginAs }) => {
      await loginAs(role)
      await page.goto('/')
      await openNavigation(page)
      await openSchedules(page)
      for (const label of shown) {
        await expect(nav(page).getByRole('link', { name: label, exact: true }).locator('visible=true').first()).toBeVisible()
      }
      for (const label of hidden) {
        await expect(nav(page).getByRole('link', { name: label, exact: true }).locator('visible=true')).toHaveCount(0)
      }
    })
  }

  for (const [width, language] of [[1024, 'de'], [1279, 'de'], [1280, 'de'], [1280, 'en'], [1536, 'de']] as const) {
    test(`passt bei ${width} px auf ${language} in die Seitenbreite`, async ({ page, loginAs }) => {
      await loginAs('admin')
      await page.addInitScript(locale => localStorage.setItem('locale', locale), language)
      await page.setViewportSize({ width, height: 800 })
      await page.goto('/')
      await expect(page.getByRole('button', { name: /Benutzerkonto|Account/ })).toBeVisible()

      const { scroll, client } = await page.evaluate(() => ({ scroll: document.documentElement.scrollWidth, client: document.documentElement.clientWidth }))
      expect(scroll).toBeLessThanOrEqual(client)
    })
  }

  test('führt Administratoren direkt zu den Einstellungen', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/')
    await openNavigation(page)
    await nav(page).getByRole('link', { name: 'Einstellungen', exact: true }).locator('visible=true').first().click()
    await expectPath(page, '/settings')
  })

  test('Dienstplan-Admins pflegen Land, Bundesland, minimale Tage und die Standard-Dienstanzahl in ihrem Tab', async ({ page, api, loginAs }) => {
    await loginAs('schedule')
    await page.goto('/settings')
    await expect(page.getByRole('tab')).toHaveText(['Dienstplan-Administration'])
    await expect(page.locator('[data-schedule-settings]')).toContainText('Bundesland')
    const minDays = page.locator('[data-setting="min_participation_count"]')
    await expect(minDays).toHaveValue('3')
    await minDays.fill('5')
    // the range a service newly given to a member starts with; an empty maximum is no limit
    await expect(page.locator('[data-setting="default_min_assignments"]')).toHaveValue('2')
    await page.locator('[data-setting="default_min_assignments"]').fill('3')
    await page.locator('[data-setting="default_max_assignments"]').fill('')
    await page.getByRole('button', { name: 'Speichern', exact: true }).click()
    await expect(page.getByText('Einstellungen erfolgreich gespeichert')).toBeVisible()
    expect(api.sent('PUT', '/settings/schedule')[0]!.body).toEqual([{ settingKey: 'min_participation_count', settingValue: '5' },
      { settingKey: 'default_min_assignments', settingValue: '3' }, { settingKey: 'default_max_assignments', settingValue: '' }])
    expect(api.sent('POST', '/settings/selected-state')).toHaveLength(1)
  })

  test('Administratoren sehen alle Tabs, die allgemeinen Einstellungen ohne die der Dienstpläne', async ({ page, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings')
    await expect(page.getByRole('tab')).toHaveText(['Verein', 'Dienstplan-Administration', 'Windenbuch', 'Betrieb', 'Veranstaltungen', 'Flugvorbereitung'])
    await expect(page.locator('[data-setting="alarm_password"]')).toHaveValue('geheim')
    await expect(page.locator('[data-setting="min_participation_count"]')).toHaveCount(0)
    await page.getByRole('tab', { name: 'Dienstplan-Administration' }).click()
    await expect(page).toHaveURL(/\/settings\?tab=schedule$/)
    await expect(page.locator('[data-setting="min_participation_count"]')).toHaveValue('3')
  })

  test('führt Benutzer direkt zur Bug-Liste', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await openNavigation(page)
    await nav(page).getByRole('link', { name: 'Bugs & Wünsche', exact: true }).locator('visible=true').first().click()
    await expectPath(page, '/request/list')
  })

  test('führt über die Kacheln der Startseite zu den Dienstplänen', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await page.getByRole('main').getByRole('link', { name: 'Dienstpläne' }).click()
    await expectPath(page, '/plan/list')
  })
})

test.describe('Sprache', () => {
  test('wechselt die Sprache und merkt sie sich', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/')
    await expect(page.getByText('Herzlich willkommen')).toBeVisible()

    await page.getByRole('button', { name: 'Sprache wählen' }).click()
    await page.getByRole('menuitem', { name: 'English' }).click()
    await expect(page.getByText('Welcome to Segelflugverein')).toBeVisible()

    await page.reload()
    await expect(page.getByText('Welcome to Segelflugverein')).toBeVisible()
  })

  test('übernimmt die gespeicherte Sprache', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.addInitScript(() => localStorage.setItem('locale', 'en'))
    await page.goto('/')
    await expect(page.getByText('Welcome to Segelflugverein')).toBeVisible()
  })
})
