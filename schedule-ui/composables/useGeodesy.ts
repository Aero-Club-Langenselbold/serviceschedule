/** Distances and courses on the ellipsoid WGS84, as the map and every satellite navigation use it. No Vue in here. */

const EQUATOR_KM = 6378.137
const FLATTENING = 1 / 298.257223563
const POLE_KM = EQUATOR_KM * (1 - FLATTENING)

export type LonLat = { lon: number, lat: number }

/**
 * The shortest way between two places (Vincenty): kilometres and the true course at its middle, where a chart is measured
 * (the course changes along the way because the meridians converge). Null for places on opposite sides of the earth.
 */
export function measureLeg(from: LonLat, to: LonLat): { distance: number, course: number } | null {
  const rad = Math.PI / 180
  const L = (to.lon - from.lon) * rad
  const U1 = Math.atan((1 - FLATTENING) * Math.tan(from.lat * rad))
  const U2 = Math.atan((1 - FLATTENING) * Math.tan(to.lat * rad))
  const [sinU1, cosU1, sinU2, cosU2] = [Math.sin(U1), Math.cos(U1), Math.sin(U2), Math.cos(U2)]
  let lambda = L
  for (let round = 0; round < 100; round++) {
    const [sinL, cosL] = [Math.sin(lambda), Math.cos(lambda)]
    const sinSigma = Math.hypot(cosU2 * sinL, cosU1 * sinU2 - sinU1 * cosU2 * cosL)
    // the same place
    if (sinSigma === 0) return { distance: 0, course: 0 }
    const cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosL
    const sigma = Math.atan2(sinSigma, cosSigma)
    const sinAlpha = cosU1 * cosU2 * sinL / sinSigma
    const cos2Alpha = 1 - sinAlpha ** 2
    const cos2M = cos2Alpha === 0 ? 0 : cosSigma - 2 * sinU1 * sinU2 / cos2Alpha
    const C = FLATTENING / 16 * cos2Alpha * (4 + FLATTENING * (4 - 3 * cos2Alpha))
    const before = lambda
    lambda = L + (1 - C) * FLATTENING * sinAlpha * (sigma + C * sinSigma * (cos2M + C * cosSigma * (2 * cos2M ** 2 - 1)))
    if (Math.abs(lambda - before) > 1e-12) continue

    const u2 = cos2Alpha * (EQUATOR_KM ** 2 - POLE_KM ** 2) / POLE_KM ** 2
    const A = 1 + u2 / 16384 * (4096 + u2 * (-768 + u2 * (320 - 175 * u2)))
    const B = u2 / 1024 * (256 + u2 * (-128 + u2 * (74 - 47 * u2)))
    const delta = B * sinSigma * (cos2M + B / 4 * (cosSigma * (2 * cos2M ** 2 - 1) - B / 6 * cos2M * (4 * sinSigma ** 2 - 3) * (4 * cos2M ** 2 - 3)))
    const start = Math.atan2(cosU2 * sinL, cosU1 * sinU2 - sinU1 * cosU2 * cosL)
    const end = Math.atan2(cosU1 * sinL, -sinU1 * cosU2 + cosU1 * sinU2 * cosL)
    // the middle of both, also over north
    const course = Math.atan2(Math.sin(start) + Math.sin(end), Math.cos(start) + Math.cos(end)) / rad
    return { distance: POLE_KM * A * (sigma - delta), course: course < 0 ? course + 360 : course }
  }
  return null
}

/** Places along the shortest way, both ends included, about every 20 km: straight lines between them follow it on a map. */
export function pathBetween(from: LonLat, to: LonLat): [number, number][] {
  const rad = Math.PI / 180
  const vector = ({ lon, lat }: LonLat) => [Math.cos(lat * rad) * Math.cos(lon * rad), Math.cos(lat * rad) * Math.sin(lon * rad), Math.sin(lat * rad)] as const
  const [a, b] = [vector(from), vector(to)]
  const angle = Math.acos(Math.min(1, Math.max(-1, a[0] * b[0] + a[1] * b[1] + a[2] * b[2])))
  const steps = Math.min(200, Math.max(1, Math.ceil(angle * 6371 / 20)))
  const between = Array.from({ length: steps - 1 }, (_, index): [number, number] => {
    const share = (index + 1) / steps
    const [ofA, ofB] = [Math.sin((1 - share) * angle) / Math.sin(angle), Math.sin(share * angle) / Math.sin(angle)]
    const [x, y, z] = [ofA * a[0] + ofB * b[0], ofA * a[1] + ofB * b[1], ofA * a[2] + ofB * b[2]]
    return [Math.atan2(y, x) / rad, Math.atan2(z, Math.hypot(x, y)) / rad]
  })
  return [[from.lon, from.lat], ...between, [to.lon, to.lat]]
}

export function middleOf(from: LonLat, to: LonLat): LonLat {
  return { lon: (from.lon + to.lon) / 2, lat: (from.lat + to.lat) / 2 }
}
