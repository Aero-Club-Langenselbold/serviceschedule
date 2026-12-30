import type { Leg, LegForecast, ModelChoice, PrepAircraft, RouteAircraft, RouteContent, RouteDetail, RoutePoint } from '~/types/flight-preparation'

/** The route being planned. id null: not stored yet, or a copy of somebody else's. */
export type RoutePlan = { id: string | null, version: number | null, name: string, shared: boolean, content: RouteContent }

const DRAFT_KEY = 'flightPreparation.route'

const noAircraft = (): RouteAircraft => ({
  type: null, registration: null, glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null, waterBallast: null, deviations: []
})
const emptyPlan = (): RoutePlan => ({ id: null, version: null, name: '', shared: false, content: { points: [], legs: [], aircraft: noAircraft(), weather: null, remarks: null } })

/** What belongs to one leg only; the rest is usually the same on all of them. */
const OWN_OF_A_LEG = { course: null, distance: null, variation: null, deviation: null, notes: null } as const

/** When it is flown (null = not chosen, then no forecast is asked for), with which model, and what the forecast says about each leg. */
type RouteForecast = { departure: string | null, model: ModelChoice, legs: (LegForecast | null)[] }
const noForecast = (): RouteForecast => ({ departure: null, model: 'AUTO', legs: [] })
/** A departure further back is one of a former flight. */
const PAST_MS = 60 * 60 * 1000

type Draft = { plan: RoutePlan, saved: string, forecast: RouteForecast }

const fingerprint = ({ name, shared, content }: RoutePlan) => JSON.stringify([name, shared, content])

/** The draft on this device; the one of somebody else who used it before is not shown. */
const storedDraft = (username: string | undefined): Draft | null => {
  try {
    const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) ?? 'null')
    const content = draft?.plan?.content
    if (draft?.username !== username || !Array.isArray(content?.points) || !Array.isArray(content?.legs) || content.legs.length !== Math.max(0, content.points.length - 1)) return null
    const forecast = Array.isArray(draft.forecast?.legs) && Date.parse(draft.forecast.departure) > Date.now() - PAST_MS ? draft.forecast : noForecast()
    return { plan: draft.plan, saved: draft.saved, forecast }
  } catch {
    return null
  }
}

/**
 * The route being planned, shared by the map, the course calculation and its print view. It stays on the device until the
 * member stores it.
 */
