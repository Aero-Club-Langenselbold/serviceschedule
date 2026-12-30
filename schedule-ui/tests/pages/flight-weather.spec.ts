import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Calculation from '~/pages/flight-preparation/calculation.vue'
import Print from '~/pages/flight-preparation/print.vue'
import ForecastBar from '~/components/flight-prep/forecast-bar.vue'
import WeatherPanel from '~/components/flight-prep/weather-panel.vue'
import Selection from '~/components/flight-prep/selection.vue'

const HOUR = 3_600_000
const now = Math.floor(Date.now() / HOUR) * HOUR
const iso = (hours: number) => new Date(now + hours * HOUR).toISOString().replace('.000Z', 'Z')
const D2 = { model: 'ICON_D2', run: iso(-3), outdated: false }
const EU = { model: 'ICON_EU', run: iso(-15), outdated: true }
const steps = Array.from({ length: 60 }, (_, index) => ({ at: iso(index), model: index < 45 ? 'ICON_D2' : 'ICON_EU' }))
const timeline = { problem: null, runs: [D2, EU], steps, heights: [0, 1000, 1500, 2000, 3000] }
const hour = (at: string) => ({ at, model: 'ICON_D2', temperature: 16, dewPoint: 8, cloudBase: 1000, wind: { from: 240, speed: 8.2 }, gusts: 15, clouds: 40, lowClouds: 30, midClouds: 10, highClouds: 0, precipitation: 0, cape: 0,
  winds: [], profile: [{ height: 500, temperature: 12, dewPoint: 6, wind: { from: 250, speed: 14 } }, { height: 1500, temperature: 3, dewPoint: null, wind: null }] })
const airports = { problem: null, loadedAt: iso(0), airports: [
  { icao: 'EDYA', name: 'Old', distanceKm: 10, metar: { report: 'METAR EDYA', observedAt: iso(-3), qnh: 999, outdated: true }, taf: null },
  { icao: 'EDYY', name: 'Musterstadt', distanceKm: 34, metar: { report: 'METAR EDYY 24008KT Q1018', observedAt: iso(0), qnh: 1018, outdated: false }, taf: { report: 'TAF EDYY', validFrom: iso(0), validUntil: iso(20) } }] }

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const asked = (name: string) => calls().filter(call => call.url === `/flight-preparation/${name}`)
const weather = (changes: any = {}) => { (globalThis as any).__flightPrep = { weather: {
  timeline, airports,
  point: { problem: null, lon: 9, lat: 50, elevation: 240, runs: [D2], hours: steps.map(step => hour(step.at)) },
  route: ({ legs }: any) => ({ problem: null, runs: [D2], legs: legs.map(({ altitude, at }: any) => altitude === null
    ? { wind: null, reason: 'NO_ALTITUDE', model: null, at: null } : { wind: { from: 270, speed: altitude / 100 }, reason: null, model: 'ICON_D2', at: new Date(Math.floor(Date.parse(at) / HOUR) * HOUR).toISOString() }) }),
  ...changes
} } }

