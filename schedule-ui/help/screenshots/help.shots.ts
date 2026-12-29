import { expect, test, type Locator, type Page } from '@playwright/test'
import { sessionFor, type MockApi, type Role } from '../../e2e/support/mock-api'
import { mockMaps } from '../../e2e/support/mock-maps'
import type { HelpLanguage } from '../../types/help'
import { installSampleData } from './sample-data'

type Shot = {
  /** public/help/<language>/<name>.png */
  name: string
  path: string
  /** nobody is signed in without role */
  role?: Role
  /** height of the picture at most (CSS pixels), the page is cut below */
  height?: number
  width?: number
  data?: (api: MockApi) => void
  /** what has to happen on the page first */
  prepare?: (page: Page) => Promise<void>
  /** what the picture shows, the content of the page by default */
  area?: (page: Page) => Locator
  /** outlined in the picture: what the text tells the reader to use */
  marks?: (page: Page) => Locator[]
}

const PLAN = 'plan-open'

const SHOTS: Shot[] = [
  { name: 'login', path: '/login', data: api => { api.state.vfLogin = true }, area: page => page.locator('main form').locator('xpath=ancestor::div[contains(@class,"rounded-2xl")][1]') },
  { name: 'login-kiosk', path: '/login', prepare: page => page.locator('[data-login-mode] [role="tab"]').nth(1).click(),
    area: page => page.locator('main form').locator('xpath=ancestor::div[contains(@class,"rounded-2xl")][1]'), marks: page => [page.locator('[data-login-mode] [role="tab"]').nth(1)] },
  { name: 'profile', path: '/profile', role: 'user', height: 480 },
  { name: 'plans-member', path: '/plan/list', role: 'user', height: 520, marks: page => [page.locator('article').first().getByRole('button').first()] },
  { name: 'availabilities', path: `/plan/availabilities/me/${PLAN}`, role: 'user', height: 620 },
  { name: 'my-services', path: '/plan/mine', role: 'user', height: 480 },
  { name: 'plan-published', path: '/plan/generated/plan-published', role: 'user', height: 480 },
  { name: 'services', path: '/service/list', role: 'admin', height: 620 },
  { name: 'plan-details', path: `/plan/details/${PLAN}`, role: 'admin', height: 620 },
  { name: 'matrix', path: `/plan/availabilities/${PLAN}`, role: 'admin', height: 560 },
  { name: 'members', path: '/members/list', role: 'admin', height: 640, width: 1400, data: api => { api.state.vfLogin = true } },
  { name: 'users', path: '/users/list', role: 'admin', height: 620, width: 1280 },
  { name: 'maintenance', path: '/maintenance', role: 'admin', height: 520 },
  { name: 'board', path: '/maintenance/a1', role: 'user', height: 620 },
  { name: 'templates', path: '/maintenance/templates', role: 'admin', height: 620 },
  { name: 'defects', path: '/maintenance/defects', role: 'user', height: 560 },
  { name: 'defect-map', path: '/maintenance/defects?aircraft=a1&show=map', role: 'user', height: 760, data: api => { api.state.defects.push(...(api.state as any).damageMap) },
    area: page => page.locator('[data-defect-map]') },
  { name: 'defect-overview', path: '/maintenance/defect-overview', role: 'admin', height: 900, data: api => { api.state.defects.push(...(api.state as any).damageMap) },
    area: page => page.locator('[data-overview="a1"]') },
  { name: 'aircraft-schema', path: '/maintenance/a1', role: 'admin',
    prepare: async page => { await page.locator('main [data-edit-aircraft]').click(); await page.locator('[data-aircraft-schema]').scrollIntoViewIfNeeded() },
    area: page => page.getByRole('dialog'), width: 1440, marks: page => [page.locator('[data-schema-preset]')] },
  { name: 'logbook', path: '/maintenance/logbook', role: 'user', height: 520 },
  { name: 'workshop', path: '/maintenance/schedule', role: 'admin', height: 520 },
  { name: 'inventory', path: '/maintenance/inventory', role: 'user', height: 560 },
  { name: 'checklist', path: '/operations/checklist/a1/start', role: 'user', height: 640 },
  { name: 'winch', path: '/maintenance/winch', role: 'operations', height: 900 },
  { name: 'winch-training', path: '/winch-training', role: 'operations', height: 640 },
  { name: 'alarm', path: '/alarm/list', role: 'alarm', height: 400 },
  { name: 'statistics', path: '/statistics?tab=operations', role: 'operations', height: 760 },
  { name: 'events', path: '/events', role: 'user', height: 620 },
  // the member is the participant "Muster, Maria" there
  { name: 'event-vote', path: '/events/ev1', role: 'user', height: 900, data: (api) => { api.state.events[0].attendees[0].name = 'user@example.org' } },
  { name: 'event-manage', path: '/events/ev1/manage', role: 'admin', height: 1000, width: 1280 },
  { name: 'activity', path: '/events/ev3', role: 'user', height: 760 },
  { name: 'activity-manage', path: '/events/ev3/manage', role: 'admin', height: 1000, width: 1280 },
  { name: 'activity-board', path: '/events/ev3/board', role: 'admin', height: 620, width: 1280 },
  { name: 'flight-preparation', path: '/flight-preparation', role: 'user', height: 1000, width: 1280, prepare: async (page) => {
    const airspaces = page.waitForResponse(/flight-preparation\/airspaces/)
    await page.locator('[data-load-map]').click()
    await airspaces
    await page.waitForTimeout(1500)
    // the control zone in the middle of the map
    const box = (await page.locator('[data-flight-map]').boundingBox())!
    await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2)
    await page.locator('[data-map-selection]').waitFor()
  } },
  { name: 'settings-flight-preparation', path: '/settings?tab=flightPreparation', role: 'admin', height: 760 },
  { name: 'settings-events', path: '/settings?tab=events', role: 'admin', height: 760 },
  { name: 'settings-club', path: '/settings?tab=club', role: 'admin', height: 680 },
  { name: 'settings-schedule', path: '/settings?tab=schedule', role: 'schedule', height: 640 },
  { name: 'platform', path: '/platform', role: 'super', height: 560, data: (api) => {
    api.state.clubs.push({ id: 't2', slug: 'alpenflieger', name: 'Alpenflieger', shortName: 'AF', vfLogin: false })
    api.state.unadministeredClubs.push('t2')
  } },
]

