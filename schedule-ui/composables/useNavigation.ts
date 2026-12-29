import type { Deviation, Leg, RouteAircraft, RoutePoint } from '~/types/flight-preparation'

/**
 * The calculations of the form "Kursberechnung" (docs, "Formblatt Kursberechnung"): angles in degrees, speeds in km/h, winds
 * from where they blow. Everything is exact, only the display rounds. No Vue in here, the tests hold the cases of the form.
 */

/** Exact factors: how many of the unit on the right make one of the left. */
export const UNIT_FACTORS = { kmPerNm: 1.852, kmhPerKt: 1.852, kmhPerMph: 1.609344, metresPerFoot: 0.3048, msPerFtMin: 0.00508 } as const

const rad = (degrees: number) => degrees * Math.PI / 180
const deg = (radians: number) => radians * 180 / Math.PI

/** 0 up to, not including, 360. */
export function normalizeCourse(degrees: number) {
  const course = degrees % 360
  return course < 0 ? course + 360 : course === 0 ? 0 : course
}

export type WindTriangle = {
  /** Luvwinkel: positive with the wind from the right */
  correction: number
  /** true heading */
  heading: number
  groundSpeed: number
}

/** The wind triangle; null when the course can not be flown: too much crosswind, or no way made against the wind. */
export function windTriangle(course: number, tas: number, windFrom: number, windSpeed: number): WindTriangle | null {
  if (!(tas > 0) || windSpeed < 0) return null
  const angle = rad(windFrom - course)
  const sine = windSpeed * Math.sin(angle) / tas
  if (Math.abs(sine) >= 1) return null
  const correction = Math.asin(sine)
  const groundSpeed = tas * Math.cos(correction) - windSpeed * Math.cos(angle)
  // the rest of a rounding is no way made
  return groundSpeed <= 1e-6 ? null : { correction: deg(correction) || 0, heading: normalizeCourse(course + deg(correction)), groundSpeed }
}

/** The deviation on a magnetic heading: between two entries of the table in a straight line, also over north. */
export function deviationAt(table: Deviation[], heading: number): number | null {
  if (!table.length) return null
  const entries = [...table].sort((a, b) => a.heading - b.heading)
  const wanted = normalizeCourse(heading)
  const next = entries.find(entry => normalizeCourse(entry.heading) >= wanted) ?? entries[0]!
  const before = [...entries].reverse().find(entry => normalizeCourse(entry.heading) <= wanted) ?? entries.at(-1)!
  const width = normalizeCourse(next.heading - before.heading)
  return width === 0 ? before.deviation : before.deviation + (next.deviation - before.deviation) * normalizeCourse(wanted - before.heading) / width
}

/** A leg of the form. Null: something it needs is missing. */
export type LegResult = {
  course: number | null
  distance: number | null
  variation: number | null
  /** the wind triangle has all it needs but the course can not be flown */
  impossible: boolean
  correction: number | null
  heading: number | null
  magneticHeading: number | null
  deviation: number | null
  compassHeading: number | null
  groundSpeed: number | null
  /** minutes */
  duration: number | null
  /** true course back, corrected for the same wind */
  reverseHeading: number | null
}

/** What the map knows of a leg: course at its middle, distance and variation. */
export type LegMeasure = { course: number, distance: number, variation: number | null }

/** Calculates one leg; what was entered goes before what was measured. Without a table there is no deviation, not 0. */
export function calculateLeg(leg: Leg, measured: LegMeasure | null, aircraft: Pick<RouteAircraft, 'deviations'>): LegResult {
  const course = leg.course ?? measured?.course ?? null
  const distance = leg.distance ?? measured?.distance ?? null
  const variation = leg.variation ?? measured?.variation ?? null
  // no wind needs no direction
  const windFrom = leg.windFrom ?? (leg.windSpeed === 0 ? 0 : null)
  const complete = course !== null && !!leg.tas && windFrom !== null && leg.windSpeed !== null
  const triangle = complete ? windTriangle(course, leg.tas!, windFrom, leg.windSpeed! * UNIT_FACTORS.kmhPerKt) : null
  const magneticHeading = triangle && variation !== null ? normalizeCourse(triangle.heading - variation) : null
  const deviation = leg.deviation ?? (magneticHeading === null ? null : deviationAt(aircraft.deviations, magneticHeading))
  return {
    course, distance, variation,
    impossible: complete && !triangle,
    correction: triangle?.correction ?? null,
    heading: triangle?.heading ?? null,
    magneticHeading,
    deviation,
    compassHeading: magneticHeading !== null && deviation !== null ? normalizeCourse(magneticHeading - deviation) : null,
    groundSpeed: triangle?.groundSpeed ?? null,
    duration: triangle && distance !== null ? distance / triangle.groundSpeed * 60 : null,
    reverseHeading: triangle && course !== null ? normalizeCourse(course + 180 - triangle.correction) : null
  }
}

/** The sum over all legs, null as long as one is missing: half a sum would look like the whole. */
export function totalOf(values: (number | null)[]): number | null {
  return values.length && values.every(value => value !== null) ? values.reduce<number>((sum, value) => sum + value!, 0) : null
}

/** Waypoints should be about 30 minutes apart; from here on the form says so. */
export const LONG_LEG_MINUTES = 45

export function emptyLeg(): Leg {
  return { altitude: null, windFrom: null, windSpeed: null, course: null, distance: null, variation: null, deviation: null, tas: null, climb: null, qnh: null, notes: null }
}

export const hasPosition = (point: RoutePoint): point is RoutePoint & { lon: number, lat: number } => point.lon !== null && point.lat !== null

// --- display

/** "007°": courses always with three digits. */
export function formatCourse(degrees: number) {
  return `${String(Math.round(normalizeCourse(degrees)) % 360).padStart(3, '0')}°`
}

/** "+4,0°", "−6,1°" */
export function formatAngle(degrees: number, locale: string) {
  const rounded = Math.round(degrees * 10) / 10
  return `${rounded > 0 ? '+' : rounded < 0 ? '−' : ''}${Math.abs(rounded).toLocaleString(locale, { minimumFractionDigits: 1 })}°`
}

/** Minutes as "42 min" or "1 h 05 min". */
export function formatDuration(minutes: number) {
  const whole = Math.round(minutes)
  return whole < 60 ? `${whole} min` : `${Math.floor(whole / 60)} h ${String(whole % 60).padStart(2, '0')} min`
}

/** The performance of an aircraft with the limits of the backend. */
export const AIRCRAFT_FIELDS = [
  { key: 'glideRatio', limits: { max: 99.9 } },
  { key: 'glideSpeed', limits: { max: 600, unit: 'km/h', whole: true } },
  { key: 'minSink', limits: { max: 20, unit: 'm/s' } },
  { key: 'minSinkSpeed', limits: { max: 600, unit: 'km/h', whole: true } },
  { key: 'climb', limits: { max: 30, unit: 'm/s' } },
  { key: 'climbSpeed', limits: { max: 600, unit: 'km/h', whole: true } },
  { key: 'cruiseSpeed', limits: { max: 600, unit: 'km/h', whole: true } }
] as const

/** The backend takes no longer route. */
export function isRouteTooLong(points: number) {
  return points > 100
}
