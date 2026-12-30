import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Calculation from '~/pages/flight-preparation/calculation.vue'
import Print from '~/pages/flight-preparation/print.vue'
import Sources from '~/pages/flight-preparation/sources.vue'

// noon tomorrow and the hours around it on this device
const at = (hour: number, minute = 0) => {
  const date = new Date()
  date.setDate(date.getDate() + 1)
  date.setHours(hour, minute, 0, 0)
  return date.toISOString()
}
const RUN = { model: 'ICON_D2', run: '2026-07-01T06:00:00Z', outdated: false, loadedAt: '2026-07-01T08:10:00Z' }
const hour = (time: string, climb: number, hint = 'NONE') => ({ step: { at: time, model: 'ICON_D2', run: RUN.run, interpolated: false, uncertain: false }, climb, ceiling: climb ? 1700 : null, hint })
const thermalPoint = { problem: null, lon: 9, lat: 50, terrain: 200, runs: [RUN], hours: [hour(at(11), 1), hour(at(12), 1.53, 'SHOWERS'), hour(at(13), 2), hour(at(14), 0.8), hour(at(15), 0)] }
const airspace = { id: 'a', name: 'TMA Muster', country: 'DE', type: 'TMA', airspaceClass: 'C', group: 'CONTROLLED', lower: { value: 2500, unit: 'FT', datum: 'MSL' }, upper: { value: 100, unit: 'FL', datum: 'STD' }, onDemand: false, onRequest: false, byNotam: false, frequency: null }
const flightPrep = () => (globalThis as any).__flightPrep
const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const asked = (name: string) => calls().filter(call => call.url === `/flight-preparation/${name}`)

beforeEach(async () => {
  localStorage.clear()
  calls().length = 0
  ;(globalThis as any).__flightPrep = {
    map: { baseMap: null, terrain: null, aipLink: 'https://ais.dfs.de/', aviation: { enabled: true, loadedAt: '2026-07-01T03:20:00Z', outdated: false } },
    check: { available: true, loadedAt: '2026-07-01T03:20:00Z', legs: [{ crossings: [{ airspace, relation: 'NEAR', sections: [], distanceKm: 1 }, { airspace: { ...airspace, id: 'b' }, relation: 'BELOW', sections: [], distanceKm: 0 }], truncated: false }, { crossings: [], truncated: false }] },
    weather: { thermalPoint, airports: { problem: null, loadedAt: at(9), airports: [] },
      route: ({ legs }: any) => ({ problem: null, runs: [RUN], legs: legs.map(({ at: time }: any) => ({ wind: { from: 270, speed: 10 }, reason: null, model: 'ICON_D2', at: time })) }) }
  }
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(async () => {
  vi.useRealTimers()
  delete (globalThis as any).__flightPrep
  clearNuxtState(['flightPreparationRoute'])
  await nextTick()
})
enableAutoUnmount(afterEach)
const stubs = { global: { stubs: { ConfirmationDialog: true, FlightPrepMap: { props: ['still', 'route'], template: '<div data-map-stub :data-still="still" />' } } } }

const planned = (climb: number | null = null) => {
  const plan = useRoutePlan()
  plan.setPoints([{ name: 'Start', lon: 9, lat: 50, elevation: null }, { name: 'Wende', lon: 9, lat: 50.6, elevation: null }, { name: 'Ziel', lon: 9.8, lat: 50.6, elevation: null }])
  plan.content.value.legs.forEach(leg => Object.assign(leg, { tas: 100, altitude: 1200, climb }))
  Object.assign(plan.content.value.aircraft, { glideRatio: 40, glideSpeed: 100 })
  return plan
}
const schedule = (page: any) => page.find('[data-schedule]')
const loaded = async (page: any) => vi.waitFor(() => expect(page.findAll('[data-schedule-thermals]').length).toBeGreaterThan(0), { timeout: 3000 })

it('shows when the glider arrives, takes over the estimated climb and warns after the end of the thermals', async () => {
  const plan = planned()
  const page = await mountSuspended(Calculation, stubs)
  await flushPromises()
  expect(schedule(page).find('[data-schedule-without-departure]').exists()).toBe(true)
  expect(asked('thermals/point')).toHaveLength(0)

  plan.forecast.value.departure = at(12)
  await loaded(page)
  // asked at the middle of the legs, rounded
  expect(asked('thermals/point').map(call => call.options.query)).toEqual([{ lon: '9.00', lat: '50.30' }, { lon: '9.40', lat: '50.60' }])
  await vi.waitFor(() => expect(schedule(page).findAll('[data-arrival]').map((item: any) => item.text())).not.toContain('–'), { timeout: 3000 })
  const arrival = (index: number) => schedule(page).findAll('[data-arrival]')[index].text()
  expect(arrival(0)).toMatch(/12:00 \(.* UTC\)$/)
  expect(arrival(1)).toMatch(/12:4\d/)
  expect(schedule(page).find('[data-schedule-leg]').text()).toContain('straight ahead, without climbing')
  expect(schedule(page).find('[data-schedule-thermals]').text()).toContain('climb 1.5 m/s · working height 1,700 m MSL')
  expect(schedule(page).find('[data-schedule-thermals]').text()).toContain('Rain or showers')
  // straight ahead nobody needs thermals
  expect(schedule(page).findAll('[data-schedule-warning]')).toHaveLength(0)
  const form = plan.results.value.map(leg => leg.duration)

  await schedule(page).find('[data-adopt-climb]').trigger('click')
  expect(plan.content.value.legs.map(leg => leg.climb)).toEqual([1.5, 2])
  expect(schedule(page).find('[data-adopt-climb]').exists()).toBe(false)
  await vi.waitFor(() => expect(arrival(2)).not.toBe('–'), { timeout: 3000 })
  // the form stays the calculation by hand
  expect(plan.results.value.map(leg => leg.duration)).toEqual(form)
  expect(arrival(1)).toMatch(/13:0\d/)

  plan.forecast.value.departure = at(13, 30)
  await vi.waitFor(() => expect(schedule(page).findAll('[data-schedule-warning]')).toHaveLength(2), { timeout: 3000 })
  expect(schedule(page).find('[data-schedule-warning]').text()).toContain('end here at about 14:00')
  expect(schedule(page).find('[data-run="ICON_D2"]').text()).toMatch(/model run of .* UTC\), loaded .* UTC\)/)
})