const outline = (element: Element) => {
  const box = element.getBoundingClientRect()
  const mark = document.createElement('div')
  Object.assign(mark.style, {
    position: 'absolute', zIndex: '9999', pointerEvents: 'none', border: '3px solid var(--ui-error)', borderRadius: '0.5rem',
    left: `${box.left + window.scrollX - 6}px`, top: `${box.top + window.scrollY - 6}px`, width: `${box.width + 12}px`, height: `${box.height + 12}px`
  })
  document.body.append(mark)
}

for (const language of ['de', 'en'] satisfies HelpLanguage[]) {
  test.describe(language, () => {
    test.use({ locale: language === 'de' ? 'de-DE' : 'en-GB' })

    for (const shot of SHOTS) {
      test(shot.name, async ({ page }) => {
        const api = await installSampleData(page, language)
        shot.data?.(api)
        if (shot.width) {
          await page.setViewportSize({ width: shot.width, height: 1400 })
        }
        await page.addInitScript(({ session, language }) => {
          localStorage.setItem('locale', language)
          if (session) {
            localStorage.setItem('user', JSON.stringify(session.user))
            localStorage.setItem('session', JSON.stringify(session.session))
          }
        }, { session: shot.role ? sessionFor(shot.role) : null, language })
        await mockMaps(page)
        await page.goto(shot.path)
        await page.waitForLoadState('networkidle')
        await shot.prepare?.(page)
        await page.evaluate(() => document.fonts.ready)
        await expect(page.locator('.animate-spin')).toHaveCount(0)

        for (const mark of shot.marks?.(page) ?? []) {
          await mark.evaluate(outline)
        }
        const area = shot.area?.(page) ?? page.locator('main > *').first()
        const box = (await area.boundingBox())!
        await page.screenshot({
          path: `public/help/${language}/${shot.name}.png`, animations: 'disabled',
          clip: { ...box, height: Math.min(box.height, shot.height ?? box.height) }
        })
      })
    }
  })
}
