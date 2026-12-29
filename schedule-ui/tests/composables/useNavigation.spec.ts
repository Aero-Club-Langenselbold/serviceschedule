import { describe, expect, it } from 'vitest'
import { measureLeg, pathBetween } from '~/composables/useGeodesy'
import { calculateLeg, deviationAt, emptyLeg, formatAngle, formatCourse, formatDuration, normalizeCourse, totalOf, UNIT_FACTORS, windTriangle } from '~/composables/useNavigation'

const KT = 1 / UNIT_FACTORS.kmhPerKt
const NO_TABLE = { deviations: [] }

describe('wind triangle', () => {
  it('holds the case of the form', () => {
    const { correction, heading, groundSpeed } = windTriangle(90, 100, 360, 20)!
    expect(correction).toBeCloseTo(-11.54, 2)
    expect(heading).toBeCloseTo(78.46, 2)
    expect(groundSpeed).toBeCloseTo(97.98, 2)

    const leg = calculateLeg({ ...emptyLeg(), course: 90, tas: 100, windFrom: 360, windSpeed: 20 * KT, variation: 4, deviation: -2 }, null, NO_TABLE)
    expect(leg.magneticHeading).toBeCloseTo(74.46, 2)
    expect(leg.compassHeading).toBeCloseTo(76.46, 2)
  })

  // "Flugplanung" of the SPL theory, chapter 9.4.5
  it.each([
    [322, 36, -6.1, 315.9, 312.9, 51.1, 42],
    [57, 30, -14.7, 42.3, 39.3, 76.8, 23],
    [184, 45, 14.9, 198.9, 195.9, 76.4, 35]
  ])('holds the leg on %d° of the flight planning', (course, distance, correction, heading, magnetic, groundSpeed, minutes) => {
    const leg = calculateLeg({ ...emptyLeg(), course, distance, tas: 70, windFrom: 300, windSpeed: 20 * KT, variation: 3 }, null, NO_TABLE)
    expect(leg.correction).toBeCloseTo(correction, 1)
    expect(leg.heading).toBeCloseTo(heading, 1)
    expect(leg.magneticHeading).toBeCloseTo(magnetic, 1)
    expect(leg.groundSpeed).toBeCloseTo(groundSpeed, 1)
    expect(Math.round(leg.duration!)).toBe(minutes)
    if (course === 184) expect(Math.round(leg.reverseHeading!)).toBe(349)
  })

  it('knows wind from ahead, from behind, across and none', () => {
    expect(windTriangle(90, 100, 90, 20)).toMatchObject({ groundSpeed: expect.closeTo(80, 9), correction: expect.closeTo(0, 9) })
    expect(windTriangle(90, 100, 270, 20)).toMatchObject({ groundSpeed: expect.closeTo(120, 9), correction: expect.closeTo(0, 9) })
    const [right, left] = [windTriangle(0, 100, 90, 30)!, windTriangle(0, 100, 270, 30)!]
    expect(right.correction).toBeCloseTo(17.46, 2)
    expect(left.correction).toBeCloseTo(-17.46, 2)
    expect(left.heading).toBeCloseTo(342.54, 2)
    expect(right.groundSpeed).toBeCloseTo(left.groundSpeed, 9)
    expect(windTriangle(123, 100, 0, 0)).toEqual({ correction: 0, heading: 123, groundSpeed: 100 })
  })

  it('says when a course can not be flown', () => {
    // more crosswind than speed, exactly as much, no way against the wind, only backwards
    expect(windTriangle(0, 50, 90, 60)).toBeNull()
    expect(windTriangle(0, 50, 90, 50)).toBeNull()
    expect(windTriangle(0, 50, 0, 50)).toBeNull()
    expect(windTriangle(0, 50, 0, 70)).toBeNull()
    expect(windTriangle(0, 0, 0, 0)).toBeNull()
    const leg = calculateLeg({ ...emptyLeg(), course: 0, distance: 10, tas: 50, windFrom: 90, windSpeed: 60 * KT }, null, NO_TABLE)
    expect(leg).toMatchObject({ impossible: true, heading: null, groundSpeed: null, duration: null, reverseHeading: null })
  })
})

