<template>
  <div class="relative isolate print:[&_.maplibregl-ctrl-attrib-button]:hidden" data-flight-map>
    <div ref="container" class="size-full" role="region" :aria-label="$t('flightPrep.map.label')" />
    <div class="pointer-events-none absolute inset-x-2 top-2 z-10 flex flex-col items-start gap-2 pr-12">
      <UAlert v-if="broken" color="error" variant="subtle" icon="i-lucide-map-pin-off" :description="$t('flightPrep.map.unsupported')" data-map-unsupported />
      <UAlert v-if="noBaseMap" color="warning" variant="subtle" icon="i-lucide-map-pin-off" :description="$t('flightPrep.map.noBaseMap')" data-map-no-base />
      <UBadge v-if="hint" color="neutral" variant="solid" size="lg" class="whitespace-normal" :label="hint" role="status" data-map-hint />
    </div>
    <slot />
  </div>
</template>

<script lang="ts" setup>
import type { GeoJSONSource, Map as MapLibreMap, Marker, StyleSpecification } from 'maplibre-gl'
// bundled as .js: not every web server delivers .mjs as script
import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'
import 'maplibre-gl/dist/maplibre-gl.css'
import { AIRSPACE_GROUPS } from '~/types/flight-preparation'
import type { Airspace, FeatureCollection, MapInfo, MapLayers, MapSelection, ModelChoice, Place, PlacedAirfield, ReportingPoint, RoutePoint, ThermalLayer, WeatherModel, WindMap } from '~/types/flight-preparation'

/**
 * The map with airspaces, airfields and reporting points. Only render it once the member agreed to load the maps
 * (useMapConsent): the browser asks their providers directly. What lies on it comes from the own server. `still`: the whole
 * route as a picture for the briefing.
 */
const props = defineProps<{ info: MapInfo, layers: MapLayers, route: RoutePoint[], planning: boolean, wind: WindView | null, thermal?: ThermalView | null, still?: boolean }>()
const emit = defineEmits<{ select: [selection: MapSelection], add: [point: PlacedPoint], move: [index: number, point: PlacedPoint], wind: [map: WindMap | null, failed: boolean], thermal: [shown: boolean] }>()

/** The wind to draw: valid time, model and which of the heights of the timeline. */
type WindView = { at: string, model: ModelChoice, height: number }

/** The thermal map to draw: the hour with its model and run, as the timeline names them. */
type ThermalView = { layer: ThermalLayer, at: string, model: WeatherModel, run: string, maxZoom: number }

type PlacedPoint = RoutePoint & { lon: number, lat: number }

const { t, locale } = useI18n()

/** Below these zooms there would be too much in the window. */
const MIN_ZOOM = { airspaces: 6, airfields: 7, 'reporting-points': 9 } as const
type LayerName = keyof typeof MIN_ZOOM
const LAYER_NAMES = Object.keys(MIN_ZOOM) as LayerName[]
const OPENAIP = '<a href="https://www.openaip.net" target="_blank" rel="noopener">openAIP</a> (CC BY-NC 4.0)'

const container = ref<HTMLElement>()
const broken = ref(false)
const noBaseMap = ref(false)
const failed = ref(false)
const zoomedOut = ref(false)
const truncated = ref(false)
const hint = computed(() => failed.value ? t('flightPrep.map.loadError') : zoomedOut.value ? t('flightPrep.map.zoomIn') : truncated.value ? t('flightPrep.map.truncated') : null)

let map: MapLibreMap | undefined
let gone = false
// by id, MapLibre turns nested properties into texts
const known = { airspaces: new Map<string, Airspace>(), airfields: new Map<string, PlacedAirfield>(), 'reporting-points': new Map<string, ReportingPoint>() }

/** MapLibre does not know the colour space of the Tailwind colours, so the browser translates them. */
const color = (name: string) => {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 1
  const context = canvas.getContext('2d', { willReadFrequently: true })
  if (!context) return 'gray'
  context.fillStyle = getComputedStyle(document.documentElement).getPropertyValue(name).trim() || 'gray'
  context.fillRect(0, 0, 1, 1)
  const [red, green, blue] = context.getImageData(0, 0, 1, 1).data
  return `rgb(${red}, ${green}, ${blue})`
}