export function useRoutePlan() {
  const { user } = storeToRefs(useUserStore())
  const username = user.value?.username
  // another member may sign in without loading the application anew
  const draft = useState<Draft & { username?: string }>('flightPreparationRoute')
  if (!draft.value || draft.value.username !== username) {
    const plan = emptyPlan()
    draft.value = { username, ...(storedDraft(username) ?? { plan, saved: fingerprint(plan), forecast: noForecast() }) }
  }
  watch(draft, value => localStorage.setItem(DRAFT_KEY, JSON.stringify(value)), { deep: true })

  const plan = computed(() => draft.value.plan)
  const content = computed(() => plan.value.content)
  const changed = computed(() => fingerprint(plan.value) !== draft.value.saved)
  /** Nothing in it yet, e.g. the empty form of the course calculation. */
  const blank = computed(() => content.value.points.every(point => !point.name && !hasPosition(point)) && content.value.legs.every(leg => Object.values(leg).every(value => value === null)))

  const year = decimalYear(new Date())
  /** null while a place has no position */
  const measured = computed<(LegMeasure | null)[]>(() => content.value.legs.map((_, index) => {
    const [from, to] = [content.value.points[index]!, content.value.points[index + 1]!]
    if (!hasPosition(from) || !hasPosition(to)) return null
    const measure = measureLeg(from, to)
    return measure && { ...measure, variation: isMagneticModelValid(year) ? magneticVariation(middleOf(from, to), year) : null }
  }))

  const forecast = computed(() => draft.value.forecast)
  /** About when the middle of each leg is flown, with the time for circling: without the wind, which is only asked for with it. null without a departure. */
  const legTimes = computed<(string | null)[]>(() => {
    if (!forecast.value.departure) return content.value.legs.map(() => null)
    let time = Date.parse(forecast.value.departure)
    return content.value.legs.map((leg, index) => {
      const distance = leg.distance ?? measured.value[index]?.distance ?? 0
      const average = averageAirspeed(leg, content.value.aircraft)
      const airspeed = 'airspeed' in average ? average.airspeed : leg.tas
      const duration = airspeed ? distance / airspeed * 3_600_000 : 0
      const middle = new Date(time + duration / 2).toISOString()
      time += duration
      return middle
    })
  })
  const forecastKeys = computed(() => content.value.legs.map((leg, index) => {
    const [from, to] = [content.value.points[index]!, content.value.points[index + 1]!]
    return JSON.stringify([from.lon, from.lat, to.lon, to.lat, leg.altitude, legTimes.value[index], forecast.value.model])
  }))
  /** What the forecast says about each leg as it is now; null: nothing asked for or not answered yet. */
  const forecasts = computed(() => forecastKeys.value.map((key, index) => {
    const found = forecast.value.legs[index]
    return forecast.value.departure && found?.key === key ? found : null
  }))
  /**
   * What is calculated with: the forecast fills what is not entered. Direction and speed belong together, so entering one
   * of them replaces both.
   */
  const effective = computed<Leg[]>(() => content.value.legs.map((leg, index) => {
    const found = forecasts.value[index]
    const wind = leg.windFrom === null && leg.windSpeed === null ? found?.wind : null
    return { ...leg, ...(wind ? { windFrom: wind.from, windSpeed: wind.speed } : {}), qnh: leg.qnh ?? found?.qnh?.value ?? null }
  }))
  const results = computed(() => effective.value.map((leg, index) => calculateLeg(leg, measured.value[index]!, content.value.aircraft)))
  const total = computed(() => ({ distance: totalOf(results.value.map(leg => leg.distance)), duration: totalOf(results.value.map(leg => leg.duration)) }))

  const nextLeg = (): Leg => {
    const last = content.value.legs.at(-1)
    return last ? { ...last, ...OWN_OF_A_LEG } : { ...emptyLeg(), tas: content.value.aircraft.cruiseSpeed }
  }
  /** What was entered for the way between two other places is wrong now. */
  const forget = (index: number) => {
    const leg = content.value.legs[index]
    if (leg) Object.assign(leg, OWN_OF_A_LEG)
  }

  const addPoint = (point: Partial<RoutePoint> = {}) => {
    const { points, legs } = content.value
    if (isRouteTooLong(points.length + 1)) return
    if (points.length) legs.push(nextLeg())
    points.push({ name: '', lon: null, lat: null, elevation: null, ...point })
  }
  /** The form without a map starts with one leg. */
  const startForm = () => {
    while (content.value.points.length < 2) addPoint()
  }
  const placePoint = (index: number, { lon, lat, elevation = null }: { lon: number, lat: number, elevation?: number | null }) => {
    const { points, legs } = content.value
    if (!points[index]) return
    Object.assign(points[index], { lon, lat, elevation })
    // what was measured by hand belonged to the former places
    for (const leg of [index - 1, index]) {
      if (legs[leg] && hasPosition(points[leg]!) && hasPosition(points[leg + 1]!)) Object.assign(legs[leg], { course: null, distance: null, variation: null })
    }
  }
  /** A place of the map: for the first one of the form still without a position, else at the end. */
  const placeNext = (point: RoutePoint & { lon: number, lat: number }) => {
    const open = content.value.points.findIndex(other => !hasPosition(other))
    if (open < 0) return addPoint(point)
    placePoint(open, point)
    if (point.name) content.value.points[open]!.name = point.name
  }
  const removePoint = (index: number) => {
    const { points, legs } = content.value
    points.splice(index, 1)
    legs.splice(Math.min(index, legs.length - 1), 1)
    if (index > 0) forget(index - 1)
  }
  const swapPoints = (index: number) => {
    const { points } = content.value
    const [first, second] = [points[index], points[index + 1]]
    if (!first || !second) return
    points.splice(index, 2, second, first)
    ;[index - 1, index, index + 1].forEach(forget)
  }
  const reverse = () => {
    content.value.points.reverse()
    content.value.legs.reverse()
    content.value.legs.forEach((_, index) => forget(index))
  }
  const setPoints = (points: RoutePoint[]) => {
    const first = { ...nextLeg() }
    content.value.points = points.map(point => ({ ...point }))
    content.value.legs = points.slice(1).map(() => ({ ...first }))
  }
  /** Altitude, wind, speeds and pressure of one leg for all of them. */
  const applyToAll = (index: number) => {
    const { altitude, windFrom, windSpeed, tas, climb, qnh } = content.value.legs[index]!
    content.value.legs.forEach(leg => Object.assign(leg, { altitude, windFrom, windSpeed, tas, climb, qnh }))
  }
  /** Copies the values of an aircraft of the club; null = another one, entered by hand. */
  /** Copies the values, with water ballast the ones that differ then. */
  const chooseAircraft = (aircraft: PrepAircraft | null, withBallast = false) => {
    const values = noAircraft()
    if (aircraft) {
      const ballast = withBallast ? aircraft.ballast : null
      Object.assign(values, { type: aircraft.type, registration: aircraft.registration, deviations: aircraft.deviations.map(row => ({ ...row })), waterBallast: ballast?.litres ?? null })
      for (const { key } of AIRCRAFT_FIELDS) values[key] = ballast?.[key] ?? aircraft[key]
    }
    const former = content.value.aircraft.cruiseSpeed
    content.value.aircraft = values
    content.value.legs.forEach(leg => {
      if (values.cruiseSpeed !== null && (leg.tas === null || leg.tas === former)) leg.tas = values.cruiseSpeed
    })
  }

  const replace = (next: RoutePlan) => {
    draft.value.plan = next
    draft.value.saved = fingerprint(next)
  }
  const clear = () => {
    replace(emptyPlan())
    draft.value.forecast = noForecast()
  }
  /** What was stored; a route of somebody else becomes a copy of the own. */
  const open = ({ route, version, content: stored }: RouteDetail) =>
    replace({ id: route.mine ? route.id : null, version: route.mine ? version : null, name: route.name, shared: route.mine && route.shared, content: structuredClone(toRaw(stored)) })

  return {
    plan, content, changed, blank, measured, results, total,
    forecast, legTimes, forecastKeys, forecasts, effective,
    addPoint, startForm, placePoint, placeNext, removePoint, swapPoints, reverse, setPoints, applyToAll, chooseAircraft, clear, open
  }
}

/** The name of a place, or its number while it has none. */
export function pointLabel(point: RoutePoint | undefined, index: number) {
  return point?.name.trim() || `WP ${index + 1}`
}

/** "50° 10,2′ N, 9° 05,0′ E" */
export function formatPosition({ lon, lat }: { lon: number, lat: number }, locale: string) {
  const part = (angle: number, sides: string) => {
    const tenths = Math.round(Math.abs(angle) * 600)
    return `${Math.floor(tenths / 600)}° ${((tenths % 600) / 10).toLocaleString(locale, { minimumIntegerDigits: 2, minimumFractionDigits: 1 })}′ ${angle < 0 ? sides[1] : sides[0]}`
  }
  return `${part(lat, 'NS')}, ${part(lon, 'EW')}`
}

/** Numbers of the form with at most so many decimals; "–" for what is missing. */
export function formatNumber(value: number | null | undefined, locale: string, digits = 0, unit = '') {
  return value === null || value === undefined ? '–' : `${value.toLocaleString(locale, { minimumFractionDigits: digits, maximumFractionDigits: digits })}${unit && ` ${unit}`}`
}
