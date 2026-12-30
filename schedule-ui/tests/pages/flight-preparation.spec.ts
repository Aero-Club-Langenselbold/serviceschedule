import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Index from '~/pages/flight-preparation/index.vue'
import Privacy from '~/pages/flight-preparation/privacy.vue'
import FlightMap from '~/components/flight-prep/map.vue'
import Selection from '~/components/flight-prep/selection.vue'

// the map itself is drawn by WebGL, see e2e/flight-preparation.spec.ts; here is what the page tells it
const { maps, markers, FakeMap, FakeMarker } = vi.hoisted(() => {
  const maps: any[] = []
  const markers = new Set<any>()
  class FakeMarker {
    handlers: Record<string, () => void> = {}
    place: any
    draggable = false
    constructor(readonly options: any) {}
    setLngLat([lng, lat]: number[]) { this.place = { lng, lat }; return this }
    getLngLat() { return this.place }
    setDraggable(draggable: boolean) { this.draggable = draggable; return this }
    addTo() { markers.add(this); return this }
    on(name: string, handler: any) { this.handlers[name] = handler }
    remove() { markers.delete(this) }
  }
  class FakeMap {
    handlers: Record<string, (event?: any) => void> = {}
    sources: Record<string, any> = {}
    layers: any[] = []
    zoom = 9
    hits: Record<string, string[]> = {}
    touchZoomRotate = { disableRotation: () => {} }
    keyboard = { disableRotation: () => {} }
    constructor(readonly options: any) { maps.push(this) }
    on(name: string, handler: any) { this.handlers[name] = handler }
    addControl() {}
    addSource(name: string, source: any) { this.sources[name] = { ...source, setData: (data: any) => { this.sources[name].data = data } } }
    getSource(name: string) { return this.sources[name] }
    addLayer(layer: any) { this.layers.push(layer) }
    getLayer(id: string) { return this.layers.find(layer => layer.id === id) }
    setLayoutProperty(id: string, name: string, value: string) { this.getLayer(id).layout[name] = value }
    getZoom() { return this.zoom }
    getCenter() { return { lng: 9, lat: 50 } }
    getBounds() { return { getWest: () => 8.9, getSouth: () => 49.9, getEast: () => 9.1, getNorth: () => 50.1 } }
    queryRenderedFeatures(_: any, { layers }: any) { return (this.hits[layers[0]] ?? []).map(id => ({ properties: { id, name: 'Hinterwald' }, geometry: { type: 'Point', coordinates: [9.5, 50.5] } })) }
    unproject([lng, lat]: number[]) { return { wrap: () => ({ lng, lat }) } }
    images = new Set<string>()
    hasImage(name: string) { return this.images.has(name) }
    addImage(name: string) { this.images.add(name) }
    fitBounds = vi.fn()
    flyTo = vi.fn()
    remove = vi.fn()
  }
  return { maps, markers, FakeMap, FakeMarker }
})
vi.mock('maplibre-gl', () => ({ Map: FakeMap, Marker: FakeMarker, NavigationControl: class {}, ScaleControl: class {}, setWorkerUrl: () => {} }))

const airspace = (id: string, lower: number) => ({ type: 'Feature', id, geometry: { type: 'Polygon', coordinates: [] }, properties: {
  id, name: `Space ${id}`, country: 'DE', type: 'CTR', airspaceClass: 'D', group: 'CONTROLLED', lower: { value: lower, unit: 'FL', datum: 'STD' }, upper: { value: 100, unit: 'FL', datum: 'STD' },
  onDemand: false, onRequest: false, byNotam: false, frequency: null
} })
const place = { kind: 'AIRFIELD', id: 'f1', name: 'Hinterwald', detail: 'EDXX', country: 'DE', lon: 9.5, lat: 50.5 }
const map = (changes: any = {}, aviation: any = {}) => ({ baseMap: 'https://maps.example.org/style', terrain: 'https://relief.example.org/tiles.json', aipLink: 'https://ais.example.org/',
  ...changes, aviation: { enabled: true, loadedAt: '2026-12-01T03:20:00Z', outdated: false, ...aviation } })

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const asked = (name: string) => calls().filter(call => call.url === `/flight-preparation/${name}`).map(call => call.options.query)
const fetched = vi.fn()