const EMPTY = { type: 'FeatureCollection' as const, features: [] }
const blankStyle = (): StyleSpecification => ({ version: 8, sources: {}, layers: [{ id: 'background', type: 'background', paint: { 'background-color': color('--color-stone-100') } }] })

/** The style of the base map; without it the airspaces are drawn on an empty map. */
const baseStyle = async (): Promise<StyleSpecification> => {
  if (!props.info.baseMap) return blankStyle()
  try {
    const response = await fetch(props.info.baseMap, { signal: AbortSignal.timeout(15_000), referrerPolicy: 'no-referrer', credentials: 'omit' })
    const style = await response.json()
    if (!response.ok || style?.version !== 8 || !Array.isArray(style.layers)) throw new Error('No style')
    return style
  } catch {
    noBaseMap.value = true
    return blankStyle()
  }
}

/** The fonts are the ones of the base map, others would not be found; without any there are no names on the map. */
const fontOf = (style: StyleSpecification) => {
  if (!style.glyphs) return null
  const fonts = style.layers.map(layer => layer.type === 'symbol' ? layer.layout?.['text-font'] : undefined)
    .filter((font): font is string[] => Array.isArray(font) && font.every(name => typeof name === 'string') && font[0] !== 'literal')
  return fonts.find(font => font.some(name => /regular/i.test(name))) ?? fonts[0] ?? null
}

const addLayers = (target: MapLibreMap, style: StyleSpecification) => {
  if (props.info.terrain) {
    target.addSource('terrain', { type: 'raster-dem', url: props.info.terrain, encoding: 'terrarium', tileSize: 512 })
    target.addLayer({ id: 'relief', type: 'hillshade', source: 'terrain', paint: { 'hillshade-exaggeration': 0.35 }, layout: { visibility: props.layers.relief ? 'visible' : 'none' } },
      style.layers.find(layer => layer.type === 'symbol')?.id)
  }
  target.addSource('airspaces', { type: 'geojson', data: EMPTY, attribution: OPENAIP })
  target.addSource('airfields', { type: 'geojson', data: EMPTY })
  target.addSource('reporting-points', { type: 'geojson', data: EMPTY })
  const groupColor = ['match', ['get', 'group'], ...AIRSPACE_GROUPS.flatMap(group => [group, color(AIRSPACE_COLORS[group])]), 'gray'] as any
  target.addLayer({ id: 'airspaces', type: 'fill', source: 'airspaces', paint: { 'fill-color': groupColor, 'fill-opacity': ['match', ['get', 'group'], ['CLASS_E', 'INFORMATION'], 0.02, 0.1] as any } })
  target.addLayer({ id: 'airspace-lines', type: 'line', source: 'airspaces', paint: { 'line-color': groupColor, 'line-width': ['interpolate', ['linear'], ['zoom'], 6, 1, 10, 2] } })
  const white = color('--color-white')
  const text = color('--color-stone-800')
  target.addLayer({ id: 'reporting-points', type: 'circle', source: 'reporting-points', paint: {
    'circle-radius': 5, 'circle-stroke-width': 2, 'circle-stroke-color': color('--color-fuchsia-700'),
    // mandatory ones are filled
    'circle-color': ['case', ['get', 'compulsory'], color('--color-fuchsia-700'), white]
  } })
  target.addLayer({ id: 'airfields', type: 'circle', source: 'airfields', paint: {
    'circle-radius': ['interpolate', ['linear'], ['zoom'], 7, 4, 11, 8], 'circle-stroke-width': 2, 'circle-stroke-color': white,
    'circle-color': ['match', ['get', 'type'], 'GLIDER_SITE', color('--color-green-700'), color('--color-stone-700')]
  } })
  const font = fontOf(style)
  if (!font) return
  const halo = { 'text-color': text, 'text-halo-color': white, 'text-halo-width': 1.5 }
  target.addLayer({ id: 'airspace-names', type: 'symbol', source: 'airspaces', minzoom: 8, paint: { ...halo, 'text-color': groupColor },
    layout: { 'symbol-placement': 'line', 'symbol-spacing': 350, 'text-font': font, 'text-size': 11, 'text-field': ['get', 'label'] } })
  target.addLayer({ id: 'airfield-names', type: 'symbol', source: 'airfields', minzoom: 8, paint: halo,
    layout: { 'text-font': font, 'text-size': 12, 'text-field': ['get', 'name'], 'text-anchor': 'top', 'text-offset': [0, 0.8], 'text-optional': true } })
  target.addLayer({ id: 'reporting-point-names', type: 'symbol', source: 'reporting-points', minzoom: 10, paint: halo,
    layout: { 'text-font': font, 'text-size': 11, 'text-field': ['get', 'name'], 'text-anchor': 'top', 'text-offset': [0, 0.7] } })
}

