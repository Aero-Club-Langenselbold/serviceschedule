import type { Leg, PrepAircraft, RouteAircraft, RouteContent, RouteDetail, RoutePoint } from '~/types/flight-preparation'

/** The route being planned. id null: not stored yet, or a copy of somebody else's. */
export type RoutePlan = { id: string | null, version: number | null, name: string, shared: boolean, content: RouteContent }

const DRAFT_KEY = 'flightPreparation.route'

const noAircraft = (): RouteAircraft => ({
  type: null, registration: null, glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null, deviations: []
})
const emptyPlan = (): RoutePlan => ({ id: null, version: null, name: '', shared: false, content: { points: [], legs: [], aircraft: noAircraft(), weather: null, remarks: null } })

/** What belongs to one leg only; the rest is usually the same on all of them. */
const OWN_OF_A_LEG = { course: null, distance: null, variation: null, deviation: null, notes: null } as const

const fingerprint = ({ name, shared, content }: RoutePlan) => JSON.stringify([name, shared, content])

/** The draft on this device; the one of somebody else who used it before is not shown. */
const storedDraft = (username: string | undefined): { plan: RoutePlan, saved: string } | null => {
  try {
    const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) ?? 'null')
    const content = draft?.plan?.content
    return draft?.username === username && Array.isArray(content?.points) && Array.isArray(content?.legs) && content.legs.length === Math.max(0, content.points.length - 1) ? draft : null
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
  const draft = useState<{ username?: string, plan: RoutePlan, saved: string }>('flightPreparationRoute')
  if (!draft.value || draft.value.username !== username) {
    const plan = emptyPlan()
    draft.value = { username, ...(storedDraft(username) ?? { plan, saved: fingerprint(plan) }) }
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
  const results = computed(() => content.value.legs.map((leg, index) => calculateLeg(leg, measured.value[index]!, content.value.aircraft)))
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
  const chooseAircraft = (aircraft: PrepAircraft | null) => {
    const { id: _, version: __, ...values } = toRaw(aircraft) ?? { ...noAircraft(), id: '', version: 0 }
    const former = content.value.aircraft.cruiseSpeed
    content.value.aircraft = structuredClone(values)
    content.value.legs.forEach(leg => {
      if (values.cruiseSpeed !== null && (leg.tas === null || leg.tas === former)) leg.tas = values.cruiseSpeed
    })
  }

  const replace = (next: RoutePlan) => {
    draft.value.plan = next
    draft.value.saved = fingerprint(next)
  }
  const clear = () => replace(emptyPlan())
  /** What was stored; a route of somebody else becomes a copy of the own. */
  const open = ({ route, version, content: stored }: RouteDetail) =>
    replace({ id: route.mine ? route.id : null, version: route.mine ? version : null, name: route.name, shared: route.mine && route.shared, content: structuredClone(toRaw(stored)) })

  return {
    plan, content, changed, blank, measured, results, total,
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