beforeEach(async () => {
  localStorage.clear()
  maps.length = 0
  markers.clear()
  calls().length = 0
  ;(globalThis as any).__flightPrep = { features: { airspaces: [airspace('high', 65), airspace('low', 0)] }, places: [place] }
  fetched.mockReset().mockResolvedValue({ ok: true, status: 200, json: async () => ({ version: 8, sources: {}, glyphs: 'x', layers: [{ id: 'names', type: 'symbol', layout: { 'text-font': ['Noto Sans Regular'] } }] }) })
  vi.stubGlobal('fetch', fetched)
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(async () => {
  vi.unstubAllGlobals()
  delete (globalThis as any).__flightPrep
  clearNuxtState('flightPreparationRoute')
  await nextTick()
})
// hooks run in reverse order: first the page goes, then its state
enableAutoUnmount(afterEach)

const open = () => mountSuspended(Index, { route: '/flight-preparation', global: { stubs: { ConfirmationDialog: true } } })
const agreed = async () => {
  localStorage.setItem('flightPreparation.mapHosts', '["maps.example.org","relief.example.org"]')
  const page = await open()
  await vi.waitFor(() => expect(maps).toHaveLength(1))
  maps[0].handlers.load()
  await vi.waitFor(() => expect(maps[0].sources.airspaces.data.features).toHaveLength(2))
  return page
}

it('loads nothing from the providers before the member agreed', async () => {
  const page = await open()
  expect(page.find('[data-map-consent]').text()).toContain('maps.example.org')
  expect(page.find('[data-map-consent] a').attributes('href')).toBe('/flight-preparation/privacy')
  expect(page.find('[data-privacy-link]').attributes('href')).toBe('/flight-preparation/privacy')
  expect(fetched).not.toHaveBeenCalled()
  expect(maps).toHaveLength(0)

  await page.find('[data-load-map]').trigger('click')
  await vi.waitFor(() => expect(maps).toHaveLength(1))
  expect(fetched.mock.calls[0]![0]).toBe('https://maps.example.org/style')
  expect(page.find('[data-map-consent]').exists()).toBe(false)
})

it('shows where the data comes from, how old it is and that it is only an aid', async () => {
  const page = await open()
  expect(page.find('[data-disclaimer]').text()).toContain('replaces neither')
  expect(page.find('[data-aip-link]').attributes('href')).toBe('https://ais.example.org/')
  expect(page.find('[data-aviation-loaded]').text()).toContain('03:20 UTC')
  expect(page.find('[data-aviation-loaded] a').attributes('href')).toBe('https://www.openaip.net')
  expect(page.find('[data-aviation-warning]').exists()).toBe(false)
  expect(page.find('[data-flight-prep-settings]').exists()).toBe(false)
})

it.each([[{ outdated: true }, 'out of date'], [{ loadedAt: null }, 'No aviation data'], [{ enabled: false }, 'switched off']])('warns about the data: %o', async (aviation, text) => {
  ;(globalThis as any).__flightPrep.map = map({}, aviation)
  const page = await open()
  expect(page.find('[data-aviation-warning]').text()).toContain(text)
})

it('draws the relief below the names and loads the section with some room around it', async () => {
  await agreed()
  expect(maps[0].layers.map((layer: any) => layer.id)).toEqual(['relief', 'airspaces', 'airspace-lines', 'reporting-points', 'airfields', 'airspace-names', 'airfield-names', 'reporting-point-names', 'wind', 'route-edge', 'route'])
  expect(maps[0].sources.airspaces.attribution).toContain('https://www.openaip.net')
  expect(asked('airspaces')).toEqual([{ bbox: '8.8000,49.8000,9.2000,50.2000', groups: 'CONTROLLED,RESTRICTED,ZONE,GLIDING,OTHER' }])
  // still inside of what is there
  maps[0].handlers.moveend()
  await nextTick()
  expect(asked('airspaces')).toHaveLength(1)
  expect(maps[0].sources.airspaces.data.features[1].properties.label).toBe('D · Space low · FL 0 – FL 100')
})

it('loads anew for other layers and heights and hides what is switched off', async () => {
  const page = await agreed()
  await page.find('[data-layer="CLASS_E"]').trigger('click')
  await vi.waitFor(() => expect(asked('airspaces').at(-1).groups).toBe('CONTROLLED,RESTRICTED,ZONE,GLIDING,CLASS_E,OTHER'))
  await page.find('[data-layer="relief"]').trigger('click')
  await vi.waitFor(() => expect(maps[0].getLayer('relief').layout.visibility).toBe('none'))
  expect(JSON.parse(localStorage.getItem('flightPreparation.layers')!)).toMatchObject({ relief: false })
  page.findComponent(FlightMap).props('layers').below = 1500
  await vi.waitFor(() => expect(asked('airspaces').at(-1).below).toBe(1500))
})

it('asks to zoom in instead of loading whole countries', async () => {
  const page = await agreed()
  maps[0].zoom = 5
  maps[0].handlers.moveend()
  await vi.waitFor(() => expect(page.find('[data-map-hint]').text()).toBe('Zoom in to see airspaces.'))
  expect(maps[0].sources.airspaces.data.features).toEqual([])
})

it('says so when there is nothing at a point', async () => {
  const page = await agreed()
  maps[0].handlers.click({ point: { x: 1, y: 1 } })
  await vi.waitFor(() => expect(page.find('[data-nothing-here]').exists()).toBe(true))
  await page.find('[data-close-selection]').trigger('click')
  expect(page.find('[data-map-selection]').exists()).toBe(false)
})

it('tells when data could not be loaded', async () => {
  const page = await agreed()
  ;(globalThis as any).__flightPrep.layerStatus = 500
  await page.find('[data-layer="CLASS_E"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-map-hint]').text()).toContain('incomplete'))
})