const DWD = '<a href="https://open-meteo.com/" target="_blank" rel="noopener">Open-Meteo</a> (CC BY 4.0) / DWD'
const addWind = (target: MapLibreMap) => {
  target.addSource('wind', { type: 'geojson', data: EMPTY, attribution: DWD })
  target.addLayer({ id: 'wind', type: 'symbol', source: 'wind', layout: {
    'icon-image': ['get', 'icon'], 'icon-rotate': ['get', 'from'], 'icon-rotation-alignment': 'map', 'icon-allow-overlap': true, 'icon-ignore-placement': true
  } })
}
let windMap: WindMap | null = null
const drawWind = () => {
  if (!map?.getSource('wind')) return
  const signs = props.wind && windMap ? windMap.points.flatMap(({ lon, lat, winds }) => {
    const wind = winds[props.wind!.height]
    return wind ? [{ lon, lat, from: wind.from, speed: wind.speed, icon: barbName(wind.speed) }] : []
  }) : []
  for (const { icon, speed } of signs) {
    const image = map.hasImage(icon) ? null : drawBarb(speed, color('--color-stone-900'), color('--color-white'))
    if (image) map.addImage(icon, image, { pixelRatio: 2 })
  }
  map.getSource<GeoJSONSource>('wind')?.setData({ type: 'FeatureCollection',
    features: signs.map(({ lon, lat, from, icon }) => ({ type: 'Feature', geometry: { type: 'Point', coordinates: [lon, lat] }, properties: { from, icon } })) })
}
let windTimer: ReturnType<typeof setTimeout> | undefined
let windRequest = 0
/** After a moment: the slider passes many hours on its way. */
const loadWind = () => {
  clearTimeout(windTimer)
  const number = ++windRequest
  if (!props.wind) {
    windMap = null
    return drawWind()
  }
  windTimer = setTimeout(async () => {
    if (!map || !props.wind) return
    const { at, model } = props.wind
    const bounds = map.getBounds()
    const bbox = [Math.max(bounds.getWest(), -180), Math.max(bounds.getSouth(), -90), Math.min(bounds.getEast(), 180), Math.min(bounds.getNorth(), 90)]
    if (bbox[0]! > bbox[2]!) return
    const { data, error } = await useAPI<WindMap>('/flight-preparation/forecast/wind', { method: 'GET', query: { bbox: bbox.map(value => value.toFixed(4)).join(','), at, model } })
    if (gone || number !== windRequest) return
    // never the wind of another hour beside the new time
    windMap = data.value ?? null
    drawWind()
    emit('wind', windMap, !!error.value || !windMap)
  }, 250)
}

// the thermal maps are pictures of the own server, which wants to know who asks
const tileAddress = new URL('flight-preparation/thermals/tile', new URL(useRuntimeConfig().public.API_URL as string, window.location.href)).href
const { session } = storeToRefs(useUserStore())
/** The area of the maps, nothing is asked for outside of it. */
const THERMAL_BOUNDS: Box = [-3.95, 43.17, 20.35, 58.1]
let thermalTimer: ReturnType<typeof setTimeout> | undefined
let thermalBroken = false
/** After a moment, as for the wind; meanwhile there is no map, never the one of another hour. */
const showThermal = () => {
  clearTimeout(thermalTimer)
  if (map?.getLayer('thermals')) map.removeLayer('thermals')
  if (map?.getSource('thermals')) map.removeSource('thermals')
  if (!props.thermal) return
  thermalTimer = setTimeout(() => {
    if (!map?.getSource('airspaces') || !props.thermal) return
    const { layer, at, model, run, maxZoom } = props.thermal
    thermalBroken = false
    map.addSource('thermals', { type: 'raster', tiles: [`${tileAddress}?${new URLSearchParams({ layer, model, run, at })}&z={z}&x={x}&y={y}`], tileSize: 512, maxzoom: maxZoom, bounds: THERMAL_BOUNDS,
      attribution: '<a href="https://www.dwd.de/" target="_blank" rel="noopener">DWD</a> (CC BY 4.0)' })
    map.addLayer({ id: 'thermals', type: 'raster', source: 'thermals', paint: { 'raster-opacity': 0.65, 'raster-fade-duration': 0 } }, belowNames ?? 'airspaces')
  }, 250)
}
/** The names of the base map stay above the colours. */
let belowNames: string | undefined

