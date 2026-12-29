import type { AirspaceGroup, MapInfo, MapLayers, VerticalLimit } from '~/types/flight-preparation'

const METRES_PER_FOOT = 0.3048

const metresOf = ({ value, unit }: VerticalLimit) => unit === 'M' ? value : value * (unit === 'FL' ? 100 : 1) * METRES_PER_FOOT

/** As it is published, always with what it refers to: "GND", "2500 ft MSL", "1000 ft AGL", "FL 100". */
export const formatLimit = ({ value, unit, datum }: VerticalLimit) =>
  datum === 'GND' && value === 0 ? 'GND' : unit === 'FL' ? `FL ${value}` : `${value} ${unit === 'M' ? 'm' : 'ft'} ${datum === 'GND' ? 'AGL' : datum}`

/** The same in metres, rounded to ten; null where it adds nothing. Flight levels depend on the pressure, so only roughly. */
export const limitInMetres = (limit: VerticalLimit, locale: string) =>
  limit.value === 0 || limit.unit === 'M' ? null : `≈ ${(Math.round(metresOf(limit) / 10) * 10).toLocaleString(locale)} m`

export const compareLimits = (a: VerticalLimit, b: VerticalLimit) => metresOf(a) - metresOf(b)

/** A time on this device and in UTC, e.g. "30.12.2026, 04:20 (03:20 UTC)"; with the day in UTC where it is another one. */
export const formatTimes = (instant: string, locale: string, timeZone?: string) => {
  const date = new Date(instant)
  const day = { day: '2-digit', month: '2-digit', year: 'numeric' } as const
  const time = { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' } as const
  const sameDay = date.toLocaleDateString(locale, { ...day, timeZone }) === date.toLocaleDateString(locale, { ...day, timeZone: 'UTC' })
  return `${date.toLocaleString(locale, { ...day, ...time, timeZone })} (${date.toLocaleString(locale, { ...(sameDay ? {} : day), ...time, timeZone: 'UTC' })} UTC)`
}

// a function, not a constant: Nuxt does not auto-import the second of two constants in consecutive lines
export function formatHeight(metres: number, locale: string) {
  return `${metres.toLocaleString(locale)} m MSL (${(Math.round(metres / METRES_PER_FOOT / 100) * 100).toLocaleString(locale)} ft)`
}

/** Heights to filter by, in metres above sea level; 0 = all. */
export const HEIGHTS = [0, 1000, 1500, 2000, 3000, 4500] as const

/** Colour of an airspace on the map and in the lists (Tailwind colours, they exist because of theme(static)). */
export const AIRSPACE_COLORS: Record<AirspaceGroup, string> = {
  CONTROLLED: '--color-blue-700',
  RESTRICTED: '--color-red-600',
  ZONE: '--color-violet-600',
  GLIDING: '--color-green-700',
  CLASS_E: '--color-sky-500',
  INFORMATION: '--color-stone-500',
  OTHER: '--color-amber-600'
}

// class E and the information regions lie nearly everywhere and would cover the others
const DEFAULT_LAYERS: MapLayers = { groups: ['CONTROLLED', 'RESTRICTED', 'ZONE', 'GLIDING', 'OTHER'], airfields: true, reportingPoints: true, relief: true, below: 0 }

const stored = <T>(key: string): T | null => {
  try {
    return JSON.parse(localStorage.getItem(key) ?? 'null')
  } catch {
    return null
  }
}

const LAYERS_KEY = 'flightPreparation.layers'
/** The layers chosen on this device. */
export function useMapLayers() {
  const layers = reactive<MapLayers>({ ...DEFAULT_LAYERS, ...stored<MapLayers>(LAYERS_KEY) })
  watch(layers, () => localStorage.setItem(LAYERS_KEY, JSON.stringify(layers)))
  return layers
}

export type MapPosition = { center: [number, number], zoom: number }
const POSITION_KEY = 'flightPreparation.position'
export function storePosition(position: MapPosition) {
  localStorage.setItem(POSITION_KEY, JSON.stringify(position))
}

export const storedPosition = (): MapPosition => stored<MapPosition>(POSITION_KEY) ?? { center: [10.2, 50.6], zoom: 7 }

const hostOf = (address: string) => {
  try {
    return new URL(address).host
  } catch {
    return address
  }
}

/** Whose servers the browser of the member asks for the map, they see the IP address. */
export const mapHosts = (info: Pick<MapInfo, 'baseMap' | 'terrain'>) =>
  [...new Set([info.baseMap, info.terrain].filter(address => address !== null).map(hostOf))]

const HOSTS_KEY = 'flightPreparation.mapHosts'
/**
 * Nothing is loaded from the providers of the maps before the member has read who they are and agreed; asked again as soon
 * as an administrator chooses others. Kept on the device.
 */
export function useMapConsent(info: Ref<MapInfo | null>) {
  const agreed = ref(stored<string[]>(HOSTS_KEY) ?? [])
  const hosts = computed(() => info.value ? mapHosts(info.value) : [])
  const given = computed(() => !!info.value && hosts.value.every(host => agreed.value.includes(host)))
  const agree = () => {
    agreed.value = hosts.value
    localStorage.setItem(HOSTS_KEY, JSON.stringify(agreed.value))
  }
  const withdraw = () => {
    agreed.value = []
    localStorage.removeItem(HOSTS_KEY)
  }
  return { hosts, given, agree, withdraw }
}