it('lists every airspace at a point from the lowest one up', async () => {
  const page = await agreed()
  maps[0].hits = { airspaces: ['high', 'low', 'high'] }
  maps[0].handlers.click({ point: { x: 1, y: 1 } })
  await vi.waitFor(() => expect(page.findAll('[data-airspace]').map(item => item.attributes('data-airspace'))).toEqual(['low', 'high']))
  const high = page.find('[data-airspace="high"]')
  expect(high.text()).toContain('Class D')
  expect(high.find('[data-limit="lower"]').text()).toBe('FL 65 ≈ 1,980 m')
  expect(high.find('[data-limit="upper"]').text()).toBe('FL 100 ≈ 3,050 m')
})

it('goes to a place that was found', async () => {
  const page = await agreed()
  await page.find('[data-place-search] input').setValue('hinter')
  await vi.waitFor(() => expect(page.find('[data-place="f1"]').exists()).toBe(true))
  await page.find('[data-place="f1"]').trigger('click')
  expect(maps[0].flyTo).toHaveBeenCalledWith({ center: [9.5, 50.5], zoom: 11 })
})

it('shows airspaces without the base map when it cannot be reached', async () => {
  fetched.mockRejectedValue(new Error('offline'))
  const page = await agreed()
  expect(page.find('[data-map-no-base]').exists()).toBe(true)
  // no fonts, so no names; the signs of the wind need none
  expect(maps[0].layers.filter((layer: any) => layer.type === 'symbol').map((layer: any) => layer.id)).toEqual(['wind'])
})

it('shows what is known about an airfield', async () => {
  const selection = await mountSuspended(Selection, { props: { selection: { airspaces: [], reportingPoints: [{ id: 'p', name: 'WHISKEY', country: 'DE', compulsory: true, airfields: 'Musterstadt' }],
    airfields: [{ lon: 9.5, lat: 50.5, id: 'f1', name: 'Hinterwald', icao: 'EDXX', country: 'DE', type: 'GLIDER_SITE', elevationMetres: 120, frequency: '122.200', runways: [{ designators: '07/25', lengthMetres: 950, surface: 'GRASS' }], ppr: true, winchOnly: false }] } } })
  const text = selection.text()
  for (const part of ['Hinterwald (EDXX)', 'Gliding site', '120 m MSL (400 ft)', 'Runway 07/25: 950 m, grass', 'Prior permission', 'WHISKEY', 'Compulsory reporting point · Musterstadt']) expect(text).toContain(part)
  expect(text).not.toContain('Winch launch only')
})

