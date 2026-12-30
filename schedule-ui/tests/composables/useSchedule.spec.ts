import { describe, expect, it } from 'vitest'
import { emptyLeg } from '~/composables/useNavigation'
import { arrivalsOf, averageAirspeed, scheduleLeg, sinkAt, thermalsDuring } from '~/composables/useSchedule'
import type { Leg, RouteAircraft, ThermalHour } from '~/types/flight-preparation'

const GLIDER = { glideRatio: 40, glideSpeed: 100, deviations: [] } as unknown as RouteAircraft
const leg = (values: Partial<Leg>): Leg => ({ ...emptyLeg(), course: 90, distance: 74.23, tas: 100, windFrom: 0, windSpeed: 0, ...values })

describe('sink', () => {
  it('is the one of the best glide there and grows on both sides of the slowest sink', () => {
    expect(sinkAt(100, GLIDER)).toBeCloseTo(100 / 3.6 / 40, 9)
    // an ASK 21 (34 at 90 km/h) sinks with about 1 m/s at 110 km/h and 2 m/s at 145 km/h
    expect(sinkAt(110, { glideRatio: 34, glideSpeed: 90 })).toBeCloseTo(0.97, 2)
    expect(sinkAt(145, { glideRatio: 34, glideSpeed: 90 })).toBeCloseTo(1.77, 1)
    expect(sinkAt(50, GLIDER)!).toBeGreaterThan(sinkAt(76, GLIDER)!)
  })
  it('is unknown without the best glide', () => {
    expect(sinkAt(100, { glideRatio: null, glideSpeed: 100 })).toBeNull()
    expect(sinkAt(100, { glideRatio: 40, glideSpeed: null })).toBeNull()
  })
})

describe('leg of the schedule', () => {
  it('adds the time for climbing what was lost', () => {
    // 2 m/s up, 0.694 m/s down: circling takes 0.347 of the time of gliding
    expect(averageAirspeed(leg({ climb: 2 }), GLIDER)).toEqual({ airspeed: expect.closeTo(74.23, 2) })
    expect(scheduleLeg(leg({ climb: 2 }), null, GLIDER)).toMatchObject({ duration: expect.closeTo(60, 2), circling: true, problem: null })
  })
  it('is the one of the form without a climb, also without values of the aircraft', () => {
    expect(scheduleLeg(leg({}), null, { deviations: [] } as unknown as RouteAircraft)).toEqual({ duration: expect.closeTo(44.54, 2), airspeed: 100, circling: false, problem: null })
  })
  it('lets the wind act while gliding and circling', () => {
    const wind = 20 / 1.852
    const kmh = (from: number) => 74.23 / (scheduleLeg(leg({ climb: 2, windFrom: from, windSpeed: wind }), null, GLIDER).duration! / 60)
    expect(kmh(90)).toBeCloseTo(54.23, 1)
    expect(kmh(270)).toBeCloseTo(94.23, 1)
    // gliding 1 h with 100 km/h against 60 km/h and 0.347 h carried back: 40 - 20.8 km in 1.347 h
    expect(74.23 / (scheduleLeg(leg({ climb: 2, windFrom: 90, windSpeed: 60 / 1.852 }), null, GLIDER).duration! / 60)).toBeCloseTo((40 - 60 * 0.3472) / 1.3472, 1)
  })
  it('names what is missing instead of guessing', () => {
    const problem = (values: Partial<Leg>, aircraft = GLIDER) => {
      const result = scheduleLeg(leg(values), null, aircraft)
      expect(result.duration).toBeNull()
      return result.problem
    }
    expect(problem({ tas: null })).toBe('NO_TAS')
    expect(problem({ windSpeed: null })).toBe('NO_WIND')
    expect(problem({ distance: null })).toBe('NO_DISTANCE')
    expect(problem({ climb: 2 }, { ...GLIDER, glideRatio: null })).toBe('NO_GLIDE')
    expect(problem({ climb: 0 })).toBe('NO_CLIMB')
    expect(problem({ climb: 0.3, windFrom: 90, windSpeed: 30 })).toBe('DRIFT')
  })
  it('has no arrival after the first leg without a time', () => {
    const [good, bad] = [scheduleLeg(leg({}), null, GLIDER), scheduleLeg(leg({ tas: null }), null, GLIDER)]
    expect(arrivalsOf('2026-07-01T10:00:00.000Z', [{ ...good, duration: 30 }, bad, good])).toEqual(['2026-07-01T10:00:00.000Z', '2026-07-01T10:30:00.000Z', null, null])
  })
})

describe('thermals of a leg', () => {
  const at = (hour: number, minute = 0) => new Date(2026, 6, 1, hour, minute).toISOString()
  const hour = (time: string, climb: number | null) => ({ step: { at: time }, climb }) as ThermalHour
  const day = [hour(at(9), 0), hour(at(11), 0.8), hour(at(12), 1.5), hour(at(13), 2), hour(at(17), 0.6), hour(at(18), 0)]
  const fit = (from: string, until: string, hours = day) => thermalsDuring(hours, from, until).fit

  it('last from the first to the last hour with usable climb', () => {
    expect(thermalsDuring(day, at(12), at(13))).toMatchObject({ fit: 'FITS', end: at(17) })
    expect(thermalsDuring(day, at(12, 20), at(13)).hour!.climb).toBe(2)
    expect(fit(at(16), at(17))).toBe('FITS')
    expect(fit(at(16), at(17, 1))).toBe('LATE')
    expect(fit(at(10), at(12))).toBe('EARLY')
  })
  it('does not take the hours that are over for a late beginning', () => {
    expect(fit(at(10, 30), at(12), day.slice(1))).toBe('FITS')
  })
  it('says when there are none or no map', () => {
    expect(fit(at(12), at(13), [hour(at(12), 0), hour(at(13), null)])).toBe('NONE')
    expect(thermalsDuring(day, new Date(2026, 6, 2, 12).toISOString(), new Date(2026, 6, 2, 13).toISOString())).toEqual({ fit: 'UNKNOWN', hour: null, end: null })
    // no hour close enough, but the day is known
    expect(thermalsDuring(day, at(14, 50), at(15, 10))).toMatchObject({ fit: 'FITS', hour: null })
  })
})