/** The route lies above everything else; its places are elements of the page, so they can be dragged. */
const addRoute = (target: MapLibreMap) => {
  target.addSource('route', { type: 'geojson', data: EMPTY })
  target.addLayer({ id: 'route-edge', type: 'line', source: 'route', layout: { 'line-cap': 'round', 'line-join': 'round' }, paint: { 'line-color': color('--color-white'), 'line-width': 7 } })
  target.addLayer({ id: 'route', type: 'line', source: 'route', layout: { 'line-cap': 'round', 'line-join': 'round' }, paint: { 'line-color': color('--color-stone-900'), 'line-width': 3 } })
}
let createMarker: ((element: HTMLElement) => Marker) | undefined
let markers: Marker[] = []
let dragged: { index: number, lon: number, lat: number } | null = null
const drawLine = () => {
  const places = props.route.map((point, index) => dragged?.index === index ? { ...point, ...dragged } : point)
  const lines = places.slice(1).flatMap((to, index) => hasPosition(places[index]!) && hasPosition(to) ? [pathBetween(places[index], to)] : [])
  map?.getSource<GeoJSONSource>('route')?.setData({ type: 'Feature', properties: {}, geometry: { type: 'MultiLineString', coordinates: lines } })
}
const drawRoute = () => {
  if (!map || !createMarker) return
  markers.forEach(marker => marker.remove())
  markers = props.route.flatMap((point, index) => {
    if (!hasPosition(point)) return []
    const element = document.createElement('div')
    element.className = `flex h-7 min-w-7 px-1 items-center justify-center rounded-full border-2 border-white bg-primary print:[print-color-adjust:exact] text-xs font-semibold text-inverted shadow ${props.planning ? 'cursor-grab' : 'pointer-events-none'}`
    // back at the start: the later marker lies on the earlier one and names both
    element.textContent = props.route.slice(0, index + 1).flatMap((other, number) => other.lon === point.lon && other.lat === point.lat ? [number + 1] : []).join('·')
    element.dataset.routePoint = String(index)
    const marker = createMarker!(element).setLngLat([point.lon, point.lat]).setDraggable(props.planning).addTo(map!)
    const position = () => {
      const { lng, lat } = marker.getLngLat()
      return { lon: Number(lng.toFixed(6)), lat: Number(lat.toFixed(6)) }
    }
    marker.on('drag', () => {
      dragged = { index, ...position() }
      drawLine()
    })
    marker.on('dragend', () => {
      dragged = null
      emit('move', index, { ...point, ...position(), elevation: null })
    })
    return [marker]
  })
  drawLine()
}

const label = ({ airspaceClass, name, lower, upper }: Airspace) =>
  `${airspaceClass.length === 1 ? `${airspaceClass} · ` : ''}${name} · ${formatLimit(lower)} – ${formatLimit(upper)}`

const wanted = (name: LayerName) => props.info.aviation.enabled
  && (name === 'airspaces' ? props.layers.groups.length > 0 : name === 'airfields' ? props.layers.airfields : props.layers.reportingPoints)

type Box = [west: number, south: number, east: number, north: number]
/** What is loaded: more than the window, so a small move needs no request. */
const loaded = new Map<LayerName, { box: Box, truncated: boolean }>()
const requests = new Map<LayerName, number>()

const load = async (name: LayerName, box: Box) => {
  const number = (requests.get(name) ?? 0) + 1
  requests.set(name, number)
  const query: Record<string, string | number> = { bbox: box.map(value => value.toFixed(4)).join(',') }
  if (name === 'airspaces') {
    query.groups = props.layers.groups.join(',')
    if (props.layers.below) query.below = props.layers.below
  }
  const { data, error } = await useAPI<FeatureCollection<any>>(`/flight-preparation/${name}`, { method: 'GET', query })
  // moved on or closed meanwhile
  if (gone || requests.get(name) !== number) return
  if (error.value || !data.value) {
    failed.value = true
    return
  }
  loaded.set(name, { box, truncated: data.value.truncated })
  show(name, data.value)
}