const STATE = ['flightPreparationRoute', 'flightForecastTimeline', 'flightForecastFailed', 'flightForecastAt', 'flightForecastView']
beforeEach(async () => {
  localStorage.clear()
  calls().length = 0
  weather()
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(async () => {
  vi.useRealTimers()
  delete (globalThis as any).__flightPrep
  clearNuxtState(STATE)
  await nextTick()
})
// hooks run in reverse order: first the page goes, then its state
enableAutoUnmount(afterEach)
const stubs = { global: { stubs: { ConfirmationDialog: true } } }

it('names hour, model and run of the forecast in local time and UTC', async () => {
  const { load, at, view } = useForecast()
  await load()
  const bar = await mountSuspended(ForecastBar, { props: { wind: null, windFailed: false } })
  expect(bar.find('[data-forecast-time]').text()).toMatch(/^Valid .* UTC\), ICON-D2$/)
  expect(bar.find('[data-run="ICON_D2"]').text()).toContain('ICON-D2, model run of')
  expect(bar.find('[data-run="ICON_EU"] [data-run-outdated]').exists()).toBe(true)
  expect(bar.text()).toContain('German Weather Service (DWD) through Open-Meteo (CC BY 4.0), converted')

  await bar.find('[data-later]').trigger('click')
  expect(at.value).toBe(iso(1))
  await bar.find('[data-earlier]').trigger('click')
  expect(bar.find('[data-earlier]').attributes('disabled')).toBeDefined()
  // another day at the same time
  await bar.findAll('[data-forecast-day]')[1]!.trigger('click')
  expect(at.value).toBe(iso(24))
  expect(bar.findAll('[data-forecast-day]')[1]!.attributes('aria-pressed')).toBe('true')

  view.value.wind = true
  await bar.setProps({ wind: { problem: 'UNREACHABLE', at: iso(24), runs: [D2], points: [], incomplete: true } as any })
  expect(bar.find('[data-weather-problem]').text()).toContain('cannot be reached')
  expect(bar.find('[data-wind-incomplete]').exists()).toBe(true)
  expect(JSON.parse(localStorage.getItem('flightPreparation.forecast')!).wind).toBe(true)
})

it('stays near the chosen hour when another model reaches less far', async () => {
  const { load, at } = useForecast()
  await load()
  at.value = iso(50)
  weather({ timeline: { ...timeline, steps: steps.slice(0, 40) } })
  await load()
  expect(at.value).toBe(iso(39))
})

it('shows the weather of a place with base, profile, course of the day and reports', async () => {
  await useForecast().load()
  const panel = await mountSuspended(WeatherPanel, { props: { place: { lon: 9, lat: 50, name: 'Hinterwald' } } })
  await flushPromises()
  expect(panel.find('h2').text()).toContain('Weather at Hinterwald')
  expect(panel.find('[data-fact="cloudBase"]').text()).toContain('1,000 m AGL')
  expect(panel.find('[data-fact="groundWind"]').text()).toContain('240° / 8 kt')
  // the highest level first
  expect(panel.findAll('[data-profile-level]').map(row => row.text())).toEqual(['1,500 m3.0 °C––', '500 m12.0 °C6.0 °C250° / 14 kt'])
  expect(panel.find('[data-line="temperature"]').attributes('points')!.split(' ')).toHaveLength(2)
  expect(panel.find('[data-line="dewPoint"]').attributes('points')!.split(' ')).toHaveLength(1)
  expect(panel.findAll('[data-day-course] tbody tr').length).toBeGreaterThan(0)
  expect(panel.find('[data-run="ICON_D2"]').exists()).toBe(true)
  expect(panel.find('[data-airport="EDYY"]').text()).toMatch(/METAR EDYY 24008KT Q1018.*UTC\).*QNH 1018 hPa.*TAF EDYY/)
  expect(panel.find('[data-airport="EDYA"] [data-metar-outdated]').exists()).toBe(true)
  expect(panel.find('[data-reports-source]').text()).toContain('Aviation Weather Center (NOAA)')
})

it('says what is wrong when a source fails or is switched off', async () => {
  weather({ point: { problem: 'UNREACHABLE', lon: 9, lat: 50, elevation: null, runs: [], hours: [] }, airports: undefined })
  const panel = await mountSuspended(WeatherPanel, { props: { place: { lon: 9, lat: 50, name: null } } })
  await flushPromises()
  expect(panel.find('[data-weather-problem]').text()).toContain('cannot be reached')
  expect(panel.find('[data-reports-problem]').text()).toContain('switched off')
})

it('offers the weather where the map was touched, at an airfield for the airfield', async () => {
  const selection = { lon: 9.1, lat: 50.1, airspaces: [], airfields: [], reportingPoints: [] }
  const card = await mountSuspended(Selection, { props: { selection, weather: true } })
  await card.find('[data-show-weather]').trigger('click')
  expect(card.emitted('weather')![0]).toEqual([{ lon: 9.1, lat: 50.1, name: null }])
  await card.setProps({ weather: false })
  expect(card.find('[data-show-weather]').exists()).toBe(false)
})

const placed = (altitude: number | null = 1000) => {
  const plan = useRoutePlan()
  plan.setPoints([{ name: 'A', lon: 9, lat: 50, elevation: null }, { name: 'B', lon: 9, lat: 51, elevation: null }, { name: 'C', lon: 10, lat: 51, elevation: null }])
  plan.content.value.legs.forEach(leg => Object.assign(leg, { tas: 100, altitude }))
  return plan
}
const answered = async (page: any) => {
  await vi.waitFor(() => expect(page.findAll('[data-leg-forecast]')).toHaveLength(2), { timeout: 3000 })
}

