import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Calculation from '~/pages/flight-preparation/calculation.vue'
import Print from '~/pages/flight-preparation/print.vue'
import Airspaces from '~/components/flight-prep/route-airspaces.vue'
import Converter from '~/components/flight-prep/unit-converter.vue'
import CupImport from '~/components/flight-prep/cup-import.vue'
import Library from '~/components/flight-prep/route-library.vue'
import Actions from '~/components/flight-prep/route-actions.vue'
import Aircraft from '~/components/settings/flight-aircraft.vue'
import type { AirspaceCrossing, Leg } from '~/types/flight-preparation'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const sent = (url: string, method: string) => calls().filter(call => call.url === url && call.options.method === method)
const stubs = { ConfirmationDialog: true, UModal: { props: ['open'], template: '<div v-if="open"><slot name="body" /><slot name="footer" /></div>' }, HelpButton: true }
const LS4 = { id: 'ls4', aircraftId: 'a4', ballast: { litres: 140, glideRatio: null, glideSpeed: 118, minSink: 0.75, minSinkSpeed: 95, climb: null, climbSpeed: null, cruiseSpeed: 130 }, version: 3, type: 'LS 4', registration: 'D-4711', glideRatio: 40, glideSpeed: 100, minSink: 0.6, minSinkSpeed: 80, climb: null, climbSpeed: null, cruiseSpeed: 110, deviations: [{ heading: 0, deviation: 2 }, { heading: 180, deviation: -2 }] }
const prep = () => (globalThis as any).__flightPrep
const place = (name: string, lon: number | null = null, lat: number | null = null) => ({ name, lon, lat, elevation: null })
const leg = (values: Partial<Leg> = {}): Leg => ({ ...emptyLeg(), ...values })
const draft = (points: ReturnType<typeof place>[], legs: Leg[], more = {}) => localStorage.setItem('flightPreparation.route', JSON.stringify({ username: 'testuser', saved: '',
  plan: { id: null, version: null, name: '', shared: false, content: { points, legs, weather: null, remarks: null, aircraft: { ...LS4, id: undefined, aircraftId: undefined, ballast: undefined, version: undefined, type: null, registration: null, deviations: [] } }, ...more } }))