it('names the providers on the privacy page and takes the consent back', async () => {
  localStorage.setItem('flightPreparation.mapHosts', '["maps.example.org","relief.example.org"]')
  const page = await mountSuspended(Privacy, { route: '/flight-preparation/privacy' })
  expect(page.findAll('[data-map-hosts] li').map(item => item.text())).toEqual(['maps.example.org', 'relief.example.org'])
  expect(page.findAll('[data-privacy]')).toHaveLength(5)
  await page.find('[data-withdraw]').trigger('click')
  expect(localStorage.getItem('flightPreparation.mapHosts')).toBeNull()
  expect(page.find('[data-withdraw]').exists()).toBe(false)
  expect(page.text()).toContain('agreed anew')
})

it('plans a route on the map', async () => {
  const page = await agreed()
  expect(page.find('[data-no-points]').exists()).toBe(true)
  // without planning a touch shows what is there
  maps[0].handlers.click({ point: { x: 9, y: 50 } })
  await nextTick()
  expect(page.find('[data-map-selection]').exists()).toBe(true)
  await page.find('[data-plan-route]').trigger('click')
  expect(page.find('[data-map-selection]').exists()).toBe(false)
  maps[0].handlers.click({ point: { x: 9, y: 50 } })
  maps[0].hits.airfields = ['f1']
  maps[0].handlers.click({ point: { x: 9.4, y: 50.4 } })
  await vi.waitFor(() => expect(page.findAll('[data-point]')).toHaveLength(2))

  // the second one is the airfield close by
  expect(page.findAll('[data-point] input').map(input => (input.element as HTMLInputElement).value)).toEqual(['', 'Hinterwald'])
  expect(page.find('[data-point="1"]').text()).toContain('50° 30.0′ N, 9° 30.0′ E')
  expect(page.find('[data-leg-line="0"]').text()).toMatch(/^course 033° · 66\.\d km · variation \+[45]\.\d°$/)
  expect(markers.size).toBe(2)
  expect(maps[0].sources.route.data.geometry.coordinates).toHaveLength(1)

  // dragged: the name stays, the route follows
  const marker = [...markers][1]
  expect(marker.draggable).toBe(true)
  marker.setLngLat([9, 51])
  marker.handlers.drag()
  expect(maps[0].sources.route.data.geometry.coordinates[0].at(-1)).toEqual([9, 51])
  marker.handlers.dragend()
  await vi.waitFor(() => expect(page.find('[data-leg-line="0"]').text()).toContain('course 000° · 111.2 km'))

  await page.find('[data-show-route]').trigger('click')
  expect(maps[0].fitBounds).toHaveBeenCalledWith([9, 50, 9, 51], expect.anything())
  await page.find('[data-plan-route]').trigger('click')
  expect([...markers].every(item => !item.draggable)).toBe(true)
  // nothing was sent but the positions for the check
  await vi.waitFor(() => expect(calls().filter(call => call.options.method === 'POST' && call.url.startsWith('/flight')).map(call => call.url)).toContain('/flight-preparation/airspace-check'))
  expect(calls().some(call => call.url === '/flight-preparation/routes')).toBe(false)
})

it('adds an airfield it shows to the route', async () => {
  const selection = await mountSuspended(Selection, { props: { selection: { airspaces: [], reportingPoints: [], airfields: [{ id: 'f1', lon: 9.5, lat: 50.5, name: 'Hinterwald', icao: null, country: 'DE', type: 'GLIDER_SITE', elevationMetres: 120, frequency: null, runways: [], ppr: false, winchOnly: false }] } } })
  await selection.find('[data-add-to-route]').trigger('click')
  expect(selection.emitted('airfield')![0]).toMatchObject([{ name: 'Hinterwald', lon: 9.5, lat: 50.5 }])
})