it('fills wind and QNH from the forecast, and what is entered goes first', async () => {
  const plan = placed()
  const page = await mountSuspended(Calculation, stubs)
  await flushPromises()
  // nothing is asked before a departure is chosen
  expect(asked('forecast/route')).toHaveLength(0)
  plan.forecast.value.departure = iso(1)
  await answered(page)

  const legs = asked('forecast/route')[0]!.options.body.legs
  // 111 km at 100 km/h: the second leg is flown about an hour and a half later
  expect((Date.parse(legs[0].at) - Date.parse(iso(1))) / 60_000).toBeCloseTo(33, 0)
  expect((Date.parse(legs[1].at) - Date.parse(iso(1))) / 60_000).toBeCloseTo(88, -1)
  const [first] = page.findAll('[data-leg]')
  const field = (name: string) => first!.find(`[data-field="${name}"] input`)
  expect(field('windFrom').attributes('placeholder')).toBe('270')
  expect(field('windSpeed').attributes('placeholder')).toBe('10')
  expect((field('windSpeed').element as HTMLInputElement).value).toBe('')
  expect(field('qnh').attributes('placeholder')).toBe('1018')
  expect(first!.find('[data-leg-wind-source]').text()).toMatch(/Wind 270° \/ 10 kt: ICON-D2, model run of .* UTC\), valid .* UTC\)\./)
  expect(first!.find('[data-leg-qnh-source]').text()).toMatch(/QNH 1018 hPa: METAR EDYY, observed/)
  expect(first!.find('[data-result="groundSpeed"]').text()).not.toBe('–')
  // nothing of it is part of the route
  expect(plan.content.value.legs[0]).toMatchObject({ windFrom: null, windSpeed: null, qnh: null })

  await field('windSpeed').setValue('20')
  expect(field('windFrom').attributes('placeholder')).toBeUndefined()
  expect(first!.find('[data-leg-wind-replaced]').text()).toContain('270° / 10 kt')
  await field('windFrom').setValue('180')
  expect(plan.effective.value[0]).toMatchObject({ windFrom: 180, windSpeed: 20 })
  expect(plan.effective.value[1]).toMatchObject({ windFrom: 270, windSpeed: 10 })
})

it('forgets the wind of a leg that has changed until the new one is there', async () => {
  const plan = placed()
  const page = await mountSuspended(Calculation, stubs)
  plan.forecast.value.departure = iso(1)
  await answered(page)
  plan.content.value.legs[0]!.altitude = 2000
  expect(plan.effective.value[0]!.windSpeed).toBeNull()
  await vi.waitFor(() => expect(plan.effective.value[0]!.windSpeed).toBe(20), { timeout: 3000 })
  // no METAR for a flight tomorrow
  plan.forecast.value.departure = iso(26)
  await vi.waitFor(() => expect(plan.forecasts.value[0]?.wind).toBeTruthy(), { timeout: 3000 })
  expect(plan.effective.value[0]!.qnh).toBeNull()
})

it('keeps the answers without a connection and says why there is no wind', async () => {
  const plan = placed(null)
  const page = await mountSuspended(Calculation, stubs)
  plan.forecast.value.departure = iso(1)
  await answered(page)
  expect(page.find('[data-leg-no-wind]').text()).toContain('Without an altitude')
  ;(globalThis as any).__flightPrep.weatherStatus = 500
  plan.content.value.legs[0]!.altitude = 1000
  await vi.waitFor(() => expect(page.find('[data-route-forecast-failed]').exists()).toBe(true), { timeout: 3000 })
  expect(plan.effective.value[0]!.windSpeed).toBeNull()
})

it('prints the wind with its source and forgets a departure that is over', async () => {
  const plan = placed()
  const page = await mountSuspended(Calculation, stubs)
  plan.forecast.value.departure = iso(1)
  await answered(page)
  page.unmount()
  const print = await mountSuspended(Print)
  expect(print.find('[data-cell="wind-0"]').text()).toBe('270° / 10 kt')
  expect(print.find('[data-cell="qnh-0"]').text()).toBe('1018 hPa')
  expect(print.find('[data-print-sources]').text()).toContain('ICON-D2, model run of')
  expect(print.text()).not.toMatch(/flightPrep\./)
  print.unmount()

  const draft = JSON.parse(localStorage.getItem('flightPreparation.route')!)
  draft.forecast.departure = iso(-3)
  clearNuxtState('flightPreparationRoute')
  await nextTick()
  localStorage.setItem('flightPreparation.route', JSON.stringify(draft))
  expect(useRoutePlan().forecast.value).toEqual({ departure: null, model: 'AUTO', legs: [] })
  expect(useRoutePlan().effective.value[0]!.windSpeed).toBeNull()
})