beforeEach(async () => {
  localStorage.clear()
  calls().length = 0
  ;(globalThis as any).__flightPrep = { aircraft: [LS4] }
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(async () => {
  delete (globalThis as any).__flightPrep
  clearNuxtState(['flightPreparationRoute', 'windTriangleReported'])
  await nextTick()
})
// hooks run in reverse order: first the pages go, then their state
enableAutoUnmount(afterEach)

const calculation = () => mountSuspended(Calculation, { route: '/flight-preparation/calculation', global: { stubs } })
type Page = Awaited<ReturnType<typeof calculation>>
const enter = async (page: Page, values: Record<string, number>, index = 0) => {
  for (const [key, value] of Object.entries(values)) await page.find(`[data-leg="${index}"] [data-field="${key}"] input`).setValue(value)
}
const result = (page: Page, key: string, index = 0) => page.find(`[data-leg="${index}"] [data-result="${key}"]`).text()
const trophies = () => sent('/achievements/wind-triangle', 'POST').length

it('calculates the case of the form without a map and reports the first own triangle once', async () => {
  const page = await calculation()
  expect(page.findAll('[data-leg]')).toHaveLength(1)
  expect(page.find('[data-missing]').text()).toContain('True course (TC), Wind speed, Wind from, True airspeed (TAS)')
  // 20 km/h
  await enter(page, { course: 90, tas: 100, windFrom: 360, windSpeed: 10.8 })
  expect(page.find('[data-field="windSpeed"]').text()).toContain('= 20.0 km/h')
  expect(result(page, 'correction')).toBe('−11.5°')
  expect(result(page, 'heading')).toBe('078°')
  expect(result(page, 'compassHeading')).toBe('–')
  await enter(page, { variation: 4, deviation: -2, distance: 49 })
  expect(result(page, 'magneticHeading')).toBe('074°')
  expect(result(page, 'compassHeading')).toBe('076°')
  expect(result(page, 'groundSpeed')).toBe('98 km/h / 53 kt')
  expect(result(page, 'duration')).toBe('30 min')
  expect(result(page, 'reverseHeading')).toBe('282°')
  expect(page.find('[data-wind-triangle]').text()).toContain('1 cm = 10 km/h')
  expect(page.findAll('[data-vector]').map(vector => vector.findAll('polyline').length)).toEqual([1, 2, 3])
  await flushPromises()
  expect(trophies()).toBe(1)

  await enter(page, { windFrom: 0, windSpeed: 200 })
  expect(page.find('[data-impossible]').text()).toContain('Cannot be flown')
  expect(page.find('[data-results]').exists()).toBe(false)
})

it('reports no trophy without wind or for a course that can not be flown', async () => {
  const page = await calculation()
  await enter(page, { course: 90, tas: 50, windFrom: 0, windSpeed: 0 })
  await enter(page, { windSpeed: 100 })
  await flushPromises()
  expect(trophies()).toBe(0)
})

it('takes speeds and deviations from the aircraft of the club and applies one leg to all', async () => {
  draft([place('A', 9, 50), place('B', 9, 51), place('C', 9, 50)], [leg({ notes: 'own' }), leg()])
  const page = await calculation()
  page.findComponent({ name: 'FlightPrepAircraftHead' }).vm.$emit('choose', reactive(structuredClone(LS4)))
  await nextTick()
  expect(page.find('[data-has-deviations]').exists()).toBe(true)
  await enter(page, { windFrom: 270, windSpeed: 10, altitude: 1200 })
  await page.find('[data-leg="0"] [data-apply-to-all]').trigger('click')
  const { content, results } = useRoutePlan()
  expect(content.value.legs.map(item => [item.tas, item.altitude, item.windFrom, item.notes])).toEqual([[110, 1200, 270, 'own'], [110, 1200, 270, null]])
  expect(results.value[0]!.course).toBeCloseTo(0, 5)
  expect(results.value[1]!.course).toBeCloseTo(180, 5)
  expect(results.value[0]!.compassHeading).not.toBeNull()
  expect(page.find('[data-sheet-total]').text()).toMatch(/^Total: 222\.\d km, 2 h \d\d min$/)
})

it('takes the values with water ballast where they differ', async () => {
  const bare = { ...LS4, id: null, aircraftId: 'a5', version: null, registration: 'D-0005', glideRatio: null, cruiseSpeed: null, deviations: [], ballast: null }
  prep().aircraft = [LS4, bare]
  draft([place('A', 9, 50), place('B', 9, 51)], [leg({ tas: 110 })])
  const page = await calculation()
  const head = page.findComponent({ name: 'FlightPrepAircraftHead' })
  const { content } = useRoutePlan()
  expect(head.find('[data-with-ballast]').exists()).toBe(false)
  head.vm.$emit('choose', LS4, false)
  await nextTick()
  expect(head.find('[data-with-ballast]').exists()).toBe(true)
  expect(head.text()).toContain('With 140 l of water ballast')
  head.vm.$emit('choose', LS4, true)
  expect(content.value.aircraft).toMatchObject({ registration: 'D-4711', waterBallast: 140, glideRatio: 40, glideSpeed: 118, minSink: 0.75, cruiseSpeed: 130 })
  expect(content.value.legs[0]!.tas).toBe(130)
  head.vm.$emit('choose', LS4, false)
  expect(content.value.aircraft).toMatchObject({ waterBallast: null, glideSpeed: 100 })
  expect(content.value.legs[0]!.tas).toBe(110)
  // one nothing is known about can be chosen as well, the legs keep their speed
  head.vm.$emit('choose', bare, false)
  await nextTick()
  expect(head.find('[data-no-values]').exists()).toBe(true)
  expect(content.value.aircraft).toMatchObject({ registration: 'D-0005', glideRatio: null })
  expect(content.value.legs[0]!.tas).toBe(110)
})

it('prints the form with every leg and the triangles in their true size', async () => {
  draft([place('Aichach'), place('Stillberghof'), place('')], [leg({ course: 322, distance: 36, tas: 70, windFrom: 300, windSpeed: 20 / 1.852, variation: 3 }), leg({ course: 10 })], { name: 'Training' })
  const page = await mountSuspended(Print, { route: '/flight-preparation/print' })
  expect(page.find('h1').text()).toBe('Flight briefing: Training')
  const cell = (row: string, index = 0) => page.find(`[data-cell="${row}-${index}"]`).text()
  expect(['course', 'correction', 'heading', 'variation', 'magneticHeading', 'deviation', 'compassHeading', 'distance', 'groundSpeed', 'duration'].map(row => cell(row)))
    .toEqual(['322°', '−6.1°', '316°', '+3.0°', '313°', '–', '–', '36.0 km', '51 km/h / 28 kt', '42 min'])
  expect(cell('course', 1)).toBe('010°')
  expect(cell('heading', 1)).toBe('–')
  expect(page.findAll('tbody th').map(row => row.text())).toEqual(expect.arrayContaining(['Altitude (MSL)', 'Wind', 'Compass heading (CH)', 'Heading back (TH)']))
  expect(page.text()).not.toContain('flightPrep.')
  expect(page.find('thead').text()).toContain('2: Stillberghof – WP 3')
  expect(page.findAll('[data-print-drawing]')).toHaveLength(1)
  expect(page.find('[data-wind-triangle] svg').attributes('style')).toMatch(/width: [\d.]+cm/)
})

it('keeps the draft on the device for the same member only', async () => {
  draft([place('A', 9, 50), place('B', 9, 51)], [leg()])
  expect(useRoutePlan().content.value.points.map(point => point.name)).toEqual(['A', 'B'])
  clearNuxtState('flightPreparationRoute')
  await useUserStore().login({ username: 'testadmin', password: 'x' })
  expect(useRoutePlan().content.value.points).toEqual([])
})

it('keeps legs and places together when the route changes', () => {
  const plan = useRoutePlan()
  plan.startForm()
  plan.content.value.legs[0]!.course = 12
  // the map fills the places of the form first
  plan.placeNext({ ...place('A'), lon: 9, lat: 50 })
  expect(plan.content.value.legs[0]!.course).toBe(12)
  plan.placeNext({ ...place('B'), lon: 9, lat: 51 })
  expect(plan.content.value.legs[0]!.course).toBeNull()
  plan.placeNext({ ...place('C'), lon: 10, lat: 51 })
  expect(plan.content.value.points.map(point => point.name)).toEqual(['A', 'B', 'C'])
  plan.content.value.legs[1]!.notes = 'river'
  plan.reverse()
  expect(plan.content.value.points.map(point => point.name)).toEqual(['C', 'B', 'A'])
  plan.swapPoints(0)
  expect(plan.content.value.points.map(point => point.name)).toEqual(['B', 'C', 'A'])
  plan.removePoint(1)
  plan.removePoint(1)
  expect([plan.content.value.points.length, plan.content.value.legs.length]).toEqual([1, 0])
  plan.removePoint(0)
  expect([plan.content.value.points.length, plan.content.value.legs.length]).toEqual([0, 0])
})

it('stores, updates and copies a route', async () => {
  draft([place('A', 9, 50), place('B', 9, 51)], [leg()])
  const actions = await mountSuspended(Actions, { global: { stubs: { ...stubs, UDropdownMenu: true } } })
  await actions.find('[data-save-route]').trigger('click')
  expect((actions.find('[data-route-name] input, input[data-route-name]').element as HTMLInputElement).value).toBe('A – B')
  await actions.find('#save-route').trigger('submit')
  await flushPromises()
  expect(sent('/flight-preparation/routes', 'POST')[0]!.options.body).toMatchObject({ name: 'A – B', shared: false, version: null, content: { points: [{ name: 'A' }, { name: 'B' }] } })
  const { plan, changed } = useRoutePlan()
  expect([plan.value.id, plan.value.version, changed.value]).toEqual(['new', 0, false])
  plan.value.content.points[0]!.name = 'Home'
  expect(changed.value).toBe(true)

  // gone meanwhile: it can still be stored anew
  await actions.find('[data-save-route]').trigger('click')
  await actions.find('#save-route').trigger('submit')
  await flushPromises()
  expect(actions.text()).toContain('no longer exists')
  await actions.find('[data-save-copy]').trigger('click')
  await flushPromises()
  expect(sent('/flight-preparation/routes', 'POST')).toHaveLength(2)
  expect(changed.value).toBe(false)
})

it('opens routes of others as a copy', async () => {
  const content = { points: [place('X', 9, 50), place('Y', 9, 51)], legs: [leg()], aircraft: { ...LS4 }, weather: null, remarks: null }
  const route = (id: string, mine: boolean) => ({ version: 4, content, route: { id, name: id, shared: true, mine, deletable: mine, owner: mine ? null : 'Muster, Eva', updatedAt: '2026-12-01T10:00:00Z', points: ['X', 'Y'] } })
  prep().routes = [route('own', true), route('other', false)]
  const library = await mountSuspended(Library, { props: { open: true, changed: true }, global: { stubs } })
  await vi.waitFor(() => expect(library.findAll('[data-route]')).toHaveLength(2))
  expect(library.find('[data-replaces]').exists()).toBe(true)
  expect(library.find('[data-route="other"]').text()).toContain('Muster, Eva')
  await library.find('[data-route="other"] [data-choose-route]').trigger('click')
  await flushPromises()
  const detail = library.emitted('chosen')![0]![0] as any
  const { plan, open } = useRoutePlan()
  open(detail)
  expect([plan.value.id, plan.value.shared, plan.value.content.points[0]!.name]).toEqual([null, false, 'X'])
  open(route('own', true))
  expect([plan.value.id, plan.value.version, plan.value.shared]).toEqual(['own', 4, true])
})

it('reads a CUP file on the device', async () => {
  const cup = await mountSuspended(CupImport, { props: { open: true, changed: false }, global: { stubs } })
  const input = cup.find('[data-cup-file]')
  const choose = async (text: string) => {
    Object.defineProperty(input.element, 'files', { configurable: true, value: [new File([text], 'x.cup')] })
    await input.trigger('change')
    await flushPromises()
  }
  await choose('nothing')
  expect(cup.text()).toContain('not a readable CUP file')
  await choose('name,lat,lon\nHome,5000.000N,00900.000E\nTurn,5100.000N,00900.000E\nBad,x,y\n-----Related Tasks-----\nDay 1,Home,Turn,Home')
  expect(cup.find('[data-cup-skipped]').text()).toContain('1 entry')
  await cup.find('[data-use-task]').trigger('click')
  expect((cup.emitted('task')![0]![0] as any).points.map((point: any) => point.name)).toEqual(['Home', 'Turn', 'Home'])
  await cup.find('[data-cup-search] input, input[data-cup-search]').setValue('tur')
  expect(cup.findAll('[data-add-waypoint]')).toHaveLength(1)
  await cup.find('[data-add-waypoint]').trigger('click')
  expect(cup.emitted('point')![0]).toMatchObject([{ name: 'Turn', lat: 51, lon: 9 }])
  // only the achievements and the like of the application, never the file
  expect(calls().some(call => call.url.startsWith('/flight-preparation'))).toBe(false)
})

it('shows the airspaces that matter first', async () => {
  const crossing = (id: string, relation: string, group = 'CONTROLLED', sections = [{ from: 0.5, to: 1 }]): AirspaceCrossing => ({ relation, sections, distanceKm: sections.length ? 0 : 1.2, airspace: {
    id, name: `Space ${id}`, country: 'DE', type: 'CTR', airspaceClass: 'D', group, lower: { value: 0, unit: 'FT', datum: 'GND' }, upper: { value: 2500, unit: 'FT', datum: 'MSL' }, onDemand: false, onRequest: false, byNotam: false, frequency: null } } as any)
  prep().check = { available: true, loadedAt: null, legs: [{ truncated: true, crossings: [crossing('in', 'INSIDE'), crossing('near', 'NEAR', 'CONTROLLED', []), crossing('below', 'BELOW'), crossing('e', 'INSIDE', 'CLASS_E')] }] }
  const props = { points: [place('A', 9, 50), place('B', 9, 51)], altitudes: [800], distances: [100] }
  const list = await mountSuspended(Airspaces, { props, global: { stubs } })
  await vi.waitFor(() => expect(list.findAll('[data-crossing]')).toHaveLength(2))
  expect(list.find('[data-crossing="in"]').text()).toContain('km 50.0 to 100.0')
  expect(list.find('[data-crossing="near"]').text()).toContain('1.2 km beside it')
  expect(list.find('[data-check-truncated]').exists()).toBe(true)
  await list.find('[data-show-all] button, button[data-show-all]').trigger('click')
  expect(list.findAll('[data-crossing]')).toHaveLength(4)

  // another altitude: the old answer goes at once
  prep().check = { available: false, loadedAt: null, legs: [] }
  await list.setProps({ altitudes: [900] })
  expect(list.find('[data-crossing]').exists()).toBe(false)
  await vi.waitFor(() => expect(list.find('[data-check-unavailable]').exists()).toBe(true))
  expect(sent('/flight-preparation/airspace-check', 'POST').map(call => call.options.body.legs[0].altitude)).toEqual([800, 900])
})

it('converts with the exact factors in both directions', async () => {
  const converter = await mountSuspended(Converter)
  const [left, right] = ['left', 'right'].map(side => converter.find(`[data-converter-${side}] input`))
  await left!.setValue(10)
  expect((right!.element as HTMLInputElement).value).toBe('18.52')
  await right!.setValue(100)
  expect((left!.element as HTMLInputElement).value).toBe('54')
})

it('keeps the aircraft of the club with their deviation tables', async () => {
  await useUserStore().login({ username: 'testflightprepadmin', password: 'x' })
  const settings = await mountSuspended(Aircraft, { global: { stubs: { ...stubs, UDropdownMenu: true } } })
  await vi.waitFor(() => expect(settings.find('[data-aircraft="ls4"]').text()).toContain('with deviation table'))
  await settings.find('[data-add-flight-aircraft]').trigger('click')
  expect(settings.find('[data-save-flight-aircraft]').attributes('disabled')).toBeDefined()
  await settings.find('[data-form-type] input, input[data-form-type]').setValue('ASK 21')
  await settings.find('[data-form-registration] input, input[data-form-registration]').setValue('D-1234')
  await settings.find('[data-every-thirty]').trigger('click')
  expect(settings.findAll('[data-deviation]')).toHaveLength(12)
  await settings.findAll('[data-deviation="3"] input')[1]!.setValue(-2)
  // the rows left empty are not sent
  await settings.find('[data-flight-aircraft-form]').trigger('submit')
  await flushPromises()
  expect(sent('/flight-preparation/aircraft', 'POST')[0]!.options.body).toMatchObject({ ballast: null, version: null, type: 'ASK 21', registration: 'D-1234', deviations: [{ heading: 90, deviation: -2 }] })
  await settings.find('[data-edit-flight-aircraft]').trigger('click')
  await settings.findAll('[data-deviation="1"] input')[0]!.setValue(360)
  expect(settings.text()).toContain('twice')
})

it('only takes values for an aircraft of the club', async () => {
  await useUserStore().login({ username: 'testflightprepadmin', password: 'x' })
  const settings = await mountSuspended(Aircraft, { global: { stubs } })
  await vi.waitFor(() => expect(settings.find('[data-of-club]').exists()).toBe(true))
  expect(settings.find('[data-aircraft="ls4"]').text()).toContain('With 140 l of water ballast')
  await settings.find('[data-edit-flight-aircraft]').trigger('click')
  expect(settings.find('[data-club-name]').text()).toBe('D-4711 · LS 4')
  expect(settings.find('[data-form-type]').exists()).toBe(false)
  // empty means the same as without
  expect(settings.find('[data-ballast-field="glideRatio"] input').attributes('placeholder')).toBe('40')
  await settings.find('[data-ballast-field="litres"] input').setValue('')
  expect(settings.find('[data-save-flight-aircraft]').attributes('disabled')).toBeDefined()
  await settings.find('[data-ballast-field="litres"] input').setValue(150)
  await settings.find('[data-flight-aircraft-form]').trigger('submit')
  await flushPromises()
  expect(calls().find(call => call.url === '/flight-preparation/club-aircraft/a4' && call.options.method === 'PUT')!.options.body).toMatchObject({ version: 3, glideRatio: 40, ballast: { litres: 150, glideRatio: null, cruiseSpeed: 130 } })
})
