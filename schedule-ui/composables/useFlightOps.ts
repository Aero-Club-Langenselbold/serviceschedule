import type { Altitude, AltitudeUnit, FlightOpsDay, FlightOpsEvent } from '~/types/flight-operations'

export const ALTITUDE_UNITS: AltitudeUnit[] = ['FL', 'FT_MSL']
/** The highest value of a unit, as the backend checks it. */
export const ALTITUDE_MAX: Record<AltitudeUnit, number> = { FT_MSL: 60000, FL: 600 }

/**
 * The flight operations ("Flugbetrieb") in words: altitudes, events and times. The events carry no texts, only what
 * happened and the names kept with them.
 */
export const useFlightOps = () => {
  const { t, locale } = useI18n()

  /** "FL 75", "1500 ft MSL" or "GND" for a lower limit without altitude. */
  const formatAltitude = (altitude: Altitude | null) => altitude
    ? t(`flightOps.altitude.${altitude.unit}`, { value: altitude.value.toLocaleString(locale.value) })
    : t('flightOps.altitude.ground')

  const formatTime = (instant: string) => new Date(instant).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })

  /** "14:05" of a moment for a time input. */
  const timeOf = (instant: string) => {
    const date = new Date(instant)
    return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }

  /** The moment of a time ("14:05") on a day ("2026-05-02") in the time of the device; null without time. */
  const momentOf = (day: string, time: string | null | undefined) => {
    if (!time) {
      return null
    }
    const [year, month, date] = day.split('-').map(Number) as [number, number, number]
    const [hours, minutes] = time.split(':').map(Number) as [number, number]
    return new Date(year, month - 1, date, hours, minutes).toISOString()
  }

  const describe = (event: FlightOpsEvent, numbers: Map<string, number>): string => {
    const none = t('flightOps.none')
    switch (event.type) {
      case 'DIRECTOR_TAKEN_OVER':
        return t('flightOps.events.DIRECTOR_TAKEN_OVER', { name: event.director ?? none })
      case 'INSTRUCTOR_SET':
      case 'SECOND_INSTRUCTOR_SET':
        return event.instructor ? t(`flightOps.events.${event.type}`, { name: event.instructor }) : t(`flightOps.events.${event.type}_NONE`)
      case 'DIRECTION_SET':
        return t('flightOps.events.DIRECTION_SET', { direction: event.direction ?? none })
      case 'SECTOR_GRANTED':
        return t('flightOps.events.SECTOR_GRANTED', { sector: event.sector, lower: formatAltitude(event.lower), upper: formatAltitude(event.upper), contact: event.contact ?? none })
      case 'SECTOR_WITHDRAWN':
        return event.automatic
          ? t('flightOps.events.SECTOR_WITHDRAWN_AUTOMATIC', { sector: event.sector })
          : t('flightOps.events.SECTOR_WITHDRAWN', { sector: event.sector, contact: event.contact ?? none })
      case 'CORRECTED':
        return event.voided
          ? t('flightOps.events.VOIDED', { number: numbers.get(event.refersToId!) })
          : t('flightOps.events.CORRECTED', { number: numbers.get(event.refersToId!) })
      default:
        return t(`flightOps.events.${event.type}`)
    }
  }

  /** What a correction says the event should have been, in words (the type of the original with the fields of the correction). */
  const describeCorrection = (correction: FlightOpsEvent, original: FlightOpsEvent | undefined, numbers: Map<string, number>) =>
    original ? describe({ ...correction, type: original.type, automatic: original.automatic }, numbers) : ''

  /** Number of every event (from 1), as in the minutes. */
  const numbersOf = (day: FlightOpsDay) => new Map(day.events.map(event => [event.id, event.seq + 1]))

  const protocolPath = (date: string) => `/operations/flight/days/${date}/protocol?lang=${locale.value.startsWith('de') ? 'de' : 'en'}`

  return { formatAltitude, formatTime, timeOf, momentOf, describe, describeCorrection, numbersOf, protocolPath }
}
