import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it } from 'vitest'
import Index from '~/pages/flight-preparation/index.vue'
import ForecastBar from '~/components/flight-prep/forecast-bar.vue'
import WeatherPanel from '~/components/flight-prep/weather-panel.vue'

const HOUR = 3_600_000
const now = Math.floor(Date.now() / HOUR) * HOUR
const iso = (hours: number) => new Date(now + hours * HOUR).toISOString().replace('.000Z', 'Z')
const D2 = { model: 'ICON_D2', run: iso(-3), outdated: false }
const EU = { model: 'ICON_EU', run: iso(-14), outdated: true }
const step = (hours: number, changes = {}) => ({ at: iso(hours), model: 'ICON_D2', run: D2.run, interpolated: false, uncertain: false, ...changes })
const thermalSteps = [step(1), step(2), step(50, { model: 'ICON_EU', run: EU.run, uncertain: true, interpolated: true })]
const legend = [{ from: 0.05, code: null, color: '#fbd9bd' }, { from: 0.5, code: null, color: '#f7b384' }, { from: 1, code: null, color: '#f08a4b' }]
const heights = [{ from: -500, code: null, color: '#e4dcfb' }, { from: 1000, code: null, color: '#c3b4f4' }, { code: 'BLUE', color: '#f2a600' }]
const thermals = { problem: null, runs: [D2, EU], steps: thermalSteps, layers: [{ layer: 'CLIMB', legend, densities: [] }, { layer: 'CLOUD_BASE', legend: heights, densities: [] },
  { layer: 'COVER', legend: [{ code: 'NO_CLIMB', color: '#8a94a6' }, ...legend], densities: [{ from: 12.5, opacity: 0.45 }, { from: 87.5, opacity: 1 }] }], ownSink: 1, maxZoom: 7 }