describe('a leg of the form', () => {
  it('stays empty until it has what it needs', () => {
    expect(calculateLeg(emptyLeg(), null, NO_TABLE)).toMatchObject({ impossible: false, course: null, heading: null })
    const without = calculateLeg({ ...emptyLeg(), tas: 100, windSpeed: 10 }, { course: 10, distance: 50, variation: 4 }, NO_TABLE)
    expect(without).toMatchObject({ impossible: false, course: 10, distance: 50, variation: 4, heading: null, duration: null })
    // no wind needs no direction, and without a table there is no compass heading
    const calm = calculateLeg({ ...emptyLeg(), tas: 100, windSpeed: 0 }, { course: 10, distance: 50, variation: 4 }, NO_TABLE)
    expect(calm).toMatchObject({ heading: 10, magneticHeading: 6, deviation: null, compassHeading: null, duration: 30 })
  })

  it('takes what was entered before what was measured, also 0', () => {
    const leg = calculateLeg({ ...emptyLeg(), course: 20, distance: 10, variation: 0, deviation: 0, tas: 100, windSpeed: 0 }, { course: 10, distance: 50, variation: 4 }, { deviations: [{ heading: 0, deviation: 9 }] })
    expect(leg).toMatchObject({ course: 20, distance: 10, magneticHeading: 20, compassHeading: 20 })
  })

  it('reads the deviation between two entries of the table, also over north', () => {
    const table = [{ heading: 330, deviation: 3 }, { heading: 30, deviation: -3 }, { heading: 180, deviation: 0 }]
    expect(deviationAt(table, 0)).toBeCloseTo(0, 9)
    expect(deviationAt(table, 345)).toBeCloseTo(1.5, 9)
    expect(deviationAt(table, 30)).toBe(-3)
    expect(deviationAt(table, 105)).toBeCloseTo(-1.5, 9)
    expect(deviationAt([{ heading: 90, deviation: 2 }], 200)).toBe(2)
    expect(deviationAt([], 200)).toBeNull()
  })

  it('sums up only complete legs', () => {
    expect(totalOf([1, 2.5])).toBe(3.5)
    expect(totalOf([1, null])).toBeNull()
    expect(totalOf([])).toBeNull()
  })

  it('shows angles and times', () => {
    expect([7.4, 359.6, -10].map(formatCourse)).toEqual(['007°', '000°', '350°'])
    expect([4, -6.12, 0.04, -0.04].map(angle => formatAngle(angle, 'de-DE'))).toEqual(['+4,0°', '−6,1°', '0,0°', '0,0°'])
    expect([42.3, 59.6, 125]. map(formatDuration)).toEqual(['42 min', '1 h 00 min', '2 h 05 min'])
    expect([-90, 720, 360].map(normalizeCourse)).toEqual([270, 0, 0])
  })
})

describe('distances and courses (WGS84)', () => {
  it('measures as the reference does', () => {
    // Flinders Peak – Buninyong, the example of Vincenty: 54972.271 m, 306°52'05.37" at the start, 307°10'25.07" at the end
    const { distance, course } = measureLeg({ lon: 144.42486788888888, lat: -37.95103341666667 }, { lon: 143.92649552777777, lat: -37.65282113888889 })!
    expect(distance).toBeCloseTo(54.972271, 6)
    expect(course).toBeCloseTo((306.868159 + 307.173631) / 2, 5)
    // one degree along the equator and along a meridian at 50 degrees
    expect(measureLeg({ lon: 0, lat: 0 }, { lon: 1, lat: 0 })).toMatchObject({ distance: expect.closeTo(111.319491, 6), course: expect.closeTo(90, 9) })
    expect(measureLeg({ lon: 9, lat: 51 }, { lon: 9, lat: 50 })).toMatchObject({ distance: expect.closeTo(111.239, 2), course: expect.closeTo(180, 9) })
  })

  it('takes the course at the middle, so the way back is exactly the other way round', () => {
    const [a, b] = [{ lon: 8, lat: 50 }, { lon: 11, lat: 50.5 }]
    const [there, back] = [measureLeg(a, b)!, measureLeg(b, a)!]
    expect(back.distance).toBeCloseTo(there.distance, 9)
    expect(back.course - there.course).toBeCloseTo(180, 6)
    // north lies between both ends
    expect(Math.abs(measureLeg({ lon: 9, lat: 50 }, { lon: 9.0001, lat: 51 })!.course)).toBeLessThan(0.01)
    expect(measureLeg(a, a)).toEqual({ distance: 0, course: 0 })
  })

  it('draws the shortest way', () => {
    const path = pathBetween({ lon: 6, lat: 50 }, { lon: 11.6, lat: 50 })
    expect(path[0]).toEqual([6, 50])
    expect(path.at(-1)).toEqual([11.6, 50])
    expect(path[Math.floor(path.length / 2)]![1]).toBeGreaterThan(50.03)
    expect(pathBetween({ lon: 6, lat: 50 }, { lon: 6, lat: 50 })).toHaveLength(2)
  })
})
