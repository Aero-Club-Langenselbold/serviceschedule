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

/** A route over three places, planned by the member before the page opens, with a departure tomorrow afternoon if wanted. */
const planRoute = (page: Page, departs = false) => page.evaluate(async (departs) => {
  const leg = (altitude: number) => ({ altitude, windFrom: 230, windSpeed: 11, course: null, distance: null, variation: null, deviation: null, tas: 110, climb: 1.5, qnh: 1018, notes: null })
  const names = localStorage.getItem('locale') === 'en' ? ['Hinterwald', 'Castle', 'Lake'] : ['Hinterwald', 'Burg', 'See']
  const points = [[9, 51.1], [10.2, 50.6], [9.1, 50.45], [9, 51.1]].map(([lon, lat], index) => ({ name: names[index % 3], lon, lat, elevation: null }))
  const content = { points, legs: [leg(800), leg(1500), leg(1200)], weather: null, remarks: null, aircraft: { type: 'LS 4', registration: 'D-4711', glideRatio: 40, glideSpeed: 100, minSink: 0.6, minSinkSpeed: 80,
    climb: null, climbSpeed: null, cruiseSpeed: 110, deviations: [{ heading: 0, deviation: 2 }, { heading: 90, deviation: -2 }, { heading: 180, deviation: 0 }, { heading: 270, deviation: 1 }] } }
  localStorage.setItem('flightPreparation.route', JSON.stringify({ username: 'user@example.org', saved: '', plan: { id: null, version: null, name: '', shared: false, content }, ...departs && { forecast: { departure: new Date(new Date().setHours(39, 30, 0, 0)).toISOString(), model: 'AUTO', legs: [] } } }))
  localStorage.setItem('flightPreparation.position', JSON.stringify({ center: [9.6, 50.75], zoom: 7.6 }))
}, departs).then(() => page.reload())

/** The forecast starts at noon, whenever the pictures are taken. */
const midday = (api: MockApi) => { api.state.flightPrep.now = new Date().setHours(12, 0, 0, 0) }