const timeline = { problem: null, runs: [D2], steps: Array.from({ length: 40 }, (_, index) => ({ at: iso(index), model: 'ICON_D2' })), heights: [0, 1500] }
const hour = (at: any, changes = {}) => ({ step: at, climb: 1.53, top: 1900, ceiling: 1700, cloudBase: 1700, cloudSource: 'MODEL', condensation: 1650, hint: 'SPREADING', cover: 70, lowCover: 70, heat: 200, cape: 50, rain: 0, temperature: 22, dewPoint: 9, ...changes })
const point = { problem: null, lon: 9, lat: 50, terrain: 200, runs: [D2, EU], hours: [
  hour(thermalSteps[0]), hour(thermalSteps[1], { cloudBase: null, cloudSource: 'BLUE', ceiling: 1900, hint: 'NONE' }), hour(thermalSteps[2], { climb: 0, ceiling: null, cloudBase: 700, cloudSource: 'OTHER', hint: 'NONE' })] }

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const weather = (changes: any = {}) => { (globalThis as any).__flightPrep = { weather: { timeline, thermals, thermalPoint: point, ...changes } } }
const STATE = ['flightForecastTimeline', 'flightForecastFailed', 'flightForecastAt', 'flightForecastView', 'flightThermalTimeline', 'flightThermalsFailed', 'thermalForecastReported']
beforeEach(async () => {
  localStorage.clear()
  calls().length = 0
  weather()
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(async () => {
  delete (globalThis as any).__flightPrep
  clearNuxtState(STATE)
  await nextTick()
})
// hooks run in reverse order: first the page goes, then its state
enableAutoUnmount(afterEach)

const bar = () => mountSuspended(ForecastBar, { props: { wind: null, windFailed: false } })

it('shows legend, marks and source of the chosen thermal map', async () => {
  const { load, at, view } = useForecast()
  await load()
  view.value.thermal = 'CLIMB'
  const page = await bar()
  // the hour that runs has no map here
  expect(page.find('[data-no-thermal-hour]').text()).toContain('05:00 to 19:00 UTC')
  at.value = iso(1)
  await nextTick()
  const box = page.find('[data-thermal-legend]')
  expect(box.findAll('[data-legend-step]').map(item => item.text())).toEqual(['< 0.5 m/s', '0.5–1 m/s', '≥ 1 m/s'])
  expect(box.text()).toContain('less 1.0 m/s for the sink of the glider')
  expect(box.find('[data-estimate]').exists()).toBe(true)
  expect(box.find('[data-uncertain]').exists()).toBe(false)
  expect(box.find('[data-dwd-source]').text()).toContain('Data basis: Deutscher Wetterdienst (CC BY 4.0), converted by us')
  expect(box.findAll('[data-run]').map(run => run.attributes('data-run'))).toEqual(['ICON_D2'])

  at.value = iso(50)
  view.value.thermal = 'CLOUD_BASE'
  await nextTick()
  expect(box.find('[data-uncertain]').text()).toContain('less certain from day 3')
  expect(box.find('[data-interpolated]').exists()).toBe(true)
  expect(box.find('[data-run="ICON_EU"] [data-run-outdated]').exists()).toBe(true)
  expect(box.findAll('[data-legend-step]').map(item => item.text())).toEqual(['< 1,000 m MSL', '≥ 1,000 m MSL', 'Blue thermals'])
  expect(box.find('[data-densities]').exists()).toBe(false)
  expect(JSON.parse(localStorage.getItem('flightPreparation.forecast')!).thermal).toBe('CLOUD_BASE')

  // every cloud, coloured from no climb to the strongest one
  view.value.thermal = 'COVER'
  await nextTick()
  expect(box.findAll('[data-legend-step]').map(item => item.text())).toEqual(['no climb', '< 0.5 m/s', '0.5–1 m/s', '≥ 1 m/s'])
  expect(box.findAll('[data-density]').map(item => item.text())).toEqual(['12.5–87.5 %', '≥ 87.5 %'])
})

it('offers the hours of both and works without the wind', async () => {
  const { load, steps, available, windAvailable } = useForecast()
  await load()
  expect(steps.value).toHaveLength(41)
  expect(steps.value.at(-1)).toEqual({ at: iso(50), model: 'ICON_EU' })
  weather({ timeline: undefined })
  await load()
  expect(steps.value.map(item => item.at)).toEqual([iso(1), iso(2), iso(50)])
  expect([available.value, windAvailable.value]).toEqual([true, false])
  const page = await bar()
  expect(page.find('[data-wind-switch]').exists()).toBe(false)
  expect(page.find('[data-thermal-layer]').exists()).toBe(true)
  expect(page.find('[data-forecast-slider]').exists()).toBe(true)
})

it('is not there when the thermal maps are switched off', async () => {
  weather({ thermals: undefined })
  const { load, view } = useForecast()
  view.value.thermal = 'CLIMB'
  await load()
  const page = await bar()
  expect(page.find('[data-thermal-layer]').exists()).toBe(false)
  expect(page.find('[data-thermal-legend]').exists()).toBe(false)
})

it('says that there are no maps yet and what is wrong', async () => {
  weather({ thermals: { ...thermals, steps: [], runs: [], problem: 'UNREACHABLE' } })
  const { load, view } = useForecast()
  view.value.thermal = 'CLIMB'
  await load()
  const box = (await bar()).find('[data-thermal-legend]')
  expect(box.find('[data-no-thermals]').exists()).toBe(true)
  expect(box.find('[data-weather-problem]').text()).toContain('cannot be reached')
})

it('shows the thermals of a place with base, blue thermals and hints', async () => {
  const { load, at } = useForecast()
  await load()
  at.value = iso(1)
  const panel = await mountSuspended(WeatherPanel, { props: { place: { lon: 9, lat: 50, name: null } } })
  await flushPromises()
  const place = panel.find('[data-thermal-place]')
  expect(place.find('[data-thermal-fact="climb"]').text()).toContain('1.5 m/s')
  expect(place.find('[data-thermal-fact="ceiling"]').text()).toContain('1,700 m MSL')
  expect(place.find('[data-thermal-fact="ceiling"]').text()).toContain('1,500 m AGL')
  expect(place.find('[data-thermal-fact="condensation"]').text()).toContain('1,650 m MSL')
  expect(place.find('[data-thermal-hint]').text()).toContain('Spreading clouds')

  at.value = iso(2)
  await nextTick()
  expect(place.find('[data-thermal-fact="cloudBase"]').text()).toContain('Blue thermals')
  expect(place.find('[data-thermal-hint]').exists()).toBe(false)
  at.value = iso(50)
  await nextTick()
  expect(place.find('[data-thermal-fact="climb"]').text()).toContain('no usable climb')
  expect(place.find('[data-thermal-fact="cloudBase"]').text()).toContain('500 m AGL, not of usable thermals')
  expect(place.findAll('[data-thermal-course] tbody tr')).toHaveLength(1)
  at.value = iso(4)
  await nextTick()
  expect(place.find('[data-no-thermal-hour]').exists()).toBe(true)
})

it('reports the first thermal map that was shown, not one that failed', async () => {
  localStorage.setItem('flightPreparation.mapConsent', JSON.stringify(['maps.example.org', 'relief.example.org']))
  localStorage.setItem('flightPreparation.forecast', JSON.stringify({ thermal: 'CLIMB' }))
  const MapStub = defineComponent({ name: 'FlightPrepMap', props: ['thermal'], emits: ['thermal'], setup: () => () => h('div') })
  const page = await mountSuspended(Index, { global: { stubs: { FlightPrepMap: MapStub, ConfirmationDialog: true } } })
  await flushPromises()
  const load = page.find('[data-load-map]')
  if (load.exists()) await load.trigger('click')
  useForecast().at.value = iso(1)
  await nextTick()
  const map = page.findComponent(MapStub)
  expect(map.props('thermal')).toEqual({ layer: 'CLIMB', at: iso(1), model: 'ICON_D2', run: D2.run, maxZoom: 7 })
  const reports = () => calls().filter(call => call.url === '/achievements/thermal-forecast')
  map.vm.$emit('thermal', false)
  await flushPromises()
  expect(reports()).toHaveLength(0)
  expect(page.find('[data-thermal-map-failed]').exists()).toBe(true)
  map.vm.$emit('thermal', true)
  map.vm.$emit('thermal', true)
  await flushPromises()
  expect(reports()).toHaveLength(1)
  expect(page.find('[data-thermal-map-failed]').exists()).toBe(false)
})
