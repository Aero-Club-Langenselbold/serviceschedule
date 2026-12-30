import type { Leg, RouteAircraft, ThermalHour } from '~/types/flight-preparation'

/**
 * When a glider arrives at the waypoints. The form "Kursberechnung" only knows the way straight ahead; here the time spent
 * circling is added: what is lost in height while gliding is climbed again with the mean climb entered for the leg. Nothing
 * of it is stored, and no Vue in here.
 */

/**
 * Sink in m/s at an airspeed in km/h, from the best glide alone: half of the drag there grows with the square of the speed,
 * the other half falls with it. Without the best glide nothing is known.
 */
export function sinkAt(tas: number, { glideRatio, glideSpeed }: Pick<RouteAircraft, 'glideRatio' | 'glideSpeed'>): number | null {
  if (!glideRatio || !glideSpeed || !(tas > 0)) return null
  const part = tas / glideSpeed
  return glideSpeed / 3.6 / glideRatio * (part ** 3 + 1 / part) / 2
}

/**
 * NO_TAS … NO_DISTANCE: what is missing. NO_CLIMB: with a mean climb of 0 nobody gets on. DRIFT: circling, the wind carries
 * the glider back further than it glides ahead.
 */
export type ScheduleProblem = 'NO_TAS' | 'NO_WIND' | 'NO_DISTANCE' | 'NO_GLIDE' | 'NO_CLIMB' | 'DRIFT'

/** airspeed: of the way through the air, circles included, in km/h. circling: with climbs, else straight ahead. */
export type LegSchedule = { duration: number | null, airspeed: number | null, circling: boolean, problem: ScheduleProblem | null }

/** How fast a leg is flown on average through the air: with a mean climb the part of the time spent circling makes no way. */
export function averageAirspeed(leg: Pick<Leg, 'tas' | 'climb'>, aircraft: Pick<RouteAircraft, 'glideRatio' | 'glideSpeed'>): { airspeed: number } | { problem: ScheduleProblem } {
  if (!leg.tas) return { problem: 'NO_TAS' }
  if (leg.climb === null) return { airspeed: leg.tas }
  const sink = sinkAt(leg.tas, aircraft)
  if (sink === null) return { problem: 'NO_GLIDE' }
  if (leg.climb <= 0) return { problem: 'NO_CLIMB' }
  return { airspeed: leg.tas * leg.climb / (leg.climb + sink) }
}

/** The wind acts all the time, gliding and circling, so the wind triangle with the average airspeed gives the way made. */
export function scheduleLeg(leg: Leg, measured: LegMeasure | null, aircraft: RouteAircraft): LegSchedule {
  const circling = leg.climb !== null
  const average = averageAirspeed(leg, aircraft)
  if ('problem' in average) return { duration: null, airspeed: null, circling, problem: average.problem }
  const { duration, impossible, distance } = calculateLeg({ ...leg, tas: average.airspeed }, measured, aircraft)
  return { duration, airspeed: average.airspeed, circling, problem: duration !== null ? null : impossible ? 'DRIFT' : distance === null ? 'NO_DISTANCE' : 'NO_WIND' }
}

/** One time per waypoint, the first one is the departure; null from the first leg on that can not be calculated. */
export function arrivalsOf(departure: string, legs: LegSchedule[]): (string | null)[] {
  let time: number | null = Date.parse(departure)
  return [departure, ...legs.map(({ duration }) => {
    time = time === null || duration === null ? null : time + duration * 60_000
    return time === null ? null : new Date(time).toISOString()
  })]
}

/** NONE: no usable thermals all day. EARLY and LATE: before they begin and after they end. UNKNOWN: no thermal map for it. */
export type ThermalFit = 'FITS' | 'EARLY' | 'LATE' | 'NONE' | 'UNKNOWN'

const HOUR = 3_600_000

/**
 * Whether a leg lies within the thermals of its place, from the estimate of the maps: they last from the first to the last
 * hour of the day with usable climb. hour: the one closest to the middle of the leg.
 */
export function thermalsDuring(hours: ThermalHour[], from: string, until: string): { fit: ThermalFit, hour: ThermalHour | null, end: string | null } {
  const [start, stop] = [Date.parse(from), Date.parse(until)]
  const middle = (start + stop) / 2
  const at = (hour: ThermalHour) => Date.parse(hour.step.at)
  const day = hours.filter(({ step }) => forecastDay(step.at) === forecastDay(new Date(middle).toISOString()))
  if (!day.length) return { fit: 'UNKNOWN', hour: null, end: null }
  const closest = day.reduce((best, hour) => Math.abs(at(hour) - middle) < Math.abs(at(best) - middle) ? hour : best)
  const hour = Math.abs(at(closest) - middle) <= HOUR ? closest : null
  const usable = day.filter(({ climb }) => climb)
  if (!usable.length) return { fit: 'NONE', hour, end: null }
  const end = usable.at(-1)!.step.at
  // hours that are over are missing, so the first one there is does not have to be the beginning
  const early = usable[0] !== day[0] && start < Date.parse(usable[0]!.step.at)
  return { fit: stop > Date.parse(end) ? 'LATE' : early ? 'EARLY' : 'FITS', hour, end }
}
