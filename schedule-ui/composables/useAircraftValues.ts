import type { Ballast, PrepAircraft } from '~/types/flight-preparation'

type Row = { heading: number | null, deviation: number | null }
/** What is typed in about an aircraft; rows and litres may still be missing. */
export type AircraftValues = Omit<PrepAircraft, 'id' | 'aircraftId' | 'version' | 'type' | 'registration' | 'deviations' | 'ballast'> & {
  deviations: Row[]
  ballast: Omit<Ballast, 'litres'> & { litres: number | null } | null
}

const emptyPerformance = () => ({ glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null })
export const emptyAircraftValues = (): AircraftValues => ({ ...emptyPerformance(), deviations: [], ballast: null })
export const emptyBallast = (): NonNullable<AircraftValues['ballast']> => ({ litres: null, ...emptyPerformance() })

export function aircraftValuesOf(aircraft: PrepAircraft): AircraftValues {
  const { id: _, aircraftId: _a, version: _v, type: _t, registration: _r, ...values } = aircraft
  return JSON.parse(JSON.stringify(values))
}

/** 0 and 360 are the same heading. */
export function hasDuplicateHeading(rows: Row[]) {
  const headings = rows.map(row => row.heading).filter(heading => heading !== null).map(normalizeCourse)
  return new Set(headings).size < headings.length
}

export const areAircraftValuesComplete = (values: AircraftValues) => !hasDuplicateHeading(values.deviations) && (!values.ballast || !!values.ballast.litres)

/** What is sent: rows left empty are no entries of the table. */
export const aircraftValuesBody = (values: AircraftValues) => ({ ...values, deviations: values.deviations.filter(row => row.heading !== null && row.deviation !== null) })

/** i18n key of what went wrong while saving. */
export const aircraftErrorKey = (status?: number) => `flightPrep.aircraft.${status === 409 ? 'conflict' : status === 400 ? 'invalid' : 'saveError'}`