it('says what a leg lacks and stops there', async () => {
  const plan = planned(2)
  plan.content.value.aircraft.glideRatio = null
  plan.forecast.value.departure = at(12)
  const page = await mountSuspended(Calculation, stubs)
  await vi.waitFor(() => expect(plan.effective.value[0]!.windSpeed).toBe(10), { timeout: 3000 })
  expect(schedule(page).find('[data-schedule-problem]').text()).toContain('glide ratio')
  expect(schedule(page).findAll('[data-arrival]').map((item: any) => item.text()).slice(1)).toEqual(['–', '–'])
  expect(schedule(page).find('[data-schedule-total]').exists()).toBe(false)
})

it('takes any minute as departure, on another day at the same time', async () => {
  const plan = planned()
  const page = await mountSuspended(Calculation, stubs)
  const day = page.findAllComponents({ name: 'USelect' }).find(select => select.vm.$attrs['data-departure-day'] !== undefined)!
  const days = day.props('items') as { value: string }[]
  expect(days).toHaveLength(5)
  day.vm.$emit('update:modelValue', days[2]!.value)
  await nextTick()
  expect(plan.forecast.value.departure).toBe(at(12))
  await page.find('input[type="time"]').setValue('10:35')
  expect(plan.forecast.value.departure).toBe(at(10, 35))
  day.vm.$emit('update:modelValue', days[3]!.value)
  expect(Date.parse(plan.forecast.value.departure!) - Date.parse(at(10, 35))).toBeGreaterThan(22 * 3_600_000)
  expect(new Date(plan.forecast.value.departure!).getMinutes()).toBe(35)
  day.vm.$emit('update:modelValue', days[0]!.value)
  expect(plan.forecast.value.departure).toBeNull()
})

it('puts everything into the briefing and leaves out what is not wanted', async () => {
  const plan = planned(2)
  plan.plan.value.name = 'Training'
  plan.content.value.legs.forEach(leg => Object.assign(leg, { windFrom: 270, windSpeed: 10 }))
  plan.forecast.value.departure = at(12)
  const page = await mountSuspended(Print, stubs)
  await loaded(page)
  expect(page.find('h1').text()).toBe('Flight briefing: Training')
  expect(page.text()).toContain('replaces neither the official briefing nor AIP and NOTAM')
  expect(page.text()).toContain('https://ais.dfs.de/')
  expect(page.find('[data-print-departure]').text()).toContain('12:00')
  expect(page.find('[data-map-stub]').attributes('data-still')).toBeDefined()
  await vi.waitFor(() => expect(page.find('[data-crossing="a"]').exists()).toBe(true), { timeout: 3000 })
  // on paper nothing can be opened, so it says that there is more
  expect(page.find('[data-omitted]').text()).toMatch(/^1 more/)
  expect(page.find('[data-check-source]').text()).toMatch(/UTC\).* openAIP \(CC BY-NC 4\.0\)/)
  expect(page.findAll('[data-print-reports]').map(item => item.find('h2').text())).toEqual(['METAR and TAF at Start', 'METAR and TAF at Ziel'])
  expect(page.find('[data-adopt-climb]').exists()).toBe(false)
  expect(page.text()).not.toMatch(/flightPrep\./)

  for (const part of ['map', 'schedule', 'sheet', 'airspaces', 'reports']) {
    page.findAllComponents({ name: 'UCheckbox' }).find(box => box.vm.$attrs['data-print-part'] === part)!.vm.$emit('update:modelValue', false)
  }
  await nextTick()
  for (const gone of ['[data-map-stub]', '[data-schedule]', '[data-print-table]', '[data-route-airspaces]', '[data-print-reports]']) expect(page.find(gone).exists(), gone).toBe(false)
})

it('loads no map into the briefing without consent', async () => {
  planned()
  flightPrep().map.baseMap = 'https://tiles.example.org/style'
  const page = await mountSuspended(Print, stubs)
  expect(page.find('[data-map-stub]').exists()).toBe(false)
  expect(page.find('[data-print-no-consent]').exists()).toBe(true)
  // without departure there is no schedule to offer
  expect(page.find('[data-print-part="schedule"]').exists()).toBe(false)
})

it('names every source with its licence, and maps of the club by their server', async () => {
  flightPrep().map.baseMap = 'https://tiles.openfreemap.org/styles/liberty'
  flightPrep().map.terrain = 'https://maps.club.example/terrain.json'
  const page = await mountSuspended(Sources)
  expect(page.findAll('[data-source]').map(item => item.attributes('data-source'))).toEqual(['aviation', 'thermals', 'forecast', 'reports', 'baseMap', 'terrain', 'magnetic'])
  expect(page.find('[data-source="aviation"]').text()).toMatch(/Last loaded: .*openAIP \(CC BY-NC 4\.0\)/)
  expect(page.find('[data-source="baseMap"]').text()).toContain('OpenStreetMap (ODbL)')
  expect(page.find('[data-source="terrain"]').text()).toContain('maps.club.example')
  expect(page.text()).not.toMatch(/flightPrep\./)
})