const SHOTS: Shot[] = [
  { name: 'login', path: '/login', data: api => { api.state.vfLogin = true }, area: page => page.locator('main form').locator('xpath=ancestor::div[contains(@class,"rounded-2xl")][1]') },
  { name: 'login-kiosk', path: '/login', prepare: page => page.locator('[data-login-mode] [role="tab"]').nth(1).click(),
    area: page => page.locator('main form').locator('xpath=ancestor::div[contains(@class,"rounded-2xl")][1]'), marks: page => [page.locator('[data-login-mode] [role="tab"]').nth(1)] },
  { name: 'profile', path: '/profile', role: 'user', height: 720 },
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
  { name: 'flight-weather-map', path: '/flight-preparation', role: 'user', width: 1280, height: 860, data: midday, prepare: async (page) => {
    await page.evaluate(() => {
      localStorage.setItem('flightPreparation.forecast', JSON.stringify({ wind: true, height: 1500, model: 'AUTO' }))
      localStorage.setItem('flightPreparation.position', JSON.stringify({ center: [9.3, 50.4], zoom: 7.2 }))
    })
    await page.reload()
    const wind = page.waitForResponse(/forecast\/wind/)
    await page.locator('[data-load-map]').click()
    await wind
    await page.addStyleTag({ content: '[data-flight-map] { height: 460px !important }' })
    await page.waitForTimeout(1500)
  }, marks: page => [page.locator('[data-forecast-bar]')] },
  { name: 'flight-weather-place', path: '/flight-preparation', role: 'user', width: 1100, height: 1560, data: midday, prepare: async (page) => {
    await page.setViewportSize({ width: 1100, height: 3000 })
    await page.addStyleTag({ content: '[data-flight-map] { height: 460px !important }' })
    await page.locator('[data-load-map]').click()
    await page.waitForTimeout(1500)
    const box = (await page.locator('[data-flight-map]').boundingBox())!
    await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2)
    await page.locator('[data-show-weather]').click()
    await page.locator('[data-airport]').waitFor()
  }, area: page => page.locator('[data-weather-panel]') },
  { name: 'flight-thermals-map', path: '/flight-preparation', role: 'user', width: 1280, height: 1000, data: midday, prepare: async (page) => {
    await page.evaluate(() => {
      localStorage.setItem('flightPreparation.forecast', JSON.stringify({ wind: false, height: 0, model: 'AUTO', thermal: 'CLIMB' }))
      localStorage.setItem('flightPreparation.position', JSON.stringify({ center: [9.3, 50.4], zoom: 6.6 }))
    })
    await page.reload()
    const tile = page.waitForResponse(/thermals\/tile/)
    await page.locator('[data-load-map]').click()
    await tile
    await page.addStyleTag({ content: '[data-flight-map] { height: 460px !important }' })
    await page.waitForTimeout(1500)
  }, marks: page => [page.locator('[data-thermal-layer]'), page.locator('[data-thermal-legend]')] },
  { name: 'flight-thermals-clouds', path: '/flight-preparation', role: 'user', width: 1280, height: 1000, data: midday, prepare: async (page) => {
    await page.evaluate(() => {
      localStorage.setItem('flightPreparation.forecast', JSON.stringify({ wind: false, height: 0, model: 'AUTO', thermal: 'COVER' }))
      localStorage.setItem('flightPreparation.position', JSON.stringify({ center: [9.3, 50.4], zoom: 6.6 }))
    })
    await page.reload()
    const tile = page.waitForResponse(/thermals\/tile/)
    await page.locator('[data-load-map]').click()
    await tile
    await page.addStyleTag({ content: '[data-flight-map] { height: 460px !important }' })
    await page.waitForTimeout(1500)
  }, marks: page => [page.locator('[data-thermal-layer]'), page.locator('[data-thermal-legend]')] },
  { name: 'flight-thermals-place', path: '/flight-preparation', role: 'user', width: 1100, height: 1560, data: midday, prepare: async (page) => {
    await page.setViewportSize({ width: 1100, height: 4000 })
    await page.addStyleTag({ content: '[data-flight-map] { height: 460px !important }' })
    await page.locator('[data-load-map]').click()
    await page.waitForTimeout(1500)
    const box = (await page.locator('[data-flight-map]').boundingBox())!
    await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2)
    await page.locator('[data-show-weather]').click()
    await page.locator('[data-thermal-course]').waitFor()
  }, area: page => page.locator('[data-thermal-place]') },
  { name: 'flight-route', path: '/flight-preparation', role: 'user', height: 1700, width: 1280, prepare: async (page) => {
    await page.setViewportSize({ width: 1280, height: 1800 })
    await planRoute(page)
    // the route below the map has to fit in, too
    await page.addStyleTag({ content: '[data-flight-map] { height: 480px !important }' })
    await page.locator('[data-load-map]').click()
    await page.locator('[data-crossing]').first().waitFor()
    await page.waitForTimeout(1500)
  }, marks: page => [page.locator('[data-plan-route]')] },
  { name: 'course-calculation', path: '/flight-preparation/calculation', role: 'user', width: 900, prepare: async (page) => {
    await planRoute(page)
    // the header would lie over the card
    await page.addStyleTag({ content: 'header:not([data-leg] header) { display: none }' })
    await page.locator('[data-leg="0"]').evaluate(card => card.scrollIntoView({ block: 'start', behavior: 'instant' }))
  }, area: page => page.locator('[data-leg="0"]') },
  { name: 'flight-schedule', path: '/flight-preparation/calculation', role: 'user', width: 900, data: midday, prepare: async (page) => {
    await planRoute(page, true)
    await page.locator('[data-schedule-warning]').first().waitFor()
    await page.addStyleTag({ content: 'header:not([data-leg] header) { display: none }' })
    await page.locator('[data-schedule]').evaluate(part => part.scrollIntoView({ block: 'start', behavior: 'instant' }))
  }, area: page => page.locator('[data-schedule]') },
  { name: 'settings-flight-aircraft', path: '/settings?tab=flightPreparation&section=aircraft', role: 'admin', data: (api) => {
    Object.assign(api.state.flightPrep.aircraft[0]!, { ballast: { litres: 140, glideRatio: null, glideSpeed: 118, minSink: 0.75, minSinkSpeed: 95, climb: null, climbSpeed: null, cruiseSpeed: 130 } })
  }, prepare: page => page.locator('[data-aircraft="ls4"] [data-edit-flight-aircraft]').click(), area: page => page.getByRole('dialog') },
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