const show = (name: LayerName, { features }: Pick<FeatureCollection<any>, 'features'>) => {
  known[name].clear()
  features.forEach(({ properties, geometry }) => {
    const [lon, lat] = geometry.type === 'Point' ? geometry.coordinates : []
    known[name].set(properties.id, { ...properties, lon, lat })
  })
  map?.getSource<GeoJSONSource>(name)?.setData({ type: 'FeatureCollection',
    features: name === 'airspaces' ? features.map(feature => ({ ...feature, properties: { ...feature.properties, label: label(feature.properties) } })) : features } as any)
}

/** Loads what the window shows and is not there yet; `anew`: whatever is there. */
const refresh = async (anew: readonly LayerName[] = []) => {
  if (!map) return
  const zoom = map.getZoom()
  const bounds = map.getBounds()
  const [west, south, east, north] = [bounds.getWest(), bounds.getSouth(), bounds.getEast(), bounds.getNorth()]
  const [width, height] = [(east - west) / 2, (north - south) / 2]
  const wide: Box = [Math.max(west - width, -180), Math.max(south - height, -90), Math.min(east + width, 180), Math.min(north + height, 90)]
  zoomedOut.value = wanted('airspaces') && zoom < MIN_ZOOM.airspaces
  failed.value = false
  await Promise.all(LAYER_NAMES.map(name => {
    if (!wanted(name) || zoom < MIN_ZOOM[name]) {
      // an answer still on its way counts no more
      requests.set(name, (requests.get(name) ?? 0) + 1)
      loaded.delete(name)
      return show(name, EMPTY)
    }
    const box = loaded.get(name)
    const inside = box && !box.truncated && box.box[0] <= west && box.box[1] <= south && box.box[2] >= east && box.box[3] >= north
    return inside && !anew.includes(name) ? undefined : load(name, wide[0] < wide[2] ? wide : [-180, wide[1], 180, wide[3]])
  }))
  truncated.value = [...loaded.values()].some(layer => layer.truncated)
}

/** A new place of the route; close to an airfield or a reporting point it is that one. */
const addAt = (target: MapLibreMap, { x, y }: { x: number, y: number }) => {
  const reach = window.matchMedia('(pointer: coarse)').matches ? 16 : 8
  const [near] = target.queryRenderedFeatures([[x - reach, y - reach], [x + reach, y + reach]], { layers: ['airfields', 'reporting-points'] })
  if (near?.geometry.type === 'Point') {
    const [lon, lat] = near.geometry.coordinates as [number, number]
    return emit('add', { name: String(near.properties.name).slice(0, 100), lon, lat, elevation: known.airfields.get(near.properties.id)?.elevationMetres ?? null })
  }
  const { lng, lat } = target.unproject([x, y]).wrap()
  emit('add', { name: '', lon: Number(lng.toFixed(6)), lat: Number(lat.toFixed(6)), elevation: null })
}

const selectAt = (target: MapLibreMap, { x, y }: { x: number, y: number }) => {
  const ids = (layer: LayerName, reach: number) => [...new Set(target.queryRenderedFeatures(reach ? [[x - reach, y - reach], [x + reach, y + reach]] : [x, y], { layers: [layer] })
    .map(feature => feature.properties.id as string))]
  const of = <T>(layer: LayerName, items: Map<string, T>, reach: number) => ids(layer, reach).map(id => items.get(id)).filter(item => item !== undefined)
  // fingers are less exact than a mouse
  const reach = window.matchMedia('(pointer: coarse)').matches ? 16 : 6
  const { lng, lat } = target.unproject([x, y]).wrap()
  emit('select', {
    lon: Number(lng.toFixed(4)), lat: Number(lat.toFixed(4)),
    airspaces: of('airspaces', known.airspaces, 0).sort((a, b) => compareLimits(a.lower, b.lower) || compareLimits(a.upper, b.upper)),
    airfields: of('airfields', known.airfields, reach),
    reportingPoints: of('reporting-points', known['reporting-points'], reach)
  })
}

/** Shows the whole route. */
const showRoute = (animate: boolean) => {
  const places = props.route.filter(hasPosition)
  if (!map || !places.length) return
  const [lons, lats] = [places.map(point => point.lon), places.map(point => point.lat)]
  map.fitBounds([Math.min(...lons), Math.min(...lats), Math.max(...lons), Math.max(...lats)], { padding: 60, maxZoom: 11, animate })
}

