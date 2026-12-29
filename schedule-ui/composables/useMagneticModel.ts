import { WMM_COEFFICIENTS, WMM_EPOCH, WMM_VALID_UNTIL } from '~/wmm2025'

/** The magnetic variation out of the World Magnetic Model, calculated here without asking anybody. No Vue in here. */

const DEGREE = 12
const EARTH_KM = 6371.2
const EQUATOR_KM = 6378.137
const POLE_KM = 6356.7523142

/** A moment as part of its year, e.g. 2026.5. */
export function decimalYear(date: Date) {
  const start = Date.UTC(date.getUTCFullYear(), 0, 1)
  return date.getUTCFullYear() + (date.getTime() - start) / (Date.UTC(date.getUTCFullYear() + 1, 0, 1) - start)
}

export const isMagneticModelValid = (year: number) => year >= WMM_EPOCH && year < WMM_VALID_UNTIL

/** Degrees between true and magnetic north, east positive. `altitude` in kilometres changes it only a little. */
export function magneticVariation({ lon, lat }: { lon: number, lat: number }, year: number, altitude = 0): number {
  const rad = Math.PI / 180
  const phi = lat * rad
  const lambda = lon * rad
  // from the ellipsoid to the sphere of the model
  const normal = EQUATOR_KM ** 2 / Math.hypot(EQUATOR_KM * Math.cos(phi), POLE_KM * Math.sin(phi))
  const across = (normal + altitude) * Math.cos(phi)
  const up = (normal * (POLE_KM / EQUATOR_KM) ** 2 + altitude) * Math.sin(phi)
  const radius = Math.hypot(across, up)
  const spherical = Math.asin(up / radius)
  const [cosine, sine] = [Math.sin(spherical), Math.cos(spherical)]

  // associated Legendre functions of the colatitude (Schmidt) and their derivatives
  const P: number[][] = [[1]]
  const dP: number[][] = [[0]]
  for (let n = 1; n <= DEGREE; n++) {
    P[n] = []
    dP[n] = []
    for (let m = 0; m <= n; m++) {
      if (m === n) {
        const factor = n === 1 ? 1 : Math.sqrt(1 - 1 / (2 * n))
        P[n]![m] = factor * sine * P[n - 1]![m - 1]!
        dP[n]![m] = factor * (sine * dP[n - 1]![m - 1]! + cosine * P[n - 1]![m - 1]!)
      } else {
        const root = Math.sqrt(n ** 2 - m ** 2)
        const second = Math.sqrt((n - 1) ** 2 - m ** 2)
        P[n]![m] = ((2 * n - 1) * cosine * P[n - 1]![m]! - second * (P[n - 2]?.[m] ?? 0)) / root
        dP[n]![m] = ((2 * n - 1) * (cosine * dP[n - 1]![m]! - sine * P[n - 1]![m]!) - second * (dP[n - 2]?.[m] ?? 0)) / root
      }
    }
  }

  let [north, east, down] = [0, 0, 0]
  for (const [n, m, g0, h0, gPerYear, hPerYear] of WMM_COEFFICIENTS) {
    const g = g0 + (year - WMM_EPOCH) * gPerYear
    const h = h0 + (year - WMM_EPOCH) * hPerYear
    const scale = (EARTH_KM / radius) ** (n + 2)
    const [cosM, sinM] = [Math.cos(m * lambda), Math.sin(m * lambda)]
    north += scale * (g * cosM + h * sinM) * dP[n]![m]!
    east += scale * m * (g * sinM - h * cosM) * P[n]![m]! / sine
    down -= scale * (n + 1) * (g * cosM + h * sinM) * P[n]![m]!
  }
  const tilt = spherical - phi
  return Math.atan2(east, north * Math.cos(tilt) - down * Math.sin(tilt)) / rad
}