/** Not every browser prints what WebGL has drawn, but all of them print a picture. It lies below the numbers of the route. */
let picture: HTMLImageElement | undefined
const toPicture = (target: MapLibreMap) => {
  if (!picture) {
    picture = document.createElement('img')
    picture.alt = t('flightPrep.map.label')
    picture.className = 'absolute inset-0 size-full max-w-none'
    picture.dataset.mapPicture = ''
    target.getCanvas().after(picture)
  }
  picture.src = target.getCanvas().toDataURL('image/png')
}

onMounted(async () => {
  const [{ Map: Library, Marker: Point, NavigationControl, ScaleControl, setWorkerUrl }, style] = await Promise.all([import('maplibre-gl'), baseStyle()])
  if (gone || !container.value) return
  setWorkerUrl(workerUrl)
  try {
    map = new Library({
      container: container.value, style, ...storedPosition(), minZoom: 4, maxZoom: 16, dragRotate: false, interactive: !props.still,
      ...(props.still ? { pixelRatio: 2, canvasContextAttributes: { preserveDrawingBuffer: true } } : {}), pitchWithRotate: false, touchPitch: false,
      attributionControl: { compact: false },
      transformRequest: url => url.startsWith(tileAddress) ? { url, headers: { Authorization: `Bearer ${session.value?.token}` } } : undefined,
      locale: { 'NavigationControl.ZoomIn': t('flightPrep.map.zoomInButton'), 'NavigationControl.ZoomOut': t('flightPrep.map.zoomOutButton'), 'Map.Title': t('flightPrep.map.label') }
    })
  } catch {
    // no WebGL
    broken.value = true
    return
  }
  const target = map
  target.touchZoomRotate.disableRotation()
  target.keyboard.disableRotation()
  if (!props.still) target.addControl(new NavigationControl({ showCompass: false }), 'top-right')
  target.addControl(new ScaleControl({ unit: 'metric' }), 'bottom-left')
  target.on('load', () => {
    belowNames = style.layers.find(layer => layer.type === 'symbol')?.id
    addLayers(target, style)
    addWind(target)
    addRoute(target)
    createMarker = element => new Point({ element })
    drawRoute()
    refresh()
    loadWind()
    showThermal()
    if (props.still) {
      showRoute(false)
      target.on('idle', () => toPicture(target))
    }
  })
  target.on('error', (event) => {
    if ((event as { sourceId?: string }).sourceId !== 'thermals') return
    thermalBroken = true
    emit('thermal', false)
  })
  target.on('sourcedata', (event) => {
    if (event.sourceId === 'thermals' && event.isSourceLoaded && event.tile && !thermalBroken) emit('thermal', true)
  })
  target.on('moveend', () => {
    const { lng, lat } = target.getCenter()
    if (!props.still) storePosition({ center: [lng, lat], zoom: target.getZoom() })
    if (!target.getSource('airspaces')) return
    refresh()
    if (props.wind) loadWind()
  })
  target.on('click', event => { if (target.getLayer('airspaces')) (props.planning ? addAt : selectAt)(target, event.point) })
})

watch(() => [props.layers.groups.join(), props.layers.below], () => refresh(['airspaces']))
watch(() => [props.layers.airfields, props.layers.reportingPoints], () => refresh())
watch(() => props.layers.relief, relief => { if (map?.getLayer('relief')) map.setLayoutProperty('relief', 'visibility', relief ? 'visible' : 'none') })
watch(() => [props.planning, props.route], drawRoute, { deep: true })
watch(() => [props.wind?.at, props.wind?.model], () => {
  windMap = null
  drawWind()
  loadWind()
})
watch(() => props.wind?.height, drawWind)
watch(() => props.thermal && Object.values(props.thermal).join(), showThermal)
// the names on the map hold no texts of the application, only the labels of the buttons do; they follow with the next visit
watch(locale, () => container.value?.querySelector('canvas')?.setAttribute('aria-label', t('flightPrep.map.label')))

onBeforeUnmount(() => {
  gone = true
  clearTimeout(windTimer)
  clearTimeout(thermalTimer)
  map?.remove()
})

defineExpose({
  /** Moves to a place found by the search. */
  goTo: ({ lon, lat }: Place) => map?.flyTo({ center: [lon, lat], zoom: Math.max(map.getZoom(), 11) }),
  showRoute: () => showRoute(true)
})
</script>
